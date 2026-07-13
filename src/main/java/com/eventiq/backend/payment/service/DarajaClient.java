package com.eventiq.backend.payment.service;

import com.eventiq.backend.common.exception.BadRequestException;
import com.eventiq.backend.payment.config.DarajaProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

/**
 * Thin, low-level wrapper around Daraja's REST API. Contains no business
 * logic about leads/wallets/withdrawals — that orchestration lives in
 * {@link PaymentService}. This class only knows how to talk to Safaricom.
 *
 * OAuth token caching: Daraja access tokens are valid for ~1 hour; this
 * caches the token in memory with a conservative 5-minute-early expiry
 * rather than fetching a new one per request. A single in-memory cache is
 * fine for this deployment shape (one backend process) — if the app is ever
 * horizontally scaled, each instance fetching its own token independently
 * is still correct, just slightly less efficient than sharing one via
 * Redis; not worth the added complexity for v1.
 */
@Service
@RequiredArgsConstructor
public class DarajaClient {

    private static final Logger log = LoggerFactory.getLogger(DarajaClient.class);
    private static final DateTimeFormatter TIMESTAMP_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");

    private final DarajaProperties darajaProperties;
    private final ObjectMapper objectMapper;

    private volatile CachedToken cachedToken;

    public record StkPushResult(String merchantRequestId, String checkoutRequestId) {
    }

    public record B2cResult(String conversationId, String originatorConversationId) {
    }

    public StkPushResult initiateStkPush(String phoneE164Local, BigDecimal amount, String accountReference, String transactionDesc) {
        requireStkConfigured();
        RestClient client = restClient();
        String timestamp = Instant.now().atZone(ZoneId.of("Africa/Nairobi")).format(TIMESTAMP_FORMAT);
        String password = Base64.getEncoder().encodeToString(
                (darajaProperties.getShortcode() + darajaProperties.getPasskey() + timestamp).getBytes(StandardCharsets.UTF_8));

        ObjectNode body = objectMapper.createObjectNode();
        body.put("BusinessShortCode", darajaProperties.getShortcode());
        body.put("Password", password);
        body.put("Timestamp", timestamp);
        body.put("TransactionType", "CustomerPayBillOnline");
        body.put("Amount", amount.setScale(0, java.math.RoundingMode.CEILING).toPlainString());
        body.put("PartyA", phoneE164Local);
        body.put("PartyB", darajaProperties.getShortcode());
        body.put("PhoneNumber", phoneE164Local);
        body.put("CallBackURL", callbackUrl("stk-callback"));
        body.put("AccountReference", accountReference);
        body.put("TransactionDesc", transactionDesc);

        JsonNode response = client.post()
                .uri("/mpesa/stkpush/v1/processrequest")
                .header("Authorization", "Bearer " + getAccessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        log.info("Daraja STK push initiated: {}", response);
        return new StkPushResult(
                response.path("MerchantRequestID").asText(),
                response.path("CheckoutRequestID").asText());
    }

    public B2cResult initiateB2c(String phoneE164Local, BigDecimal amount, String remarks, String occasion) {
        requireB2cConfigured();
        RestClient client = restClient();

        ObjectNode body = objectMapper.createObjectNode();
        body.put("InitiatorName", darajaProperties.getB2cInitiatorName());
        body.put("SecurityCredential", darajaProperties.getB2cSecurityCredential());
        body.put("CommandID", "BusinessPayment");
        body.put("Amount", amount.setScale(0, java.math.RoundingMode.FLOOR).toPlainString());
        body.put("PartyA", darajaProperties.getShortcode());
        body.put("PartyB", phoneE164Local);
        body.put("Remarks", remarks);
        body.put("QueueTimeOutURL", callbackUrl("b2c-timeout"));
        body.put("ResultURL", callbackUrl("b2c-result"));
        body.put("Occasion", occasion);

        JsonNode response = client.post()
                .uri("/mpesa/b2c/v1/paymentrequest")
                .header("Authorization", "Bearer " + getAccessToken())
                .contentType(MediaType.APPLICATION_JSON)
                .body(body)
                .retrieve()
                .body(JsonNode.class);

        log.info("Daraja B2C payment initiated: {}", response);
        return new B2cResult(
                response.path("ConversationID").asText(),
                response.path("OriginatorConversationID").asText());
    }

    private String callbackUrl(String path) {
        return darajaProperties.getCallbackBaseUrl() + "/api/v1/payments/mpesa/" + path
                + "/" + darajaProperties.getCallbackToken();
    }

    private synchronized String getAccessToken() {
        if (cachedToken != null && cachedToken.expiresAt().isAfter(Instant.now())) {
            return cachedToken.token();
        }

        String credentials = Base64.getEncoder().encodeToString(
                (darajaProperties.getConsumerKey() + ":" + darajaProperties.getConsumerSecret()).getBytes(StandardCharsets.UTF_8));

        JsonNode response = restClient().get()
                .uri("/oauth/v1/generate?grant_type=client_credentials")
                .header("Authorization", "Basic " + credentials)
                .retrieve()
                .body(JsonNode.class);

        String token = response.path("access_token").asText();
        int expiresInSeconds = response.path("expires_in").asInt(3600);
        // Refresh 5 minutes before actual expiry so a request never lands
        // exactly as the token dies mid-flight.
        Instant expiresAt = Instant.now().plusSeconds(Math.max(60, expiresInSeconds - 300));
        cachedToken = new CachedToken(token, expiresAt);
        return token;
    }

    private RestClient restClient() {
        return RestClient.builder().baseUrl(darajaProperties.baseUrl()).build();
    }

    private void requireStkConfigured() {
        if (!darajaProperties.isStkConfigured()) {
            throw new BadRequestException("PAYMENTS_NOT_CONFIGURED",
                    "M-Pesa payments are not available: Daraja credentials are not configured on this environment");
        }
    }

    private void requireB2cConfigured() {
        if (!darajaProperties.isB2cConfigured()) {
            throw new BadRequestException("B2C_NOT_CONFIGURED",
                    "M-Pesa payouts are not available: Daraja B2C credentials are not configured on this environment");
        }
    }

    private record CachedToken(String token, Instant expiresAt) {
    }
}
