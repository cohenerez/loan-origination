package com.erez.loans.notifications.domain;

import java.util.Locale;


public enum Language {

    ENGLISH("en", "ltr"),
    HEBREW("he", "rtl");

    private final String code;
    private final String direction;

    Language(String code, String direction) {
        this.code = code;
        this.direction = direction;
    }


    public String code() {
        return code;
    }


    public String direction() {
        return direction;
    }


    public static Language fromCode(String code) {
        if (code == null) {
            return ENGLISH;
        }
        return switch (code.trim().toLowerCase(Locale.ROOT)) {
            case "he", "iw" -> HEBREW;
            default -> ENGLISH;
        };
    }
}
