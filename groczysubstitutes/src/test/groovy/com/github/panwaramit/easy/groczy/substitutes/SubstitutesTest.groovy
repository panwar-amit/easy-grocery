package com.github.panwaramit.easy.groczy.substitutes

import com.github.panwaramit.easy.groczy.substitutes.web.SubstitutesController
import de.hybris.platform.basecommerce.enums.StockLevelStatus
import de.hybris.platform.catalog.enums.ArticleApprovalStatus
import de.hybris.platform.catalog.enums.ProductReferenceTypeEnum
import de.hybris.platform.catalog.model.ProductReferenceModel
import de.hybris.platform.commerceservices.price.CommercePriceService
import de.hybris.platform.commerceservices.stock.CommerceStockService
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.jalo.order.price.PriceInformation
import de.hybris.platform.product.ProductService
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.store.BaseStoreModel
import de.hybris.platform.store.services.BaseStoreService
import de.hybris.platform.util.PriceValue
import spock.lang.Specification

/** A wrong substitute can make a customer ill or hurt their belief, so each rule has its test. */
class SubstitutesTest extends Specification {

    def soldOut = ['atta'] as Set
    def withoutPrice = [] as Set
    def unapproved = [] as Set
    def diets = [:]
    def allergens = [:]
    def pairs = []
    def stockSystem = true
    def products = [:].withDefault { String code -> product(code) }

    def substitutes = new Substitutes(
            productService: Stub(ProductService) {
                getProductForCode(_) >> { String code ->
                    if (code == 'unknown') { throw new UnknownIdentifierException('no') }
                    products[code]
                }
            },
            commerceStockService: Stub(CommerceStockService) {
                isStockSystemEnabled(_) >> { stockSystem }
                getStockLevelStatusForProductAndBaseStore(_, _) >> { ProductModel p, s -> p.code in soldOut ? StockLevelStatus.OUTOFSTOCK : StockLevelStatus.INSTOCK }
            },
            commercePriceService: Stub(CommercePriceService) {
                getWebPriceForProduct(_) >> { ProductModel p -> p.code in withoutPrice ? null : new PriceInformation(new PriceValue('INR', 10d, false)) }
            },
            baseStoreService: Stub(BaseStoreService) { getCurrentBaseStore() >> Stub(BaseStoreModel) },
            modelService: Stub(ModelService) { getAttributeValue(_, _) >> { ProductModel p, String name -> (name == 'groczyDiet' ? diets : allergens)[p.code] } })

    private ProductModel product(String code) {
        return Stub(ProductModel) {
            getCode() >> code
            getApprovalStatus() >> { code in unapproved ? ArticleApprovalStatus.CHECK : ArticleApprovalStatus.APPROVED }
            getProductReferences() >> { code == 'atta' ? pairs : [] }
        }
    }

    private ProductReferenceModel pair(String target, Map more = [:]) {
        return Stub(ProductReferenceModel) {
            getTarget() >> { products[target] }
            getReferenceType() >> (more.type ?: ProductReferenceTypeEnum.SIMILAR)
            getActive() >> (more.active == null ? true : more.active)
            getQuantity() >> more.quantity
        }
    }

    private List<String> offered() {
        return substitutes.of(['atta'])[0].substitutes*.code
    }

    def "only products that are sold out are in the answer"() {
        given:
        pairs = [pair('besan')]

        expect:
        substitutes.of(['atta', 'rice', 'unknown']) == [[code: 'atta', substitutes: [[code: 'besan', quantity: 1]]]]
    }

    def "a shop without stock is never sold out"() {
        given:
        stockSystem = false

        expect:
        substitutes.of(['atta']) == []
    }

    def "the answer is empty if there is nothing similar"() {
        expect:
        substitutes.of(['atta']) == [[code: 'atta', substitutes: []]]
    }

    def "what cannot be bought is not offered"() {
        given:
        pairs = [pair('besan'), pair('rice'), pair('poha'), pair('atta'), pair('sugar', [active: false]), pair('salt', [type: ProductReferenceTypeEnum.ACCESSORIES]), pair('dal')]
        soldOut << 'besan'
        withoutPrice << 'rice'
        unapproved << 'poha'

        expect:
        offered() == ['dal']
    }

    def "there are at most three, each one once, in the order of the shop"() {
        given:
        pairs = ['e', 'b', 'e', 'd', 'a'].collect { pair(it) }

        expect:
        offered() == ['e', 'b', 'd']
    }

    def "the quantity says how many packs stand in for one"() {
        given:
        pairs = [pair('small', [quantity: 5]), pair('wrong', [quantity: 0])]

        expect:
        substitutes.of(['atta'])[0].substitutes*.quantity == [5, 1]
    }

    def "the diet is kept: #mine is replaced by #theirs: #fine"() {
        given:
        pairs = [pair('other')]
        diets = [atta: mine, other: theirs]

        expect:
        offered() == (fine ? ['other'] : [])

        where:
        mine     | theirs   | fine
        'veg'    | 'veg'    | true
        'veg'    | 'vegan'  | true
        'veg'    | 'nonveg' | false
        'veg'    | null     | false
        'vegan'  | 'vegan'  | true
        'vegan'  | 'veg'    | false
        'nonveg' | 'veg'    | true
        null     | null     | true
    }

    def "a new allergen is named: #mine and then #theirs"() {
        given:
        pairs = [pair('other')]
        diets = [atta: 'veg', other: 'veg']
        allergens = [atta: mine, other: theirs]

        expect:
        substitutes.of(['atta'])[0].substitutes[0].subMap(['newAllergens', 'allergensUnknown']).findAll { it.value != null } == said

        where:
        mine          | theirs         || said
        'gluten'      | 'gluten, milk' || [newAllergens: ['milk']]
        'gluten,milk' | 'milk'         || [:]
        'none'        | 'peanut'       || [newAllergens: ['peanut']]
        null          | 'peanut'       || [newAllergens: ['peanut']]
        'gluten'      | 'none'         || [:]
        'gluten'      | null           || [allergensUnknown: true]
    }

    def "soap says nothing about allergens"() {
        given:
        pairs = [pair('soap')]

        expect:
        substitutes.of(['atta'])[0].substitutes == [[code: 'soap', quantity: 1]]
    }

    def "a question for nothing or for too much is an error"() {
        given:
        def controller = new SubstitutesController(substitutes: substitutes)

        expect:
        controller.execute([parameters: [codes: codes]]).responseCode == status

        where:
        codes                    | status
        null                     | 400
        ' , '                    | 400
        (1..51).join(',')        | 400
        'atta, atta'             | 200
    }
}
