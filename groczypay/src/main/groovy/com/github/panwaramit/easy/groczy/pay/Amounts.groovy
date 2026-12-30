package com.github.panwaramit.easy.groczy.pay

import de.hybris.platform.core.model.order.AbstractOrderEntryModel
import de.hybris.platform.core.model.order.AbstractOrderModel
import groovy.transform.CompileStatic

import java.math.RoundingMode
import java.nio.charset.StandardCharsets
import java.security.MessageDigest

/** Money in paise, and what a cart is made of. */
@CompileStatic
final class Amounts {

    private Amounts() {
    }

    static long payable(AbstractOrderModel order) {
        return paise(order.totalPrice) + (order.net ? paise(order.totalTax) : 0L)
    }

    static BigDecimal rupees(long paise) {
        return BigDecimal.valueOf(paise, 2)
    }

    static long paise(Number amount) {
        return amount == null ? 0L : new BigDecimal(amount.toString()).movePointRight(2).setScale(0, RoundingMode.HALF_UP).longValueExact()
    }

    /** Changes with everything that the customer has paid for. */
    static String fingerprint(AbstractOrderModel cart) {
        String all = [payable(cart), cart.currency?.isocode, cart.deliveryAddress?.pk, cart.deliveryMode?.code,
                      (cart.entries ?: []).collect { AbstractOrderEntryModel e -> "${e.product?.code}*${e.quantity}@${e.deliveryPointOfService?.name}".toString() }.sort().join(',')].join('|')
        return MessageDigest.getInstance('SHA-256').digest(all.getBytes(StandardCharsets.UTF_8)).encodeHex().toString()
    }
}
