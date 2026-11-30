@IsTest
private class LoanLabelsTest {
  @IsTest
  static void formatFillsEveryPlaceholderAndKeepsApostrophes() {
    System.runAs(LoanTestUsers.english()) {
      Assert.areEqual(
        'Loan LA-1 can\'t move from Draft.',
        LoanLabels.format(
          'Loan {0} can\'t move from {1}.',
          new List<Object>{ 'LA-1', 'Draft' }
        )
      );
      Assert.areEqual('Score 750', LoanLabels.format('Score {0}', 750));
      Assert.areEqual(
        'x  y',
        LoanLabels.format('x {0} y', new List<Object>{ null })
      );
    }
  }

  @IsTest
  static void picklistValuesUseTheirLabels() {
    System.runAs(LoanTestUsers.english()) {
      // The test user's language is English, so these are the English master labels
      Assert.areEqual(
        'Pending Approval',
        LoanLabels.status('Pending_Approval')
      );
      Assert.areEqual(
        'Branch Manager',
        LoanLabels.approvalLevel('Branch_Manager')
      );
      Assert.areEqual('Personal', LoanLabels.purpose('Personal'));
      Assert.areEqual('Timeout', LoanLabels.checkStatus('Timeout'));
    }
  }

  @IsTest
  static void unknownAndMissingValuesFallBack() {
    System.runAs(LoanTestUsers.english()) {
      Assert.areEqual('Some New Value', LoanLabels.status('Some_New Value'));
      Assert.isNull(LoanLabels.status(null));
    }
  }

  @IsTest
  static void labelsResolve() {
    System.runAs(LoanTestUsers.english()) {
      Assert.areEqual('Submit application', System.Label.Loan_Action_Submit);
    }
  }
}
