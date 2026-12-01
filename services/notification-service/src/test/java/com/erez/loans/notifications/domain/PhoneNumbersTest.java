package com.erez.loans.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class PhoneNumbersTest {

    @Test
    void localNumbersKeepOnlyTheirDigits() {
        assertThat(PhoneNumbers.normalize("054-792 7400")).isEqualTo("0547927400");
        assertThat(PhoneNumbers.normalize("(054) 7927400")).isEqualTo("0547927400");
    }

    @Test
    void israeliInternationalNumbersBecomeLocal() {
        assertThat(PhoneNumbers.normalize("+972 54-792-7400")).isEqualTo("0547927400");
        assertThat(PhoneNumbers.normalize("972547927400")).isEqualTo("0547927400");
        assertThat(PhoneNumbers.normalize("+972 054 792 7400")).isEqualTo("0547927400");
    }

    @Test
    void otherInternationalNumbersKeepTheirPlus() {
        assertThat(PhoneNumbers.normalize("+1 (415) 555-1212")).isEqualTo("+14155551212");
    }

    @Test
    void missingOrTooShortNumbersAreNone() {
        assertThat(PhoneNumbers.normalize(null)).isNull();
        assertThat(PhoneNumbers.normalize("  ")).isNull();
        assertThat(PhoneNumbers.normalize("12345")).isNull();
    }
}
