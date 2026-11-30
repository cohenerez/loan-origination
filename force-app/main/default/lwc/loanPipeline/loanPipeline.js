import { LightningElement, wire } from "lwc";
import { NavigationMixin } from "lightning/navigation";
import { refreshApex } from "@salesforce/apex";
import getPipeline from "@salesforce/apex/LoanPipelineController.getPipeline";
import LOCALE from "@salesforce/i18n/locale";
import CURRENCY from "@salesforce/i18n/currency";
import { format } from "c/loanI18n";
import LOAN_EYEBROW from "@salesforce/label/c.Loan_Eyebrow";
import LOAN_PIPELINEOVERVIEW from "@salesforce/label/c.Loan_PipelineOverview";
import LOAN_REFRESH from "@salesforce/label/c.Loan_Refresh";
import LOAN_NEWAPPLICATION from "@salesforce/label/c.Loan_NewApplication";
import LOAN_OPENPIPELINE from "@salesforce/label/c.Loan_OpenPipeline";
import LOAN_AWAITINGAPPROVALKPI from "@salesforce/label/c.Loan_AwaitingApprovalKpi";
import LOAN_BRANCHORCOMMITTEE from "@salesforce/label/c.Loan_BranchOrCommittee";
import LOAN_APPROVALRATE from "@salesforce/label/c.Loan_ApprovalRate";
import LOAN_AVERAGESCORE from "@salesforce/label/c.Loan_AverageScore";
import LOAN_ACROSSSCORED from "@salesforce/label/c.Loan_AcrossScored";
import LOAN_PIPELINEBYSTAGE from "@salesforce/label/c.Loan_PipelineByStage";
import LOAN_CLICKSTAGETOFILTER from "@salesforce/label/c.Loan_ClickStageToFilter";
import LOAN_SHOWALL from "@salesforce/label/c.Loan_ShowAll";
import LOAN_COL_APPLICATION from "@salesforce/label/c.Loan_Col_Application";
import LOAN_COL_APPLICANT from "@salesforce/label/c.Loan_Col_Applicant";
import LOAN_COL_AMOUNT from "@salesforce/label/c.Loan_Col_Amount";
import LOAN_COL_STATUS from "@salesforce/label/c.Loan_Col_Status";
import LOAN_COL_SCORE from "@salesforce/label/c.Loan_Col_Score";
import LOAN_COL_UPDATED from "@salesforce/label/c.Loan_Col_Updated";
import LOAN_OPENONE from "@salesforce/label/c.Loan_OpenOne";
import LOAN_OPENMANY from "@salesforce/label/c.Loan_OpenMany";
import LOAN_NODECISIONS from "@salesforce/label/c.Loan_NoDecisions";
import LOAN_OFDECIDED from "@salesforce/label/c.Loan_OfDecided";
import LOAN_LOADINGPIPELINE from "@salesforce/label/c.Loan_LoadingPipeline";
import LOAN_TOTALONE from "@salesforce/label/c.Loan_TotalOne";
import LOAN_TOTALMANY from "@salesforce/label/c.Loan_TotalMany";
import LOAN_NOAPPLICATIONSYET from "@salesforce/label/c.Loan_NoApplicationsYet";
import LOAN_RECENTAPPLICATIONS from "@salesforce/label/c.Loan_RecentApplications";
import LOAN_RECENTINSTAGE from "@salesforce/label/c.Loan_RecentInStage";
import LOAN_NORECENTINSTAGE from "@salesforce/label/c.Loan_NoRecentInStage";
import LOAN_NOAPPLICATIONSCREATE from "@salesforce/label/c.Loan_NoApplicationsCreate";
import LOAN_UNKNOWNERROR from "@salesforce/label/c.Loan_UnknownError";

const COMPACT_CURRENCY = new Intl.NumberFormat(LOCALE, {
  style: "currency",
  currency: CURRENCY,
  notation: "compact",
  minimumFractionDigits: 0,
  maximumFractionDigits: 1
});

const LABELS = {
  eyebrow: LOAN_EYEBROW,
  pipelineOverview: LOAN_PIPELINEOVERVIEW,
  refresh: LOAN_REFRESH,
  newApplication: LOAN_NEWAPPLICATION,
  openPipeline: LOAN_OPENPIPELINE,
  awaitingApprovalKpi: LOAN_AWAITINGAPPROVALKPI,
  branchOrCommittee: LOAN_BRANCHORCOMMITTEE,
  approvalRate: LOAN_APPROVALRATE,
  averageScore: LOAN_AVERAGESCORE,
  acrossScored: LOAN_ACROSSSCORED,
  pipelineByStage: LOAN_PIPELINEBYSTAGE,
  clickStageToFilter: LOAN_CLICKSTAGETOFILTER,
  showAll: LOAN_SHOWALL,
  colApplication: LOAN_COL_APPLICATION,
  colApplicant: LOAN_COL_APPLICANT,
  colAmount: LOAN_COL_AMOUNT,
  colStatus: LOAN_COL_STATUS,
  colScore: LOAN_COL_SCORE,
  colUpdated: LOAN_COL_UPDATED,
  openOne: LOAN_OPENONE,
  openMany: LOAN_OPENMANY,
  noDecisions: LOAN_NODECISIONS,
  ofDecided: LOAN_OFDECIDED,
  loadingPipeline: LOAN_LOADINGPIPELINE,
  totalOne: LOAN_TOTALONE,
  totalMany: LOAN_TOTALMANY,
  noApplicationsYet: LOAN_NOAPPLICATIONSYET,
  recentApplications: LOAN_RECENTAPPLICATIONS,
  recentInStage: LOAN_RECENTINSTAGE,
  noRecentInStage: LOAN_NORECENTINSTAGE,
  noApplicationsCreate: LOAN_NOAPPLICATIONSCREATE,
  unknownError: LOAN_UNKNOWNERROR
};

export const STAGE_COLORS = {
  Draft: "#94a3b8",
  Submitted: "#3b82f6",
  Scoring: "#06b6d4",
  Pending_Approval: "#f59e0b",
  Approved: "#10b981",
  Funded: "#059669",
  Rejected: "#ef4444"
};

const STATUS_PILLS = {
  Draft: "pill pill-draft",
  Submitted: "pill pill-submitted",
  Scoring: "pill pill-scoring",
  Pending_Approval: "pill pill-pending",
  Approved: "pill pill-approved",
  Funded: "pill pill-funded",
  Rejected: "pill pill-rejected"
};

function reduceError(error) {
  if (Array.isArray(error?.body)) {
    return error.body.map((e) => e.message).join(", ");
  }
  return error?.body?.message || error?.message || LABELS.unknownError;
}

/**
 * Home dashboard for loan officers: KPIs, the pipeline by stage and recent applications.
 */
export default class LoanPipeline extends NavigationMixin(LightningElement) {
  labels = LABELS;
  pipeline;
  error;
  selectedStatus;
  wiredResult;

  @wire(getPipeline)
  wiredPipeline(result) {
    this.wiredResult = result;
    if (result.data) {
      this.pipeline = result.data;
      this.error = undefined;
    } else if (result.error) {
      this.error = reduceError(result.error);
    }
  }

  // ---------- handlers ----------

  handleRefresh() {
    return refreshApex(this.wiredResult);
  }

  handleNew() {
    this[NavigationMixin.Navigate]({
      type: "standard__objectPage",
      attributes: { objectApiName: "Loan_Application__c", actionName: "new" }
    });
  }

  handleOpen(event) {
    event.preventDefault();
    this[NavigationMixin.Navigate]({
      type: "standard__recordPage",
      attributes: {
        recordId: event.currentTarget.dataset.id,
        actionName: "view"
      }
    });
  }

  handleStageClick(event) {
    const status = event.currentTarget.dataset.status;
    this.selectedStatus = this.selectedStatus === status ? undefined : status;
  }

  clearFilter() {
    this.selectedStatus = undefined;
  }

  // ---------- KPIs ----------

  get openAmount() {
    return this.pipeline?.openAmount ?? 0;
  }

  get openCountText() {
    const count = this.pipeline?.openCount ?? 0;
    return count === 1 ? LABELS.openOne : format(LABELS.openMany, count);
  }

  get pendingApprovalCount() {
    return this.pipeline?.pendingApprovalCount ?? 0;
  }

  get approvalRateText() {
    const rate = this.pipeline?.approvalRate;
    return rate === null || rate === undefined ? "—" : `${rate}%`;
  }

  get decidedText() {
    const decided = this.pipeline?.decidedCount ?? 0;
    return decided === 0
      ? LABELS.noDecisions
      : format(LABELS.ofDecided, decided);
  }

  get averageScoreText() {
    const score = this.pipeline?.averageScore;
    return score === null || score === undefined ? "—" : String(score);
  }

  get subtitle() {
    if (!this.pipeline) {
      return LABELS.loadingPipeline;
    }
    const total = this.pipeline.totalCount;
    return total === 1 ? LABELS.totalOne : format(LABELS.totalMany, total);
  }

  // ---------- stages ----------

  get stages() {
    return (this.pipeline?.stages || []).map((stage) => ({
      ...stage,
      dotStyle: `background: ${STAGE_COLORS[stage.status]};`,
      amountText: COMPACT_CURRENCY.format(stage.amount || 0),
      className: [
        "lp-stage",
        stage.status === this.selectedStatus ? "lp-stage-active" : "",
        stage.count === 0 ? "lp-stage-empty" : ""
      ]
        .filter(Boolean)
        .join(" ")
    }));
  }

  get barSegments() {
    const stages = (this.pipeline?.stages || []).filter(
      (stage) => stage.count > 0
    );
    const total = stages.reduce((sum, stage) => sum + stage.count, 0);
    if (total === 0) {
      return [
        {
          status: "empty",
          style: "flex: 1; background: #e8edf5;",
          title: LABELS.noApplicationsYet
        }
      ];
    }
    return stages.map((stage) => ({
      status: stage.status,
      title: `${stage.label}: ${stage.count}`,
      style: `flex: ${stage.count} 1 0; background: ${STAGE_COLORS[stage.status]};`
    }));
  }

  // ---------- table ----------

  get rows() {
    return (this.pipeline?.recent || [])
      .filter(
        (row) => !this.selectedStatus || row.status === this.selectedStatus
      )
      .map((row) => ({
        ...row,
        applicantText: row.applicantName || "—",
        lastModifiedTime: row.lastModified
          ? new Date(row.lastModified).getTime()
          : null,
        pillClass: STATUS_PILLS[row.status] || "pill",
        scoreText:
          row.creditScore === null || row.creditScore === undefined
            ? "—"
            : String(Math.round(row.creditScore)),
        scoreClass: `score score-${(row.riskTier || "none").toLowerCase()}`
      }));
  }

  get hasRows() {
    return this.rows.length > 0;
  }

  get tableTitle() {
    if (!this.selectedStatus) {
      return LABELS.recentApplications;
    }
    const stage = (this.pipeline?.stages || []).find(
      (s) => s.status === this.selectedStatus
    );
    return format(
      LABELS.recentInStage,
      stage ? stage.label : this.selectedStatus
    );
  }

  get emptyText() {
    return this.selectedStatus
      ? LABELS.noRecentInStage
      : LABELS.noApplicationsCreate;
  }
}
