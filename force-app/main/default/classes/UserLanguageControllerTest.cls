@IsTest
private class UserLanguageControllerTest {
  private static String languageOf(Id userId) {
    return [SELECT LanguageLocaleKey FROM User WHERE Id = :userId]
    .LanguageLocaleKey;
  }

  @IsTest
  static void switchesTheRunningUsersLanguageBothWays() {
    // Needs Hebrew under Setup > Language Settings; without it the next test covers the refusal
    if (!UserLanguageController.isEnabledInOrg('iw')) {
      return;
    }
    User officer = LoanTestUsers.english();
    System.runAs(officer) {
      Assert.areEqual('iw', UserLanguageController.setMyLanguage('iw'));
      Assert.areEqual('iw', languageOf(officer.Id));

      UserLanguageController.setMyLanguage('en_US');
      Assert.areEqual('en_US', languageOf(officer.Id));
    }
  }

  @IsTest
  static void englishIsAlwaysAvailable() {
    Assert.isTrue(UserLanguageController.isEnabledInOrg('en_US'));
  }

  @IsTest
  static void hebrewIsRefusedClearlyWhenTheOrgDoesNotDisplayIt() {
    if (UserLanguageController.isEnabledInOrg('iw')) {
      return;
    }
    User officer = LoanTestUsers.english();
    System.runAs(officer) {
      try {
        UserLanguageController.setMyLanguage('iw');
        Assert.fail(
          'Hebrew should be refused while the org does not display it'
        );
      } catch (AuraHandledException e) {
        Assert.isTrue(e.getMessage().contains('iw'), e.getMessage());
      }
    }
  }

  @IsTest
  static void rejectsLanguagesTheAppIsNotTranslatedInto() {
    User officer = LoanTestUsers.english();
    System.runAs(officer) {
      try {
        UserLanguageController.setMyLanguage('fr');
        Assert.fail('French should be rejected');
      } catch (AuraHandledException e) {
        Assert.isTrue(e.getMessage().contains('fr'), e.getMessage());
      }
      Assert.areEqual('en_US', languageOf(officer.Id));
    }
  }
}
