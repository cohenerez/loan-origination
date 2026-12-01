package com.erez.loans.bridge.leader;


public interface LeaderLock {


    boolean tryAcquire();


    boolean isHeld();

    void release();
}
