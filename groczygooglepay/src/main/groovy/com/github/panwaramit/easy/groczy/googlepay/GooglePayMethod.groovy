package com.github.panwaramit.easy.groczy.googlepay

import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

/**
 * "Google Pay" on the payment page, as it is in India: an app that pays over UPI. Google never tells a shop whether somebody has paid. The
 * payment provider does, so the link comes from there and the provider is asked. See PayMethods in groczypay.
 */
@CompileStatic
@Slf4j
class GooglePayMethod {

    final String id = 'googlepay'

    private static final String UPI = 'upi://pay?'
    private static final String APP = 'com.google.android.apps.nbu.paisa.user'

    /** Has upiLink, upiQr, check, payBack and checkPayBack. No class is shared, so that another provider can take its place. */
    @Resource(name = 'groczyPaytm')
    Object provider

    @CompileDynamic
    boolean ready() {
        return provider.ready()
    }

    @CompileDynamic
    Map<String, Object> start(Map<String, Object> payment) {
        if (payment.device == 'other') {
            String image = provider.upiQr(payment)
            return image == null ? null : [show: 'qr', image: image]
        }
        String link = provider.upiLink(payment)
        String app = link == null ? null : appLink(link, payment.device)
        return app == null ? null : [show: 'link', link: app]
    }

    /** The link of the provider opens any app for UPI. This one opens Google Pay, with the same payment. */
    static String appLink(String link, String device) {
        if (!(link ==~ /upi:\/\/pay\?[A-Za-z0-9%&=._~+@:\/,!*()-]{10,2000}+/)) {
            log.error('The provider gave a link that is not for UPI')
            return null
        }
        String values = link.substring(UPI.length())
        return device == 'android' ? "intent://pay?${values}#Intent;scheme=upi;package=${APP};end".toString() : 'gpay://upi/pay?' + values
    }

    @CompileDynamic
    Map<String, Object> check(String code) {
        return provider.check(code)
    }

    @CompileDynamic
    String payBack(Map<String, Object> request) {
        return provider.payBack(request)
    }

    @CompileDynamic
    String checkPayBack(Map<String, Object> request) {
        return provider.checkPayBack(request)
    }
}
