package com.github.panwaramit.easy.groczy.slots

import de.hybris.platform.commerceservices.order.hook.CommercePlaceOrderMethodHook
import de.hybris.platform.commerceservices.service.data.CommerceCheckoutParameter
import de.hybris.platform.commerceservices.service.data.CommerceOrderResult
import de.hybris.platform.order.InvalidCartException
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The last check for those who place orders without SAP's check of the cart, and the place where the order gets its window. */
@CompileStatic
class SlotOrderHook implements CommercePlaceOrderMethodHook {

    @Resource(name = 'groczySlots')
    Slots slots

    @Override
    void beforePlaceOrder(CommerceCheckoutParameter parameter) throws InvalidCartException {
        if (parameter.cart == null) {
            return
        }
        Slots.Answer answer = slots.renew(parameter.cart)
        if (!(answer in [Slots.Answer.NOT_NEEDED, Slots.Answer.HELD])) {
            throw new InvalidCartException(answer == Slots.Answer.MISSING ? 'Choose a delivery window first' : 'The delivery window is no longer free. Choose another one')
        }
    }

    @Override
    void beforeSubmitOrder(CommerceCheckoutParameter parameter, CommerceOrderResult result) {
        if (parameter.cart != null && result.order != null) {
            slots.order(parameter.cart, result.order.code)
        }
    }

    @Override
    void afterPlaceOrder(CommerceCheckoutParameter parameter, CommerceOrderResult result) {
        // nothing
    }
}
