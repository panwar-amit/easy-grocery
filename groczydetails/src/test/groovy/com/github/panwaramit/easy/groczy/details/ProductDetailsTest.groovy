package com.github.panwaramit.easy.groczy.details

import com.github.panwaramit.easy.groczy.details.web.ProductDetailsController
import de.hybris.platform.catalog.enums.ArticleApprovalStatus
import de.hybris.platform.commerceservices.price.CommercePriceService
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.core.model.product.UnitModel
import de.hybris.platform.jalo.order.price.PriceInformation
import de.hybris.platform.product.ProductService
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.util.PriceValue
import spock.lang.Specification

/** Wrong details can make a customer ill, so what is not known must stay open. */
class ProductDetailsTest extends Specification {

    def entered = [:]
    Double content = 0.5d
    Double price = 58d
    def status = ArticleApprovalStatus.APPROVED

    def details = new ProductDetails(
            productService: Stub(ProductService) {
                getProductForCode(_) >> { String code ->
                    if (code == 'unknown') { throw new UnknownIdentifierException('no') }
                    product(code)
                }
            },
            commercePriceService: Stub(CommercePriceService) { getWebPriceForProduct(_) >> { price == null ? null : new PriceInformation(new PriceValue('INR', price, false)) } },
            modelService: Stub(ModelService) { getAttributeValue(_, _) >> { ProductModel p, String name -> entered[name] } })

    private ProductModel product(String code) {
        return Stub(ProductModel) {
            getCode() >> code
            getApprovalStatus() >> status
            getNumberContentUnits() >> content
            getContentUnit() >> Stub(UnitModel) { getName() >> 'kg' }
        }
    }

    def "the price is for one whole unit"() {
        given:
        content = amount
        price = pack

        expect:
        details.of(['x'])[0].unitPrice == [value: each, currencyIso: 'INR', unit: 'kg']

        where:
        pack | amount | each
        58d  | 0.5d   | 116.00
        265d | 5d     | 53.00
        100d | 0.28d  | 357.14
    }

    def "without a price or a content there is no price per unit"() {
        given:
        content = amount
        price = pack

        expect:
        !details.of(['x'])[0].containsKey('unitPrice')

        where:
        pack | amount
        null | 1d
        10d  | null
        10d  | 0d
    }

    def "allergens that nobody entered are not the same as none"() {
        given:
        entered.groczyAllergens = text

        expect:
        details.of(['x'])[0].get('allergens') == found
        details.of(['x'])[0].containsKey('allergens') == (found != null)

        where:
        text            | found
        null            | null
        ' '             | null
        'none'          | []
        'gluten, milk,' | ['gluten', 'milk']
    }

    def "products that are unknown or not for sale are left out"() {
        expect:
        details.of(['unknown', 'x'])*.code == ['x']

        when:
        status = ArticleApprovalStatus.CHECK

        then:
        details.of(['x']) == []
    }

    def "the service wants 1 to 50 products"() {
        given:
        def controller = new ProductDetailsController(details: details)

        expect:
        controller.execute([parameters: [codes: codes]]).responseCode == answer

        where:
        codes                 | answer
        null                  | 400
        ' , '                 | 400
        'a,b,a'               | 200
        (1..50).join(',')     | 200
        (1..51).join(',')     | 400
    }
}
