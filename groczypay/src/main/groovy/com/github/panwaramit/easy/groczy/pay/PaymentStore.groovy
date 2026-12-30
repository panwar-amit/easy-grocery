package com.github.panwaramit.easy.groczy.pay

import com.github.panwaramit.easy.groczy.pay.models.GroczyPayBackModel
import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import de.hybris.platform.core.PK
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import de.hybris.platform.tx.Transaction
import de.hybris.platform.tx.TransactionBody
import de.hybris.platform.util.Config
import de.hybris.platform.util.Utilities
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.springframework.jdbc.core.JdbcTemplate

import java.util.function.Supplier

/** Payments and what was paid back. It always asks the database, because another node may just have changed them. */
@CompileStatic
class PaymentStore {

    @Resource
    ModelService modelService

    @Resource
    FlexibleSearchService flexibleSearchService

    @Resource
    JdbcTemplate jdbcTemplate

    GroczyPaymentModel payment(String code) {
        return first(search('SELECT {pk} FROM {GroczyPayment} WHERE {code}=?v', [v: code]))
    }

    GroczyPaymentModel ofOrder(String orderCode) {
        return first(search("SELECT {pk} FROM {GroczyPayment} WHERE {orderCode}=?v AND {state}='${Payments.ORDERED}'".toString(), [v: orderCode]))
    }

    List<GroczyPaymentModel> ofCart(String cartGuid) {
        return search('SELECT {pk} FROM {GroczyPayment} WHERE {cartGuid}=?v', [v: cartGuid]).collect { PK pk -> this.<GroczyPaymentModel> load(pk) }
    }

    /** The numbers of the payments that are not settled and that it is time to ask for. */
    List<String> toCheck(long now) {
        return search('SELECT {pk} FROM {GroczyPayment} WHERE {state} IN (?states) AND {nextCheckAt}<=?now ORDER BY {nextCheckAt}',
                [states: [Payments.OPEN, Payments.PAID], now: now]).collect { PK pk -> this.<GroczyPaymentModel> load(pk).code }
    }

    List<String> payBacksToCheck(long now) {
        return search('SELECT {pk} FROM {GroczyPayBack} WHERE {state} IN (?states) AND {nextCheckAt}<=?now ORDER BY {nextCheckAt}',
                [states: [PayBacks.ASK, PayBacks.WAITING], now: now]).collect { PK pk -> this.<GroczyPayBackModel> load(pk).code }
    }

    /** Paid orders of which something was cancelled, or that were refused after the payment, such as by the fraud check. */
    List<String> ofCancelledOrders(Date since) {
        List<PK> cancelled = search('''SELECT DISTINCT {p.pk} FROM {GroczyPayment AS p JOIN Order AS o ON {o.code}={p.orderCode} AND {o.versionID} IS NULL
                JOIN OrderCancelRecord AS r ON {r.order}={o.pk}} WHERE {p.state}=?ordered AND {o.modifiedtime}>?since''', [ordered: Payments.ORDERED, since: since])
        List<PK> refused = search('''SELECT {p.pk} FROM {GroczyPayment AS p JOIN Order AS o ON {o.code}={p.orderCode} AND {o.versionID} IS NULL
                JOIN OrderStatus AS s ON {s.pk}={o.status}} WHERE {p.state}=?ordered AND {o.modifiedtime}>?since AND {s.code}='CANCELLED\'''', [ordered: Payments.ORDERED, since: since])
        return (cancelled + refused).unique().collect { PK pk -> this.<GroczyPaymentModel> load(pk).code }
    }

    GroczyPayBackModel payBack(String code) {
        return first(search('SELECT {pk} FROM {GroczyPayBack} WHERE {code}=?v', [v: code]))
    }

    List<GroczyPayBackModel> payBacks(String payment) {
        return search('SELECT {pk} FROM {GroczyPayBack} WHERE {payment}=?v', [v: payment]).collect { PK pk -> this.<GroczyPayBackModel> load(pk) }
    }

    CartModel cart(String guid) {
        return first(search('SELECT {pk} FROM {Cart} WHERE {guid}=?v', [v: guid]))
    }

    OrderModel order(String code) {
        return first(search('SELECT {pk} FROM {Order} WHERE {code}=?v AND {versionID} IS NULL', [v: code]))
    }

    /** Only one at a time can work on the payments of a cart. Everything in the work is saved, or nothing. */
    def <T> T locked(String cartGuid, Supplier<T> work) {
        return (T) Transaction.current().execute(new TransactionBody() {
            @Override
            Object execute() {
                // An update that changes nothing takes the row lock on every database. SAP's own lock call does not work on HSQLDB.
                jdbcTemplate.update('UPDATE ' + Config.getString('db.tableprefix', '') + 'groczypayments SET hjmpTS = hjmpTS WHERE p_cartguid = ?', cartGuid)
                return work.get()
            }
        })
    }

    private <T> T first(List<PK> found) {
        return found.isEmpty() ? null : this.<T> load(found.get(0))
    }

    private <T> T load(PK pk) {
        Utilities.invalidateCache(pk)
        T model = modelService.<T> get(pk)
        modelService.refresh(model)
        return model
    }

    private List<PK> search(String text, Map values) {
        FlexibleSearchQuery query = new FlexibleSearchQuery(text, values as Map<String, Object>)
        query.resultClassList = [PK] as List<Class<?>>
        query.disableCaching = true
        query.disableSearchRestrictions = true
        return flexibleSearchService.<PK> search(query).result
    }
}
