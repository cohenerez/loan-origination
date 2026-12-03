package com.erez.loans.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.erez.loans.notifications.messaging.LoanStatusEvent;
import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mail.MailSendException;
import jakarta.mail.Message;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import java.util.Properties;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:notifications;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.kafka.listener.auto-startup=false",
        "spring.kafka.admin.auto-create=false"
})
class NotificationServiceTest {

    @Autowired
    private NotificationService service;

    @Autowired
    private NotificationRepository repository;

    @MockitoBean
    private JavaMailSender mailSender;

    @MockitoBean
    private SmsSender smsSender;

    @BeforeEach
    void resetSenders() {
        reset(mailSender, smsSender);
        when(smsSender.isConfigured()).thenReturn(true);
    }

    private static LoanStatusEvent event(String newStatus, String email) {
        return event(newStatus, email, null);
    }

    private static LoanStatusEvent event(String newStatus, String email, String language) {
        return event(newStatus, email, language, null, null);
    }

    private static LoanStatusEvent event(String newStatus, String email, String language,
                                         String phone, String channel) {
        return new LoanStatusEvent(UUID.randomUUID().toString(), "a01di00001O3s0jAAB", "Scoring", newStatus,
                new BigDecimal("30000"), email, language, phone, channel, "2026-11-06T10:00:00Z", "cmVwbGF5");
    }


    private MimeMessage sentMessage() throws Exception {
        ArgumentCaptor<MimeMessagePreparator> preparator = ArgumentCaptor.forClass(MimeMessagePreparator.class);
        verify(mailSender).send(preparator.capture());
        MimeMessage message = new MimeMessage(Session.getInstance(new Properties()));
        preparator.getValue().prepare(message);
        message.saveChanges();
        return message;
    }

    @Test
    void sendsTheEmailAndRecordsIt() throws Exception {
        LoanStatusEvent event = event("Approved", "noam@example.com");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        MimeMessage mail = sentMessage();
        assertThat(mail.getRecipients(Message.RecipientType.TO)).extracting(Object::toString)
                .containsExactly("noam@example.com");
        assertThat(mail.getSubject()).isEqualTo("Your loan of $30,000 is approved");
        assertThat(mail.getHeader("Content-Language")).containsExactly("en");

        Notification saved = repository.findByEventUuid(event.eventUuid()).orElseThrow();
        assertThat(saved.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(saved.getAttempts()).isEqualTo(1);
        assertThat(saved.getSentAt()).isNotNull();
    }

    @Test
    void hebrewSpeakingApplicantsGetTheEmailInHebrew() throws Exception {
        LoanStatusEvent event = event("Approved", "yael@example.com", "he");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        MimeMessage mail = sentMessage();
        assertThat(mail.getSubject()).isEqualTo("ההלוואה שלך בסך $30,000 אושרה");
        assertThat(mail.getHeader("Content-Language")).containsExactly("he");
        assertThat(repository.findByEventUuid(event.eventUuid()).orElseThrow().getSubject())
                .isEqualTo("ההלוואה שלך בסך $30,000 אושרה");
    }

    @Test
    void aDuplicateEventIsNotEmailedTwice() {
        LoanStatusEvent event = event("Funded", "tamar@example.com");

        service.handle(event);
        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        verify(mailSender, times(1)).send(any(MimeMessagePreparator.class));
    }

    @Test
    void internalStatusesAreRecordedButNotSent() {
        LoanStatusEvent event = event("Scoring", "dana@example.com");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SKIPPED);

        verify(mailSender, never()).send(any(MimeMessagePreparator.class));
        assertThat(repository.findByEventUuid(event.eventUuid()).orElseThrow().getLastError())
                .contains("No customer email");
    }

    @Test
    void applicationsWithoutAnEmailAreSkipped() {
        LoanStatusEvent event = event("Approved", null);

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SKIPPED);

        verify(mailSender, never()).send(any(MimeMessagePreparator.class));
    }

    @Test
    void aFailedSendIsRecordedAndRetriedSuccessfully() {
        LoanStatusEvent event = event("Approved", "maya@example.com");
        doThrow(new MailSendException("SMTP down")).when(mailSender).send(any(MimeMessagePreparator.class));

        assertThatThrownBy(() -> service.handle(event)).isInstanceOf(NotificationDeliveryException.class);
        Notification failed = repository.findByEventUuid(event.eventUuid()).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(failed.getLastError()).contains("SMTP down");

        reset(mailSender);
        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);
        Notification sent = repository.findByEventUuid(event.eventUuid()).orElseThrow();
        assertThat(sent.getAttempts()).isEqualTo(2);
        assertThat(sent.getLastError()).isNull();
    }

    @Test
    void malformedEventsAreIgnored() {
        LoanStatusEvent noUuid = new LoanStatusEvent(null, "a01", null, "Approved", null, "x@example.com", null, null, null, null, null);

        assertThat(service.handle(noUuid)).isEqualTo(NotificationStatus.SKIPPED);
        verify(mailSender, never()).send(any(MimeMessagePreparator.class));
    }

    // ---------- SMS ----------

    @Test
    void withoutAChannelPreferenceOnlyEmailIsSent() {
        LoanStatusEvent event = event("Approved", "noam@example.com", null, "0547000000", null);

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        verify(mailSender).send(any(MimeMessagePreparator.class));
        verify(smsSender, never()).send(anyString(), anyString(), anyString());
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS)).isEmpty();
    }

    @Test
    void smsOnlyApplicantsGetATextAndNoEmail() {
        LoanStatusEvent event = event("Approved", "noam@example.com", null, "054-700 0000", "SMS");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        verify(mailSender, never()).send(any(MimeMessagePreparator.class));
        verify(smsSender).send("0547000000", "Erez Bank: congratulations! Your loan #S0JAAB for $30,000 is approved.",
                event.eventUuid());
        Notification sms = repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow();
        assertThat(sms.getStatus()).isEqualTo(NotificationStatus.SENT);
        assertThat(sms.getRecipient()).isEqualTo("0547000000");
        assertThat(repository.findByEventUuid(event.eventUuid())).isEmpty();
    }

    @Test
    void bothMeansAnEmailAndATextInTheApplicantsLanguage() {
        LoanStatusEvent event = event("Funded", "yael@example.com", "he", "+972 54-700-0000", "Both");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        verify(mailSender).send(any(MimeMessagePreparator.class));
        verify(smsSender).send(eq("0547000000"), eq("בנק ארז: כספי ההלוואה #S0JAAB ($30,000) הועברו לחשבונך."),
                eq(event.eventUuid()));
        assertThat(repository.findByEventUuid(event.eventUuid()).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.SENT);
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void bothChannelsAreSentAtTheSameTime() {
        LoanStatusEvent event = event("Approved", "noa@example.com", null, "0547000000", "Both");
        // Each sender waits until the other one has started. Run one after the other, the first
        // would time out; run in parallel, both meet at once.
        CountDownLatch bothStarted = new CountDownLatch(2);
        AtomicBoolean emailMetSms = new AtomicBoolean();
        AtomicBoolean smsMetEmail = new AtomicBoolean();
        doAnswer(invocation -> {
            bothStarted.countDown();
            emailMetSms.set(bothStarted.await(5, TimeUnit.SECONDS));
            return null;
        }).when(mailSender).send(any(MimeMessagePreparator.class));
        doAnswer(invocation -> {
            bothStarted.countDown();
            smsMetEmail.set(bothStarted.await(5, TimeUnit.SECONDS));
            return null;
        }).when(smsSender).send(anyString(), anyString(), anyString());

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        assertThat(emailMetSms).isTrue();
        assertThat(smsMetEmail).isTrue();
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.EMAIL).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.SENT);
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.SENT);
    }

    @Test
    void aDuplicateEventIsNotTextedTwice() {
        LoanStatusEvent event = event("Approved", null, null, "0547000000", "SMS");

        service.handle(event);
        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        verify(smsSender, times(1)).send(anyString(), anyString(), anyString());
    }

    @Test
    void aFailedTextIsRetriedWithoutEmailingAgain() {
        LoanStatusEvent event = event("Approved", "maya@example.com", null, "0547000000", "Both");
        doThrow(new SmsDeliveryException("Pulseem answered HTTP 503")).when(smsSender)
                .send(anyString(), anyString(), anyString());

        assertThatThrownBy(() -> service.handle(event)).isInstanceOf(NotificationDeliveryException.class)
                .hasMessageContaining("text");
        assertThat(repository.findByEventUuid(event.eventUuid()).orElseThrow().getStatus())
                .isEqualTo(NotificationStatus.SENT);
        Notification failed = repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow();
        assertThat(failed.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(failed.getLastError()).contains("503");

        reset(smsSender);
        when(smsSender.isConfigured()).thenReturn(true);
        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        verify(mailSender, times(1)).send(any(MimeMessagePreparator.class));
        verify(smsSender, times(1)).send(anyString(), anyString(), anyString());
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow().getAttempts())
                .isEqualTo(2);
    }

    @Test
    void noMobileNumberMeansNoText() {
        LoanStatusEvent event = event("Approved", null, null, "  ", "SMS");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SKIPPED);

        verify(smsSender, never()).send(anyString(), anyString(), anyString());
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow().getLastError())
                .contains("no mobile number");
    }

    @Test
    void withoutPulseemSettingsTextsAreSkippedNotFailed() {
        when(smsSender.isConfigured()).thenReturn(false);
        LoanStatusEvent event = event("Approved", null, null, "0547000000", "SMS");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SKIPPED);

        verify(smsSender, never()).send(anyString(), anyString(), anyString());
        assertThat(repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow().getLastError())
                .contains("not configured");
    }

    @Test
    void internalStatusesAreNotTexted() {
        LoanStatusEvent event = event("Scoring", null, null, "0547000000", "SMS");

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SKIPPED);

        verify(smsSender, never()).send(anyString(), anyString(), anyString());
    }

    @Test
    void aNumberRefusedForGoodIsRecordedWithoutRetry() {
        LoanStatusEvent event = event("Approved", "maya@example.com", null, "0547000000", "Both");
        doThrow(new SmsRejectedException("Pulseem refused SMS: KOSHER")).when(smsSender)
                .send(anyString(), anyString(), anyString());

        assertThat(service.handle(event)).isEqualTo(NotificationStatus.SENT);

        Notification sms = repository.findByEventUuidAndChannel(event.eventUuid(), Channel.SMS).orElseThrow();
        assertThat(sms.getStatus()).isEqualTo(NotificationStatus.FAILED);
        assertThat(sms.getLastError()).contains("KOSHER");
        verify(mailSender).send(any(MimeMessagePreparator.class));
    }
}
