package com.github.panwaramit.easy.groczy.pay.web

import com.github.panwaramit.easy.groczy.pay.PayMethods
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.site.BaseSiteService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** How customers can pay. The storefront shows only this. */
@CompileStatic
class MethodsController implements EasyRestServiceController {

    @Resource(name = 'groczyPayMethods')
    PayMethods methods

    @Resource
    BaseSiteService baseSiteService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        String site = baseSiteService.currentBaseSite?.uid
        return [responseCode: 200, body: [methods: methods.offered(site), cards: methods.hasCardForm(site)]] as Map<String, Object>
    }
}
