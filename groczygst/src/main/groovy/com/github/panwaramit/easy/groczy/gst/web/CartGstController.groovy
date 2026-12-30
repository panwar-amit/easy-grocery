package com.github.panwaramit.easy.groczy.gst.web

import com.github.panwaramit.easy.groczy.gst.GstStatement
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.order.CartService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The tax of the caller's cart. SAP's filters have checked that it is theirs and put it into the session. */
@CompileStatic
class CartGstController implements EasyRestServiceController {

    @Resource(name = 'groczyGstStatement')
    GstStatement statement

    @Resource
    CartService cartService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        if (!cartService.hasSessionCart()) {
            return [responseCode: 404, body: [message: 'There is no such cart']] as Map<String, Object>
        }
        return [responseCode: 200, body: statement.of(cartService.sessionCart)] as Map<String, Object>
    }
}
