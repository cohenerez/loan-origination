package com.erez.loans.notifications.domain;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Set;


public enum Channel {

    EMAIL,
    SMS;


    public static Set<Channel> fromPreference(String preference) {
        if (preference == null) {
            return EnumSet.of(EMAIL);
        }
        return switch (preference.trim().toLowerCase(Locale.ROOT)) {
            case "sms" -> EnumSet.of(SMS);
            case "both" -> EnumSet.of(EMAIL, SMS);
            default -> EnumSet.of(EMAIL);
        };
    }
}
