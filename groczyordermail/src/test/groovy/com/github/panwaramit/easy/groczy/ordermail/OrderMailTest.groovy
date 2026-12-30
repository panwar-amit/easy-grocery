package com.github.panwaramit.easy.groczy.ordermail

import de.hybris.platform.acceleratorservices.model.cms2.pages.EmailPageModel
import de.hybris.platform.acceleratorservices.process.email.context.AbstractEmailContext
import de.hybris.platform.acceleratorservices.process.email.context.EmailContextFactory
import de.hybris.platform.acceleratorservices.urlresolver.SiteBaseUrlResolutionService
import de.hybris.platform.basecommerce.model.site.BaseSiteModel
import de.hybris.platform.commerceservices.enums.CustomerType
import de.hybris.platform.commons.model.renderer.RendererTemplateModel
import de.hybris.platform.core.model.c2l.CurrencyModel
import de.hybris.platform.core.model.c2l.LanguageModel
import de.hybris.platform.core.model.c2l.RegionModel
import de.hybris.platform.core.model.order.OrderEntryModel
import de.hybris.platform.core.model.order.OrderModel
import de.hybris.platform.core.model.order.delivery.DeliveryModeModel
import de.hybris.platform.core.model.product.ProductModel
import de.hybris.platform.core.model.user.AddressModel
import de.hybris.platform.core.model.user.CustomerModel
import de.hybris.platform.orderprocessing.model.OrderProcessModel
import de.hybris.platform.processengine.model.BusinessProcessModel
import org.apache.velocity.VelocityContext
import org.apache.velocity.app.VelocityEngine
import spock.lang.Specification
import spock.lang.Unroll

class OrderMailTest extends Specification {

    static final Locale HINDI = Locale.forLanguageTag('hi')

    static class Gst {
        boolean applies = true
        Map statement = [tax: 25.24, bands: [
                [rate: 0, taxable: 30.00, tax: 0.00, cgst: 0.00, sgst: 0.00],
                [rate: 5, taxable: 504.76, tax: 25.24, cgst: 12.62, sgst: 12.62]]]

        boolean appliesTo(OrderModel order) { applies }

        Map of(OrderModel order) { statement }
    }

    static class Slots {
        Map slot = [code: 'morning', day: '2027-01-01', start: '07:00', end: '14:30']

        Map ofOrder(String code) { slot }
    }

    def gst = new Gst()
    def slots = new Slots()
    def mail = new OrderMail(gstStatement: gst, slots: slots, siteBaseUrlResolutionService: Stub(SiteBaseUrlResolutionService) {
        getWebsiteUrlForSite(_, true, _) >> { site, secure, path -> 'https://shop.example' + path }
    })

    private OrderModel order(Map changes = [:]) {
        def v = [language: 'en', type: null, name: 'Ravi', product: 'Atta 5 kg', street: '12 MG Road', delivery: 40d, discount: 0d, total: 570d, address: true] + changes
        def product = Stub(ProductModel) { getName(Locale.ENGLISH) >> v.product; getName(HINDI) >> v.hindi; getCode() >> 'atta-5kg' }
        def address = Stub(AddressModel) {
            getFirstname() >> 'Asha'; getLastname() >> 'Rao'; getLine1() >> v.street; getLine2() >> null; getTown() >> 'Bengaluru'; getPostalcode() >> '560001'
            getRegion() >> Stub(RegionModel) { getName(Locale.ENGLISH) >> 'Karnataka'; getName(HINDI) >> 'कर्नाटक' }
        }
        return Stub(OrderModel) {
            getCode() >> '00012345'
            getLanguage() >> Stub(LanguageModel) { getIsocode() >> v.language }
            getCurrency() >> Stub(CurrencyModel) { getSymbol() >> '₹' }
            getUser() >> Stub(CustomerModel) { getDisplayName() >> v.name; getType() >> v.type }
            getEntries() >> [
                    Stub(OrderEntryModel) { getEntryNumber() >> 1; getProduct() >> product; getQuantity() >> 2L; getTotalPrice() >> 530d },
                    Stub(OrderEntryModel) { getEntryNumber() >> 0; getProduct() >> null; getInfo() >> 'An old product'; getQuantity() >> 1L; getTotalPrice() >> 30d }]
            getSubtotal() >> 560d
            getTotalDiscounts() >> v.discount
            getDeliveryCost() >> v.delivery
            getDeliveryMode() >> Stub(DeliveryModeModel) { getName(Locale.ENGLISH) >> 'Standard delivery'; getName(HINDI) >> 'सामान्य डिलीवरी' }
            getTotalPrice() >> v.total
            getDeliveryAddress() >> (v.address ? address : null)
        }
    }

    /** The text as it is in the ImpEx, filled in by the same Velocity that SAP Commerce uses. */
    private String render(OrderModel order, String language, String template = 'Body') {
        String impex = new File('src/main/resources/impex/install/01-email.impex').getText('UTF-8')
        def texts = (impex =~ /(?s); groczyOrderConfirmation${template}\s*; "((?:[^"]++|"")*+)" ; "((?:[^"]++|"")*+)"/)[0]
        def ctx = new VelocityContext([groczy: mail.of(order), baseSite: [name: 'Groczy']])
        def out = new StringWriter()
        new VelocityEngine().evaluate(new VelocityContext([ctx: ctx]), out, 'mail', (language == 'hi' ? texts[2] : texts[1]).replace('""', '"'))
        return out.toString()
    }

    @Unroll
    def "#amount is written as #written"() {
        expect:
        OrderMail.money(amount, '₹') == written

        where:
        amount      | written
        null        | '₹0.00'
        0.5d        | '₹0.50'
        999d        | '₹999.00'
        1000d       | '₹1,000.00'
        123456.5d   | '₹1,23,456.50'
        12345678.9d | '₹1,23,45,678.90'
        0.1d + 0.2d | '₹0.30'
        -1500d      | '-₹1,500.00'
    }

    def "the English e-mail has products, GST, time and address"() {
        when:
        def text = render(order(), 'en')

        then:
        text.contains('Hello Ravi, we have received your order <b>00012345</b>')
        text.contains('Friday, 1 January, between 7:00 AM and 2:30 PM')
        text.contains('Asha Rao<br>12 MG Road<br>Bengaluru 560001<br>Karnataka')
        text.indexOf('1 × An old product') < text.indexOf('2 × Atta 5 kg')
        ['₹530.00', 'Standard delivery', '₹40.00', '₹570.00', 'Includes ₹25.24 GST', '5 %', '₹504.76', 'Central GST (CGST): ₹12.62', 'State GST (SGST): ₹12.62',
         'https://shop.example/en/my-account/order/00012345'].every { text.contains(it) }
        !text.contains('IGST')
        !text.contains('Discount')
        !text.contains('$') && !text.contains('#if') && !text.contains('#end')
        render(order(), 'en', 'Subject') == 'Your order 00012345 from Groczy'
    }

    def "the Hindi e-mail is in Hindi, with English where a name has no translation"() {
        when:
        def text = render(order(language: 'hi', hindi: null), 'hi')

        then:
        ['नमस्ते Ravi', 'शुक्रवार, 1 जनवरी', 'कर्नाटक', 'सामान्य डिलीवरी', 'Atta 5 kg', 'जीएसटी शामिल है', '/hi/my-account/order/00012345'].every { text.contains(it) }
        !text.contains('$') && !text.contains('#if') && !text.contains('#end')
        render(order(language: 'hi', hindi: 'आटा'), 'hi').contains('2 × आटा')
        render(order(language: 'hi'), 'hi', 'Subject') == 'Groczy से आपका ऑर्डर 00012345'
    }

    def "what a customer has typed in can't become a part of the page"() {
        when:
        def text = render(order(name: '<img src=x>', street: '"><script>alert(1)</script>', product: 'Salt & pepper $m.code #end'), 'en')

        then:
        !text.contains('<img') && !text.contains('<script')
        text.contains('Salt &amp; pepper $m.code #end')
    }

    def "goods for another state have IGST, and a discount and free delivery are shown"() {
        given:
        gst.statement = [tax: 25.24, bands: [[rate: 5, taxable: 504.76, tax: 25.24, igst: 25.24]]]

        when:
        def text = render(order(delivery: 0d, discount: 30d, total: 530d), 'en')

        then:
        text.contains('Integrated GST (IGST): ₹25.24')
        !text.contains('CGST')
        text.contains('-₹30.00')
        text.contains('>Free<')
    }

    def "a guest is called by the name in the address, and gets no link to an account"() {
        when:
        def text = render(order(type: CustomerType.GUEST, name: 'Guest'), 'en')

        then:
        text.contains('Hello Asha,')
        !text.contains('my-account')
    }

    def "an order without a delivery time or address still has an e-mail"() {
        given:
        slots.slot = null

        when:
        def text = render(order(address: false), 'en')

        then:
        !text.contains('We deliver on')
        !text.contains('<b>To</b>')
        text.contains('₹570.00')
    }

    def "only the e-mails for orders with GST get the data, all others stay as SAP made them"() {
        given:
        def context = Mock(AbstractEmailContext)
        def original = Stub(EmailContextFactory) { create(_, _, _) >> context }
        def factory = new OrderMailContextFactory(original: original, orderMail: mail)
        gst.applies = applies
        def placed = order()
        def process = isOrder ? Stub(OrderProcessModel) { getOrder() >> placed } : Stub(BusinessProcessModel)

        when:
        def result = factory.create(process, Stub(EmailPageModel), Stub(RendererTemplateModel))

        then:
        result.is(context)
        times * context.put('groczy', { it.code == '00012345' })

        where:
        isOrder | applies | times
        true    | true    | 1
        true    | false   | 0
        false   | true    | 0
    }
}
