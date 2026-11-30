@IsTest
private class UserLanguageControllerTest {
  private static String languageOf(Id userId) {
    return [SELECT LanguageLocaleKey FROM User WHERE Id = :userId]
    .LanguageLocaleKey;
  }

  @IsTest
  static void switchesTheRunningUsersLanguageBothWays() {
    User officer = LoanTestUsers.english();
    System.runAs(officer) {
      Assert.areEqual('iw', UserLanguageController.setMyLanguage('iw'));
      Assert.areEqual('iw', languageOf(officer.Id));

      UserLanguageController.setMyLanguage('en_US');
      Assert.areEqual('en_US', languageOf(officer.Id));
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
