package com.github.panwaramit.easy.groczy.slots.web

import com.github.panwaramit.easy.groczy.slots.Slots
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.commerceservices.customer.CustomerAccountService
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.servicelayer.exceptions.ModelNotFoundException
import de.hybris.platform.servicelayer.exceptions.UnknownIdentifierException
import de.hybris.platform.servicelayer.user.UserService
import de.hybris.platform.store.services.BaseStoreService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The delivery window of an order. A customer finds their own orders by code, a guest finds theirs by the long GUID only. */
@CompileStatic
class OrderSlotController implements EasyRestServiceController {

    @Resource(name = 'groczySlots')
    Slots slots

    @Resource
    CustomerAccountService customerAccountService

    @Resource
    UserService userService

    @Resource
    BaseStoreService baseStoreService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        String code = ((Map<String, String>) ctx.pathParameters)?.get('code')
        try {
            OrderModel order = userService.isAnonymousUser(userService.currentUser) ?
                    customerAccountService.getGuestOrderForGUID(code, baseStoreService.currentBaseStore) :
                    customerAccountService.getOrderForCode((CustomerModel) userService.currentUser, code, baseStoreService.currentBaseStore)
            if (order != null) {
                // An order from before there were windows has none
                return [responseCode: 200, body: slots.ofOrder(order.code) ?: [:]] as Map<String, Object>
            }
        } catch (ModelNotFoundException | UnknownIdentifierException | IllegalArgumentException ignored) {
            // the same answer as for an order of somebody else
        }
        return [responseCode: 404, body: [message: 'There is no such order']] as Map<String, Object>
    }
}
