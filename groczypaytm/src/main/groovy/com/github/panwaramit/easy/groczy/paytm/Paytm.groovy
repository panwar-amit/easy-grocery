package com.github.panwaramit.easy.groczy.paytm

import com.fasterxml.jackson.databind.JsonNode
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

import java.nio.charset.StandardCharsets

/** What the shop does with Paytm. Each payment has a number of the shop, so the same request never makes a second one. */
@CompileStatic
@Slf4j
class Paytm {

    /** Paytm's own fault, or a wrong setting here. That says nothing about the payment. */
    private static final List<String> NO_STATUS = ['501', '334', '335', '330']
    /** A payment back that Paytm has already */
    private static final List<String> KNOWN = ['617', '628']
    /** Paytm can't at the moment: another one is running, no balance, a fault, or a wrong setting here */
    private static final List<String> LATER = ['626', '620', '652', '501', '330', '335']

    @Resource(name = 'groczyPaytmClient')
    PaytmClient client

    boolean ready() {
        return client.ready
    }

    /** The token with which Paytm's page opens, or null. */
    String token(Map<String, Object> payment, boolean onlyUpi) {
        Map<String, Object> body = [requestType: 'Payment', mid: client.merchant(), websiteName: client.website(), orderId: payment.code,
                                    txnAmount: [value: text(payment.amount), currency: 'INR'], userInfo: [custId: payment.customer]] as Map<String, Object>
        if (onlyUpi) {
            body.put('enablePaymentMode', [[mode: 'UPI', channels: ['UPIPUSH']]])
        }
        PaytmClient.Answer answer = client.signed(url(client.checkout(), 'initiateTransaction', payment), body,
                [version: 'v1', channelId: payment.device == 'other' ? 'WEB' : 'WAP'] as Map<String, Object>)
        String token = answer?.body?.path('txnToken')?.asText('')
        if (!token) {
            tell('start', answer)
        }
        return token ?: null
    }

    /** A link that opens an app for UPI on the phone, or null. */
    String upiLink(Map<String, Object> payment) {
        String token = token(payment, true)
        if (token == null) {
            return null
        }
        PaytmClient.Answer answer = client.withToken(url(client.checkout(), 'processTransaction', payment),
                [requestType: 'NATIVE', mid: client.merchant(), orderId: payment.code, paymentMode: 'UPI_INTENT'] as Map<String, Object>, token)
        String link = answer?.body?.path('deepLinkInfo')?.path('deepLink')?.asText('')
        if (!link) {
            tell('link', answer)
        }
        return link ?: null
    }

    /** A QR code as a PNG in Base64, that every app for UPI can read, or null. */
    String upiQr(Map<String, Object> payment) {
        PaytmClient.Answer answer = client.signed(client.service() + '/paymentservices/qr/create',
                [mid: client.merchant(), orderId: payment.code, amount: text(payment.amount), businessType: 'UPI_QR_CODE', posId: 'web'] as Map<String, Object>,
                [version: 'v1'] as Map<String, Object>)
        String image = answer?.body?.path('image')?.asText('')
        if (!(image ==~ /[A-Za-z0-9+\/=]{100,200000}+/)) {
            tell('QR code', answer)
            return null
        }
        return image
    }

    Map<String, Object> check(String code) {
        PaytmClient.Answer answer = client.signed(client.service() + '/v3/order/status', [mid: client.merchant(), orderId: code] as Map<String, Object>)
        String result = answer?.body?.path('resultInfo')?.path('resultStatus')?.asText('')
        String number = answer?.body?.path('resultInfo')?.path('resultCode')?.asText('')
        if (answer == null || number in NO_STATUS) {
            tell('status', answer)
            return state('UNKNOWN')
        }
        switch (result) {
            case 'TXN_SUCCESS':
                return paid(code, answer)
            case 'PENDING':
                return state('WAITING')
            case 'TXN_FAILURE':
                return state('FAILED')
            case 'NO_RECORD_FOUND':
                return state('NONE')
            default:
                tell('status', answer)
                return state('UNKNOWN')
        }
    }

    private Map<String, Object> paid(String code, PaytmClient.Answer answer) {
        JsonNode body = answer.body
        String amount = body.path('txnAmount').asText('')
        if (!answer.signed || body.path('orderId').asText() != code || body.path('mid').asText() != client.merchant() || !(amount ==~ /\d{1,12}(\.\d{1,2})?/)) {
            log.error("Paytm says that ${code} is paid, but the answer is not signed or about something else")
            return state('UNKNOWN')
        }
        // Paytm's answer has no currency. The payment was started in rupees, and Paytm has no other here.
        return [state: 'PAID', transaction: body.path('txnId').asText(''), amount: new BigDecimal(amount), currency: 'INR'] as Map<String, Object>
    }

    /** Money back to where it came from. The number of it can be used once, so asking again is safe. */
    String payBack(Map<String, Object> request) {
        PaytmClient.Answer answer = client.signed(client.service() + '/refund/apply', [mid: client.merchant(), txnType: 'REFUND', orderId: request.payment,
                txnId: request.transaction, refId: request.code, refundAmount: text(request.amount)] as Map<String, Object>)
        String result = answer?.body?.path('resultInfo')?.path('resultStatus')?.asText('')
        String number = answer?.body?.path('resultInfo')?.path('resultCode')?.asText('')
        if (number == '629') {
            return 'DONE'
        }
        if (number in KNOWN || (result == 'PENDING' && number != '501')) {
            return 'WAITING'
        }
        tell('payment back', answer)
        return result == 'TXN_FAILURE' && !(number in LATER) ? 'REFUSED' : 'UNKNOWN'
    }

    String checkPayBack(Map<String, Object> request) {
        PaytmClient.Answer answer = client.signed(client.service() + '/v2/refund/status',
                [mid: client.merchant(), orderId: request.payment, refId: request.code] as Map<String, Object>)
        JsonNode body = answer?.body
        String result = body?.path('resultInfo')?.path('resultStatus')?.asText('')
        String number = body?.path('resultInfo')?.path('resultCode')?.asText('')
        if (result == 'TXN_SUCCESS') {
            return answer.signed && body.path('refId').asText() == request.code ? 'DONE' : 'UNKNOWN'
        }
        if (number == '631') {
            return 'NONE'
        }
        if (result == 'PENDING') {
            return 'WAITING'
        }
        tell('status of a payment back', answer)
        return result == 'TXN_FAILURE' && !(number in LATER) ? 'REFUSED' : 'UNKNOWN'
    }

    private String url(String server, String step, Map<String, Object> payment) {
        return "${server}/theia/api/v1/${step}?mid=${URLEncoder.encode(client.merchant(), StandardCharsets.UTF_8)}&orderId=${payment.code}".toString()
    }

    private static Map<String, Object> state(String state) {
        return [state: state] as Map<String, Object>
    }

    private static String text(Object amount) {
        return ((BigDecimal) amount).setScale(2).toPlainString()
    }

    /** Only the codes: messages can name the customer. */
    private static void tell(String what, PaytmClient.Answer answer) {
        JsonNode info = answer?.body?.path('resultInfo')
        log.warn("Paytm, ${what}: ${info == null ? 'no answer' : info.path('resultStatus').asText() + ' ' + info.path('resultCode').asText()}")
    }
}
