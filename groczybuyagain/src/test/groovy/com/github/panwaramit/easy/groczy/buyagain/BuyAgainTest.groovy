package com.github.panwaramit.easy.groczy.buyagain

import com.github.panwaramit.easy.groczy.buyagain.web.BuyAgainController
import de.hybris.platform.catalog.enums.ArticleApprovalStatus
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.product.ProductService
import de.hybris.platform.servicelayer.config.ConfigurationService
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.search.FlexibleSearchQuery
import de.hybris.platform.servicelayer.search.FlexibleSearchService
import de.hybris.platform.servicelayer.search.SearchResult
import de.hybris.platform.servicelayer.user.UserService
import de.hybris.platform.store.BaseStoreModel
import de.hybris.platform.store.services.BaseStoreService
import org.apache.commons.configuration2.BaseConfiguration
import spock.lang.Specification

import java.time.Duration
import java.time.Instant

class BuyAgainTest extends Specification {

    def customer = Stub(CustomerModel)
    def store = Stub(BaseStoreModel)
    def day = Date.from(Instant.parse('2026-12-01T10:00:00Z'))
    def settings = new BaseConfiguration()
    def search = Mock(FlexibleSearchService)

    def buyAgain = new BuyAgain(
            flexibleSearchService: search,
            productService: Stub(ProductService) {
                getProductForCode(_) >> { String code ->
                    if (code == 'gone') { throw new UnknownIdentifierException('no') }
                    Stub(ProductModel) { getApprovalStatus() >> (code == 'blocked' ? ArticleApprovalStatus.UNAPPROVED : ArticleApprovalStatus.APPROVED) }
                }
            },
            baseStoreService: Stub(BaseStoreService) { getCurrentBaseStore() >> store },
            configurationService: Stub(ConfigurationService) { getConfiguration() >> settings })

    private void bought(List rows) {
        search.search(_ as FlexibleSearchQuery) >> Stub(SearchResult) { getResult() >> rows }
    }

    def "what the shop no longer sells is left out, and the order stays"() {
        given:
        bought([['milk', 5L, day], ['gone', 4L, day], ['blocked', 3L, day], ['atta', 1L, day]])

        expect:
        buyAgain.of(customer) == [[code: 'milk', orders: 5L, last: '2026-12-01T10:00:00Z'], [code: 'atta', orders: 1L, last: '2026-12-01T10:00:00Z']]
    }

    def "it asks for this customer in this store, and for the last months only"() {
        given:
        settings.setProperty('groczybuyagain.months', months)

        when:
        buyAgain.of(customer)

        then:
        1 * search.search(_ as FlexibleSearchQuery) >> { FlexibleSearchQuery query ->
            assert query.queryParameters.user.is(customer)
            assert query.queryParameters.store.is(store)
            def days = Duration.between(query.queryParameters.since.toInstant(), Instant.now()).toDays()
            assert days >= least && days <= most
            Stub(SearchResult) { getResult() >> [] }
        }

        where:
        months | least | most
        1      | 28    | 32
        12     | 364   | 367
    }

    def "a guest gets nothing: all guests are one user"() {
        given:
        def controller = new BuyAgainController(buyAgain: buyAgain, userService: Stub(UserService) {
            getCurrentUser() >> customer
            isAnonymousUser(_) >> true
        })

        when:
        def answer = controller.execute([:])

        then:
        0 * search._
        answer == [responseCode: 200, body: [products: []]]
    }
}
