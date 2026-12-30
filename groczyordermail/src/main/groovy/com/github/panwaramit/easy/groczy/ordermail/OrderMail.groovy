package com.github.panwaramit.easy.groczy.ordermail

import de.hybris.platform.acceleratorservices.urlresolver.SiteBaseUrlResolutionService
import de.hybris.platform.commerceservices.enums.CustomerType
import de.hybris.platform.core.model.order.AbstractOrderEntryModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.core.model.user.AddressModel
import de.hybris.platform.core.model.user.CustomerModel
import groovy.transform.CompileDynamic
import groovy.transform.CompileStatic
import jakarta.annotation.Resource
import org.springframework.web.util.HtmlUtils

import java.math.RoundingMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * What the e-mail about an order says, ready to print. The template does not escape anything, so every text that somebody has
 * typed in, such as a name or an address, is escaped here.
 */
@CompileStatic
class OrderMail {

    /** From groczygst. Only its name is used, so that something else can take its place. */
    @Resource(name = 'groczyGstStatement')
    Object gstStatement

    /** From groczyslots, in the same way. */
    @Resource(name = 'groczySlots')
    Object slots

    @Resource
    SiteBaseUrlResolutionService siteBaseUrlResolutionService

    @CompileDynamic
    boolean appliesTo(OrderModel order) {
        return gstStatement.appliesTo(order)
    }

    Map<String, Object> of(OrderModel order) {
        String language = order.language?.isocode ?: 'en'
        Locale locale = Locale.forLanguageTag(language.replace('_', '-'))
        String symbol = order.currency?.symbol ?: order.currency?.isocode ?: ''
        return [
                code        : text(order.code),
                name        : text(name(order)),
                lines       : (order.entries ?: []).toSorted { AbstractOrderEntryModel it -> it.entryNumber }.collect { AbstractOrderEntryModel it ->
                    [name: text(productName(it, locale)), quantity: it.quantity, amount: money(it.totalPrice, symbol)]
                },
                subtotal    : money(order.subtotal, symbol),
                discount    : order.totalDiscounts ? money(order.totalDiscounts, symbol) : null,
                delivery    : order.deliveryCost ? money(order.deliveryCost, symbol) : null,
                deliveryMode: text(order.deliveryMode?.getName(locale) ?: order.deliveryMode?.getName(Locale.ENGLISH)),
                total       : money(order.totalPrice, symbol),
                gst         : gst(order, symbol),
                time        : time(order, locale),
                address     : address(order.deliveryAddress, locale),
                url         : url(order, language)
        ] as Map<String, Object>
    }

    /** Indian grouping: the last three digits, then pairs. Java has no format for it. */
    static String money(Number amount, String symbol) {
        BigDecimal rounded = new BigDecimal((amount ?: 0).toString()).setScale(2, RoundingMode.HALF_UP)
        String[] parts = rounded.abs().toPlainString().split(/\./)
        String whole = parts[0]
        if (whole.length() > 3) {
            whole = whole[0..-4].replaceAll(/\B(?=(\d{2})+$)/, ',') + ',' + whole[-3..-1]
        }
        return (rounded.signum() < 0 ? '-' : '') + HtmlUtils.htmlEscape(symbol, 'UTF-8') + whole + '.' + parts[1]
    }

    @CompileDynamic
    private Map<String, Object> gst(OrderModel order, String symbol) {
        Map statement = gstStatement.of(order)
        Map<String, Object> gst = [
                tax  : money(statement.tax, symbol),
                bands: statement.bands.collect { [rate: (it.rate ?: 0).toString(), taxable: money(it.taxable, symbol), tax: money(it.tax, symbol)] }
        ]
        // Who gets it: only the parts that this order has
        ['cgst', 'sgst', 'utgst', 'igst'].each { String part ->
            List<BigDecimal> amounts = statement.bands.findResults { it[part] }
            if (amounts) {
                gst[part] = money(amounts.sum(), symbol)
            }
        }
        return gst
    }

    /** An order without a window, such as one that staff has typed in, has no time in its e-mail. */
    @CompileDynamic
    private Map<String, String> time(OrderModel order, Locale locale) {
        Map slot = slots.ofOrder(order.code)
        if (slot == null) {
            return null
        }
        DateTimeFormatter clock = DateTimeFormatter.ofPattern('h:mm a', locale)
        return [
                day : DateTimeFormatter.ofPattern('EEEE, d MMMM', locale).format(LocalDate.parse(slot.day)),
                from: clock.format(LocalTime.parse(slot.start)),
                to  : clock.format(LocalTime.parse(slot.end))
        ]
    }

    /** SAP calls every guest "Guest". The address has their name. */
    private static String name(OrderModel order) {
        return isGuest(order) ? order.deliveryAddress?.firstname : ((CustomerModel) order.user).displayName
    }

    private static boolean isGuest(OrderModel order) {
        return ((CustomerModel) order.user).type == CustomerType.GUEST
    }

    private static String productName(AbstractOrderEntryModel entry, Locale locale) {
        return entry.product?.getName(locale) ?: entry.product?.getName(Locale.ENGLISH) ?: entry.product?.code ?: entry.info
    }

    private static List<String> address(AddressModel address, Locale locale) {
        if (address == null) {
            return []
        }
        String region = address.region?.getName(locale) ?: address.region?.getName(Locale.ENGLISH)
        return [
                [address.firstname, address.lastname].findAll().join(' '),
                address.line1,
                address.line2,
                [address.town, address.postalcode].findAll().join(' '),
                region
        ].findAll().collect { String it -> text(it) }
    }

    /** A guest has no account, so there is no page to lead them to. */
    private String url(OrderModel order, String language) {
        return isGuest(order) ? null : text(siteBaseUrlResolutionService.getWebsiteUrlForSite(order.site, true, "/${language}/my-account/order/${order.code}".toString()))
    }

    /** With the encoding, only the characters that mean something in HTML change, and Hindi stays Hindi. */
    private static String text(String value) {
        return value == null ? null : HtmlUtils.htmlEscape(value, 'UTF-8')
    }
}
