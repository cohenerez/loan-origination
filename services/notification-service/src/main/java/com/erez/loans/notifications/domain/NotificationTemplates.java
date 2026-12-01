package com.erez.loans.notifications.domain;

import com.erez.loans.notifications.config.NotificationProperties;
import com.erez.loans.notifications.messaging.LoanStatusEvent;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.Locale;
import java.util.Optional;
import org.springframework.stereotype.Component;


@Component
public class NotificationTemplates {

    private final String bankName;
    private final String bankNameHebrew;

    public NotificationTemplates(NotificationProperties properties) {
        this.bankName = properties.bankName();
        this.bankNameHebrew = properties.bankNameHebrew();
    }

    public Optional<EmailMessage> forEvent(LoanStatusEvent event) {
        Language language = Language.fromCode(event.applicantLanguage());
        String amount = formatAmount(event.amount(), language);
        String reference = reference(event.loanId());
        return Optional.ofNullable(switch (event.newStatus() == null ? "" : event.newStatus()) {
            case "Submitted" -> submitted(event.oldStatus(), amount, reference, language);
            case "Pending_Approval" -> message(language,
                    "Your loan application " + reference + " is under review",
                    "Good news: your application for " + amount + " passed our initial credit assessment"
                            + " and is now with our approval team. We'll let you know as soon as a decision is made.",
                    "בקשת ההלוואה " + reference + " בבדיקה",
                    "חדשות טובות: בקשתך להלוואה בסך " + amount + " עברה את הבדיקה האשראית הראשונית"
                            + " ונמצאת כעת אצל צוות האישורים שלנו. נעדכן אותך ברגע שתתקבל החלטה.");
            case "Approved" -> message(language,
                    "Your loan of " + amount + " is approved",
                    "Congratulations! Your loan application " + reference + " for " + amount
                            + " has been approved. Your loan officer will contact you about the next steps.",
                    "ההלוואה שלך בסך " + amount + " אושרה",
                    "ברכות! בקשת ההלוואה שלך " + reference + " בסך " + amount
                            + " אושרה. נציג ההלוואות שלנו ייצור איתך קשר לגבי השלבים הבאים.");
            case "Rejected" -> message(language,
                    "An update on your loan application " + reference,
                    "Thank you for your application for " + amount + ". After careful review, we are unable"
                            + " to approve it at this time. Your loan officer can explain the decision and discuss"
                            + " other options with you.",
                    "עדכון לגבי בקשת ההלוואה " + reference,
                    "תודה על בקשתך להלוואה בסך " + amount + ". לאחר בדיקה מעמיקה, איננו יכולים לאשר אותה"
                            + " בשלב זה. נציג ההלוואות שלנו ישמח להסביר את ההחלטה ולבחון איתך אפשרויות נוספות.");
            case "Funded" -> message(language,
                    "Your loan of " + amount + " has been funded",
                    "The funds for your loan " + reference + " (" + amount + ") have been released to your"
                            + " account. Thank you for choosing " + bankName + ".",
                    "ההלוואה שלך בסך " + amount + " הועברה לחשבונך",
                    "כספי ההלוואה " + reference + " (" + amount + ") הועברו לחשבונך."
                            + " תודה שבחרת ב" + bankNameHebrew + ".");
            default -> null;
        });
    }


    private EmailMessage submitted(String oldStatus, String amount, String reference, Language language) {
        return switch (oldStatus == null ? "" : oldStatus) {
            case "", "Draft" -> message(language,
                    "We received your loan application " + reference,
                    "Thank you for applying for a loan of " + amount + ". We received your application and"
                            + " will assess it shortly. Your reference is " + reference + ".",
                    "קיבלנו את בקשת ההלוואה שלך " + reference,
                    "תודה על בקשתך להלוואה בסך " + amount + ". הבקשה התקבלה ותיבדק בקרוב."
                            + " מספר האסמכתא שלך הוא " + reference + ".");
            case "Pending_Approval" -> message(language,
                    "Your loan application " + reference + " needs a few changes",
                    "Your loan officer reviewed your application for " + amount + " and needs some updated"
                            + " details before it can continue. They will contact you shortly.",
                    "נדרשים כמה עדכונים בבקשת ההלוואה " + reference,
                    "נציג ההלוואות שלנו בדק את בקשתך להלוואה בסך " + amount + " וזקוק לכמה פרטים מעודכנים"
                            + " לפני שניתן יהיה להמשיך. ניצור איתך קשר בקרוב.");
            default -> null;
        };
    }


    public Optional<SmsMessage> smsForEvent(LoanStatusEvent event) {
        Language language = Language.fromCode(event.applicantLanguage());
        String amount = formatAmount(event.amount(), language);
        String reference = reference(event.loanId());
        String status = event.newStatus() == null ? "" : event.newStatus();
        String oldStatus = event.oldStatus() == null ? "" : event.oldStatus();
        return Optional.ofNullable(switch (status) {
            case "Submitted" -> switch (oldStatus) {
                case "", "Draft" -> sms(language,
                        "we received your loan application " + reference + " for " + amount + ". We'll update you soon.",
                        "קיבלנו את בקשת ההלוואה " + reference + " בסך " + amount + ". נעדכן בקרוב.");
                case "Pending_Approval" -> sms(language,
                        "your loan application " + reference + " needs a few changes. Your loan officer will contact you.",
                        "נדרשים כמה עדכונים בבקשה " + reference + ". נציג ההלוואות ייצור איתך קשר.");
                default -> null;
            };
            case "Pending_Approval" -> sms(language,
                    "your application " + reference + " passed the credit check and is with our approval team.",
                    "הבקשה " + reference + " עברה את בדיקת האשראי ונמצאת אצל צוות האישורים.");
            case "Approved" -> sms(language,
                    "congratulations! Your loan " + reference + " for " + amount + " is approved.",
                    "ברכות! ההלוואה " + reference + " בסך " + amount + " אושרה.");
            case "Rejected" -> sms(language,
                    "an update on your application " + reference + " was sent to your email. Your loan officer can explain it.",
                    "עדכון לגבי הבקשה " + reference + " נשלח לדוא\"ל שלך. נציג ההלוואות ישמח להסביר.");
            case "Funded" -> sms(language,
                    "the funds for loan " + reference + " (" + amount + ") were released to your account.",
                    "כספי ההלוואה " + reference + " (" + amount + ") הועברו לחשבונך.");
            default -> null;
        });
    }

    private SmsMessage sms(Language language, String text, String hebrewText) {
        return language == Language.HEBREW
                ? new SmsMessage(bankNameHebrew + ": " + hebrewText, Language.HEBREW)
                : new SmsMessage(bankName + ": " + text, Language.ENGLISH);
    }

    private EmailMessage message(Language language, String subject, String text,
                                 String hebrewSubject, String hebrewText) {
        return language == Language.HEBREW
                ? new EmailMessage(hebrewSubject, "שלום,\n\n" + hebrewText + "\n\nבברכה,\n" + bankNameHebrew + "\n",
                        Language.HEBREW)
                : new EmailMessage(subject, "Hello,\n\n" + text + "\n\nKind regards,\n" + bankName + "\n",
                        Language.ENGLISH);
    }

    static String formatAmount(BigDecimal amount) {
        return formatAmount(amount, Language.ENGLISH);
    }

    /** Loans are in US dollars, written $150,000 in both languages. */
    static String formatAmount(BigDecimal amount, Language language) {
        if (amount == null) {
            return language == Language.HEBREW ? "הסכום המבוקש" : "your requested amount";
        }
        NumberFormat format = NumberFormat.getCurrencyInstance(Locale.US);
        format.setMaximumFractionDigits(0);
        return format.format(amount);
    }

    static String reference(String loanId) {
        if (loanId == null || loanId.length() < 6) {
            return "#" + loanId;
        }
        return "#" + loanId.substring(loanId.length() - 6).toUpperCase(Locale.ROOT);
    }
}
