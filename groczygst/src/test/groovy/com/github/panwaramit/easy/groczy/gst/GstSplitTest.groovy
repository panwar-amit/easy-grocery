package com.github.panwaramit.easy.groczy.gst

import spock.lang.Specification

/** A statement must add up to the paisa, whatever is in the cart. */
class GstSplitTest extends Specification {

    static GstBand band(int rate, long goods, long tax) {
        return new GstBand(code: 'gst-' + rate, rate: rate, goods: goods, tax: tax)
    }

    def "the total is divided over the bands and nothing is lost"() {
        when: 'three equal bands share a total that three does not divide'
        def lines = GstSplit.lines([band(0, 100, 0), band(5, 100, 5), band(18, 100, 15)], 400)

        then:
        lines*.gross.sum() == 400
        lines*.gross.toSorted() == [133, 133, 134]
        lines.every { it.taxable + it.tax == it.gross }
    }

    def "delivery is spread in proportion to the goods"() {
        when: 'Rs 300 of goods and Rs 30 of delivery'
        def lines = GstSplit.lines([band(5, 10000, 524), band(18, 20000, 3356)], 33000)

        then:
        lines*.gross == [11000, 22000]
        lines*.taxable == [10476, 18644]
    }

    def "an empty or free cart gives no error"() {
        expect:
        GstSplit.lines([], 0) == []
        GstSplit.lines([band(5, 0, 0)], 0)*.gross == [0L]
    }

    def "#seller to #buyer: #parts"() {
        expect:
        GstSplit.parts(tax, seller, buyer) == parts

        where:
        tax | seller  | buyer   || parts
        500 | 'IN-KA' | 'IN-KA' || [cgst: 250L, sgst: 250L]
        501 | 'IN-KA' | 'IN-KA' || [cgst: 251L, sgst: 250L]
        500 | 'IN-KA' | 'IN-MH' || [igst: 500L]
        500 | 'IN-CH' | 'IN-CH' || [cgst: 250L, utgst: 250L]
        500 | 'IN-DL' | 'IN-DL' || [cgst: 250L, sgst: 250L]
        500 | 'IN-KA' | null    || [:]
        500 | ''      | 'IN-KA' || [:]
    }
}
