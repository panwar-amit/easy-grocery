package com.github.panwaramit.easy.groczy.pay

import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import de.hybris.platform.basecommerce.model.site.BaseSiteModel
import de.hybris.platform.catalog.CatalogVersionService
import de.hybris.platform.catalog.model.CatalogModel
import de.hybris.platform.catalog.model.CatalogVersionModel
import de.hybris.platform.commerceservices.enums.SalesApplication
import de.hybris.platform.commerceservices.impersonation.ImpersonationContext
import de.hybris.platform.commerceservices.impersonation.ImpersonationService
import de.hybris.platform.commerceservices.order.CommerceCartService
import de.hybris.platform.commerceservices.order.CommerceCheckoutService
import de.hybris.platform.commerceservices.service.data.CommerceCartParameter
import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.core.model.order.AbstractOrderEntryModel
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.core.model.order.payment.InvoicePaymentInfoModel
import de.hybris.platform.core.model.user.AddressModel
import de.hybris.platform.order.InvalidCartException
import de.hybris.platform.servicelayer.i18n.CommonI18NService
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.user.UserService
import de.hybris.platform.site.BaseSiteService
import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * From the first click to the order. The customer pays at the provider, so the money can arrive while nobody looks.
 * <ol>
 * <li>OPEN is saved before the provider hears of the payment. From then on, somebody asks for it until it is clear.</li>
 * <li>PAID: the provider says so, not the browser. The amount is the one that was asked for.</li>
 * <li>ORDERED is saved together with the order.</li>
 * </ol>
 * Money that can't become an order goes back: PAYING_BACK. CLOSED: nothing arrived. UNCLEAR: staff has to look.
 */
@CompileStatic
@Slf4j
class Payments {

    static final String OPEN = 'OPEN'
    static final String PAID = 'PAID'
    static final String ORDERED = 'ORDERED'
    static final String PAYING_BACK = 'PAYING_BACK'
    static final String CLOSED = 'CLOSED'
    static final String UNCLEAR = 'UNCLEAR'
    static final String INFO_PREFIX = 'groczypay-'

    private static final long MINUTE = 60_000L
    private static final long HOUR = 60 * MINUTE
    private static final long DAY = 24 * HOUR
    private static final int MOST_ATTEMPTS = 30
    private static final SecureRandom RANDOM = new SecureRandom()

    @Resource(name = 'groczyPayMethods')
    PayMethods methods

    @Resource(name = 'groczyPaymentStore')
    PaymentStore store

    @Resource(name = 'groczyPayBacks')
    PayBacks payBacks

    @Resource
    ModelService modelService

    @Resource
    UserService userService

    @Resource
    CommerceCartService commerceCartService

    @Resource
    CommerceCheckoutService commerceCheckoutService

    @Resource
    ImpersonationService impersonationService

    @Resource
    BaseSiteService baseSiteService

    @Resource
    CommonI18NService commonI18NService

    @Resource
    CatalogVersionService catalogVersionService

    /**
     * @param shown the total that the customer saw, in paise
     * @param device android, iphone or other
     */
    @CompileDynamic
    Map<String, Object> start(CartModel cart, String site, String methodId, long shown, String device) {
        if (!(methodId in methods.offered(site))) {
            throw new PayException(404, 'NO_METHOD', 'The shop does not offer this')
        }
        prepare(cart)
        long amount = Amounts.payable(cart)
        if (amount != shown) {
            throw new PayException(409, 'TOTAL_CHANGED', 'The total is not what the customer saw')
        }
        if (amount <= 0 || cart.currency.isocode != 'INR') {
            throw new PayException(409, 'NOTHING_TO_PAY', 'This can only be paid in rupees')
        }
        if (store.ofCart(cart.guid).size() >= MOST_ATTEMPTS) {
            throw new PayException(429, 'TOO_MANY', 'Too many payments were started for this cart')
        }
        long now = System.currentTimeMillis()
        GroczyPaymentModel payment = modelService.create(GroczyPaymentModel)
        payment.code = newCode()
        payment.cartGuid = cart.guid
        payment.site = site
        payment.language = commonI18NService.currentLanguage.isocode
        payment.method = methodId
        payment.amount = amount
        payment.fingerprint = Amounts.fingerprint(cart)
        payment.state = OPEN
        payment.startedAt = now
        payment.checkedAt = now
        payment.nextCheckAt = now + MINUTE
        modelService.save(payment)
        Map<String, Object> browser = methods.get(methodId).start([code: payment.code, amount: Amounts.rupees(amount), customer: customer(cart), device: device])
        if (browser == null) {
            throw new PayException(503, 'NOT_AVAILABLE', 'The payment provider does not answer')
        }
        return [payment: payment.code, cart: cart.guid] + browser
    }

    /** Asks the provider, unless somebody just did, and goes on as far as possible. */
    GroczyPaymentModel advance(String code, long atMostEvery) {
        GroczyPaymentModel payment = store.payment(code)
        if (payment == null) {
            return null
        }
        if (payment.state == OPEN && claim(payment, atMostEvery)) {
            check(payment)
        }
        payment = store.payment(code)
        if (payment.state == PAID) {
            place(payment)
            payment = store.payment(code)
        }
        return payment
    }

    /** Several browsers, nodes and the job can want to ask at the same moment. One does. */
    private boolean claim(GroczyPaymentModel seen, long atMostEvery) {
        return store.locked(seen.cartGuid) {
            GroczyPaymentModel payment = store.payment(seen.code)
            long now = System.currentTimeMillis()
            if (payment.state != OPEN || now < payment.checkedAt + atMostEvery) {
                return false
            }
            payment.checkedAt = now
            // Often in the beginning, then less and less
            payment.nextCheckAt = now + Math.max(MINUTE, Math.min(6 * HOUR, (now - payment.startedAt).intdiv(4).longValue()))
            modelService.save(payment)
            return true
        }
    }

    private void check(GroczyPaymentModel seen) {
        Map<String, Object> answer = ask(seen)
        String said = answer.get('state')
        store.locked(seen.cartGuid) {
            GroczyPaymentModel payment = store.payment(seen.code)
            if (payment.state != OPEN) {
                return null
            }
            long age = System.currentTimeMillis() - payment.startedAt
            if (said == 'PAID') {
                payment.transaction = answer.get('transaction') as String
                boolean exact = answer.get('currency') == 'INR' && Amounts.paise(answer.get('amount') as BigDecimal) == payment.amount && payment.transaction
                payment.state = exact ? PAID : UNCLEAR
                if (!exact) {
                    payment.note = 'The provider names another amount'
                    log.error("Payment ${payment.code}: the provider names another amount or no transaction. Staff has to look.")
                }
            } else if (said in ['FAILED', 'NONE']) {
                payment.note = said
                // The customer can try again at the provider for a while, with the same number
                if (age > DAY) {
                    payment.state = CLOSED
                }
            } else if (age > 7 * DAY) {
                payment.state = UNCLEAR
                payment.note = 'No clear answer for a week'
                log.error("Payment ${payment.code}: no clear answer from the provider for a week. Staff has to look.")
            } else {
                payment.note = null
            }
            modelService.save(payment)
            return null
        }
    }

    @CompileDynamic
    private Map<String, Object> ask(GroczyPaymentModel payment) {
        Object method = methods.get(payment.method)
        return method == null ? [state: 'UNKNOWN'] : method.check(payment.code)
    }

    /** The money is there. Either there is an order now, or the money goes back. */
    private void place(GroczyPaymentModel seen) {
        try {
            store.locked(seen.cartGuid) {
                GroczyPaymentModel payment = store.payment(seen.code)
                if (payment.state != PAID) {
                    return null
                }
                CartModel cart = store.cart(payment.cartGuid)
                if (cart == null || store.ofCart(payment.cartGuid).any { GroczyPaymentModel p -> p.state == ORDERED }) {
                    throw new PayException(409, 'ALREADY_ORDERED', 'The cart was ordered or removed')
                }
                OrderModel order = impersonationService.<OrderModel, PayException> executeInContext(contextOf(cart, payment), {
                    placeOrder(cart, payment)
                } as ImpersonationService.Executor<OrderModel, PayException>)
                payment.orderCode = order.code
                payment.state = ORDERED
                payment.note = null
                modelService.save(payment)
                return null
            }
        } catch (PayException refused) {
            log.warn("Payment ${seen.code} is paid back: ${refused.message}")
            payBacks.instead(seen, refused.code)
        } catch (RuntimeException e) {
            // All is as before, so the next try can work. After an hour the customer should not wait any longer.
            log.error("Payment ${seen.code} has arrived, but its order can't be placed yet", e)
            if (System.currentTimeMillis() - seen.checkedAt > HOUR) {
                payBacks.instead(seen, 'NOT_PLACED')
            }
        }
    }

    private OrderModel placeOrder(CartModel cart, GroczyPaymentModel payment) {
        prepare(cart)
        if (Amounts.fingerprint(cart) != payment.fingerprint) {
            throw new PayException(409, 'CART_CHANGED', 'The cart changed while it was paid')
        }
        CommerceCheckoutParameter parameter = new CommerceCheckoutParameter()
        parameter.enableHooks = true
        parameter.cart = cart
        parameter.salesApplication = SalesApplication.WEB
        OrderModel order
        PaymentOrderHook.begin(payment)
        try {
            order = commerceCheckoutService.placeOrder(parameter).order
        } catch (InvalidCartException ignored) {
            throw new PayException(409, 'CART_CHANGED', 'The cart can no longer be ordered')
        } finally {
            PaymentOrderHook.end()
        }
        if (order == null || !order.paymentTransactions) {
            throw new IllegalStateException('The order has no payment. Are the place-order hooks switched on?')
        }
        modelService.remove(cart)
        return order
    }

    /** Whether the cart can become an order now: address, delivery, stock, and what other extensions check. */
    private void prepare(CartModel cart) {
        if (!cart.entries) {
            throw new PayException(409, 'CART_CHANGED', 'The cart is empty')
        }
        if (userService.isAnonymousUser(cart.user) || cart.deliveryMode == null
                || (cart.deliveryAddress == null && cart.entries.any { AbstractOrderEntryModel it -> it.deliveryPointOfService == null })) {
            throw new PayException(409, 'NOT_COMPLETE', 'E-mail address, delivery address or delivery mode is missing')
        }
        if (!cart.paymentInfo?.code?.startsWith(INFO_PREFIX)) {
            // Other extensions only check a cart that has got as far as the payment
            InvoicePaymentInfoModel info = modelService.create(InvoicePaymentInfoModel)
            info.code = INFO_PREFIX + UUID.randomUUID()
            info.user = cart.user
            if (cart.deliveryAddress != null) {
                AddressModel billing = modelService.<AddressModel> clone(cart.deliveryAddress)
                billing.owner = info
                info.billingAddress = billing
            }
            modelService.save(info)
            cart.paymentInfo = info
            cart.paymentAddress = info.billingAddress
            modelService.save(cart)
        }
        CommerceCartParameter parameter = new CommerceCartParameter()
        parameter.enableHooks = true
        parameter.cart = cart
        if (!commerceCartService.validateCart(parameter).isEmpty()) {
            throw new PayException(409, 'CART_CHANGED', 'Stock, prices or delivery times changed')
        }
        commerceCartService.recalculateCart(parameter)
    }

    /** The job has no customer, no language and no catalogs of its own. */
    private ImpersonationContext contextOf(CartModel cart, GroczyPaymentModel payment) {
        BaseSiteModel site = baseSiteService.getBaseSiteForUID(payment.site)
        ImpersonationContext context = new ImpersonationContext()
        context.site = site
        context.user = cart.user
        context.currency = cart.currency
        context.language = commonI18NService.getLanguage(payment.language)
        Collection<CatalogVersionModel> versions = site.stores.collectMany { it.catalogs }.collect { CatalogModel it -> it.activeCatalogVersion }.findAll() as Collection<CatalogVersionModel>
        context.catalogVersions = versions
        return context
    }

    /** The provider gets no name and no e-mail address, only a number that stays the same for this customer. */
    private static String customer(CartModel cart) {
        return MessageDigest.getInstance('SHA-256').digest(('groczypay ' + cart.user.pk).getBytes(StandardCharsets.UTF_8)).encodeHex().toString().substring(0, 24)
    }

    private static String newCode() {
        byte[] bytes = new byte[16]
        RANDOM.nextBytes(bytes)
        return 'GZ' + bytes.encodeHex().toString()
    }
}
