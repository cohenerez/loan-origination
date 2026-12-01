package com.erez.loans.notifications.sms;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;


@ConfigurationProperties("pulseem")
public record PulseemProperties(
        @DefaultValue("https://api.pulseem.com") String baseUrl,
        @DefaultValue("") String apiKey,
        @DefaultValue("") String fromNumber,
        @DefaultValue("10s") java.time.Duration timeout) {
}
