package com.github.panwaramit.easy.groczy.gst

import groovy.transform.CompileStatic

/** One line of the statement: a band with its share of the order's total. In paise. */
@CompileStatic
class GstLine {
    String code
    BigDecimal rate
    long gross
    long taxable
    long tax
}
