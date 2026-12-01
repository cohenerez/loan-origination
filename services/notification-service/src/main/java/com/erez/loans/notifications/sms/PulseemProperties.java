package com.erez.loans.notifications.sms;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

/**
 * Pulseem Direct Send API (https://ui-api.pulseem.com/swagger). SMS is off until an API key is set.
 *
 * @param apiKey     sent in the APIKey header; from the PULSEEM_API_KEY environment variable, never in git
 * @param fromNumber the sender shown on the phone: a name or number approved in the Pulseem account
 */
@ConfigurationProperties("pulseem")
public record PulseemProperties(
        @DefaultValue("https://ui-api.pulseem.com") String baseUrl,
        @DefaultValue("") String apiKey,
        @DefaultValue("") String fromNumber,
        @DefaultValue("10s") java.time.Duration timeout) {
}
