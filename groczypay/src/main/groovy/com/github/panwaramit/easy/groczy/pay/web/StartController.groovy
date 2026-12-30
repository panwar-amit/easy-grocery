package com.github.panwaramit.easy.groczy.pay.web

import com.github.panwaramit.easy.groczy.pay.Amounts
import com.github.panwaramit.easy.groczy.pay.PayException
import com.github.panwaramit.easy.groczy.pay.Payments
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.order.CartService
import de.hybris.platform.site.BaseSiteService
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

/** Starts a payment. SAP's filters have checked that the cart is the caller's and put it into the session. */
@CompileStatic
@Slf4j
class StartController implements EasyRestServiceController {

    @Resource(name = 'groczyPayments')
    Payments payments

    @Resource
    CartService cartService

    @Resource
    BaseSiteService baseSiteService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        Map body = ctx.body instanceof Map ? (Map) ctx.body : [:]
        if (!cartService.hasSessionCart() || !(body.get('amount') instanceof Number) || !(body.get('method') instanceof String)) {
            return answer(400, [code: 'BAD_REQUEST', message: 'The request needs a method and the amount'])
        }
        if (body.get('terms') != true) {
            return answer(409, [code: 'TERMS', message: 'The customer has to accept the terms first'])
        }
        String device = body.get('device') in ['android', 'iphone'] ? (String) body.get('device') : 'other'
        try {
            return answer(200, payments.start(cartService.sessionCart, baseSiteService.currentBaseSite?.uid, (String) body.get('method'),
                    Amounts.paise((Number) body.get('amount')), device))
        } catch (PayException e) {
            return answer(e.status, [code: e.code, message: e.message])
        } catch (Exception e) {
            log.error('A payment could not be started', e)
            return answer(503, [code: 'NOT_AVAILABLE', message: 'The payment could not be started'])
        }
    }

    private static Map<String, Object> answer(int status, Map body) {
        return [responseCode: status, body: body] as Map<String, Object>
    }
}
