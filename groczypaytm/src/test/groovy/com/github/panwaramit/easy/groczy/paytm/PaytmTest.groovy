package com.github.panwaramit.easy.groczy.paytm

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import de.hybris.platform.servicelayer.config.ConfigurationService
import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.apache.commons.configuration2.BaseConfiguration
import spock.lang.Specification
import spock.lang.Unroll

/** Against a small server that answers like Paytm. The real one is still to be tried with a merchant's own account. */
class PaytmTest extends Specification {

    static final String KEY = '0123456789abcdef'

    HttpServer server = HttpServer.create(new InetSocketAddress('127.0.0.1', 0), 0)
    List<Map> asked = []
    int httpStatus = 200
    Closure<String> reply
    def config = new BaseConfiguration()
    def client = new PaytmClient(configurationService: Stub(ConfigurationService) { getConfiguration() >> config })
    def paytm = new Paytm(client: client)

    def setup() {
        server.createContext('/') { HttpExchange e ->
            String text = e.requestBody.getText('UTF-8')
            asked << [path: e.requestURI as String, text: text, json: new JsonSlurper().parseText(text)]
            byte[] answer = reply().getBytes('UTF-8')
            e.sendResponseHeaders(httpStatus, answer.length)
            e.responseBody.withStream { it.write(answer) }
        }
        server.start()
        String here = "http://127.0.0.1:${server.address.port}"
        ['groczypaytm.merchant': 'TEST', 'groczypaytm.key': KEY, 'groczypaytm.website': 'WEBSTAGING', 'groczypaytm.checkout.url': here, 'groczypaytm.service.url': here]
                .each { k, v -> config.setProperty(k, v) }
    }

    def cleanup() { server.stop(0) }

    static String signed(Map body, String key = KEY) {
        // Paytm's own spacing, which a second writing would lose
        String text = JsonOutput.prettyPrint(JsonOutput.toJson(body))
        return '{"head": ' + JsonOutput.toJson([signature: PaytmSignature.of(text, key)]) + ', "body" : ' + text + '}'
    }

    static Map result(String status, String code, Map more = [:]) { [resultInfo: [resultStatus: status, resultCode: code, resultMsg: 'x']] + more }

    static final Map PAID = [txnId: '777', orderId: 'GZ1', mid: 'TEST', txnAmount: '345.50']

    def "the signature is the one that openssl calculates"() {
        given:
        String text = '{"mid":"TEST","orderId":"GZ1"}'
        String known = 'y/HOeqO8ZHaeEoLuDDw6A2qe1Tcr/UFQmyJBoazNlPe11fSROYy3gHSo0mmXy9mNUs/cSS2XaBbmilVcJ6rP07Bi7AAZKryVKaRnAG7xJNA='

        expect:
        PaytmSignature.of(text, KEY, 'ab1+') == known
        PaytmSignature.isValid(text, KEY, known)
        PaytmSignature.isValid(text, KEY, PaytmSignature.of(text, KEY))
        !PaytmSignature.isValid(text + ' ', KEY, known)
        !PaytmSignature.isValid(text, 'fedcba9876543210', known)
        !PaytmSignature.isValid(text, KEY, wrong)

        where:
        wrong << [null, '', 'abc', '%%%', 'QUJDRA==']
    }

    def "a payment starts with the amount in rupees, no name and no e-mail address"() {
        given:
        reply = { signed(result('S', '0000', [txnToken: 'tok'])) }

        when:
        Map browser = new PaytmMethod(paytm: paytm).start([code: 'GZ1', amount: 345.5, customer: 'c1', device: 'android'])

        then:
        browser.token == 'tok' && browser.amount == '345.50' && browser.script.endsWith('/merchantpgpui/checkoutjs/merchants/TEST.js')
        !browser.toString().contains(KEY)
        asked[0].path == '/theia/api/v1/initiateTransaction?mid=TEST&orderId=GZ1'
        asked[0].json.body == [requestType: 'Payment', mid: 'TEST', websiteName: 'WEBSTAGING', orderId: 'GZ1', txnAmount: [value: '345.50', currency: 'INR'], userInfo: [custId: 'c1']]
        asked[0].json.head.channelId == 'WAP'
        PaytmSignature.isValid(PaytmClient.bodyOf(asked[0].text), KEY, asked[0].json.head.signature)
    }

    @Unroll
    def "status #status #code means #state"() {
        given:
        reply = { signed(result(status, code, PAID)) }

        expect:
        paytm.check('GZ1').state == state

        where:
        status            | code  || state
        'TXN_SUCCESS'     | '01'  || 'PAID'
        'PENDING'         | '402' || 'WAITING'
        'TXN_FAILURE'     | '227' || 'FAILED'
        'NO_RECORD_FOUND' | '331' || 'NONE'
        'TXN_FAILURE'     | '501' || 'UNKNOWN'
        'TXN_FAILURE'     | '335' || 'UNKNOWN'
        'SOMETHING'       | '999' || 'UNKNOWN'
    }

    def "paid tells the amount and the transaction"() {
        given:
        reply = { signed(result('TXN_SUCCESS', '01', PAID)) }

        expect:
        paytm.check('GZ1') == [state: 'PAID', transaction: '777', amount: 345.50, currency: 'INR']
    }

    @Unroll
    def "nobody believes a payment with #why"() {
        given:
        reply = { answer }

        expect:
        paytm.check('GZ1').state == 'UNKNOWN'

        where:
        why                  | answer
        'another signature'  | signed(result('TXN_SUCCESS', '01', PAID), 'fedcba9876543210')
        'no signature'       | JsonOutput.toJson([head: [:], body: result('TXN_SUCCESS', '01', PAID)])
        'another order'      | signed(result('TXN_SUCCESS', '01', PAID + [orderId: 'GZ2']))
        'another merchant'   | signed(result('TXN_SUCCESS', '01', PAID + [mid: 'OTHER']))
        'a negative amount'  | signed(result('TXN_SUCCESS', '01', PAID + [txnAmount: '-1.00']))
        'no JSON'            | '<html>busy</html>'
    }

    def "no answer is unknown, never a no"() {
        given:
        reply = { 'x' }
        httpStatus = 502

        expect:
        paytm.check('GZ1').state == 'UNKNOWN'
        paytm.payBack([payment: 'GZ1', transaction: '777', code: 'R1', amount: 10.0]) == 'UNKNOWN'
        paytm.checkPayBack([payment: 'GZ1', code: 'R1']) == 'UNKNOWN'
        paytm.token([code: 'GZ1', amount: 1.0, customer: 'c', device: 'other'], false) == null
        paytm.upiQr([code: 'GZ1', amount: 1.0]) == null
    }

    @Unroll
    def "paying back: #status #code means #state"() {
        given:
        reply = { signed(result(status, code)) }

        expect:
        paytm.payBack([payment: 'GZ1', transaction: '777', code: 'R1', amount: 10.0]) == state
        asked[0].json.body == [mid: 'TEST', txnType: 'REFUND', orderId: 'GZ1', txnId: '777', refId: 'R1', refundAmount: '10.00']

        where:
        status        | code  || state
        'PENDING'     | '601' || 'WAITING'
        'PENDING'     | '501' || 'UNKNOWN'
        'TXN_FAILURE' | '617' || 'WAITING'
        'TXN_FAILURE' | '629' || 'DONE'
        'TXN_FAILURE' | '626' || 'UNKNOWN'
        'TXN_FAILURE' | '620' || 'UNKNOWN'
        'TXN_FAILURE' | '619' || 'REFUSED'
    }

    @Unroll
    def "status of a payment back: #status #code means #state"() {
        given:
        reply = { signed(result(status, code, [refId: ref])) }

        expect:
        paytm.checkPayBack([payment: 'GZ1', code: 'R1']) == state

        where:
        status        | code  | ref  || state
        'TXN_SUCCESS' | '10'  | 'R1' || 'DONE'
        'TXN_SUCCESS' | '10'  | 'R2' || 'UNKNOWN'
        'PENDING'     | '601' | 'R1' || 'WAITING'
        'TXN_FAILURE' | '631' | 'R1' || 'NONE'
        'TXN_FAILURE' | '665' | 'R1' || 'REFUSED'
        'TXN_FAILURE' | '330' | 'R1' || 'UNKNOWN'
    }

    def "a UPI link is asked for with the token of the payment"() {
        given:
        def replies = [signed(result('S', '0000', [txnToken: 'tok'])), JsonOutput.toJson([body: result('S', '0000', [deepLinkInfo: [deepLink: 'upi://pay?pa=x']])])]
        reply = { replies.remove(0) }

        expect:
        paytm.upiLink([code: 'GZ1', amount: 1.0, customer: 'c', device: 'iphone']) == 'upi://pay?pa=x'
        asked[0].json.body.enablePaymentMode == [[mode: 'UPI', channels: ['UPIPUSH']]]
        asked[1].json.head.txnToken == 'tok' && asked[1].json.body.paymentMode == 'UPI_INTENT'
    }

    def "a QR code is only a picture"() {
        given:
        reply = { signed(result('SUCCESS', 'QR_0001', [image: image])) }

        expect:
        (paytm.upiQr([code: 'GZ1', amount: 1.0]) != null) == good

        where:
        image            || good
        'iVBORw0K' * 20  || true
        '"><script>' * 20 || false
    }

    @Unroll
    def "without a merchant or a key of the right length nobody sees Paytm: #name"() {
        given:
        config.setProperty('groczypaytm.' + name, value)

        expect:
        !paytm.ready()

        where:
        name       | value
        'merchant' | ''
        'key'      | ''
        'key'      | 'short'
    }

    def "the key never travels without encryption to another computer"() {
        given:
        config.setProperty('groczypaytm.service.url', 'http://paytm.example.com')

        when:
        paytm.check('GZ1')

        then:
        thrown(IllegalStateException)
    }
}
