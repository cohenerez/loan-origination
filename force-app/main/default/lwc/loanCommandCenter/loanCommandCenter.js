import { LightningElement, api, wire } from "lwc";
import { refreshApex } from "@salesforce/apex";
import { ShowToastEvent } from "lightning/platformShowToastEvent";
import { notifyRecordUpdateAvailable } from "lightning/uiRecordApi";
import getLoanView from "@salesforce/apex/LoanApplicationController.getLoanView";
import changeStatus from "@salesforce/apex/LoanApplicationController.changeStatus";
import checkHealth from "@salesforce/apex/CreditScoringHealthCheck.check";
import { format } from "c/loanI18n";
import LOAN_LOANAPPLICATION from "@salesforce/label/c.Loan_LoanApplication";
import LOAN_REQUESTEDAMOUNT from "@salesforce/label/c.Loan_RequestedAmount";
import LOAN_TERM from "@salesforce/label/c.Loan_Term";
import LOAN_PURPOSE from "@salesforce/label/c.Loan_Purpose";
import LOAN_SCORINGBANNERTITLE from "@salesforce/label/c.Loan_ScoringBannerTitle";
import LOAN_SCORINGBANNERTEXT from "@salesforce/label/c.Loan_ScoringBannerText";
import LOAN_CREDITASSESSMENT from "@salesforce/label/c.Loan_CreditAssessment";
import LOAN_APPROVALLEVEL from "@salesforce/label/c.Loan_ApprovalLevel";
import LOAN_DECISION from "@salesforce/label/c.Loan_Decision";
import LOAN_LOANPROFILE from "@salesforce/label/c.Loan_LoanProfile";
import LOAN_MONTHLYINCOME from "@salesforce/label/c.Loan_MonthlyIncome";
import LOAN_LOANTOINCOME from "@salesforce/label/c.Loan_LoanToIncome";
import LOAN_SUBMITTED from "@salesforce/label/c.Loan_Submitted";
import LOAN_NOTYET from "@salesforce/label/c.Loan_NotYet";
import LOAN_DECIDED from "@salesforce/label/c.Loan_Decided";
import LOAN_PENDING from "@salesforce/label/c.Loan_Pending";
import LOAN_NEXTSTEPS from "@salesforce/label/c.Loan_NextSteps";
import LOAN_REASONPLACEHOLDER from "@salesforce/label/c.Loan_ReasonPlaceholder";
import LOAN_REASONREQUIRED from "@salesforce/label/c.Loan_ReasonRequired";
import LOAN_CANCEL from "@salesforce/label/c.Loan_Cancel";
import LOAN_CONFIRMACTION from "@salesforce/label/c.Loan_ConfirmAction";
import LOAN_SAVING from "@salesforce/label/c.Loan_Saving";
import LOAN_SCORINGHISTORY from "@salesforce/label/c.Loan_ScoringHistory";
import LOAN_NOSCORINGRUNS from "@salesforce/label/c.Loan_NoScoringRuns";
import LOAN_UNKNOWNERROR from "@salesforce/label/c.Loan_UnknownError";
import LOAN_SCORINGFAILEDTITLE from "@salesforce/label/c.Loan_ScoringFailedTitle";
import LOAN_SCORINGCOMPLETETITLE from "@salesforce/label/c.Loan_ScoringCompleteTitle";
import LOAN_SCORINGFAILEDMESSAGE from "@salesforce/label/c.Loan_ScoringFailedMessage";
import LOAN_STATUSCHANGEDMESSAGE from "@salesforce/label/c.Loan_StatusChangedMessage";
import LOAN_ACTIONFAILED from "@salesforce/label/c.Loan_ActionFailed";
import LOAN_NOAPPLICANT from "@salesforce/label/c.Loan_NoApplicant";
import LOAN_TERMMONTHS from "@salesforce/label/c.Loan_TermMonths";
import LOAN_HEALTHONLINE from "@salesforce/label/c.Loan_HealthOnline";
import LOAN_HEALTHOFFLINE from "@salesforce/label/c.Loan_HealthOffline";
import LOAN_HEALTHCHECKING from "@salesforce/label/c.Loan_HealthChecking";
import LOAN_HEALTHRECHECK from "@salesforce/label/c.Loan_HealthRecheck";
import LOAN_RISKTIERBADGE from "@salesforce/label/c.Loan_RiskTierBadge";
import LOAN_NOTSCORED from "@salesforce/label/c.Loan_NotScored";
import LOAN_AWAITINGAPPROVAL from "@salesforce/label/c.Loan_AwaitingApproval";
import LOAN_SCORINGINPROGRESS from "@salesforce/label/c.Loan_ScoringInProgress";
import LOAN_REASONFOR from "@salesforce/label/c.Loan_ReasonFor";
import LOAN_DECISIONWORD from "@salesforce/label/c.Loan_DecisionWord";
import LOAN_LOANFUNDED from "@salesforce/label/c.Loan_LoanFunded";
import LOAN_APPLICATIONREJECTED from "@salesforce/label/c.Loan_ApplicationRejected";
import LOAN_FUNDEDCLOSED from "@salesforce/label/c.Loan_FundedClosed";
import LOAN_APPLICATIONCLOSED from "@salesforce/label/c.Loan_ApplicationClosed";
import LOAN_SCOREVALUE from "@salesforce/label/c.Loan_ScoreValue";
import LOAN_RUNSONE from "@salesforce/label/c.Loan_RunsOne";
import LOAN_RUNSMANY from "@salesforce/label/c.Loan_RunsMany";

const LABELS = {
  loanApplication: LOAN_LOANAPPLICATION,
  requestedAmount: LOAN_REQUESTEDAMOUNT,
  term: LOAN_TERM,
  purpose: LOAN_PURPOSE,
  scoringBannerTitle: LOAN_SCORINGBANNERTITLE,
  scoringBannerText: LOAN_SCORINGBANNERTEXT,
  creditAssessment: LOAN_CREDITASSESSMENT,
  approvalLevel: LOAN_APPROVALLEVEL,
  decision: LOAN_DECISION,
  loanProfile: LOAN_LOANPROFILE,
  monthlyIncome: LOAN_MONTHLYINCOME,
  loanToIncome: LOAN_LOANTOINCOME,
  submitted: LOAN_SUBMITTED,
  notYet: LOAN_NOTYET,
  decided: LOAN_DECIDED,
  pending: LOAN_PENDING,
  nextSteps: LOAN_NEXTSTEPS,
  reasonPlaceholder: LOAN_REASONPLACEHOLDER,
  reasonRequired: LOAN_REASONREQUIRED,
  cancel: LOAN_CANCEL,
  confirmAction: LOAN_CONFIRMACTION,
  saving: LOAN_SAVING,
  scoringHistory: LOAN_SCORINGHISTORY,
  noScoringRuns: LOAN_NOSCORINGRUNS,
  unknownError: LOAN_UNKNOWNERROR,
  scoringFailedTitle: LOAN_SCORINGFAILEDTITLE,
  scoringCompleteTitle: LOAN_SCORINGCOMPLETETITLE,
  scoringFailedMessage: LOAN_SCORINGFAILEDMESSAGE,
  statusChangedMessage: LOAN_STATUSCHANGEDMESSAGE,
  actionFailed: LOAN_ACTIONFAILED,
  noApplicant: LOAN_NOAPPLICANT,
  termMonths: LOAN_TERMMONTHS,
  healthOnline: LOAN_HEALTHONLINE,
  healthOffline: LOAN_HEALTHOFFLINE,
  healthChecking: LOAN_HEALTHCHECKING,
  healthRecheck: LOAN_HEALTHRECHECK,
  riskTierBadge: LOAN_RISKTIERBADGE,
  notScored: LOAN_NOTSCORED,
  awaitingApproval: LOAN_AWAITINGAPPROVAL,
  scoringInProgress: LOAN_SCORINGINPROGRESS,
  reasonFor: LOAN_REASONFOR,
  decisionWord: LOAN_DECISIONWORD,
  loanFunded: LOAN_LOANFUNDED,
  applicationRejected: LOAN_APPLICATIONREJECTED,
  fundedClosed: LOAN_FUNDEDCLOSED,
  applicationClosed: LOAN_APPLICATIONCLOSED,
  scoreValue: LOAN_SCOREVALUE,
  runsOne: LOAN_RUNSONE,
  runsMany: LOAN_RUNSMANY
};

const POLL_INTERVAL_MS = 3000;
const POLL_TIMEOUT_MS = 60000;

const STATUS_CLASSES = {
  Draft: "status-draft",
  Submitted: "status-submitted",
  Scoring: "status-scoring",
  Pending_Approval: "status-pending",
  Approved: "status-approved",
  Funded: "status-funded",
  Rejected: "status-rejected"
};

/** Turns any Apex, wire or JS error into one readable sentence. */
export function reduceError(error) {
  if (!error) {
    return LABELS.unknownError;
  }
  if (Array.isArray(error.body)) {
    return error.body.map((e) => e.message).join(", ");
  }
  if (error.body && typeof error.body.message === "string") {
    return error.body.message;
  }
  if (typeof error.message === "string") {
    return error.message;
  }
  return LABELS.unknownError;
}

/**
 * Command center for a loan application: progress, credit score, the actions allowed right now,
 * scoring history and the live status of the scoring service. While the application is in
 * Scoring it polls until the background job finishes.
 */
export default class LoanCommandCenter extends LightningElement {
  @api recordId;

  labels = LABELS;

  view;
  error;
  busy = false;
  pendingAction;
  reason = "";
  reasonError;
  health;
  healthChecking = false;

  wiredResult;
  pollTimer;
  pollStartedAt;

  @wire(getLoanView, { loanId: "$recordId" })
  wiredView(result) {
    this.wiredResult = result;
    const { data, error } = result;
    if (data) {
      const previousStatus = this.view?.status;
      this.view = data;
      this.error = undefined;
      this.onStatus(previousStatus);
    } else if (error) {
      this.error = reduceError(error);
    }
  }

  connectedCallback() {
    this.runHealthCheck();
  }

  disconnectedCallback() {
    this.stopPolling();
  }

  // ---------- live updates ----------

  onStatus(previousStatus) {
    if (this.view.status === "Scoring") {
      this.startPolling();
      return;
    }
    this.stopPolling();
    if (previousStatus === "Scoring") {
      notifyRecordUpdateAvailable([{ recordId: this.recordId }]);
      const failed = this.view.status === "Submitted";
      this.toast(
        failed ? LABELS.scoringFailedTitle : LABELS.scoringCompleteTitle,
        failed
          ? LABELS.scoringFailedMessage
          : format(
              LABELS.statusChangedMessage,
              this.view.name,
              this.view.statusLabel
            ),
        failed ? "warning" : "success"
      );
    }
  }

  startPolling() {
    if (this.pollTimer) {
      return;
    }
    this.pollStartedAt = Date.now();
    // eslint-disable-next-line @lwc/lwc/no-async-operation
    this.pollTimer = setInterval(() => {
      if (Date.now() - this.pollStartedAt > POLL_TIMEOUT_MS) {
        this.stopPolling();
        return;
      }
      refreshApex(this.wiredResult);
    }, POLL_INTERVAL_MS);
  }

  stopPolling() {
    if (this.pollTimer) {
      clearInterval(this.pollTimer);
      this.pollTimer = undefined;
    }
  }

  async runHealthCheck() {
    this.healthChecking = true;
    try {
      this.health = await checkHealth();
    } catch (e) {
      this.health = { up: false, errorMessage: reduceError(e) };
    } finally {
      this.healthChecking = false;
    }
  }

  // ---------- actions ----------

  handleAction(event) {
    const target = event.currentTarget.dataset.status;
    const action = (this.view.actions || []).find(
      (a) => a.targetStatus === target
    );
    if (!action) {
      return;
    }
    if (action.requiresReason) {
      this.pendingAction = action;
      this.reason = "";
      this.reasonError = undefined;
      return;
    }
    this.submit(action, null);
  }

  handleReasonChange(event) {
    this.reason = event.detail.value;
    this.reasonError = undefined;
  }

  cancelReason() {
    this.pendingAction = undefined;
    this.reasonError = undefined;
  }

  confirmReason() {
    if (!this.reason || !this.reason.trim()) {
      this.reasonError = LABELS.reasonRequired;
      return;
    }
    this.submit(this.pendingAction, this.reason.trim());
  }

  async submit(action, reason) {
    this.busy = true;
    try {
      await changeStatus({
        loanId: this.recordId,
        targetStatus: action.targetStatus,
        reason
      });
      this.pendingAction = undefined;
      await refreshApex(this.wiredResult);
      notifyRecordUpdateAvailable([{ recordId: this.recordId }]);
      this.toast(
        action.label,
        format(
          LABELS.statusChangedMessage,
          this.view.name,
          this.view.statusLabel
        ),
        "success"
      );
    } catch (e) {
      this.toast(
        format(LABELS.actionFailed, action.label),
        reduceError(e),
        "error"
      );
    } finally {
      this.busy = false;
    }
  }

  toast(title, message, variant) {
    this.dispatchEvent(new ShowToastEvent({ title, message, variant }));
  }

  // ---------- view state ----------

  get isLoading() {
    return !this.view && !this.error;
  }

  get isScoring() {
    return this.view?.status === "Scoring";
  }

  get statusPillClass() {
    return `status-pill ${STATUS_CLASSES[this.view.status] || ""}`;
  }

  get applicantText() {
    return this.view.applicantName || LABELS.noApplicant;
  }

  get termText() {
    return this.view.termMonths
      ? format(LABELS.termMonths, this.view.termMonths)
      : "—";
  }

  get purposeText() {
    return this.view.purpose || "—";
  }

  get healthState() {
    if (this.healthChecking || !this.health) {
      return "checking";
    }
    return this.health.up ? "up" : "down";
  }

  get healthChipClass() {
    return `health-chip health-${this.healthState}`;
  }

  get healthLabel() {
    switch (this.healthState) {
      case "up":
        return format(LABELS.healthOnline, this.health.elapsedMs);
      case "down":
        return LABELS.healthOffline;
      default:
        return LABELS.healthChecking;
    }
  }

  get healthTitle() {
    return this.health?.errorMessage || LABELS.healthRecheck;
  }

  get tierBadgeClass() {
    return `tier-badge tier-${(this.view.riskTier || "none").toLowerCase()}`;
  }

  get tierBadgeText() {
    return this.view.riskTier
      ? format(LABELS.riskTierBadge, this.view.riskTier)
      : LABELS.notScored;
  }

  get approvalLevelText() {
    return this.view.approvalLevelLabel || "—";
  }

  get decisionText() {
    if (this.view.decisionReason) {
      return this.view.decisionReason;
    }
    if (
      this.view.status === "Pending_Approval" &&
      this.view.approvalLevelLabel
    ) {
      return format(LABELS.awaitingApproval, this.view.approvalLevelLabel);
    }
    if (this.view.status === "Scoring") {
      return LABELS.scoringInProgress;
    }
    return "—";
  }

  get loanToIncomeText() {
    const ratio = this.view.loanToIncome;
    return ratio === null || ratio === undefined
      ? "—"
      : `${Number(ratio).toFixed(2)}×`;
  }

  get loanToIncomeClass() {
    const ratio = Number(this.view.loanToIncome);
    if (ratio > 5) {
      return "tile-value tone-danger";
    }
    if (ratio > 3) {
      return "tile-value tone-warn";
    }
    return "tile-value";
  }

  get actions() {
    return (this.view.actions || []).map((action) => ({
      ...action,
      className: `action action-${action.style}`,
      iconVariant: action.style === "neutral" ? "" : "inverse"
    }));
  }

  get hasActions() {
    return this.actions.length > 0;
  }

  get reasonLabel() {
    return format(
      LABELS.reasonFor,
      this.pendingAction?.label?.toLowerCase() || LABELS.decisionWord
    );
  }

  get confirmText() {
    return format(LABELS.confirmAction, this.pendingAction?.label || "");
  }

  get isClosed() {
    return this.view.status === "Funded" || this.view.status === "Rejected";
  }

  get closedClass() {
    return `closed-banner closed-${this.view.status === "Funded" ? "funded" : "rejected"}`;
  }

  get closedIcon() {
    return this.view.status === "Funded" ? "utility:success" : "utility:ban";
  }

  get closedTitle() {
    return this.view.status === "Funded"
      ? LABELS.loanFunded
      : LABELS.applicationRejected;
  }

  get closedSubtitle() {
    return this.view.status === "Funded"
      ? LABELS.fundedClosed
      : this.view.decisionReason || LABELS.applicationClosed;
  }

  get checks() {
    return (this.view.creditChecks || []).map((check) => ({
      ...check,
      statusLabel: check.statusLabel || check.status,
      itemClass: `timeline-item check-${(check.status || "unknown").toLowerCase()}`,
      createdTime: check.createdDate
        ? new Date(check.createdDate).getTime()
        : null,
      scoreText:
        check.score === null || check.score === undefined
          ? "—"
          : format(LABELS.scoreValue, Math.round(check.score)),
      timeText:
        check.responseTimeMs === null || check.responseTimeMs === undefined
          ? ""
          : `${Math.round(check.responseTimeMs)} ms`
    }));
  }

  get hasChecks() {
    return this.checks.length > 0;
  }

  get checksCountText() {
    const count = this.checks.length;
    return count === 1 ? LABELS.runsOne : format(LABELS.runsMany, count);
  }
}
