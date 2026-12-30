package com.github.panwaramit.easy.groczy.substitutes.web

import com.github.panwaramit.easy.groczy.substitutes.Substitutes
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The substitutes for several products at once, so that a cart needs one request. */
@CompileStatic
class SubstitutesController implements EasyRestServiceController {

    static final int MOST = 50

    @Resource(name = 'groczySubstitutes')
    Substitutes substitutes

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        List<String> codes = (((Map<String, String>) ctx.parameters)?.get('codes') ?: '').split(',').toList()*.trim().findAll().unique()
        if (!codes || codes.size() > MOST) {
            return [responseCode: 400, body: [message: "Name 1 to ${MOST} products in codes, with commas".toString()]] as Map<String, Object>
        }
        return [responseCode: 200, body: [products: substitutes.of(codes)]] as Map<String, Object>
    }
}
