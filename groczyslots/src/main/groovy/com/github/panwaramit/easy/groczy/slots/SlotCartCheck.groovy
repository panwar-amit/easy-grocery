package com.github.panwaramit.easy.groczy.slots

import de.hybris.platform.commerceservices.order.CommerceCartModification
import de.hybris.platform.commerceservices.service.data.CommerceCartParameter
import de.hybris.platform.commerceservices.strategies.hooks.CartValidationHook
import de.hybris.platform.core.model.order.CartModel
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** SAP checks the cart before it asks for the money. So nobody pays for an order whose window others have taken. */
@CompileStatic
class SlotCartCheck implements CartValidationHook {

    @Resource(name = 'groczySlots')
    Slots slots

    @Override
    void beforeValidateCart(CommerceCartParameter parameter, List<CommerceCartModification> modifications) {
        // nothing
    }

    @Override
    void afterValidateCart(CommerceCartParameter parameter, List<CommerceCartModification> modifications) {
        CartModel cart = parameter.cart
        // The cart page asks too, before anybody could choose
        if (cart?.paymentInfo == null || !cart.entries) {
            return
        }
        Slots.Answer answer = slots.renew(cart)
        if (answer in [Slots.Answer.NOT_NEEDED, Slots.Answer.HELD]) {
            return
        }
        CommerceCartModification modification = new CommerceCartModification()
        modification.statusCode = answer == Slots.Answer.MISSING ? 'groczySlotMissing' : 'groczySlotGone'
        // SAP's answer always is about an entry
        modification.entry = cart.entries.first()
        modifications.add(modification)
    }
}
