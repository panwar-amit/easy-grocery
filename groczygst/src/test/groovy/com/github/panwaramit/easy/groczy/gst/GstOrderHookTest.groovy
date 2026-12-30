package com.github.panwaramit.easy.groczy.gst

import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.core.model.order.CartEntryModel
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.europe1.enums.UserTaxGroup
import de.hybris.platform.order.InvalidCartException
import de.hybris.platform.store.BaseStoreModel
import de.hybris.platform.util.TaxValue
import spock.lang.Specification

/** Goods without a tax band must not be sold with no tax. */
class GstOrderHookTest extends Specification {

    def hook = new GstOrderHook()

    CommerceCheckoutParameter checkout(String taxGroup, Collection<TaxValue> taxes) {
        def entry = Stub(CartEntryModel) { getTaxValues() >> taxes; getProduct() >> Stub(ProductModel) { getCode() >> 'rice' } }
        def store = Stub(BaseStoreModel) { getTaxGroup() >> UserTaxGroup.valueOf(taxGroup) }
        def cart = Stub(CartModel) { getStore() >> store; getEntries() >> [entry] }
        return new CommerceCheckoutParameter(cart: cart)
    }

    def "a product without a band is refused by name"() {
        when:
        hook.beforePlaceOrder(checkout('groczy-gst', taxes))

        then:
        def e = thrown(InvalidCartException)
        e.message.contains('rice')

        where:
        taxes << [[], [new TaxValue('jp-vat-full', 5d, false, null)]]
    }

    def "a band of 0 % is a band"() {
        when:
        hook.beforePlaceOrder(checkout('groczy-gst', [new TaxValue('gst-0', 0d, false, null)]))

        then:
        noExceptionThrown()
    }

    def "other stores are left alone"() {
        when:
        hook.beforePlaceOrder(checkout('jp-taxes', []))

        then:
        noExceptionThrown()
    }
}
