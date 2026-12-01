package com.erez.loans.notifications.domain;

/**
 * The provider refused this recipient for good (a blocked, kosher or invalid number): retrying cannot help,
 * so the notification is recorded as failed and the event is not retried.
 */
public class SmsRejectedException extends SmsDeliveryException {

    public SmsRejectedException(String message) {
        super(message);
    }
}
