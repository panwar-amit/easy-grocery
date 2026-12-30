package com.github.panwaramit.easy.groczy.pay

import com.github.panwaramit.easy.groczy.pay.models.GroczyPayBackModel
import com.github.panwaramit.easy.groczy.pay.models.GroczyPaymentModel
import de.hybris.platform.basecommerce.enums.ReturnStatus
import de.hybris.platform.processengine.action.AbstractSimpleDecisionAction.Transition
import de.hybris.platform.returns.model.ReturnProcessModel
import de.hybris.platform.returns.model.ReturnRequestModel
import de.hybris.platform.task.RetryLaterException
import de.hybris.platform.yacceleratorordermanagement.actions.returns.CaptureRefundAction
import groovy.transform.CompileStatic
import org.slf4j.Logger
import org.slf4j.LoggerFactory

/** Pays a return back with the provider of the payment. The step only goes on when the provider says that it is done. */
@CompileStatic
class ReturnPayBackAction extends CaptureRefundAction {

    private static final Logger LOG = LoggerFactory.getLogger(ReturnPayBackAction)

    PaymentStore store
    PayBacks payBacks

    /** The bean that was here before, for all orders with other payments. */
    CaptureRefundAction original

    @Override
    Transition executeAction(ReturnProcessModel process) throws RetryLaterException, Exception {
        ReturnRequestModel request = process.returnRequest
        GroczyPaymentModel payment = store.ofOrder(request.order.code)
        if (payment == null) {
            return original.executeAction(process) as Transition
        }
        BigDecimal custom = refundAmountCalculationService.getCustomRefundAmount(request)
        BigDecimal amount = custom != null && custom.signum() > 0 ? custom : refundAmountCalculationService.getOriginalRefundAmount(request)
        GroczyPayBackModel payBack = payBacks.forReturn(payment, request.code, Amounts.paise(amount))
        if (payBack == null || payBack.state == PayBacks.REFUSED) {
            LOG.error("Return ${request.code} of order ${request.order.code} could not be paid back. Staff has to look.")
            setReturnRequestStatus(request, ReturnStatus.PAYMENT_REVERSAL_FAILED)
            return Transition.NOK
        }
        if (payBack.state != PayBacks.DONE) {
            RetryLaterException later = new RetryLaterException("The provider has not paid back return ${request.code} yet")
            later.delay = 300_000L
            throw later
        }
        setReturnRequestStatus(request, ReturnStatus.PAYMENT_REVERSED)
        return Transition.OK
    }
}
