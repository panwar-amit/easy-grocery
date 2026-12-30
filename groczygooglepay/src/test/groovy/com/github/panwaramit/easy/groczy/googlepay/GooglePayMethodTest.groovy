package com.github.panwaramit.easy.groczy.googlepay

import spock.lang.Specification

class GooglePayMethodTest extends Specification {

    static final String LINK = 'upi://pay?pa=shop@example&pn=Groczy&tr=GZ1&am=345.50&cu=INR'

    /** As the bean of another extension: no class is shared */
    static class Provider {
        String link = LINK
        String image = 'iVBO'
        String upiLink(Map p) { link }
        String upiQr(Map p) { image }
    }

    def provider = new Provider()
    def method = new GooglePayMethod(provider: provider)

    def "a phone opens Google Pay with the same payment, a computer shows a QR code"() {
        expect:
        method.start([device: 'android']) == [show: 'link', link: 'intent://pay?pa=shop@example&pn=Groczy&tr=GZ1&am=345.50&cu=INR#Intent;scheme=upi;package=com.google.android.apps.nbu.paisa.user;end']
        method.start([device: 'iphone']) == [show: 'link', link: 'gpay://upi/pay?pa=shop@example&pn=Groczy&tr=GZ1&am=345.50&cu=INR']
        method.start([device: 'other']) == [show: 'qr', image: 'iVBO']
    }

    def "no answer of the provider stays no answer"() {
        given:
        provider.link = null
        provider.image = null

        expect:
        method.start([device: 'android']) == null
        method.start([device: 'other']) == null
    }

    def "only links for UPI are passed on: #link"() {
        expect:
        GooglePayMethod.appLink(link, 'android') == null

        where:
        link << ['javascript:alert(1)//pay?aaaaaaaaaaaa', 'https://example.com/pay?a=1234567890', 'upi://pay?a=1234567890#Intent;package=evil;end', 'upi://pay?a=12345 67890"']
    }
}
