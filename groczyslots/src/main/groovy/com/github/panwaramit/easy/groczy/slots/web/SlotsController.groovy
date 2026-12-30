package com.github.panwaramit.easy.groczy.slots.web

import com.github.panwaramit.easy.groczy.slots.Slots
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.core.model.order.CartModel
import de.hybris.platform.order.CartService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The windows for the caller's cart. SAP's filters have checked that it is theirs and put it into the session. */
@CompileStatic
class SlotsController implements EasyRestServiceController {

    @Resource(name = 'groczySlots')
    Slots slots

    @Resource
    CartService cartService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        if (!cartService.hasSessionCart()) {
            return [responseCode: 404, body: [message: 'There is no such cart']] as Map<String, Object>
        }
        return answer(cartService.sessionCart, ctx)
    }

    protected Map<String, Object> answer(CartModel cart, Map<String, Object> ctx) {
        return [responseCode: 200, body: slots.offer(cart)] as Map<String, Object>
    }
}
