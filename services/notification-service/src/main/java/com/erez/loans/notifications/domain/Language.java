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

    /** ISO 639-1 code, used for the email's Content-Language header and the HTML lang attribute. */
    public String code() {
        return code;
    }

    /** Text direction for the HTML part: "ltr" or "rtl". */
    public String direction() {
        return direction;
    }

    /**
     * The applicant's language as sent by Salesforce. "iw" is Salesforce's own code for Hebrew;
     * anything unknown or missing (events published before the field existed) falls back to English.
     */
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
