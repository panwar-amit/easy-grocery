package com.github.panwaramit.easy.groczy.substitutes

import de.hybris.platform.basecommerce.enums.StockLevelStatus
import de.hybris.platform.catalog.enums.ArticleApprovalStatus
import de.hybris.platform.catalog.enums.ProductReferenceTypeEnum
import de.hybris.platform.catalog.model.ProductReferenceModel
import de.hybris.platform.commerceservices.price.CommercePriceService
import de.hybris.platform.commerceservices.stock.CommerceStockService
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.product.ProductService
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.store.BaseStoreModel
import de.hybris.platform.store.services.BaseStoreService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** What can stand in for a product that is sold out. People choose the pairs, as SAP's product references of the type SIMILAR. */
@CompileStatic
class Substitutes {

    static final int MOST = 3

    /** Who eats this may also eat that. What is not listed here has no rule. */
    private static final Map<String, List<String>> ALSO_FINE = [veg: ['veg', 'vegan'], vegan: ['vegan']]

    @Resource
    ProductService productService

    @Resource
    CommerceStockService commerceStockService

    @Resource
    CommercePriceService commercePriceService

    @Resource
    BaseStoreService baseStoreService

    @Resource
    ModelService modelService

    /** Only the products that are sold out, each with its substitutes. The list can be empty: then there is nothing similar. */
    List<Map<String, Object>> of(Collection<String> codes) {
        BaseStoreModel store = baseStoreService.currentBaseStore
        return codes.collect { String code -> find(code) }
                .findAll { ProductModel it -> it != null && soldOut(it, store) }
                .collect { ProductModel it -> [code: it.code, substitutes: substitutes(it, store)] as Map<String, Object> }
    }

    private ProductModel find(String code) {
        try {
            return productService.getProductForCode(code)
        } catch (UnknownIdentifierException ignored) {
            return null
        }
    }

    private boolean soldOut(ProductModel product, BaseStoreModel store) {
        return commerceStockService.isStockSystemEnabled(store) &&
                commerceStockService.getStockLevelStatusForProductAndBaseStore(product, store) == StockLevelStatus.OUTOFSTOCK
    }

    private List<Map<String, Object>> substitutes(ProductModel product, BaseStoreModel store) {
        Collection<ProductReferenceModel> all = product.productReferences ?: [] as Collection<ProductReferenceModel>
        return all.findAll { ProductReferenceModel it ->
            it.referenceType == ProductReferenceTypeEnum.SIMILAR && it.active && it.target != null && canStandIn(it.target, product, store)
        }.unique { ProductReferenceModel it -> it.target.code }
                .take(MOST)
                .collect { ProductReferenceModel it -> offer(it, product) }
    }

    private Map<String, Object> offer(ProductReferenceModel pair, ProductModel product) {
        Map<String, Object> offer = [code: pair.target.code, quantity: Math.max(1, pair.quantity ?: 1)] as Map<String, Object>
        offer.putAll(allergens(pair.target, product))
        return offer
    }

    private boolean canStandIn(ProductModel other, ProductModel product, BaseStoreModel store) {
        List<String> fine = ALSO_FINE[text(product, 'groczyDiet') ?: '']
        return other.code != product.code &&
                other.approvalStatus == ArticleApprovalStatus.APPROVED &&
                (fine == null || text(other, 'groczyDiet') in fine) &&
                !soldOut(other, store) &&
                commercePriceService.getWebPriceForProduct(other) != null
    }

    /** What the customer must know before the swap: allergens that the product did not have, or that nobody has said which there are. */
    private Map<String, Object> allergens(ProductModel other, ProductModel product) {
        String theirs = text(other, 'groczyAllergens')
        if (theirs == null) {
            // Soap has no allergens on a food label, and nobody misses them
            return (text(other, 'groczyDiet') == null ? [:] : [allergensUnknown: true]) as Map<String, Object>
        }
        List<String> added = codes(theirs) - codes(text(product, 'groczyAllergens'))
        return (added ? [newAllergens: added] : [:]) as Map<String, Object>
    }

    private static List<String> codes(String entered) {
        return (entered ?: '').split(',').toList()*.trim().findAll { String it -> it && it != 'none' }
    }

    private String text(ProductModel product, String attribute) {
        return ((String) modelService.getAttributeValue(product, attribute))?.trim() ?: null
    }
}
