package com.github.panwaramit.easy.groczy.buyagain

import de.hybris.platform.catalog.enums.ArticleApprovalStatus
import de.hybris.platform.core.enums.OrderStatus
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.core.model.user.UserModel
import de.hybris.platform.product.ProductService
import de.hybris.platform.servicelayer.config.ConfigurationService
import de.hybris.platform.servicelayer.exceptions.AmbiguousIdentifierException
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import de.hybris.platform.store.services.BaseStoreService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

import java.time.LocalDate
import java.time.ZoneOffset

/** What a customer has bought in this store: what is in most of their orders comes first, then the newest. */
@CompileStatic
class BuyAgain {

    static final int MOST = 50

    // Versions are the copies that SAP Commerce keeps when an order changes. A cancelled line stays, with the quantity 0.
    static final String BOUGHT = """
        SELECT {p.code}, COUNT(DISTINCT {o.pk}), MAX({o.date})
        FROM {OrderEntry AS e JOIN Order AS o ON {e.order} = {o.pk} JOIN Product AS p ON {e.product} = {p.pk}}
        WHERE {o.user} = ?user AND {o.store} = ?store AND {o.versionID} IS NULL AND {o.date} >= ?since AND {e.quantity} > 0
          AND ({o.status} IS NULL OR {o.status} NOT IN (?cancelled))
        GROUP BY {p.code}
        ORDER BY COUNT(DISTINCT {o.pk}) DESC, MAX({o.date}) DESC, {p.code}"""

    @Resource
    FlexibleSearchService flexibleSearchService

    @Resource
    ProductService productService

    @Resource
    BaseStoreService baseStoreService

    @Resource
    ConfigurationService configurationService

    /** Products that the shop no longer sells are left out. Those that are sold out stay: the storefront says so. */
    List<Map<String, Object>> of(UserModel customer) {
        FlexibleSearchQuery query = new FlexibleSearchQuery(BOUGHT, [
                user     : customer,
                store    : baseStoreService.currentBaseStore,
                since    : Date.from(LocalDate.now(ZoneOffset.UTC).minusMonths(configurationService.configuration.getInt('groczybuyagain.months', 12)).atStartOfDay().toInstant(ZoneOffset.UTC)),
                cancelled: [OrderStatus.CANCELLED, OrderStatus.CANCELLING]
        ] as Map<String, Object>)
        query.resultClassList = [String, Long, Date] as List<Class>
        query.count = MOST
        List<List<Object>> rows = flexibleSearchService.<List<Object>> search(query).result
        return rows.findAll { List<Object> it -> isSold((String) it[0]) }
                .collect { List<Object> it -> [code: it[0], orders: it[1], last: ((Date) it[2]).toInstant().toString()] as Map<String, Object> }
    }

    private boolean isSold(String code) {
        try {
            ProductModel product = productService.getProductForCode(code)
            return product.approvalStatus == ArticleApprovalStatus.APPROVED
        } catch (UnknownIdentifierException | AmbiguousIdentifierException ignored) {
            return false
        }
    }
}
