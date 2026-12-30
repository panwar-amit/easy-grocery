import com.github.panwaramit.easy.groczy.pay.*
import com.github.panwaramit.easy.groczy.pay.web.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    // The extensions of the payment providers add themselves to its list "methods"
    groczyPayMethods(PayMethods)
    groczyPaymentStore(PaymentStore)
    groczyPayBacks(PayBacks)
    groczyPayments(Payments)

    // No order without its payment, also not through SAP's own service
    groczyPaymentOrderHook(PaymentOrderHook)
    addToList('commercePlaceOrderMethodHooks', 'groczyPaymentOrderHook')

    // SAP's cron job engine finds it by this name
    groczyPayJob(PayJob) { bean ->
        bean.parent = ref('abstractJobPerformable')
        store = ref('groczyPaymentStore')
        payments = ref('groczyPayments')
        payBacks = ref('groczyPayBacks')
    }

    // Passes on to the bean that was there before, so that orders with other payments keep their own step
    groczyReturnPayBackAction(ReturnPayBackAction) { bean ->
        bean.parent = ref('abstractAction')
        paymentService = ref('paymentService')
        refundAmountCalculationService = ref('refundAmountCalculationService')
        store = ref('groczyPaymentStore')
        payBacks = ref('groczyPayBacks')
        original = ref('captureRefundAction')
    }
    registerAlias('groczyReturnPayBackAction', 'captureRefundAction')

    groczyPayMethodsController(MethodsController)
    groczyPayStartController(StartController)
    groczyPayResultController(ResultController)
}

logger.info "[${extension.id}] beans registered"
