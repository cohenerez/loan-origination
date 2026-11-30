public with sharing class LoanDiagnosticsAction {
  /** How long an application may wait at each human step before it counts as stuck. */
  @TestVisible
  static final Integer SCORING_MINUTES = 10;
  @TestVisible
  static final Integer SUBMITTED_HOURS = 24;
  @TestVisible
  static final Integer APPROVAL_HOURS = 48;
  @TestVisible
  static final Integer FUNDING_HOURS = 72;

  public class Request {
    @InvocableVariable(
      label='Loan application'
      description='The loan application number, for example LA-000012, or its record Id.'
      required=true
    )
    public String loanReference;
  }

  public class Result {
    @InvocableVariable(
      label='Found'
      description='False when no loan application matches the reference.'
    )
    public Boolean found = false;
    @InvocableVariable(label='Loan number')
    public String loanName;
    @InvocableVariable(label='Status')
    public String status;
    @InvocableVariable(
      label='Stuck'
      description='True when the application is not moving and someone must act.'
    )
    public Boolean stuck = false;
    @InvocableVariable(
      label='Summary'
      description='One-sentence diagnosis to lead the answer with.'
    )
    public String summary;
    @InvocableVariable(
      label='Blockers'
      description='What keeps the application from moving on, one per line.'
    )
    public String blockers;
    @InvocableVariable(label='Next step' description='Who should do what next.')
    public String nextStep;
    @InvocableVariable(
      label='Last updated'
      description='When the application last changed.'
    )
    public Datetime lastUpdated;
  }

  @InvocableMethod(
    label='Diagnose Loan Application'
    description='Explains the current status of a loan application, why it may be stuck or delayed, and the next step. Use it when a user asks why an application is stuck, slow, not moving, or what is happening with it.'
    category='Loan Origination'
  )
  public static List<Result> diagnose(List<Request> requests) {
    List<Result> results = new List<Result>();
    CreditScoringHealthCheck.Status health;
    for (Request request : requests) {
      Loan_Application__c loan = find(request.loanReference);
      if (loan == null) {
        Result notFound = new Result();
        notFound.summary = LoanLabels.format(
          System.Label.Loan_Diag_NotFound,
          request.loanReference
        );
        results.add(notFound);
        continue;
      }

      if (health == null && needsHealthCheck(loan)) {
        health = CreditScoringHealthCheck.check();
      }
      results.add(diagnose(loan, Datetime.now(), health));
    }
    return results;
  }

  private static Loan_Application__c find(String reference) {
    if (String.isBlank(reference)) {
      return null;
    }
    String value = reference.trim();
    Id loanId = toId(value);
    List<Loan_Application__c> loans = loanId != null
      ? query(loanId, null)
      : query(null, value.toUpperCase());
    return loans.isEmpty() ? null : loans[0];
  }

  @TestVisible
  static Id toId(String value) {
    if ((value.length() != 15 && value.length() != 18) || value.contains('-')) {
      return null;
    }
    try {
      return Id.valueOf(value);
    } catch (StringException notAnId) {
      return null;
    }
  }

  private static List<Loan_Application__c> query(Id loanId, String name) {
    return [
      SELECT
        Id,
        Name,
        Status__c,
        Amount__c,
        Monthly_Income__c,
        Applicant__c,
        Applicant__r.Email,
        Approval_Level__c,
        Credit_Score__c,
        Decision_Reason__c,
        Submitted_Date__c,
        Total_Documents__c,
        Verified_Documents__c,
        LastModifiedDate,
        (
          SELECT Status__c, Error_Message__c, CreatedDate
          FROM Credit_Checks__r
          ORDER BY CreatedDate DESC
          LIMIT 1
        )
      FROM Loan_Application__c
      WHERE Id = :loanId OR Name = :name
      WITH USER_MODE
      LIMIT 1
    ];
  }

  @TestVisible
  static Boolean needsHealthCheck(Loan_Application__c loan) {
    return loan.Status__c == LoanStatusMachine.SCORING || lastCheckFailed(loan);
  }

  @TestVisible
  static Result diagnose(
    Loan_Application__c loan,
    Datetime now,
    CreditScoringHealthCheck.Status health
  ) {
    Result result = new Result();
    result.found = true;
    result.loanName = loan.Name;
    result.status = loan.Status__c;
    result.lastUpdated = loan.LastModifiedDate;

    List<String> blockers = new List<String>();
    Integer minutesSince = minutesBetween(loan.LastModifiedDate, now);
    String waited = describeDuration(minutesSince);

    switch on loan.Status__c {
      when 'Draft' {
        blockers.addAll(missingDetails(loan));
        result.summary = blockers.isEmpty()
          ? System.Label.Loan_Diag_DraftReady
          : System.Label.Loan_Diag_DraftMissing;
        result.nextStep = blockers.isEmpty()
          ? System.Label.Loan_Diag_NextSubmit
          : System.Label.Loan_Diag_NextCompleteAndSubmit;
      }
      when 'Submitted' {
        blockers.addAll(missingDetails(loan));
        if (lastCheckFailed(loan)) {
          Credit_Check__c check = loan.Credit_Checks__r[0];
          result.stuck = true;
          result.summary = LoanLabels.format(
            System.Label.Loan_Diag_ScoringFailed,
            describeDuration(minutesBetween(check.CreatedDate, now))
          );
          blockers.add(
            LoanLabels.format(
              System.Label.Loan_Diag_LastAttempt,
              LoanLabels.checkStatus(check.Status__c) +
              (String.isBlank(check.Error_Message__c)
                ? ''
                : ' (' + check.Error_Message__c + ')')
            )
          );
          blockers.add(explainFailure(check, health));
          result.nextStep = System.Label.Loan_Diag_NextFixAndRetry;
        } else {
          result.stuck = minutesSince >= SUBMITTED_HOURS * 60;
          result.summary = LoanLabels.format(
            System.Label.Loan_Diag_WaitingForScoring,
            waited
          );
          result.nextStep = System.Label.Loan_Diag_NextRunScoring;
        }
      }
      when 'Scoring' {
        if (minutesSince < SCORING_MINUTES) {
          result.summary = System.Label.Loan_Diag_ScoringRunning;
          result.nextStep = System.Label.Loan_Diag_NextCheckAgain;
        } else {
          result.stuck = true;
          result.summary = LoanLabels.format(
            System.Label.Loan_Diag_ScoringNoResult,
            waited
          );
          blockers.add(System.Label.Loan_Diag_JobDidNotFinish);
          if (health != null && health.up != true) {
            blockers.add(serviceDown(health));
          }
          result.nextStep = System.Label.Loan_Diag_NextAdminCheckJob;
        }
      }
      when 'Pending_Approval' {
        String approver = approverLabel(loan.Approval_Level__c);
        result.stuck = minutesSince >= APPROVAL_HOURS * 60;
        result.summary = LoanLabels.format(
          System.Label.Loan_Diag_WaitingForApprover,
          new List<Object>{ loan.Credit_Score__c, approver, waited }
        );
        blockers.add(
          LoanLabels.format(System.Label.Loan_Diag_NeedsDecision, approver)
        );
        Integer unverified = unverifiedDocuments(loan);
        if (unverified > 0) {
          blockers.add(
            LoanLabels.format(
              System.Label.Loan_Diag_UnverifiedDocs,
              new List<Object>{ unverified, loan.Total_Documents__c.intValue() }
            )
          );
        }
        result.nextStep = LoanLabels.format(
          System.Label.Loan_Diag_NextApprover,
          approver
        );
      }
      when 'Approved' {
        result.stuck = minutesSince >= FUNDING_HOURS * 60;
        result.summary = LoanLabels.format(
          System.Label.Loan_Diag_WaitingForFunding,
          waited
        );
        result.nextStep = System.Label.Loan_Diag_NextFund;
      }
      when 'Funded' {
        result.summary = System.Label.Loan_Diag_Funded;
        result.nextStep = System.Label.Loan_Diag_NoAction;
      }
      when 'Rejected' {
        result.summary = String.isBlank(loan.Decision_Reason__c)
          ? System.Label.Loan_Diag_Rejected
          : LoanLabels.format(
              System.Label.Loan_Diag_RejectedWithReason,
              loan.Decision_Reason__c
            );
        result.nextStep = System.Label.Loan_Diag_NextNewApplication;
      }
      when else {
        result.summary = LoanLabels.format(
          System.Label.Loan_Diag_UnknownStatus,
          loan.Status__c
        );
        result.nextStep = System.Label.Loan_Diag_NextAdminCheckRecord;
      }
    }

    result.blockers = String.join(blockers, '\n');
    return result;
  }

  private static List<String> missingDetails(Loan_Application__c loan) {
    List<String> missing = new List<String>();
    if (loan.Amount__c == null) {
      missing.add(System.Label.Loan_Diag_MissingAmount);
    }
    if (loan.Monthly_Income__c == null) {
      missing.add(System.Label.Loan_Diag_MissingIncome);
    }
    if (loan.Applicant__c == null) {
      missing.add(System.Label.Loan_Diag_NoApplicant);
    } else if (
      loan.Applicant__r == null || String.isBlank(loan.Applicant__r.Email)
    ) {
      missing.add(System.Label.Loan_Diag_NoApplicantEmail);
    }
    return missing;
  }

  private static Boolean lastCheckFailed(Loan_Application__c loan) {
    List<Credit_Check__c> checks = loan.Credit_Checks__r;
    return checks != null &&
      !checks.isEmpty() &&
      checks[0].Status__c != 'Success';
  }

  @TestVisible
  static String explainFailure(
    Credit_Check__c check,
    CreditScoringHealthCheck.Status health
  ) {
    String error = check.Error_Message__c == null ? '' : check.Error_Message__c;
    if (error.contains('401') || error.contains('403')) {
      return System.Label.Loan_Diag_ApiKeyRejected;
    }
    if (health != null && health.up != true) {
      return serviceDown(health);
    }
    if (check.Status__c == 'Timeout') {
      return System.Label.Loan_Diag_TimeoutNowUp;
    }
    if (health != null && health.up == true) {
      return System.Label.Loan_Diag_TemporaryFailure;
    }
    return System.Label.Loan_Diag_ServiceError;
  }

  private static String serviceDown(CreditScoringHealthCheck.Status health) {
    return String.isBlank(health.errorMessage)
      ? System.Label.Loan_Diag_ServiceDown
      : LoanLabels.format(
          System.Label.Loan_Diag_ServiceDownWithError,
          health.errorMessage
        );
  }

  private static String approverLabel(String approvalLevel) {
    if (approvalLevel == 'Credit_Committee') {
      return System.Label.Loan_Approver_CreditCommittee;
    }
    if (approvalLevel == 'Branch_Manager') {
      return System.Label.Loan_Approver_BranchManager;
    }
    return System.Label.Loan_Approver_Generic;
  }

  private static Integer unverifiedDocuments(Loan_Application__c loan) {
    Decimal total = loan.Total_Documents__c == null
      ? 0
      : loan.Total_Documents__c;
    Decimal verified = loan.Verified_Documents__c == null
      ? 0
      : loan.Verified_Documents__c;
    return Math.max(0, (total - verified).intValue());
  }

  private static Integer minutesBetween(Datetime fromTime, Datetime toTime) {
    if (fromTime == null || toTime == null) {
      return 0;
    }
    return ((toTime.getTime() - fromTime.getTime()) / 60000).intValue();
  }

  @TestVisible
  static String describeDuration(Integer minutes) {
    if (minutes < 2) {
      return System.Label.Loan_Duration_Minute;
    }
    if (minutes < 120) {
      return LoanLabels.format(System.Label.Loan_Duration_Minutes, minutes);
    }
    Integer hours = minutes / 60;
    if (hours < 48) {
      return LoanLabels.format(System.Label.Loan_Duration_Hours, hours);
    }
    return LoanLabels.format(System.Label.Loan_Duration_Days, hours / 24);
  }
}
