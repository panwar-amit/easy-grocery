package com.github.panwaramit.easy.groczy.buyagain.web

import com.github.panwaramit.easy.groczy.buyagain.BuyAgain
import com.sap.cx.boosters.easyrest.controller.EasyRestServiceController
import de.hybris.platform.servicelayer.user.UserService
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** Only for customers with an account. All guests are one user in SAP Commerce, so a list for them would show the orders of others. */
@CompileStatic
class BuyAgainController implements EasyRestServiceController {

    @Resource(name = 'groczyBuyAgain')
    BuyAgain buyAgain

    @Resource
    UserService userService

    @Override
    Map<String, Object> execute(Map<String, Object> ctx) {
        def user = userService.currentUser
        if (userService.isAnonymousUser(user)) {
            return [responseCode: 200, body: [products: []]] as Map<String, Object>
        }
        return [responseCode: 200, body: [products: buyAgain.of(user)]] as Map<String, Object>
    }
}
