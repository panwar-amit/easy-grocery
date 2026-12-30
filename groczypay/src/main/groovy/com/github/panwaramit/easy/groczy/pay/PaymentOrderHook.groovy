package com.github.panwaramit.easy.groczy.pay

import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import de.hybris.platform.commerceservices.order.hook.CommercePlaceOrderMethodHook
import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.commerceservices.service.data.CommerceOrderResult
import de.hybris.platform.core.model.order.AbstractOrderModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.order.InvalidCartException
import de.hybris.platform.payment.dto.TransactionStatus
import de.hybris.platform.payment.dto.TransactionStatusDetails
import de.hybris.platform.payment.enums.PaymentTransactionType
import de.hybris.platform.payment.model.PaymentTransactionEntryModel
import de.hybris.platform.payment.model.PaymentTransactionModel
import de.hybris.platform.servicelayer.model.ModelService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** Refuses orders that nobody has paid for, and writes the payment into the ones that are paid. */
@CompileStatic
class PaymentOrderHook implements CommercePlaceOrderMethodHook {

    private static final ThreadLocal<GroczyPaymentModel> CURRENT = new ThreadLocal<>()

    @Resource(name = 'groczyPayMethods')
    PayMethods methods

    @Resource
    ModelService modelService

    static void begin(GroczyPaymentModel payment) {
        CURRENT.set(payment)
    }

    static void end() {
        CURRENT.remove()
    }

    /** SAP's own service would place an order "on invoice" without asking for money. */
    @Override
    void beforePlaceOrder(CommerceCheckoutParameter parameter) throws InvalidCartException {
        AbstractOrderModel cart = parameter.cart
        if (CURRENT.get() != null || cart == null || !methods.appliesTo(cart.site?.uid)) {
            return
        }
        if (cart.paymentInfo?.code?.startsWith(Payments.INFO_PREFIX) || !methods.hasCardForm(cart.site.uid)) {
            throw new InvalidCartException('The order is not paid')
        }
    }

    @Override
    void beforeSubmitOrder(CommerceCheckoutParameter parameter, CommerceOrderResult result) {
        GroczyPaymentModel paid = CURRENT.get()
        if (paid == null) {
            return
        }
        OrderModel order = result.order
        // SAP calculates the order again, so the total is compared again
        if (Amounts.payable(order) != paid.amount) {
            throw new PayException(409, 'CART_CHANGED', 'The total of the order is not what was paid')
        }
        PaymentTransactionModel payment = modelService.create(PaymentTransactionModel)
        payment.code = Payments.INFO_PREFIX + paid.code
        payment.order = order
        payment.info = order.paymentInfo
        payment.paymentProvider = 'groczypay-' + paid.method
        payment.requestId = paid.transaction
        payment.requestToken = paid.code
        payment.plannedAmount = Amounts.rupees(paid.amount)
        payment.currency = order.currency
        PaymentTransactionEntryModel entry = modelService.create(PaymentTransactionEntryModel)
        entry.code = payment.code + '-CAPTURE'
        entry.paymentTransaction = payment
        entry.type = PaymentTransactionType.CAPTURE
        entry.transactionStatus = TransactionStatus.ACCEPTED.name()
        entry.transactionStatusDetails = TransactionStatusDetails.SUCCESFULL.name()
        entry.requestId = paid.transaction
        entry.requestToken = paid.code
        entry.amount = payment.plannedAmount
        entry.currency = order.currency
        entry.time = new Date()
        modelService.saveAll(payment, entry)
        order.paymentTransactions = [payment]
        modelService.save(order)
    }

    @Override
    void afterPlaceOrder(CommerceCheckoutParameter parameter, CommerceOrderResult result) {
        // nothing
    }
}
