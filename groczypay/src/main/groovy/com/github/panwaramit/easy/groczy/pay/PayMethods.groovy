package com.github.panwaramit.easy.groczy.pay

import de.hybris.platform.servicelayer.config.ConfigurationService
import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/**
 * The ways to pay. Each one is a bean of another extension. No class is shared, so that a provider can be replaced alone. A way to pay has:
 * <ul>
 * <li><code>id</code>, and <code>ready()</code>: false while its settings are missing</li>
 * <li><code>start([code, amount, customer, device])</code>: what the browser needs, or null if the provider did not clearly answer</li>
 * <li><code>check(code)</code>: <code>[state, transaction, amount, currency]</code>, with the state PAID, FAILED, WAITING, NONE or UNKNOWN</li>
 * <li><code>payBack([payment, transaction, code, amount])</code> and <code>checkPayBack([payment, code])</code>: DONE, WAITING, REFUSED,
 * NONE or UNKNOWN</li>
 * </ul>
 * Amounts are in rupees with two digits. UNKNOWN is never a "no".
 */
@CompileStatic
class PayMethods {

    List<Object> methods = []

    @Resource
    ConfigurationService configurationService

    boolean appliesTo(String site) {
        return site != null && configurationService.configuration.getString('groczypay.sites', '').split(',').any { String it -> it.trim() == site }
    }

    /** The shop also has a form for cards. Then orders can come without a payment of this extension. */
    boolean hasCardForm(String site) {
        return !configurationService.configuration.getString('sop.post.url.' + site, '').trim().isEmpty()
    }

    @CompileDynamic
    List<String> offered(String site) {
        return appliesTo(site) ? methods.findAll { it.ready() }.collect { it.id as String } : []
    }

    @CompileDynamic
    Object get(String id) {
        return methods.find { it.id == id }
    }
}
