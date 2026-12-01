package com.erez.loans.bridge.kafka;

import java.math.BigDecimal;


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
