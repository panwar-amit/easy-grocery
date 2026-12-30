package com.github.panwaramit.easy.groczy.gst

import de.hybris.platform.core.model.order.AbstractOrderEntryModel
import de.hybris.platform.core.model.order.AbstractOrderModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.servicelayer.config.ConfigurationService
import de.hybris.platform.servicelayer.model.ModelService
import de.hybris.platform.util.TaxValue
import groovy.transform.CompileStatic
import jakarta.annotation.Resource

/** The tax of a cart or an order, by band and by HSN code, as an Indian invoice shows it. */
@CompileStatic
class GstStatement {

    /** The tax group of the stores that use these bands. */
    static final String TAX_GROUP = 'groczy-gst'
    static final String PREFIX = 'gst-'

    @Resource
    ModelService modelService

    @Resource
    ConfigurationService configurationService

    /** The band of a line, or nothing if its product has none. */
    static TaxValue bandOf(AbstractOrderEntryModel entry) {
        return entry.taxValues?.find { TaxValue it -> it.code.startsWith(PREFIX) }
    }

    static boolean appliesTo(AbstractOrderModel order) {
        return order.store?.taxGroup?.code == TAX_GROUP
    }

    String sellerState(AbstractOrderModel order) {
        String kept = order instanceof OrderModel ? (String) modelService.getAttributeValue(order, 'groczySellerState') : null
        return kept ?: configurationService.configuration.getString('groczygst.sellerState', '').trim()
    }

    /** The state that the goods go to. Goods that the buyer collects are sold in the state of the seller. */
    String buyerState(AbstractOrderModel order) {
        if (order.deliveryAddress != null) {
            return order.deliveryAddress.region?.isocode
        }
        boolean collected = order.entries && order.entries.every { AbstractOrderEntryModel it -> it.deliveryPointOfService != null }
        return collected ? sellerState(order) : null
    }

    String hsn(AbstractOrderEntryModel entry) {
        String kept = entry.order instanceof OrderModel ? (String) modelService.getAttributeValue(entry, 'groczyHsn') : null
        return kept ?: (entry.product == null ? null : (String) modelService.getAttributeValue(entry.product, 'groczyHsn'))
    }

    Map<String, Object> of(AbstractOrderModel order) {
        String seller = sellerState(order)
        String buyer = buyerState(order)
        long total = paise(order.totalPrice)
        List<GstLine> lines = GstSplit.lines(bands(order), total)
        long tax = lines.sum(0L) { GstLine it -> it.tax } as long
        return [
                currency   : order.currency?.isocode,
                sellerState: seller ?: null,
                buyerState : buyer,
                total      : rupees(total),
                taxable    : rupees(total - tax),
                tax        : rupees(tax),
                bands      : lines.collect { GstLine it ->
                    [code: it.code, rate: it.rate, gross: rupees(it.gross), taxable: rupees(it.taxable), tax: rupees(it.tax)] +
                            GstSplit.parts(it.tax, seller, buyer).collectEntries { String name, Long part -> [(name): rupees(part)] }
                },
                goods      : (order.entries ?: []).collect { AbstractOrderEntryModel it ->
                    [entryNumber: it.entryNumber, product: it.product?.code, hsn: hsn(it), rate: rate(bandOf(it)), quantity: it.quantity, amount: rupees(paise(it.totalPrice))]
                }
        ] as Map<String, Object>
    }

    private static List<GstBand> bands(AbstractOrderModel order) {
        Map<String, GstBand> bands = new TreeMap<>()
        for (AbstractOrderEntryModel entry : order.entries ?: []) {
            TaxValue tax = bandOf(entry)
            String code = tax?.code ?: 'none'
            GstBand band = bands.computeIfAbsent(code) { new GstBand(code: code, rate: rate(tax)) }
            band.goods += paise(entry.totalPrice)
        }
        for (TaxValue tax : order.totalTaxValues ?: []) {
            GstBand band = bands.get(tax.code)
            if (band != null) {
                band.tax += paise(tax.appliedValue)
            }
        }
        return bands.values().toSorted { GstBand it -> it.rate ?: BigDecimal.ZERO }
    }

    private static BigDecimal rate(TaxValue tax) {
        return tax == null ? null : new BigDecimal(Double.toString(tax.value)).stripTrailingZeros().with { BigDecimal it -> it.scale() < 0 ? it.setScale(0) : it }
    }

    private static long paise(Double amount) {
        return amount == null ? 0L : new BigDecimal(Double.toString(amount)).movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).longValueExact()
    }

    private static BigDecimal rupees(long paise) {
        return BigDecimal.valueOf(paise, 2)
    }
}
