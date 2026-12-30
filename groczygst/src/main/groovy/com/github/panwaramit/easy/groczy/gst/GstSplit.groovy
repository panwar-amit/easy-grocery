package com.github.panwaramit.easy.groczy.gst

import groovy.transform.CompileStatic

/**
 * The arithmetic of a tax statement, in paise. SAP Commerce has calculated the tax of each band already; this class only divides:
 * the total of the order over the bands, and the tax over CGST, SGST or UTGST, and IGST. So a statement always adds up to the order.
 */
@CompileStatic
class GstSplit {

    /** Union territories without a parliament of their own. There the second half is UTGST instead of SGST. */
    static final Set<String> UNION_TERRITORIES = ['IN-AN', 'IN-CH', 'IN-DH', 'IN-LA', 'IN-LD'].toSet()

    /**
     * Divides the total over the bands in proportion to their goods, as SAP Commerce does for the tax. The paise that are left over
     * after rounding go to the lines with the largest remainders.
     */
    static List<GstLine> lines(List<GstBand> bands, long total) {
        long goods = bands.sum(0L) { GstBand it -> it.goods } as long
        if (goods == 0L) {
            return bands.collect { GstBand it -> new GstLine(code: it.code, rate: it.rate) }
        }
        List<GstLine> lines = bands.collect { GstBand it ->
            new GstLine(code: it.code, rate: it.rate, tax: it.tax, gross: (BigInteger.valueOf(it.goods) * BigInteger.valueOf(total)).divide(BigInteger.valueOf(goods)).longValueExact())
        }
        long left = total - (lines.sum(0L) { GstLine it -> it.gross } as long)
        List<Integer> order = (0..<bands.size()).toList().toSorted { Integer i ->
            -(BigInteger.valueOf(bands[i].goods) * BigInteger.valueOf(total)).mod(BigInteger.valueOf(goods)).longValueExact()
        }
        for (int i = 0; i < left; i++) {
            lines[order[i]].gross++
        }
        lines.each { GstLine it -> it.taxable = it.gross - it.tax }
        return lines
    }

    /**
     * Who gets the tax. Without the buyer's state it is not known yet, and the answer is empty.
     * Two halves of an odd number of paise can't be equal: CGST gets the odd one, so that the sum stays the tax that was charged.
     */
    static Map<String, Long> parts(long tax, String sellerState, String buyerState) {
        if (!buyerState || !sellerState) {
            return [:]
        }
        if (buyerState != sellerState) {
            return [igst: tax]
        }
        long half = tax.intdiv(2).longValue()
        return UNION_TERRITORIES.contains(buyerState) ? [cgst: tax - half, utgst: half] : [cgst: tax - half, sgst: half]
    }
}
