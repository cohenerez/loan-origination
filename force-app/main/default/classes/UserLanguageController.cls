/**
 * Lets a loan officer switch their own Salesforce language from the app (English or Hebrew).
 * The UI, labels, picklists and the Loan Assistant all follow the user's language.
 */
public with sharing class UserLanguageController {
  /** The languages the app is translated into: Salesforce language keys. */
  @TestVisible
  static final Set<String> SUPPORTED = new Set<String>{ 'en_US', 'iw' };

  /** Changes the running user's own language. The page must reload to show it. */
  @AuraEnabled
  public static String setMyLanguage(String languageKey) {
    if (!SUPPORTED.contains(languageKey) || !isEnabledInOrg(languageKey)) {
      throw auraError(
        LoanLabels.format(
          System.Label.Loan_Error_LanguageNotSupported,
          languageKey
        )
      );
    }
    if (UserInfo.getLanguage() != languageKey) {
      // Only ever the running user's own record
      update new User(
        Id = UserInfo.getUserId(),
        LanguageLocaleKey = languageKey
      );
    }
    return languageKey;
  }

  /**
   * A user can only be set to a language the org displays (Setup > Language Settings).
   * Translations alone are not enough.
   */
  @TestVisible
  static Boolean isEnabledInOrg(String languageKey) {
    for (
      Schema.PicklistEntry entry : User.LanguageLocaleKey.getDescribe()
        .getPicklistValues()
    ) {
      if (entry.getValue() == languageKey && entry.isActive()) {
        return true;
      }
    }
    return false;
  }

  private static AuraHandledException auraError(String message) {
    AuraHandledException e = new AuraHandledException(message);
    e.setMessage(message);
    return e;
  }
}
