package com.github.panwaramit.easy.groczy.details.web

import com.github.panwaramit.easy.groczy.details.ProductDetails
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The details of several products at once, so that a list of products needs one request. */
@CompileStatic
class ProductDetailsController implements EasyRestServiceController {

    static final int MOST = 50

    @Resource(name = 'groczyProductDetails')
    ProductDetails details

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        List<String> codes = (((Map<String, String>) ctx.parameters)?.get('codes') ?: '').split(',').toList()*.trim().findAll().unique()
        if (!codes || codes.size() > MOST) {
            return [responseCode: 400, body: [message: "Name 1 to ${MOST} products in codes, with commas".toString()]] as Map<String, Object>
        }
        return [responseCode: 200, body: [products: details.of(codes)]] as Map<String, Object>
    }
}
