package com.erez.loans.notifications.domain;


public class SmsRejectedException extends SmsDeliveryException {

    public SmsRejectedException(String message) {
        super(message);
    }
}
