package com.github.panwaramit.easy.groczy.ordermail

import de.hybris.platform.acceleratorservices.model.cms2.pages.EmailPageModel
import de.hybris.platform.acceleratorservices.process.email.context.AbstractEmailContext
import de.hybris.platform.acceleratorservices.process.email.context.EmailContextFactory
import de.hybris.platform.commons.model.renderer.RendererTemplateModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.orderprocessing.model.OrderProcessModel
import de.hybris.platform.processengine.model.BusinessProcessModel
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** Adds the GST and the delivery time to what SAP gives the text of an e-mail. The e-mails of other shops stay as they are. */
@CompileStatic
class OrderMailContextFactory implements EmailContextFactory<BusinessProcessModel> {

    EmailContextFactory<BusinessProcessModel> original

    @Resource(name = 'groczyOrderMail')
    OrderMail orderMail

    @Override
    AbstractEmailContext<BusinessProcessModel> create(BusinessProcessModel process, EmailPageModel page, RendererTemplateModel template) {
        AbstractEmailContext<BusinessProcessModel> context = original.create(process, page, template)
        OrderModel order = process instanceof OrderProcessModel ? ((OrderProcessModel) process).order : null
        if (order != null && orderMail.appliesTo(order)) {
            context.put('groczy', orderMail.of(order))
        }
        return context
    }
}
