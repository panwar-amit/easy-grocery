package com.github.panwaramit.easy.groczy.pay.web

import com.fasterxml.jackson.annotation.JsonInclude
import com.fasterxml.jackson.databind.ObjectMapper
import com.fasterxml.jackson.databind.SerializationFeature
import com.github.panwaramit.easy.groczy.pay.PaymentStore
import com.github.panwaramit.easy.groczy.pay.Payments
import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.commercefacades.order.data.OrderData
import de.hybris.platform.commercewebservicescommons.dto.order.OrderWsDTO
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.servicelayer.dto.converter.Converter
import de.hybris.platform.site.BaseSiteService
import de.hybris.platform.webservicescommons.mapping.DataMapper
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource
import org.springframework.web.context.request.RequestContextHolder
import org.springframework.web.context.request.ServletRequestAttributes
import org.springframework.web.servlet.support.RequestContextUtils

/** Asked again and again while the customer pays. Only who has both secret numbers can ask, and only on the day of the payment. */
@CompileStatic
@Slf4j
class ResultController implements EasyRestServiceController {

    private static final long DAY = 86_400_000L
    private static final long PAUSE = 2_500L
    private static final ObjectMapper JSON = new ObjectMapper().setSerializationInclusion(JsonInclude.Include.NON_NULL)
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)

    @Resource(name = 'groczyPayments')
    Payments payments

    @Resource(name = 'groczyPaymentStore')
    PaymentStore store

    @Resource
    BaseSiteService baseSiteService

    @Resource(name = 'orderConverter')
    Converter<OrderModel, OrderData> orderConverter

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        Map body = ctx.body instanceof Map ? (Map) ctx.body : [:]
        Object code = body.get('payment')
        GroczyPaymentModel payment = code instanceof String ? store.payment((String) code) : null
        if (payment == null || payment.cartGuid != body.get('cart') || payment.site != baseSiteService.currentBaseSite?.uid
                || payment.startedAt < System.currentTimeMillis() - DAY) {
            return [responseCode: 404, body: [code: 'NO_PAYMENT', message: 'There is no such payment']] as Map<String, Object>
        }
        try {
            payment = payments.advance(payment.code, PAUSE)
        } catch (RuntimeException e) {
            // Nobody knows how far it came, so this must not look like a "no"
            log.error("Payment ${payment.code} could not be checked", e)
            return [responseCode: 200, body: [state: 'WAITING']] as Map<String, Object>
        }
        return [responseCode: 200, body: answer(payment)] as Map<String, Object>
    }

    private Map<String, Object> answer(GroczyPaymentModel payment) {
        switch (payment.state) {
            case Payments.ORDERED:
                return [state: 'ORDERED', order: order(store.order(payment.orderCode))] as Map<String, Object>
            case Payments.PAYING_BACK:
                return [state: 'PAYING_BACK', code: payment.note] as Map<String, Object>
            case Payments.OPEN:
                return [state: payment.note == 'FAILED' ? 'FAILED' : 'WAITING'] as Map<String, Object>
            case Payments.CLOSED:
                return [state: 'FAILED'] as Map<String, Object>
            default:
                return [state: 'WAITING'] as Map<String, Object>
        }
    }

    /** In the same form in which OCC gives an order when it is placed. Guests can't ask OCC for it later. */
    private Map order(OrderModel order) {
        // The mapper exists only in the web application of OCC
        ServletRequestAttributes current = (ServletRequestAttributes) RequestContextHolder.currentRequestAttributes()
        DataMapper mapper = RequestContextUtils.findWebApplicationContext(current.request).getBean('dataMapper', DataMapper)
        return JSON.convertValue(mapper.map(orderConverter.convert(order), OrderWsDTO, 'FULL'), Map)
    }
}
