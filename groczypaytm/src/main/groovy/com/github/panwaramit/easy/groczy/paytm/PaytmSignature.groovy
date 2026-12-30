package com.github.panwaramit.easy.groczy.paytm

import groovy.transform.CompileStatic

import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec
import java.nio.charset.StandardCharsets
import java.security.GeneralSecurityException
import java.security.MessageDigest
import java.security.SecureRandom

/** Paytm's signature, as its own libraries make it: a hash with salt, encrypted with the key of the merchant. */
@CompileStatic
final class PaytmSignature {

    private static final byte[] IV = '@@@@&&&&####$$$$'.getBytes(StandardCharsets.US_ASCII)
    private static final int SALT = 4
    private static final SecureRandom RANDOM = new SecureRandom()

    private PaytmSignature() {
    }

    static String of(String text, String key) {
        byte[] bytes = new byte[3]
        RANDOM.nextBytes(bytes)
        return of(text, key, Base64.encoder.encodeToString(bytes))
    }

    protected static String of(String text, String key, String salt) {
        return Base64.encoder.encodeToString(cipher(Cipher.ENCRYPT_MODE, key).doFinal((hash(text, salt) + salt).getBytes(StandardCharsets.UTF_8)))
    }

    static boolean isValid(String text, String key, String signature) {
        if (!signature) {
            return false
        }
        try {
            String found = new String(cipher(Cipher.DECRYPT_MODE, key).doFinal(Base64.decoder.decode(signature)), StandardCharsets.UTF_8)
            if (found.length() <= SALT) {
                return false
            }
            String salt = found.substring(found.length() - SALT)
            return MessageDigest.isEqual((hash(text, salt) + salt).getBytes(StandardCharsets.UTF_8), found.getBytes(StandardCharsets.UTF_8))
        } catch (GeneralSecurityException | IllegalArgumentException ignored) {
            return false
        }
    }

    private static String hash(String text, String salt) {
        return MessageDigest.getInstance('SHA-256').digest((text + '|' + salt).getBytes(StandardCharsets.UTF_8)).encodeHex().toString()
    }

    private static Cipher cipher(int mode, String key) {
        Cipher cipher = Cipher.getInstance('AES/CBC/PKCS5Padding')
        cipher.init(mode, new SecretKeySpec(key.getBytes(StandardCharsets.UTF_8), 'AES'), new IvParameterSpec(IV))
        return cipher
    }
}
