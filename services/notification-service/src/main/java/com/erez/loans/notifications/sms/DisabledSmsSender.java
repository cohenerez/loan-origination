package com.erez.loans.notifications.sms;

import com.erez.loans.notifications.domain.SmsSender;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;


@Component
@ConditionalOnProperty(prefix = "sms", name = "provider", havingValue = "none", matchIfMissing = true)
public class DisabledSmsSender implements SmsSender {

    @Override
    public boolean isConfigured() {
        return false;
    }

    @Override
    public void send(String phoneNumber, String text, String reference) {
        throw new IllegalStateException("No SMS provider is configured (set sms.provider)");
    }
}
