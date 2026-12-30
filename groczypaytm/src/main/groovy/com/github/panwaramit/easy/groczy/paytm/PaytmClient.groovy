package com.github.panwaramit.easy.groczy.paytm

import com.fasterxml.jackson.core.JsonParser
import com.fasterxml.jackson.core.JsonToken
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import de.hybris.platform.servicelayer.config.ConfigurationService
import groovy.transform.CompileStatic
import groovy.util.logging.Slf4j
import jakarta.annotation.Resource

import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.charset.StandardCharsets
import java.time.Duration

/** Sends signed requests to Paytm and checks who has signed the answer. */
@CompileStatic
@Slf4j
class PaytmClient {

    /** What Paytm said, and whether it was signed with the merchant's key */
    static class Answer {
        JsonNode body
        boolean signed
    }

    private static final ObjectMapper JSON = new ObjectMapper()

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    @Resource
    ConfigurationService configurationService

    boolean isReady() {
        return merchant() && setting('key').getBytes(StandardCharsets.UTF_8).length in [16, 24, 32]
    }

    String merchant() {
        return setting('merchant')
    }

    String website() {
        return setting('website')
    }

    /** The address of Paytm's payment page. Only a server on the same computer may be asked without encryption. */
    String checkout() {
        return address('checkout.url')
    }

    String service() {
        return address('service.url')
    }

    /** With a signature over the body. Null if there is no answer that can be trusted: nobody knows then what happened. */
    Answer signed(String url, Map<String, Object> body, Map<String, Object> head = [:]) {
        String text = JSON.writeValueAsString(body)
        Map<String, Object> all = new LinkedHashMap<>(head)
        all.put('signature', PaytmSignature.of(text, setting('key')))
        // The text that was signed, not written a second time
        return post(url, '{"body":' + text + ',"head":' + JSON.writeValueAsString(all) + '}')
    }

    /** For the steps of a payment that has a token already */
    Answer withToken(String url, Map<String, Object> body, String token) {
        return post(url, JSON.writeValueAsString([body: body, head: [txnToken: token]]))
    }

    protected Answer post(String url, String text) {
        String step = URI.create(url).path
        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofSeconds(20))
                    .header('Content-Type', 'application/json').POST(HttpRequest.BodyPublishers.ofString(text)).build()
            HttpResponse<String> response = http.send(request, HttpResponse.BodyHandlers.ofString())
            if (response.statusCode() != 200) {
                log.warn("Paytm answered ${response.statusCode()} to ${step}")
                return null
            }
            return read(step, response.body())
        } catch (IOException e) {
            log.warn("No answer from Paytm to ${step}: ${e.class.simpleName}")
        } catch (InterruptedException ignored) {
            Thread.currentThread().interrupt()
        }
        return null
    }

    protected Answer read(String step, String text) {
        JsonNode all = JSON.readTree(text)
        String signature = all.path('head').path('signature').asText('')
        boolean signed = PaytmSignature.isValid(bodyOf(text), setting('key'), signature)
        if (signature && !signed) {
            log.error("The answer of Paytm to ${step} has a wrong signature. Is the key the one of this merchant?")
            return null
        }
        return new Answer(body: all.path('body'), signed: signed)
    }

    /** The body exactly as Paytm wrote it, because that is what it has signed. */
    protected static String bodyOf(String text) {
        JsonParser parser = JSON.factory.createParser(text)
        try {
            parser.nextToken()
            while (parser.nextToken() == JsonToken.FIELD_NAME) {
                String name = parser.currentName()
                parser.nextToken()
                int start = parser.currentTokenLocation().charOffset as int
                parser.skipChildren()
                if (name == 'body') {
                    return text.substring(start, parser.currentLocation().charOffset as int)
                }
            }
            return ''
        } finally {
            parser.close()
        }
    }

    private String address(String name) {
        String url = setting(name)
        URI uri = URI.create(url)
        if (uri.scheme != 'https' && !(uri.host in ['localhost', '127.0.0.1'])) {
            throw new IllegalStateException("groczypaytm.${name} must begin with https")
        }
        return url
    }

    private String setting(String name) {
        return configurationService.configuration.getString('groczypaytm.' + name, '').trim()
    }
}
