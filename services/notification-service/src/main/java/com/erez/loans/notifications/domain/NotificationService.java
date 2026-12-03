package com.erez.loans.notifications.domain;

import com.erez.loans.notifications.config.NotificationProperties;
import com.erez.loans.notifications.messaging.LoanStatusEvent;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.mail.MailException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.mail.javamail.MimeMessagePreparator;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;


@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository repository;
    private final NotificationTemplates templates;
    private final JavaMailSender mailSender;
    private final SmsSender smsSender;
    private final NotificationProperties properties;
    private final Clock clock;

    public NotificationService(NotificationRepository repository, NotificationTemplates templates,
                               JavaMailSender mailSender, SmsSender smsSender,
                               NotificationProperties properties, Clock clock) {
        this.repository = repository;
        this.templates = templates;
        this.mailSender = mailSender;
        this.smsSender = smsSender;
        this.properties = properties;
        this.clock = clock;
    }


    public NotificationStatus handle(LoanStatusEvent event) {
        if (!StringUtils.hasText(event.eventUuid()) || !StringUtils.hasText(event.loanId())) {
            log.warn("Ignoring event without eventUuid or loanId: {}", event);
            return NotificationStatus.SKIPPED;
        }

        Set<Channel> channels = Channel.fromPreference(event.notificationChannel());
          List<NotificationStatus> results = channels.size() == 1
                ? List.of(deliver(event, channels.iterator().next()))
                : deliverInParallel(event, channels);
        return results.contains(NotificationStatus.SENT) ? NotificationStatus.SENT : NotificationStatus.SKIPPED;
    }

    private NotificationStatus deliver(LoanStatusEvent event, Channel channel) {
        return channel == Channel.EMAIL ? email(event) : sms(event);
    }


    private List<NotificationStatus> deliverInParallel(LoanStatusEvent event, Set<Channel> channels) {
        List<Future<NotificationStatus>> futures;
        try (ExecutorService executor = Executors.newVirtualThreadPerTaskExecutor()) {
            futures = channels.stream()
                    .map(channel -> executor.submit(() -> deliver(event, channel)))
                    .toList();
        }

        List<NotificationStatus> results = new ArrayList<>();
        RuntimeException firstFailure = null;
        for (Future<NotificationStatus> future : futures) {
            switch (future.state()) {
                case SUCCESS -> results.add(future.resultNow());
                case FAILED -> {
                    if (firstFailure == null) {
                        firstFailure = asRuntime(future.exceptionNow());
                    }
                }
                default -> throw new IllegalStateException("Channel task ended as " + future.state());
            }
        }
        if (firstFailure != null) {
            throw firstFailure;
        }
        return results;
    }

    private static RuntimeException asRuntime(Throwable failure) {
        return failure instanceof RuntimeException runtime
                ? runtime
                : new NotificationDeliveryException("Delivery failed: " + failure.getMessage(), failure);
    }

    private NotificationStatus email(LoanStatusEvent event) {
        Notification notification = existingOrNew(event, Channel.EMAIL);
        if (notification.isDone()) {
            log.info("Email for event {} already handled ({}); skipping duplicate",
                    event.eventUuid(), notification.getStatus());
            return notification.getStatus();
        }

        Optional<EmailMessage> message = templates.forEvent(event);
        if (message.isEmpty()) {
            return skip(notification, "No customer email for status " + event.newStatus());
        }
        if (!StringUtils.hasText(event.applicantEmail())) {
            return skip(notification, "Application has no applicant email");
        }

        EmailMessage email = message.get();
        try {
            mailSender.send(mimeMessage(event.applicantEmail(), email));

            notification.sent(event.applicantEmail(), email.subject(), email.body(), Instant.now(clock));
            repository.save(notification);
            log.info("Emailed {} about loan {} ({})", event.applicantEmail(), event.loanId(), event.newStatus());
            return NotificationStatus.SENT;
        } catch (MailException e) {
            notification.failed(event.applicantEmail(), email.subject(), e.getMessage());
            repository.save(notification);
            throw new NotificationDeliveryException("Could not email " + event.applicantEmail(), e);
        }
    }

    private NotificationStatus sms(LoanStatusEvent event) {
        Notification notification = existingOrNew(event, Channel.SMS);
        if (notification.isDone()) {
            log.info("SMS for event {} already handled ({}); skipping duplicate",
                    event.eventUuid(), notification.getStatus());
            return notification.getStatus();
        }

        Optional<SmsMessage> message = templates.smsForEvent(event);
        if (message.isEmpty()) {
            return skip(notification, "No customer SMS for status " + event.newStatus());
        }
        String phone = PhoneNumbers.normalize(event.applicantPhone());
        if (phone == null) {
            return skip(notification, "Applicant has no mobile number");
        }
        if (!smsSender.isConfigured()) {
            return skip(notification, "SMS is not configured (no Pulseem API key or sender)");
        }

        SmsMessage sms = message.get();
        try {
            smsSender.send(phone, sms.text(), event.eventUuid());

            notification.sent(phone, null, sms.text(), Instant.now(clock));
            repository.save(notification);
            log.info("Texted {} about loan {} ({})", phone, event.loanId(), event.newStatus());
            return NotificationStatus.SENT;
        } catch (SmsRejectedException e) {
            // Final: a retry cannot help, so the event is not retried and the email is unaffected
            notification.failed(phone, null, e.getMessage());
            repository.save(notification);
            log.warn("SMS to {} about loan {} refused for good: {}", phone, event.loanId(), e.getMessage());
            return NotificationStatus.FAILED;
        } catch (SmsDeliveryException e) {
            notification.failed(phone, null, e.getMessage());
            repository.save(notification);
            throw new NotificationDeliveryException("Could not text " + phone, e);
        }
    }

    private Notification existingOrNew(LoanStatusEvent event, Channel channel) {
        return repository.findByEventUuidAndChannel(event.eventUuid(), channel)
                .orElseGet(() -> new Notification(event.eventUuid(), channel, event.loanId(),
                        event.newStatus() == null ? "unknown" : event.newStatus(), Instant.now(clock)));
    }

    private NotificationStatus skip(Notification notification, String reason) {
        notification.skipped(reason);
        repository.save(notification);
        return NotificationStatus.SKIPPED;
    }


    MimeMessagePreparator mimeMessage(String to, EmailMessage email) {
        return mimeMessage -> {
            MimeMessageHelper helper = new MimeMessageHelper(mimeMessage, true, "UTF-8");
            helper.setFrom(properties.fromAddress());
            helper.setTo(to);
            helper.setSubject(email.subject());
            helper.setText(email.body(), email.html());
            mimeMessage.setHeader("Content-Language", email.language().code());
        };
    }
}
