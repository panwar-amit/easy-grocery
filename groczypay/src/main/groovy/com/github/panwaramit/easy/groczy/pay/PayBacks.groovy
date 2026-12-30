package com.github.panwaramit.easy.groczy.pay

import com.github.panwaramit.easy.groczy.pay.models.GroczyPayBackModel
import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import de.hybris.platform.core.enums.OrderStatus
import de.hybris.platform.core.model.order.AbstractOrderEntryModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.servicelayer.model.ModelService
import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/**
 * Money that goes back to the customer. ASK is saved first, so that it is not forgotten, and with a number that the provider takes only once,
 * so that it is not paid twice. WAITING: the provider has it. DONE, or REFUSED: staff has to look. If staff sets REFUSED to ASK, it is tried
 * again with a new number.
 */
@CompileStatic
@Slf4j
class PayBacks {

    static final String ASK = 'ASK'
    static final String WAITING = 'WAITING'
    static final String DONE = 'DONE'
    static final String REFUSED = 'REFUSED'

    private static final String CANCEL = 'cancel-'
    private static final long MINUTE = 60_000L

    @Resource(name = 'groczyPayMethods')
    PayMethods methods

    @Resource(name = 'groczyPaymentStore')
    PaymentStore store

    @Resource
    ModelService modelService

    /** The payment can't become an order, so all of it goes back. */
    void instead(GroczyPaymentModel seen, String why) {
        GroczyPayBackModel payBack = store.locked(seen.cartGuid) {
            GroczyPaymentModel payment = store.payment(seen.code)
            if (payment.state != Payments.PAID) {
                return null
            }
            payment.state = Payments.PAYING_BACK
            payment.note = why
            modelService.save(payment)
            return create(payment, 'no-order', payment.amount)
        }
        if (payBack != null) {
            advance(payBack.code)
        }
    }

    /** What was cancelled since the last time. */
    void cancelled(String code) {
        GroczyPaymentModel seen = store.payment(code)
        GroczyPayBackModel payBack = store.locked(seen.cartGuid) {
            GroczyPaymentModel payment = store.payment(code)
            OrderModel order = store.order(payment.orderCode)
            List<GroczyPayBackModel> before = store.payBacks(code)
            List<GroczyPayBackModel> cancels = before.findAll { GroczyPayBackModel b -> b.reason.startsWith(CANCEL) }
            boolean all = order.status == OrderStatus.CANCELLED || (order.entries ?: []).every { AbstractOrderEntryModel e -> !e.quantity }
            long due = payment.amount - (all ? 0L : Amounts.payable(order)) - sum(cancels)
            due = Math.min(due, payment.amount - sum(before))
            return due > 0 ? create(payment, CANCEL + (cancels.size() + 1), due) : null
        }
        if (payBack != null) {
            advance(payBack.code)
        }
    }

    /** For a return. The same return again gives the same row. */
    GroczyPayBackModel forReturn(GroczyPaymentModel seen, String returnCode, long amount) {
        GroczyPayBackModel payBack = store.locked(seen.cartGuid) {
            String reason = 'return-' + returnCode
            GroczyPayBackModel known = store.payBack(seen.code + ':' + reason)
            if (known != null) {
                return known
            }
            if (amount <= 0 || amount > seen.amount - sum(store.payBacks(seen.code))) {
                return null
            }
            return create(seen, reason, amount)
        }
        return payBack == null ? null : advance(payBack.code)
    }

    GroczyPayBackModel advance(String code) {
        GroczyPayBackModel seen = store.payBack(code)
        GroczyPaymentModel payment = store.payment(seen.payment)
        boolean mine = store.locked(payment.cartGuid) {
            GroczyPayBackModel now = store.payBack(code)
            if (!(now.state in [ASK, WAITING]) || now.nextCheckAt > System.currentTimeMillis()) {
                return false
            }
            // Nobody else asks in the meantime
            now.nextCheckAt = System.currentTimeMillis() + Math.min(60, 1 + now.asked) * MINUTE
            now.asked = now.asked + 1
            modelService.save(now)
            return true
        }
        if (!mine) {
            return store.payBack(code)
        }
        String said = ask(payment, store.payBack(code))
        store.locked(payment.cartGuid) {
            GroczyPayBackModel now = store.payBack(code)
            if (said in [DONE, WAITING, REFUSED] && now.state in [ASK, WAITING]) {
                now.state = said
                if (said == REFUSED) {
                    now.attempt = now.attempt + 1
                    now.asked = 0
                    log.error("The provider refused to pay back ${now.code}. Staff has to look.")
                }
                modelService.save(now)
            }
            return null
        }
        return store.payBack(code)
    }

    @CompileDynamic
    private String ask(GroczyPaymentModel payment, GroczyPayBackModel payBack) {
        Object method = methods.get(payment.method)
        if (method == null) {
            return 'UNKNOWN'
        }
        String number = number(payBack)
        if (payBack.state == WAITING || payBack.asked > 1) {
            // The answer to an earlier try can be lost
            String known = method.checkPayBack([payment: payment.code, code: number])
            if (known != 'NONE' || payBack.state == WAITING) {
                return known
            }
        }
        return method.payBack([payment: payment.code, transaction: payment.transaction, code: number, amount: Amounts.rupees(payBack.amount)])
    }

    /** The provider takes each number once. It is the same for every try, until staff wants a new attempt after a refusal. */
    private static String number(GroczyPayBackModel payBack) {
        String text = payBack.code + '|' + payBack.attempt
        return 'GR' + MessageDigest.getInstance('SHA-256').digest(text.getBytes(StandardCharsets.UTF_8)).encodeHex().toString().substring(0, 40)
    }

    private GroczyPayBackModel create(GroczyPaymentModel payment, String reason, long amount) {
        GroczyPayBackModel payBack = modelService.create(GroczyPayBackModel)
        payBack.code = payment.code + ':' + reason
        payBack.payment = payment.code
        payBack.reason = reason
        payBack.amount = amount
        payBack.state = ASK
        payBack.attempt = 1
        payBack.asked = 0
        payBack.nextCheckAt = 0L
        modelService.save(payBack)
        return payBack
    }

    private static long sum(List<GroczyPayBackModel> payBacks) {
        return payBacks.sum(0L) { GroczyPayBackModel it -> it.amount } as long
    }
}
