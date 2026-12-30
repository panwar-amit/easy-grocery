package com.github.panwaramit.easy.groczy.slots

import com.github.panwaramit.easy.groczy.slots.models.GroczySlotBookingModel
import de.hybris.platform.commerceservices.service.data.CommerceCartParameter
import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.core.model.order.CartEntryModel
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.core.model.order.delivery.DeliveryModeModel
import de.hybris.platform.core.model.order.payment.PaymentInfoModel
import de.hybris.platform.order.InvalidCartException
import de.hybris.platform.servicelayer.config.ConfigurationService
import de.hybris.platform.servicelayer.exceptions.ModelSavingException
import groovy.json.JsonSlurper
import org.apache.commons.configuration2.BaseConfiguration
import spock.lang.Specification
import spock.lang.Unroll

import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.function.Supplier

import static com.github.panwaramit.easy.groczy.slots.Slots.Answer.*

/** What the storefront may offer and what an order may have. The lock itself only shows with a real database. */
class SlotsTest extends Specification {

    /** Keeps the bookings in memory */
    static class MemoryStore extends SlotStore {
        List<SlotWindow> all = []
        List<GroczySlotBookingModel> bookings = []
        int failNext = 0

        List<SlotWindow> windows(String mode) { mode == 'standard' ? all : [] }
        Map<String, Integer> taken(Collection<String> codes, String cart, long now) {
            bookings.findAll { it.windowCode in codes && it.cartGuid != cart && (it.orderCode || it.heldUntil > now) }.countBy { key(it.windowCode, it.deliveryDay) }
        }
        GroczySlotBookingModel ofCart(String guid) { bookings.find { it.cartGuid == guid && !it.orderCode } }
        GroczySlotBookingModel ofOrder(String code) { bookings.find { it.orderCode == code } }
        def <T> T locked(String code, Supplier<T> work) { work.get() }
        void forgetAbandoned(String code, long now) { }
        void order(GroczySlotBookingModel b, String code) { b.orderCode = code }
        void hold(String guid, SlotWindow w, LocalDate day, long until) {
            if (failNext-- > 0) throw new ModelSavingException('the row is there already')
            def b = ofCart(guid)
            if (!b) bookings.add(b = new GroczySlotBookingModel(cartGuid: guid))
            b.windowCode = w.code; b.deliveryDay = day.toString(); b.startTime = w.start.toString(); b.endTime = w.end.toString(); b.heldUntil = until
        }
    }

    // 22:00 on 30 December in UTC is 03:30 on the 31st in India
    static final String NIGHT = '2026-12-30T22:00:00Z'

    def store = new MemoryStore()
    def slots = new Slots(store: store, configurationService: Stub(ConfigurationService) { getConfiguration() >> new BaseConfiguration() })

    def setup() {
        at(NIGHT)
        store.all = [SlotWindow.of('morning', '07:00', '10:00', 0, 2, 12, 1)]
    }

    void at(String time) { slots.clock = Clock.fixed(Instant.parse(time), ZoneOffset.UTC) }

    CartModel cart(String guid, String mode = 'standard', boolean paid = true) {
        def entries = [Stub(CartEntryModel)]
        return Stub(CartModel) {
            getGuid() >> guid; getDeliveryMode() >> (mode ? Stub(DeliveryModeModel) { getCode() >> mode } : null)
            getPaymentInfo() >> (paid ? Stub(PaymentInfoModel) : null); getEntries() >> entries
        }
    }

    def "days are those of India, and today is closed 12 hours before"() {
        expect:
        slots.offer(cart('a')).days*.day == ['2027-01-01', '2027-01-02']
    }

    @Unroll
    def "a window closes #hours hours before it starts, to the minute: #time"() {
        expect:
        SlotWindow.of('w', '07:00', '10:00', 0, 3, hours, 1).isOpen(LocalDate.parse('2026-12-31'), Instant.parse(time).atZone(java.time.ZoneId.of('Asia/Kolkata'))) == open

        where:
        time                   | hours || open
        '2026-12-30T13:30:00Z' | 12    || true
        '2026-12-30T13:30:01Z' | 12    || false
        '2026-12-31T01:30:00Z' | 0     || true
        '2026-12-31T01:31:00Z' | 0     || false
    }

    def "only one cart gets the last place, and it can keep it"() {
        expect:
        slots.choose(cart('a'), 'morning', '2027-01-01') == HELD
        slots.choose(cart('b'), 'morning', '2027-01-01') == FULL
        slots.choose(cart('a'), 'morning', '2027-01-01') == HELD
        slots.choose(cart('b'), 'morning', '2027-01-02') == HELD
        slots.offer(cart('b')).days*.windows*.available == [[false], [true]]
        slots.offer(cart('b')).selected.day == '2027-01-02'
    }

    def "another choice gives the first place back"() {
        when:
        slots.choose(cart('a'), 'morning', '2027-01-01')
        slots.choose(cart('a'), 'morning', '2027-01-02')

        then:
        slots.choose(cart('b'), 'morning', '2027-01-01') == HELD
    }

    def "after 30 minutes others can have it, and the first cart is told"() {
        given:
        slots.choose(cart('a'), 'morning', '2027-01-01')
        at('2026-12-30T22:31:00Z')

        expect: 'nobody else wants it: the first cart still has it'
        slots.offer(cart('a')).selected
        slots.renew(cart('a')) == HELD

        when:
        at('2026-12-30T23:05:00Z')
        slots.choose(cart('b'), 'morning', '2027-01-01')

        then:
        !slots.offer(cart('a')).selected
        slots.renew(cart('a')) == FULL
    }

    def "a window that closes while the customer pays is kept, but not for ever"() {
        given:
        at('2026-12-31T13:25:00Z')
        slots.choose(cart('a'), 'morning', '2027-01-01')

        when:
        at('2026-12-31T13:35:00Z')

        then:
        slots.renew(cart('a')) == HELD

        when:
        at('2026-12-31T13:56:00Z')

        then:
        slots.renew(cart('a')) == CLOSED
    }

    @Unroll
    def "a wish for #code on #day is refused"() {
        expect:
        slots.choose(cart('a'), code, day) == CLOSED
        store.bookings.isEmpty()

        where:
        code      | day
        'morning' | '2026-12-31'
        'morning' | '2027-01-03'
        'morning' | '2020-01-01'
        'morning' | "1' OR '1'='1"
        'morning' | null
        'other'   | '2027-01-01'
        null      | '2027-01-01'
    }

    def "a window of another delivery mode does not count"() {
        given:
        slots.choose(cart('a'), 'morning', '2027-01-01')
        store.all = [SlotWindow.of('evening', '19:00', '22:00', 1, 2, 12, 1)]

        expect:
        slots.renew(cart('a')) == MISSING
        !slots.offer(cart('a')).selected
    }

    def "two clicks at the same moment end with one row"() {
        given:
        store.failNext = 1

        expect:
        slots.choose(cart('a'), 'morning', '2027-01-01') == HELD
        store.bookings.size() == 1
    }

    def "the order takes the place with it"() {
        given:
        slots.choose(cart('a'), 'morning', '2027-01-01')
        slots.order(cart('a'), '0001')
        at('2026-12-31T05:00:00Z')

        expect:
        slots.ofOrder('0001') == [code: 'morning', day: '2027-01-01', start: '07:00', end: '10:00']
        slots.ofOrder('0002') == null
        slots.choose(cart('b'), 'morning', '2027-01-01') == FULL
    }

    @Unroll
    def "before the payment, a cart #what gives #expected"() {
        given:
        def found = []

        when:
        new SlotCartCheck(slots: slots).afterValidateCart(new CommerceCartParameter(cart: basket.call(this)), found)

        then:
        found*.statusCode == expected
        found.every { it.entry }

        where:
        what                                | basket                                    || expected
        'without a window'                  | { it.cart('a') }                          || ['groczySlotMissing']
        'of a delivery mode with no windows' | { it.cart('a', 'post') }                 || []
        'that has no payment yet'           | { it.cart('a', 'standard', false) }       || []
        'with a window'                     | { it.slots.choose(it.cart('a'), 'morning', '2027-01-01'); it.cart('a') } || []
    }

    def "an order without a window is refused, also when nobody checked the cart"() {
        when:
        new SlotOrderHook(slots: slots).beforePlaceOrder(new CommerceCheckoutParameter(cart: cart('a')))

        then:
        thrown(InvalidCartException)
    }

    def "carts of other shops are left alone"() {
        when:
        new SlotOrderHook(slots: slots).beforePlaceOrder(new CommerceCheckoutParameter(cart: cart('a', mode)))

        then:
        noExceptionThrown()

        where:
        mode << ['premium-gross', null]
    }

    @Unroll
    def "a window with a typing error is named: #start to #end, days #first to #last"() {
        when:
        SlotWindow.of('morning', start, end, first, last, 12, 5)

        then:
        def e = thrown(IllegalArgumentException)
        e.message.contains('morning')

        where:
        start   | end     | first | last
        '7 am'  | '10:00' | 1     | 2
        '10:00' | '07:00' | 1     | 2
        '07:00' | '10:00' | 3     | 2
        null    | '10:00' | 1     | 2
    }

    def "the types have tables of their own, so carts and orders keep theirs"() {
        expect:
        new JsonSlurper().parse(new File('src/main/resources/easytypes.json')).itemtypes*.deployment*.table == ['groczyslotwindows', 'groczyslotbookings']
    }

    def "SAP Commerce is told the class of each type, else it can save none of them"() {
        given:
        def properties = new Properties()
        new File('src/main/resources/easy.properties').withInputStream { properties.load(it) }

        expect:
        new JsonSlurper().parse(new File('src/main/resources/easytypes.json')).itemtypes.every {
            Class.forName(properties["easytype.${it.code}.modelClass"] as String).simpleName == it.modelClassName
        }
    }
}
