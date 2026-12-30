package com.github.panwaramit.easy.groczy.paytm

import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** "Paytm" on the payment page: Paytm's own window with UPI, cards, banks and the wallet. See PayMethods in groczypay. */
@CompileStatic
class PaytmMethod {

    final String id = 'paytm'

    @Resource(name = 'groczyPaytm')
    Paytm paytm

    boolean ready() {
        return paytm.ready()
    }

    Map<String, Object> start(Map<String, Object> payment) {
        String token = paytm.token(payment, false)
        String merchant = paytm.client.merchant()
        return token == null ? null : [show: 'paytm', script: "${paytm.client.checkout()}/merchantpgpui/checkoutjs/merchants/${merchant}.js".toString(),
                                       token: token, amount: ((BigDecimal) payment.amount).setScale(2).toPlainString()] as Map<String, Object>
    }

    Map<String, Object> check(String code) {
        return paytm.check(code)
    }

    String payBack(Map<String, Object> request) {
        return paytm.payBack(request)
    }

    String checkPayBack(Map<String, Object> request) {
        return paytm.checkPayBack(request)
    }
}
