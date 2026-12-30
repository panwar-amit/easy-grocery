package com.github.panwaramit.easy.groczy.slots

import com.github.panwaramit.easy.groczy.slots.models.GroczySlotBookingModel
import com.github.panwaramit.easy.groczy.slots.models.GroczySlotWindowModel
import de.hybris.platform.core.PK
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import de.hybris.platform.tx.Transaction
import de.hybris.platform.tx.TransactionBody
import de.hybris.platform.util.Config
import de.hybris.platform.util.Utilities
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource
import org.springframework.jdbc.core.JdbcTemplate

import java.time.LocalDate
import java.util.function.Supplier

/** The windows and who has booked them. It always asks the database, because another node may just have changed them. */
@CompileStatic
@Slf4j
class SlotStore {

    private static final long DAY = 24L * 60 * 60 * 1000

    @Resource
    ModelService modelService

    @Resource
    FlexibleSearchService flexibleSearchService

    @Resource
    JdbcTemplate jdbcTemplate

    /** One wrong window must not take the others away. */
    List<SlotWindow> windows(String deliveryMode) {
        List<PK> found = this.<PK> search('SELECT {pk} FROM {GroczySlotWindow} WHERE {deliveryMode}=?mode AND {active}=?yes ORDER BY {startTime}, {code}',
                [mode: deliveryMode, yes: true] as Map<String, Object>, [PK])
        List<SlotWindow> windows = []
        for (PK pk : found) {
            GroczySlotWindowModel w = this.<GroczySlotWindowModel> load(pk)
            try {
                windows << SlotWindow.of(w.code, w.startTime, w.endTime, w.firstDay, w.lastDay, w.closesHoursBefore, w.capacity)
            } catch (IllegalArgumentException e) {
                log.error(e.message)
            }
        }
        return windows
    }

    /** How many orders and other carts have each window, with the key "code day". A cancelled order gives its place back. */
    Map<String, Integer> taken(Collection<String> windowCodes, String exceptCart, long now) {
        if (!windowCodes) {
            return [:]
        }
        List<List<Object>> rows = this.<List<Object>> search('''SELECT {b.windowCode}, {b.deliveryDay}, COUNT({b.pk})
                FROM {GroczySlotBooking AS b LEFT JOIN Order AS o ON {o.code}={b.orderCode} AND {o.versionID} IS NULL LEFT JOIN OrderStatus AS s ON {s.pk}={o.status}}
                WHERE {b.windowCode} IN (?codes) AND {b.cartGuid}<>?cart
                AND (({b.orderCode} IS NULL AND {b.heldUntil}>?now) OR ({b.orderCode} IS NOT NULL AND ({s.code} IS NULL OR {s.code} NOT IN (?cancelled))))
                GROUP BY {b.windowCode}, {b.deliveryDay}''',
                [codes: windowCodes, cart: exceptCart, now: now, cancelled: ['CANCELLED', 'CANCELLING']] as Map<String, Object>, [String, String, Integer])
        return rows.collectEntries { List<Object> row -> [(key(row[0] as String, row[1] as String)): row[2] as Integer] } as Map<String, Integer>
    }

    static String key(String windowCode, Object day) {
        return windowCode + ' ' + day
    }

    GroczySlotBookingModel ofCart(String cartGuid) {
        return booking('{cartGuid}=?v AND {orderCode} IS NULL', cartGuid)
    }

    GroczySlotBookingModel ofOrder(String orderCode) {
        return booking('{orderCode}=?v', orderCode)
    }

    /** Only one customer at a time can take a place in this window. Everything in the work is saved, or nothing. */
    def <T> T locked(String windowCode, Supplier<T> work) {
        return (T) Transaction.current().execute(new TransactionBody() {
            @Override
            Object execute() {
                // An update that changes nothing takes the row lock on every database. SAP's own lock call does not work on HSQLDB.
                jdbcTemplate.update('UPDATE ' + table('groczyslotwindows') + ' SET hjmpTS = hjmpTS WHERE p_code = ?', windowCode)
                return work.get()
            }
        })
    }

    void hold(String cartGuid, SlotWindow window, LocalDate day, long until) {
        GroczySlotBookingModel booking = ofCart(cartGuid)
        if (booking == null) {
            booking = modelService.create(GroczySlotBookingModel)
            booking.cartGuid = cartGuid
        }
        booking.windowCode = window.code
        booking.deliveryDay = day.toString()
        booking.startTime = window.start.toString()
        booking.endTime = window.end.toString()
        booking.heldUntil = until
        modelService.save(booking)
    }

    void order(GroczySlotBookingModel booking, String orderCode) {
        booking.orderCode = orderCode
        modelService.save(booking)
    }

    /** Carts that nobody came back to. In one statement, so that it cannot meet a customer who chooses again at this moment. */
    void forgetAbandoned(String windowCode, long now) {
        jdbcTemplate.update('DELETE FROM ' + table('groczyslotbookings') + ' WHERE p_windowcode = ? AND p_ordercode IS NULL AND p_helduntil < ?', windowCode, now - DAY)
    }

    private static String table(String name) {
        return Config.getString('db.tableprefix', '') + name
    }

    private GroczySlotBookingModel booking(String where, String value) {
        List<PK> found = this.<PK> search('SELECT {pk} FROM {GroczySlotBooking} WHERE ' + where, [v: value] as Map<String, Object>, [PK])
        return found.isEmpty() ? null : this.<GroczySlotBookingModel> load(found.get(0))
    }

    private <T> T load(PK pk) {
        Utilities.invalidateCache(pk)
        T model = modelService.<T> get(pk)
        modelService.refresh(model)
        return model
    }

    private <T> List<T> search(String text, Map<String, Object> values, List<Class> columns) {
        FlexibleSearchQuery query = new FlexibleSearchQuery(text, values)
        query.resultClassList = columns as List<Class<?>>
        query.disableCaching = true
        query.disableSearchRestrictions = true
        return flexibleSearchService.<T> search(query).result
    }
}
