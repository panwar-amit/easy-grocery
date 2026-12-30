package com.github.panwaramit.easy.groczy.slots.web

import com.github.panwaramit.easy.groczy.slots.Slots
import de.hybris.platform.core.model.order.CartModel
import groovy.transform.CompileStatic

/** Holds a window. The answer has the windows of this moment, so that a customer who was too late can choose again at once. */
@CompileStatic
class ChooseSlotController extends SlotsController {

    @Override
    protected Map<String, Object> answer(CartModel cart, Map<String, Object> ctx) {
        Map wish = ctx.body instanceof Map ? (Map) ctx.body : [:]
        Slots.Answer result = slots.choose(cart, wish.get('code') as String, wish.get('day') as String)
        return [responseCode: 200, body: slots.offer(cart) + ([result: result.name().toLowerCase(Locale.ROOT)] as Map<String, Object>)] as Map<String, Object>
    }
}
