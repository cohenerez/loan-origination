package com.erez.loans.notifications.domain;


final class PhoneNumbers {

    private PhoneNumbers() {
    }


    static String normalize(String phone) {
        if (phone == null) {
            return null;
        }
        String trimmed = phone.trim();
        String digits = trimmed.replaceAll("\\D", "");
        if (digits.length() < 9) {
            return null;
        }
        if (digits.startsWith("972") && digits.length() >= 11) {
            // People also write +972 054..., with the local 0 kept
            String national = digits.substring(3);
            return national.startsWith("0") ? national : "0" + national;
        }
        return trimmed.startsWith("+") ? "+" + digits : digits;
    }
}
