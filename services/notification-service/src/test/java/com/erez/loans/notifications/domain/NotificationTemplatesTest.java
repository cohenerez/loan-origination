
package com.erez.loans.notifications.domain;

import static org.assertj.core.api.Assertions.assertThat;

import com.erez.loans.notifications.config.NotificationProperties;
import com.erez.loans.notifications.messaging.LoanStatusEvent;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class NotificationTemplatesTest {

    private final NotificationTemplates templates =
            new NotificationTemplates(new NotificationProperties("loan-events", "loans@bank.example", "Erez Bank", "בנק ארז"));

    private static LoanStatusEvent event(String newStatus) {
        return event("Draft", newStatus);
    }

    private static LoanStatusEvent event(String oldStatus, String newStatus) {
        return event(oldStatus, newStatus, null);
    }

    private static LoanStatusEvent event(String oldStatus, String newStatus, String language) {
        return new LoanStatusEvent("u-1", "a01di00001O3s0jAAB", oldStatus, newStatus,
                new BigDecimal("150000"), "dana@example.com", language, "0547000000", "Both", null, null);
    }

    @Test
    void approvedEmailMentionsTheAmount() {
        EmailMessage message = templates.forEvent(event("Approved")).orElseThrow();

        assertThat(message.subject()).isEqualTo("Your loan of $150,000 is approved");
        assertThat(message.body()).contains("Congratulations").contains("#S0JAAB").endsWith("Erez Bank\n");
    }

    @Test
    void everyCustomerFacingStatusHasATemplate() {
        for (String status : new String[] {"Submitted", "Pending_Approval", "Approved", "Rejected", "Funded"}) {
            assertThat(templates.forEvent(event(status))).as(status).isPresent();
        }
    }

    @Test
    void internalStatusesSendNothing() {
        assertThat(templates.forEvent(event("Draft"))).isEmpty();
        assertThat(templates.forEvent(event("Scoring"))).isEmpty();
        assertThat(templates.forEvent(event(null))).isEmpty();
    }

    @Test
    void submittingFromDraftConfirmsReceipt() {
        EmailMessage message = templates.forEvent(event("Draft", "Submitted")).orElseThrow();

        assertThat(message.subject()).isEqualTo("We received your loan application #S0JAAB");
    }

    @Test
    void scoringRetryDoesNotRepeatTheReceiptEmail() {
        assertThat(templates.forEvent(event("Scoring", "Submitted"))).isEmpty();
    }

    @Test
    void returnForChangesAsksForUpdatedDetails() {
        EmailMessage message = templates.forEvent(event("Pending_Approval", "Submitted")).orElseThrow();

        assertThat(message.subject()).isEqualTo("Your loan application #S0JAAB needs a few changes");
        assertThat(message.body()).contains("loan officer").doesNotContain("score");
    }

    @Test
    void rejectionDoesNotRevealInternalDetails() {
        String body = templates.forEvent(event("Rejected")).orElseThrow().body().toLowerCase();

        assertThat(body).doesNotContain("score").doesNotContain("tier").contains("loan officer");
    }

    @Test
    void hebrewApplicantsGetHebrewEmails() {
        EmailMessage message = templates.forEvent(event("Pending_Approval", "Approved", "he")).orElseThrow();

        assertThat(message.language()).isEqualTo(Language.HEBREW);
        assertThat(message.subject()).isEqualTo("ההלוואה שלך בסך $150,000 אושרה");
        assertThat(message.body()).startsWith("שלום,").contains("#S0JAAB").endsWith("בברכה,\nבנק ארז\n");
    }

    @Test
    void everyCustomerFacingStatusHasAHebrewTemplate() {
        for (String status : new String[] {"Submitted", "Pending_Approval", "Approved", "Rejected", "Funded"}) {
            EmailMessage message = templates.forEvent(event("Draft", status, "he")).orElseThrow();
            assertThat(message.language()).as(status).isEqualTo(Language.HEBREW);
            assertThat(message.subject() + message.body()).as(status)
                    .doesNotContainIgnoringCase("loan").doesNotContain("Hello").doesNotContain("Erez Bank");
        }
    }

    @Test
    void theSubmittedRulesHoldInHebrewToo() {
        assertThat(templates.forEvent(event("Draft", "Submitted", "he")).orElseThrow().subject())
                .isEqualTo("קיבלנו את בקשת ההלוואה שלך #S0JAAB");
        assertThat(templates.forEvent(event("Pending_Approval", "Submitted", "he")).orElseThrow().subject())
                .startsWith("נדרשים כמה עדכונים");
        assertThat(templates.forEvent(event("Scoring", "Submitted", "he"))).isEmpty();
    }

    @Test
    void missingOrUnknownLanguagesFallBackToEnglish() {
        assertThat(templates.forEvent(event("Draft", "Approved", null)).orElseThrow().language())
                .isEqualTo(Language.ENGLISH);
        assertThat(templates.forEvent(event("Draft", "Approved", "fr")).orElseThrow().language())
                .isEqualTo(Language.ENGLISH);
        assertThat(Language.fromCode("iw")).isEqualTo(Language.HEBREW);
    }

    @Test
    void theHtmlPartReadsRightToLeftForHebrew() {
        String html = templates.forEvent(event("Draft", "Approved", "he")).orElseThrow().html();

        assertThat(html).contains("<html lang=\"he\" dir=\"rtl\">").contains("text-align:right")
                .contains("<p>שלום,</p>").contains("בברכה,<br>בנק ארז");
    }

    @Test
    void theHtmlPartEscapesTheText() {
        String html = new EmailMessage("s", "Tom & <Jerry>").html();

        assertThat(html).contains("dir=\"ltr\"").contains("<p>Tom &amp; &lt;Jerry&gt;</p>");
    }

    @Test
    void referenceIsTheEndOfTheRecordId() {
        assertThat(NotificationTemplates.reference("a01di00001O3s0jAAB")).isEqualTo("#S0JAAB");
        assertThat(NotificationTemplates.formatAmount(null)).isEqualTo("your requested amount");
    }

    @Test
    void smsStartsWithTheBankAndCarriesTheReference() {
        SmsMessage sms = templates.smsForEvent(event("Pending_Approval", "Approved")).orElseThrow();

        assertThat(sms.language()).isEqualTo(Language.ENGLISH);
        assertThat(sms.text()).isEqualTo("Erez Bank: congratulations! Your loan #S0JAAB for $150,000 is approved.");
    }

    @Test
    void hebrewApplicantsGetHebrewSms() {
        SmsMessage sms = templates.smsForEvent(event("Approved", "Funded", "he")).orElseThrow();

        assertThat(sms.language()).isEqualTo(Language.HEBREW);
        assertThat(sms.text()).isEqualTo("בנק ארז: כספי ההלוואה #S0JAAB ($150,000) הועברו לחשבונך.");
    }

    @Test
    void everyCustomerFacingStatusHasAnSmsInBothLanguages() {
        for (String status : new String[] {"Submitted", "Pending_Approval", "Approved", "Rejected", "Funded"}) {
            for (String language : new String[] {"en", "he"}) {
                SmsMessage sms = templates.smsForEvent(event("Draft", status, language)).orElseThrow();
                assertThat(sms.text()).as(status + "/" + language).contains("#S0JAAB")
                        .startsWith("he".equals(language) ? "בנק ארז: " : "Erez Bank: ");
                // Long messages are split and billed per part; keep each one to at most two parts
                assertThat(sms.text().length()).as(status + "/" + language).isLessThanOrEqualTo(134);
            }
        }
    }

    @Test
    void smsFollowsTheSameSubmittedRulesAsEmail() {
        assertThat(templates.smsForEvent(event("Draft", "Submitted")).orElseThrow().text())
                .contains("we received your loan application");
        assertThat(templates.smsForEvent(event("Pending_Approval", "Submitted")).orElseThrow().text())
                .contains("needs a few changes");
        assertThat(templates.smsForEvent(event("Scoring", "Submitted"))).isEmpty();
        assertThat(templates.smsForEvent(event("Submitted", "Scoring"))).isEmpty();
    }
}
