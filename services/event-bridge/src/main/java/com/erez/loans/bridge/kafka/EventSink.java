package com.erez.loans.bridge.kafka;


public interface EventSink {

    void publish(LoanStatusEvent event) throws Exception;
}
