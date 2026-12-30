import com.github.panwaramit.easy.groczy.slots.*
import com.github.panwaramit.easy.groczy.slots.web.*

logger.info "[${extension.id}] registering beans"

easyCoreBeans {
    groczySlotStore(SlotStore)
    groczySlots(Slots)

    // SAP asks the first one before the payment, and the second one right before the order
    groczySlotCartCheck(SlotCartCheck)
    addToList('cartValidationHooks', 'groczySlotCartCheck')
    groczySlotOrderHook(SlotOrderHook)
    addToList('commercePlaceOrderMethodHooks', 'groczySlotOrderHook')

    groczySlotsController(SlotsController)
    groczyChooseSlotController(ChooseSlotController)
    groczyOrderSlotController(OrderSlotController)
}

logger.info "[${extension.id}] beans registered"
