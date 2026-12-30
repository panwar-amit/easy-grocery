package com.github.panwaramit.easy.groczy.pay

import groovy.json.JsonSlurper
import spock.lang.Specification

class TypesTest extends Specification {

    def "each type has a class of its own"() {
        given:
        def settings = new Properties()
        getClass().getResourceAsStream('/easy.properties').withStream { settings.load(it) }
        def types = new JsonSlurper().parse(getClass().getResource('/easytypes.json')).itemtypes

        expect: "without the setting, SAP Commerce creates a plain ItemModel"
        types.every { Class.forName(settings["easytype.${it.code}.modelClass".toString()]).simpleName == it.modelClassName }
    }
}
