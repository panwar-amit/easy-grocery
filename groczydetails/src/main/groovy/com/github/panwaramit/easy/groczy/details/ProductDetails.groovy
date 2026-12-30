package com.github.panwaramit.easy.groczy.details

import de.hybris.platform.catalog.enums.ArticleApprovalStatus
import de.hybris.platform.commerceservices.price.CommercePriceService
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.product.ProductService
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.model.ModelService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

import java.math.RoundingMode

/** What a grocery shopper wants to know about a product. What nobody has entered is left out: a missing allergen must not look like none. */
@CompileStatic
class ProductDetails {

    @Resource
    ProductService productService

    @Resource
    CommercePriceService commercePriceService

    @Resource
    ModelService modelService

    /** The products that the shop sells, in the order that was asked for. Others are left out. */
    List<Map<String, Object>> of(Collection<String> codes) {
        return codes.collect { String code -> find(code) }.findAll().collect { ProductModel it -> details(it) }
    }

    private ProductModel find(String code) {
        try {
            ProductModel product = productService.getProductForCode(code)
            return product.approvalStatus == ArticleApprovalStatus.APPROVED ? product : null
        } catch (UnknownIdentifierException ignored) {
            return null
        }
    }

    private Map<String, Object> details(ProductModel product) {
        Map<String, Object> all = [
                code         : product.code,
                diet         : text(product, 'groczyDiet'),
                allergens    : allergens(text(product, 'groczyAllergens')),
                shelfLifeDays: modelService.getAttributeValue(product, 'groczyShelfLifeDays'),
                unitPrice    : unitPrice(product)
        ] as Map<String, Object>
        return all.findAll { it.value != null }
    }

    private String text(ProductModel product, String attribute) {
        return ((String) modelService.getAttributeValue(product, attribute))?.trim() ?: null
    }

    /** An empty list means that somebody has checked: there are none. */
    private static List<String> allergens(String entered) {
        if (entered == null) {
            return null
        }
        List<String> codes = entered.split(',').toList()*.trim().findAll()
        return codes == ['none'] ? [] : codes
    }

    private Map<String, Object> unitPrice(ProductModel product) {
        Double content = product.numberContentUnits
        if (product.contentUnit == null || content == null || content <= 0d) {
            return null
        }
        def price = commercePriceService.getWebPriceForProduct(product)?.priceValue
        if (price == null) {
            return null
        }
        BigDecimal value = new BigDecimal(Double.toString(price.value)).divide(new BigDecimal(Double.toString(content)), 2, RoundingMode.HALF_UP)
        return [value: value, currencyIso: price.currencyIso, unit: product.contentUnit.name ?: product.contentUnit.code] as Map<String, Object>
    }
}
