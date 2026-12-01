package com.erez.loans.notifications.sms;

import com.erez.loans.notifications.domain.SmsDeliveryException;
import com.erez.loans.notifications.domain.SmsSender;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;
import java.util.Map;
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

        String status = response == null ? null : response.path("status").asText(null);
        if (status != null && !"Success".equalsIgnoreCase(status)) {
            throw new SmsDeliveryException("Pulseem refused the SMS: " + response);
        }
        log.debug("Pulseem accepted SMS {}: {}", reference, response);
    }
}
