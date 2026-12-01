package com.erez.loans.notifications.sms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.erez.loans.notifications.domain.SmsDeliveryException;
import com.erez.loans.notifications.domain.SmsRejectedException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PulseemSmsSenderTest {

    private static final PulseemProperties PROPERTIES = new PulseemProperties(
            "https://pulseem.test", "test-api-key", "ErezBank", Duration.ofSeconds(5));

    private MockRestServiceServer server;
    private PulseemSmsSender sender;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        sender = new PulseemSmsSender(PROPERTIES, PulseemSmsSender.configure(builder, PROPERTIES).build());
    }

    @Test
    void sendsOneMessageInPulseemsFormat() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("APIKey", "test-api-key"))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(jsonPath("$.isAsync").value(false))
                .andExpect(jsonPath("$.sendId").isNotEmpty())
                .andExpect(jsonPath("$.smsSendData.fromNumber").value("ErezBank"))
                .andExpect(jsonPath("$.smsSendData.toNumberList[0]").value("0547000000"))
                .andExpect(jsonPath("$.smsSendData.textList[0]").value("בנק ארז: הבקשה אושרה."))
                .andExpect(jsonPath("$.smsSendData.referenceList[0]").value("event-1"))
                .andRespond(withSuccess("{\"status\":\"Success\"}", MediaType.APPLICATION_JSON));

        sender.send("0547000000", "בנק ארז: הבקשה אושרה.", "event-1");

        server.verify();
    }

    @Test
    void aRefusalInsideA200IsAFailure() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"status\":\"Error\",\"error\":\"Not enough credits\"}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("0547000000", "text", "event-2"))
                .isInstanceOf(SmsDeliveryException.class)
                .hasMessageContaining("Not enough credits");
    }

    @Test
    void anHttpErrorIsAFailureWithItsBody() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withStatus(HttpStatus.UNAUTHORIZED).body("Invalid API key"));

        assertThatThrownBy(() -> sender.send("0547000000", "text", "event-3"))
                .isInstanceOf(SmsDeliveryException.class)
                .hasMessageContaining("401")
                .hasMessageContaining("Invalid API key");
    }

    @Test
    void aServerErrorIsAFailure() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms")).andRespond(withServerError());

        assertThatThrownBy(() -> sender.send("0547000000", "text", "event-4"))
                .isInstanceOf(SmsDeliveryException.class)
                .hasMessageContaining("500");
    }

    @Test
    void itIsConfiguredOnlyWithAKeyAndASender() {
        assertThat(sender.isConfigured()).isTrue();
        assertThat(new PulseemSmsSender(new PulseemProperties("https://pulseem.test", "", "ErezBank",
                Duration.ofSeconds(5)), RestClient.create()).isConfigured()).isFalse();
        assertThat(new PulseemSmsSender(new PulseemProperties("https://pulseem.test", "key", " ",
                Duration.ofSeconds(5)), RestClient.create()).isConfigured()).isFalse();
    }

    @Test
    void aSuccessfulRecipientResultIsASuccess() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"sendId\":\"x\",\"status\":\"Success\",\"error\":null,"
                        + "\"count\":1,\"success\":1,\"failure\":0,"
                        + "\"items\":[{\"toNumber\":\"0547000000\",\"reference\":\"event-5\",\"message\":\"SUCCESS\"}]}",
                        MediaType.APPLICATION_JSON));

        sender.send("0547000000", "text", "event-5");

        server.verify();
    }

    @Test
    void aBlockedOrInvalidNumberIsRefusedForGood() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"status\":\"Success\",\"count\":1,\"success\":0,\"failure\":1,"
                        + "\"items\":[{\"toNumber\":\"0547000000\",\"reference\":\"event-6\","
                        + "\"message\":\"INVALID_PHONE_NUMBER\"}]}", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("0547000000", "text", "event-6"))
                .isInstanceOf(SmsRejectedException.class)
                .hasMessageContaining("INVALID_PHONE_NUMBER");
    }

    @Test
    void aMissingBalanceCanBeRetried() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"status\":\"Success\",\"items\":[{\"toNumber\":\"0547000000\","
                        + "\"reference\":\"event-7\",\"message\":\"NOT_ENOUGH_BALANCE\"}]}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("0547000000", "text", "event-7"))
                .isInstanceOf(SmsDeliveryException.class)
                .isNotInstanceOf(SmsRejectedException.class)
                .hasMessageContaining("NOT_ENOUGH_BALANCE");
    }

    @Test
    void aSendFailedWithAnInvalidNumberIsRefusedForGood() {
        // The documented shape of a refused recipient
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"sendId\":\"xyzabc\",\"status\":\"Error\",\"error\":\"SEND_FAILED\","
                        + "\"count\":1,\"success\":0,\"failure\":1,\"items\":[{\"toNumber\":\"0561111111\","
                        + "\"reference\":\"event-8\",\"message\":\"INVALID_PHONE_NUMBER\"}]}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("0561111111", "text", "event-8"))
                .isInstanceOf(SmsRejectedException.class)
                .hasMessageContaining("INVALID_PHONE_NUMBER");
    }

    @Test
    void aSenderTheAccountMayNotUseIsAFailureWithPulseemsReason() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"sendId\":\"s\",\"status\":\"Error\",\"error\":\"English letter are not "
                        + "allowed in 'FromNumber' for this account\",\"count\":0,\"items\":[]}",
                        MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> sender.send("0547000000", "text", "event-9"))
                .isInstanceOf(SmsDeliveryException.class)
                .isNotInstanceOf(SmsRejectedException.class)
                .hasMessageContaining("FromNumber");
    }

    @Test
    void theDocumentedSuccessIsASuccess() {
        server.expect(requestTo("https://pulseem.test/api/v1/SmsApi/SendSms"))
                .andRespond(withSuccess("{\"sendId\":\"xyzabc\",\"status\":\"SUCCESS\",\"error\":null,\"count\":1,"
                        + "\"success\":1,\"failure\":0,\"items\":[{\"toNumber\":\"972525447467\","
                        + "\"reference\":\"event-10\",\"message\":\"SUCCESS\"}]}", MediaType.APPLICATION_JSON));

        sender.send("972525447467", "text", "event-10");

        server.verify();
    }
}
