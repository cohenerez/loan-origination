package com.erez.loans.notifications.messaging;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import java.math.BigDecimal;



@JsonIgnoreProperties(ignoreUnknown = true)
public record LoanStatusEvent(
        String eventUuid,
        String loanId,
        String oldStatus,
        String newStatus,
        BigDecimal amount,
        String applicantEmail,
        String applicantLanguage,
        String applicantPhone,
        String notificationChannel,
        String occurredAt,
        String replayId) {
}
