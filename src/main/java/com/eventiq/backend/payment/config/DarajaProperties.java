package com.eventiq.backend.payment.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Safaricom Daraja API configuration. Like {@code R2Properties}, this is
 * deliberately NOT validated at application startup — payment/ is only
 * exercised when a vendor actually tries to unlock a lead or an admin
 * processes a withdrawal, and failing the whole app's boot over unset
 * sandbox credentials would block everyone working on unrelated modules.
 * {@code DarajaClient} validates completeness the first time it's actually
 * asked to call out to Safaricom.
 */
@Component
@ConfigurationProperties(prefix = "app.daraja")
public class DarajaProperties {

    /** "sandbox" or "production" — selects the Daraja base URL. */
    private String environment = "sandbox";
    private String consumerKey;
    private String consumerSecret;
    private String shortcode;
    private String passkey;
    /** Publicly reachable base URL Safaricom will POST callbacks to, e.g. https://api.eventiq.co.ke */
    private String callbackBaseUrl;
    private String b2cInitiatorName;
    private String b2cSecurityCredential;
    /**
     * An unguessable secret embedded in the callback URL path. Safaricom's
     * webhooks carry no bearer token or signature Eventiq could verify, so
     * this is the practical safeguard against a third party POSTing forged
     * success callbacks to this endpoint — the URL itself acts as the
     * credential. Generate with e.g. `openssl rand -hex 32`.
     */
    private String callbackToken;

    public boolean isStkConfigured() {
        return notBlank(consumerKey) && notBlank(consumerSecret) && notBlank(shortcode)
                && notBlank(passkey) && notBlank(callbackBaseUrl) && notBlank(callbackToken);
    }

    public boolean isB2cConfigured() {
        return isStkConfigured() && notBlank(b2cInitiatorName) && notBlank(b2cSecurityCredential);
    }

    public String baseUrl() {
        return "production".equalsIgnoreCase(environment)
                ? "https://api.safaricom.co.ke"
                : "https://sandbox.safaricom.co.ke";
    }

    private boolean notBlank(String value) {
        return value != null && !value.isBlank();
    }

    public String getEnvironment() {
        return environment;
    }

    public void setEnvironment(String environment) {
        this.environment = environment;
    }

    public String getConsumerKey() {
        return consumerKey;
    }

    public void setConsumerKey(String consumerKey) {
        this.consumerKey = consumerKey;
    }

    public String getConsumerSecret() {
        return consumerSecret;
    }

    public void setConsumerSecret(String consumerSecret) {
        this.consumerSecret = consumerSecret;
    }

    public String getShortcode() {
        return shortcode;
    }

    public void setShortcode(String shortcode) {
        this.shortcode = shortcode;
    }

    public String getPasskey() {
        return passkey;
    }

    public void setPasskey(String passkey) {
        this.passkey = passkey;
    }

    public String getCallbackBaseUrl() {
        return callbackBaseUrl;
    }

    public void setCallbackBaseUrl(String callbackBaseUrl) {
        this.callbackBaseUrl = callbackBaseUrl;
    }

    public String getB2cInitiatorName() {
        return b2cInitiatorName;
    }

    public void setB2cInitiatorName(String b2cInitiatorName) {
        this.b2cInitiatorName = b2cInitiatorName;
    }

    public String getB2cSecurityCredential() {
        return b2cSecurityCredential;
    }

    public void setB2cSecurityCredential(String b2cSecurityCredential) {
        this.b2cSecurityCredential = b2cSecurityCredential;
    }

    public String getCallbackToken() {
        return callbackToken;
    }

    public void setCallbackToken(String callbackToken) {
        this.callbackToken = callbackToken;
    }
}
