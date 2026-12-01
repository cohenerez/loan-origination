package com.erez.loans.notifications.sms;

import static org.assertj.core.api.Assertions.assertThat;

import com.erez.loans.notifications.domain.SmsSender;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.web.client.RestClientAutoConfiguration;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;


class SmsProviderSelectionTest {

    @Configuration
    @EnableConfigurationProperties(PulseemProperties.class)
    @Import({PulseemSmsSender.class, DisabledSmsSender.class})
    static class SmsSenders {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(RestClientAutoConfiguration.class))
            .withUserConfiguration(SmsSenders.class);

    @Test
    void withoutAProviderSmsIsDisabled() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(SmsSender.class);
            assertThat(context.getBean(SmsSender.class)).isInstanceOf(DisabledSmsSender.class);
            assertThat(context.getBean(SmsSender.class).isConfigured()).isFalse();
        });
    }

    @Test
    void pulseemIsUsedWhenChosen() {
        runner.withPropertyValues("sms.provider=pulseem", "pulseem.api-key=k", "pulseem.from-number=ErezBank")
                .run(context -> {
                    assertThat(context).hasSingleBean(SmsSender.class);
                    assertThat(context.getBean(SmsSender.class)).isInstanceOf(PulseemSmsSender.class);
                    assertThat(context.getBean(SmsSender.class).isConfigured()).isTrue();
                });
    }

    @Test
    void anUnknownProviderLeavesNoSender() {
               runner.withPropertyValues("sms.provider=twilio")
                .run(context -> assertThat(context).doesNotHaveBean(SmsSender.class));
    }
}
