package com.github.panwaramit.easy.groczy.pay

import com.github.panwaramit.easy.groczy.pay.models.GroczyPayBackModel
import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import de.hybris.platform.basecommerce.model.site.BaseSiteModel
import de.hybris.platform.commerceservices.impersonation.ImpersonationService
import de.hybris.platform.commerceservices.order.CommerceCartModification
import de.hybris.platform.commerceservices.order.CommerceCartService
import de.hybris.platform.commerceservices.order.CommerceCheckoutService
import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.commerceservices.service.data.CommerceOrderResult
import de.hybris.platform.core.PK
import de.hybris.platform.core.enums.OrderStatus
import de.hybris.platform.core.model.c2l.CurrencyModel
import de.hybris.platform.core.model.c2l.LanguageModel
import de.hybris.platform.core.model.order.CartEntryModel
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.core.model.order.OrderEntryModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.core.model.order.delivery.DeliveryModeModel
import de.hybris.platform.core.model.order.payment.PaymentInfoModel
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.core.model.user.AddressModel
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.order.InvalidCartException
import de.hybris.platform.payment.model.PaymentTransactionModel
import de.hybris.platform.servicelayer.config.ConfigurationService
import de.hybris.platform.servicelayer.i18n.CommonI18NService
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.user.UserService
import de.hybris.platform.site.BaseSiteService
import org.apache.commons.configuration2.BaseConfiguration
import spock.lang.Specification
import spock.lang.Unroll

import java.util.function.Supplier

/** What becomes of the money. The locks and the real order only show in the shop, see tools/check_payment.py. */
class PaymentsTest extends Specification {

    static final long HOUR = 3_600_000L

    static class MemoryStore extends PaymentStore {
        List<GroczyPaymentModel> payments = []
        List<GroczyPayBackModel> backs = []
        CartModel cart
        OrderModel order
        GroczyPaymentModel payment(String code) { payments.find { it.code == code } }
        GroczyPaymentModel ofOrder(String code) { payments.find { it.orderCode == code } }
        List<GroczyPaymentModel> ofCart(String guid) { payments.findAll { it.cartGuid == guid } }
        GroczyPayBackModel payBack(String code) { backs.find { it.code == code } }
        List<GroczyPayBackModel> payBacks(String payment) { backs.findAll { it.payment == payment } }
        CartModel cart(String guid) { cart }
        OrderModel order(String code) { order }
        def <T> T locked(String guid, Supplier<T> work) { work.get() }
    }

    /** As the bean of a payment provider */
    static class Provider {
        String id = 'test'
        boolean ready = true
        Closure onStart = { [show: 'x'] }
        Map status = [state: 'WAITING']
        List<String> payBackSays = ['WAITING']
        String known = 'NONE'
        List<Map> paidBack = []
        int asked = 0
        boolean ready() { ready }
        Map start(Map p) { onStart(p) }
        Map check(String code) { asked++; status }
        String payBack(Map r) { paidBack << r; payBackSays.size() > 1 ? payBackSays.remove(0) : payBackSays[0] }
        String checkPayBack(Map r) { known }
    }

    def store = new MemoryStore()
    def provider = new Provider()
    def config = new BaseConfiguration()
    def configuration = Stub(ConfigurationService) { getConfiguration() >> config }
    def methods = new PayMethods(configurationService: configuration, methods: [provider])
    def models = Stub(ModelService) {
        create(_ as Class) >> { Class c -> c.getDeclaredConstructor().newInstance() }
        save(_) >> { args ->
            def m = args[0]
            if (m instanceof GroczyPaymentModel && !store.payments.any { it.is(m) }) store.payments << m
            if (m instanceof GroczyPayBackModel && !store.backs.any { it.is(m) }) store.backs << m
        }
    }
    def payBacks = Spy(PayBacks, constructorArgs: [])
    def checkout = Mock(CommerceCheckoutService)
    def cartService = Stub(CommerceCartService) { validateCart(_) >> { problems } }
    List problems = []
    double total = 345.5
    long quantity = 2
    def payments

    def setup() {
        config.setProperty('groczypay.sites', 'groczy')
        payBacks.methods = methods; payBacks.store = store; payBacks.modelService = models
        def language = Stub(LanguageModel) { getIsocode() >> 'hi' }
        payments = new Payments(methods: methods, store: store, payBacks: payBacks, modelService: models, commerceCartService: cartService, commerceCheckoutService: checkout,
                userService: Stub(UserService) { isAnonymousUser(_) >> false },
                impersonationService: Stub(ImpersonationService) { executeInContext(_, _) >> { ctx, work -> work.execute() } },
                baseSiteService: Stub(BaseSiteService) { getBaseSiteForUID(_) >> Stub(BaseSiteModel) { getStores() >> [] } },
                commonI18NService: Stub(CommonI18NService) { getCurrentLanguage() >> language; getLanguage(_) >> language })
        store.cart = cart()
    }

    CartModel cart() {
        def product = Stub(ProductModel) { getCode() >> 'rice' }
        def entry = Stub(CartEntryModel) { getProduct() >> product; getQuantity() >> { quantity } }
        return Stub(CartModel) {
            getGuid() >> 'g1'; getEntries() >> [entry]; getTotalPrice() >> { total }; getNet() >> false
            getCurrency() >> Stub(CurrencyModel) { getIsocode() >> 'INR' }
            getUser() >> Stub(CustomerModel) { getPk() >> PK.fromLong(1) }
            getDeliveryMode() >> Stub(DeliveryModeModel) { getCode() >> 'standard' }
            getDeliveryAddress() >> Stub(AddressModel) { getPk() >> PK.fromLong(2) }
            getPaymentInfo() >> Stub(PaymentInfoModel) { getCode() >> 'groczypay-1' }
        }
    }

    def "the payment is saved before the provider hears of it"() {
        given:
        def seen = null
        provider.onStart = { Map p -> seen = [store.payment(p.code)?.state, p.amount, p.customer]; [show: 'x'] }

        when:
        def browser = payments.start(store.cart, 'groczy', 'test', 34550, 'other')

        then:
        seen[0] == 'OPEN' && seen[1] == 345.50 && seen[2] ==~ /[0-9a-f]{24}/
        browser.payment ==~ /GZ[0-9a-f]{32}/ && browser.cart == 'g1' && browser.show == 'x'
        store.payments[0].amount == 34550 && store.payments[0].language == 'hi'
    }

    def "if the provider does not answer, the payment stays open: it may have arrived there"() {
        given:
        provider.onStart = { null }

        when:
        payments.start(store.cart, 'groczy', 'test', 34550, 'other')

        then:
        PayException refused = thrown()
        refused.code == 'NOT_AVAILABLE'
        store.payments[0].state == 'OPEN'
    }

    @Unroll
    def "no payment starts: #code"() {
        given:
        provider.ready = ready
        problems = changed ? [new CommerceCartModification()] : []

        when:
        payments.start(store.cart, site, 'test', shown, 'other')

        then:
        PayException refused = thrown()
        refused.code == code
        store.payments.isEmpty()

        where:
        site          | ready | shown | changed || code
        'electronics' | true  | 34550 | false   || 'NO_METHOD'
        'groczy'      | false | 34550 | false   || 'NO_METHOD'
        'groczy'      | true  | 34549 | false   || 'TOTAL_CHANGED'
        'groczy'      | true  | 34550 | true    || 'CART_CHANGED'
    }

    private String started() {
        String code = payments.start(store.cart, 'groczy', 'test', 34550, 'other').payment
        store.payment(code).checkedAt = 0
        return code
    }

    private static Map paid(def amount = 345.50, String currency = 'INR') { [state: 'PAID', transaction: 't1', amount: amount as BigDecimal, currency: currency] }

    def "money becomes an order, once"() {
        given:
        String code = started()
        provider.status = paid()

        when:
        payments.advance(code, 0)
        def after = payments.advance(code, 0)

        then:
        1 * checkout.placeOrder(_) >> new CommerceOrderResult(order: Stub(OrderModel) { getCode() >> 'O1'; getPaymentTransactions() >> [new PaymentTransactionModel()] })
        after.state == 'ORDERED' && after.orderCode == 'O1' && after.transaction == 't1'
        provider.asked == 1 && store.backs.isEmpty()
    }

    @Unroll
    def "another amount or currency is never an order: #amount #currency"() {
        given:
        String code = started()
        provider.status = paid(amount, currency)

        when:
        def after = payments.advance(code, 0)

        then:
        0 * checkout.placeOrder(_)
        after.state == 'UNCLEAR'

        where:
        amount | currency
        1.00   | 'INR'
        345.49 | 'INR'
        345.50 | 'USD'
    }

    @Unroll
    def "#said leaves the payment open, and it can still arrive"() {
        given:
        String code = started()
        provider.status = [state: said]
        payments.advance(code, 0)
        def before = store.payment(code).state
        provider.status = paid()
        checkout.placeOrder(_) >> new CommerceOrderResult(order: Stub(OrderModel) { getCode() >> 'O1'; getPaymentTransactions() >> [new PaymentTransactionModel()] })

        expect:
        before == 'OPEN'
        payments.advance(code, 0).state == 'ORDERED'

        where:
        said << ['UNKNOWN', 'WAITING', 'FAILED', 'NONE']
    }

    @Unroll
    def "after #hours hours, #said becomes #state"() {
        given:
        String code = started()
        store.payment(code).startedAt = System.currentTimeMillis() - hours * HOUR
        provider.status = [state: said]

        expect:
        payments.advance(code, 0).state == state

        where:
        said      | hours || state
        'FAILED'  | 23    || 'OPEN'
        'NONE'    | 25    || 'CLOSED'
        'WAITING' | 25    || 'OPEN'
        'UNKNOWN' | 25    || 'OPEN'
        'UNKNOWN' | 169   || 'UNCLEAR'
    }

    def "many who ask at once are one question to the provider"() {
        given:
        String code = started()

        when:
        5.times { payments.advance(code, 2500) }

        then:
        provider.asked == 1
    }

    @Unroll
    def "money that can't be an order goes back: #why"() {
        given:
        String code = started()
        provider.status = paid()
        change(this)

        when:
        def after = payments.advance(code, 0)

        then:
        0 * checkout.placeOrder(_)
        after.state == 'PAYING_BACK' && after.note == note
        provider.paidBack.size() == 1 && provider.paidBack[0].amount == 345.50 && provider.paidBack[0].transaction == 't1'

        where:
        why                       | note              | change
        'the cart was removed'    | 'ALREADY_ORDERED' | { it.store.cart = null }
        'the cart has more in it' | 'CART_CHANGED'    | { it.quantity = 3 }
        'the price changed'       | 'CART_CHANGED'    | { it.total = 400 }
        'something is sold out'   | 'CART_CHANGED'    | { it.problems = [new CommerceCartModification()] }
        'paid a second time'      | 'ALREADY_ORDERED' | { it.store.payments << new GroczyPaymentModel(code: 'x', cartGuid: 'g1', state: 'ORDERED') }
    }

    def "a fault of the shop is tried again for an hour, then the money goes back"() {
        given:
        String code = started()
        provider.status = paid()
        checkout.placeOrder(_) >> { throw new IllegalStateException('database') }

        when:
        def first = payments.advance(code, 0).state
        store.payment(code).checkedAt = System.currentTimeMillis() - 2 * HOUR
        def later = payments.advance(code, 0).state

        then:
        first == 'PAID' && later == 'PAYING_BACK'
        provider.paidBack.size() == 1
    }

    private GroczyPaymentModel ordered() {
        def p = new GroczyPaymentModel(code: 'GZ1', cartGuid: 'g1', state: 'ORDERED', orderCode: 'O1', amount: 34550L, method: 'test', transaction: 't1')
        store.payments << p
        return p
    }

    private void order(double left, OrderStatus status, long quantity) {
        def entry = Stub(OrderEntryModel) { getQuantity() >> quantity }
        store.order = Stub(OrderModel) { getTotalPrice() >> left; getNet() >> false; getStatus() >> status; getEntries() >> [entry] }
    }

    def "a lost answer is asked for, and tried again with the same number"() {
        given:
        ordered()
        provider.payBackSays = ['UNKNOWN', 'WAITING']
        def row = payBacks.forReturn(store.payments[0], 'RET1', 1000)
        def first = row.state

        when:
        row.nextCheckAt = 0L
        payBacks.advance(row.code)

        then:
        first == 'ASK' && row.state == 'WAITING'
        provider.paidBack*.code.unique().size() == 1

        when: "it had arrived"
        provider.known = 'DONE'
        row.nextCheckAt = 0L
        payBacks.advance(row.code)

        then:
        row.state == 'DONE' && provider.paidBack.size() == 2
    }

    def "after a refusal, staff can ask again and it gets a new number"() {
        given:
        ordered()
        provider.payBackSays = ['REFUSED', 'WAITING']
        def row = payBacks.forReturn(store.payments[0], 'RET1', 1000)

        when:
        def refused = row.state
        row.state = 'ASK'; row.nextCheckAt = 0L
        payBacks.advance(row.code)

        then:
        refused == 'REFUSED' && row.state == 'WAITING'
        provider.paidBack*.code.unique().size() == 2
    }

    def "a return is paid back once, and never more than was paid"() {
        given:
        def p = ordered()

        expect:
        payBacks.forReturn(p, 'RET1', 30000).is(payBacks.forReturn(p, 'RET1', 30000))
        payBacks.forReturn(p, 'RET2', 4551) == null
        payBacks.forReturn(p, 'RET2', 4550) != null
        payBacks.forReturn(p, 'RET3', 0) == null
        provider.paidBack*.amount == [300.00, 45.50]
    }

    def "of a partly cancelled order the difference goes back, later the rest"() {
        given:
        ordered()

        when:
        order(200.0d, OrderStatus.CREATED, 1)
        2.times { payBacks.cancelled('GZ1') }
        order(0.0d, OrderStatus.CANCELLED, 0)
        2.times { payBacks.cancelled('GZ1') }

        then:
        provider.paidBack*.amount == [145.50, 200.00]
    }

    def "an order that the fraud check cancelled is paid back completely"() {
        given:
        ordered()
        order(345.5d, OrderStatus.CANCELLED, 2)

        when:
        payBacks.cancelled('GZ1')

        then:
        provider.paidBack*.amount == [345.50]
    }

    @Unroll
    def "an order without a payment is refused: #why"() {
        given:
        config.setProperty('sop.post.url.groczy', cardForm)
        def cart = Stub(CartModel) { getSite() >> Stub(BaseSiteModel) { getUid() >> site }; getPaymentInfo() >> Stub(PaymentInfoModel) { getCode() >> info } }
        def refused = false

        when:
        try {
            new PaymentOrderHook(methods: methods).beforePlaceOrder(new CommerceCheckoutParameter(cart: cart))
        } catch (InvalidCartException ignored) {
            refused = true
        }

        then:
        refused == expected

        where:
        why                        | site          | info          | cardForm || expected
        'started, but not paid'    | 'groczy'      | 'groczypay-1' | '/form'  || true
        'no card form in the shop' | 'groczy'      | 'invoice'     | ''       || true
        'a card'                   | 'groczy'      | 'card'        | '/form'  || false
        'another site'             | 'electronics' | 'invoice'     | ''       || false
    }
}
