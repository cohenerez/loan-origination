/**
 * Test users with a fixed language, so tests that check English texts pass whatever language the
 * person running them uses (labels and picklist labels follow the running user's language).
 */
@IsTest
public class LoanTestUsers {
  /**
   * A copy of the running user's profile with English as its language and the Loan_Officer
   * permission set, which grants the field access that user-mode queries and DML need.
   */
  public static User english() {
    String unique = String.valueOf(Crypto.getRandomInteger()).replace('-', '');
    User user = new User(
      ProfileId = UserInfo.getProfileId(),
      Username = 'english.' +
        unique +
        '.' +
        UserInfo.getOrganizationId() +
        '@test.example.com',
      LastName = 'English',
      Email = 'english.user@test.example.com',
      Alias = 'eng' + unique.left(5),
      TimeZoneSidKey = 'Asia/Jerusalem',
      LocaleSidKey = 'en_US',
      EmailEncodingKey = 'UTF-8',
      LanguageLocaleKey = 'en_US'
    );
    insert user;
    insert new PermissionSetAssignment(
      AssigneeId = user.Id,
      PermissionSetId = [
        SELECT Id
        FROM PermissionSet
        WHERE Name = 'Loan_Officer'
        LIMIT 1
      ]
      .Id
    );
    return user;
  }
}
