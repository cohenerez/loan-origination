package com.erez.loans.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.reset;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import com.erez.loans.notifications.messaging.LoanStatusEvent;
import java.math.BigDecimal;
import java.util.UUID;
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

    @BeforeEach
    void resetMail() {
        reset(mailSender);
    }

    private static LoanStatusEvent event(String newStatus, String email) {
        return event(newStatus, email, null);
    }

    private static LoanStatusEvent event(String newStatus, String email, String language) {
        return new LoanStatusEvent(UUID.randomUUID().toString(), "a01di00001O3s0jAAB", "Scoring", newStatus,
                new BigDecimal("30000"), email, language, "2026-11-06T10:00:00Z", "cmVwbGF5");
    }

    /** Runs the preparator the service handed to the mail sender, as the real sender would. */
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
        LoanStatusEvent noUuid = new LoanStatusEvent(null, "a01", null, "Approved", null, "x@example.com", null, null, null);

        assertThat(service.handle(noUuid)).isEqualTo(NotificationStatus.SKIPPED);
        verify(mailSender, never()).send(any(MimeMessagePreparator.class));
    }
}