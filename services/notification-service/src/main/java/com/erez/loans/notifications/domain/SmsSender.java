package com.erez.loans.notifications.domain;


public interface SmsSender {


    boolean isConfigured();


    void send(String phoneNumber, String text, String reference);
}
