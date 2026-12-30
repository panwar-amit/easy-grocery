package com.github.panwaramit.easy.groczy.pay

import groovy.transform.CompileStatic

/** A clear "no", with a code that the storefront has a text for. */
@CompileStatic
class PayException extends RuntimeException {

    final int status
    final String code

    PayException(int status, String code, String message) {
        super(message)
        this.status = status
        this.code = code
    }
}
