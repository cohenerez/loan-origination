package com.erez.loans.notifications.sms;

import com.erez.loans.notifications.domain.SmsDeliveryException;
import com.erez.loans.notifications.domain.SmsRejectedException;
import com.erez.loans.notifications.domain.SmsSender;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;


@Component
@ConditionalOnProperty(prefix = "sms", name = "provider", havingValue = "pulseem")
public class PulseemSmsSender implements SmsSender {

    static final String SEND_SMS_PATH = "/api/v1/SmsApi/SendSms";

    // Per-recipient results that a retry cannot change (Pulseem SendSms documentation)
    static final Set<String> PERMANENT_REFUSALS =
            Set.of("INVALID_PHONE_NUMBER", "BLOCKED", "KOSHER", "PALESTINIAN_AUTHORITY");

    private static final Logger log = LoggerFactory.getLogger(PulseemSmsSender.class);

    private final PulseemProperties properties;
    private final RestClient client;

    @Autowired
    public PulseemSmsSender(PulseemProperties properties, RestClient.Builder builder) {
        this(properties, configure(builder.requestFactory(withTimeouts(properties)), properties).build());
    }


    PulseemSmsSender(PulseemProperties properties, RestClient client) {
        this.properties = properties;
        this.client = client;
    }


    static RestClient.Builder configure(RestClient.Builder builder, PulseemProperties properties) {
        return builder
                .baseUrl(properties.baseUrl())
                .defaultHeader("APIKey", properties.apiKey());
    }

    private static SimpleClientHttpRequestFactory withTimeouts(PulseemProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.timeout());
        requestFactory.setReadTimeout(properties.timeout());
        return requestFactory;
    }

    @Override
    public boolean isConfigured() {
        return StringUtils.hasText(properties.apiKey()) && StringUtils.hasText(properties.fromNumber());
    }

    @Override
    public void send(String phoneNumber, String text, String reference) {
        Map<String, Object> request = Map.of(
                "sendId", UUID.randomUUID().toString(),
                "isAsync", false,
                "smsSendData", Map.of(
                        "fromNumber", properties.fromNumber(),
                        "toNumberList", List.of(phoneNumber),
                        "referenceList", List.of(reference),
                        "textList", List.of(text),
                        "isAutomaticUnsubscribeLink", false));
        JsonNode response;
        try {
            response = client.post()
                    .uri(SEND_SMS_PATH)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (RestClientResponseException e) {
            throw new SmsDeliveryException("Pulseem answered HTTP " + e.getStatusCode().value() + ": "
                    + e.getResponseBodyAsString(), e);
        } catch (RestClientException e) {
            throw new SmsDeliveryException("Pulseem call failed: " + e.getMessage(), e);
        }

        checkResponse(response, reference);
        log.debug("Pulseem accepted SMS {}: {}", reference, response);
    }

    // Pulseem answers HTTP 200 also when it refuses: {"status": "SUCCESS" | "Error", "error",
    // "items": [{"toNumber", "reference", "message"}]}. A refused recipient comes as status Error,
    // error SEND_FAILED and the reason in its item, so the item is read first.
    private static void checkResponse(JsonNode response, String reference) {
        if (response == null) {
            throw new SmsDeliveryException("Pulseem answered with an empty body");
        }
        String result = text(response.path("items").path(0).path("message"));
        if (result != null && !"SUCCESS".equalsIgnoreCase(result)) {
            String message = "Pulseem refused SMS " + reference + ": " + result;
            if (PERMANENT_REFUSALS.contains(result.toUpperCase(Locale.ROOT))) {
                throw new SmsRejectedException(message);
            }
            throw new SmsDeliveryException(message);
        }
        // A request-level error without a recipient result: wrong key, sender not allowed, bad input
        String error = text(response.path("error"));
        String status = text(response.path("status"));
        if (error != null || (status != null && !"SUCCESS".equalsIgnoreCase(status))) {
            throw new SmsDeliveryException("Pulseem refused the request: " + (error != null ? error : status));
        }
    }

    private static String text(JsonNode node) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        String value = node.asText();
        return value.isBlank() ? null : value;
    }
}
