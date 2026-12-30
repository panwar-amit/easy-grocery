package com.github.panwaramit.easy.groczy.gst

import groovy.transform.CompileStatic

/** One band: what its goods cost before delivery and discounts, and the tax that SAP Commerce calculated for it. In paise. */
@CompileStatic
class GstBand {
    String code
    BigDecimal rate
    long goods
    long tax
}
