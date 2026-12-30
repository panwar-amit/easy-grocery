import com.github.panwaramit.easy.groczy.gst.*
import com.github.panwaramit.easy.groczy.gst.web.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczyGstStatement(GstStatement)
    groczyGstOrderHook(GstOrderHook)
    addToList('commercePlaceOrderMethodHooks', 'groczyGstOrderHook')

    groczyGstCartController(CartGstController)
    groczyGstOrderController(OrderGstController)
}

logger.info "[${extension.id}] beans registered"
