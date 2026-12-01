package com.erez.loans.bridge.leader;


public class AlwaysLeaderLock implements LeaderLock {

    @Override
    public boolean tryAcquire() {
        return true;
    }

    @Override
    public boolean isHeld() {
        return true;
    }

    @Override
    public void release() {

    }
}
