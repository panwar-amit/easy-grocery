package com.github.panwaramit.easy.groczy.gst

import groovy.json.JsonSlurper
import spock.lang.Specification

/**
 * Easy types add a column only to the table of the type that they name. A field of an abstract type gets no column in the tables of its
 * subtypes, and from the next restart on SAP Commerce can save no cart and no order at all. That has happened.
 */
class FieldsTest extends Specification {

    def "the fields belong to types with a table of their own"() {
        expect:
        new JsonSlurper().parse(new File('src/main/resources/easytypes.json')).itemtypes*.code == ['Product', 'OrderEntry', 'Order']
    }
}
