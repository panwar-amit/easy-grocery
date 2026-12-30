package com.github.panwaramit.easy.groczy.gst

import de.hybris.platform.commerceservices.order.hook.CommercePlaceOrderMethodHook
import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.commerceservices.service.data.CommerceOrderResult
import de.hybris.platform.core.model.order.AbstractOrderEntryModel
import de.hybris.platform.core.model.order.AbstractOrderModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.order.InvalidCartException
import de.hybris.platform.servicelayer.model.ModelService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** Refuses an order with goods that have no tax band, and keeps with the order what its tax statement needs. */
@CompileStatic
class GstOrderHook implements CommercePlaceOrderMethodHook {

    @Resource(name = 'groczyGstStatement')
    GstStatement statement

    @Resource
    ModelService modelService

    /** Without a band, SAP Commerce would charge no tax and say nothing. The merchant would owe it. */
    @Override
    void beforePlaceOrder(CommerceCheckoutParameter parameter) throws InvalidCartException {
        AbstractOrderModel cart = parameter.cart
        if (cart == null || !GstStatement.appliesTo(cart)) {
            return
        }
        List<String> without = (cart.entries ?: []).findAll { AbstractOrderEntryModel it -> GstStatement.bandOf(it) == null }
                .collect { AbstractOrderEntryModel it -> it.product?.code }
        if (without) {
            throw new InvalidCartException('These products have no GST band and cannot be sold: ' + without.join(', '))
        }
    }

    /** A product can get another HSN code later, and the shop can move. The order must not change with them. */
    @Override
    void beforeSubmitOrder(CommerceCheckoutParameter parameter, CommerceOrderResult result) {
        OrderModel order = result.order
        if (order == null || !GstStatement.appliesTo(order)) {
            return
        }
        modelService.setAttributeValue(order, 'groczySellerState', statement.sellerState(order))
        for (AbstractOrderEntryModel entry : order.entries ?: []) {
            modelService.setAttributeValue(entry, 'groczyHsn', statement.hsn(entry))
            modelService.save(entry)
        }
        modelService.save(order)
    }

    @Override
    void afterPlaceOrder(CommerceCheckoutParameter parameter, CommerceOrderResult result) {
        // nothing
    }
}
