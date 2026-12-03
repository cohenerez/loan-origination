# Loan Origination: Salesforce + Spring Boot

[![CI](https://github.com/cohenerez/loan-origination/actions/workflows/ci.yml/badge.svg)](https://github.com/cohenerez/loan-origination/actions/workflows/ci.yml)
![Salesforce](https://img.shields.io/badge/Salesforce-API%2068.0-00A1E0?logo=salesforce&logoColor=white)
![Apex](https://img.shields.io/badge/Apex-coverage%2096%25-brightgreen)
![Java](https://img.shields.io/badge/Java-21-ED8B00?logo=openjdk&logoColor=white)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F?logo=springboot&logoColor=white)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17-4169E1?logo=postgresql&logoColor=white)
![Kafka](https://img.shields.io/badge/Apache%20Kafka-KRaft-231F20?logo=apachekafka&logoColor=white)
![gRPC](https://img.shields.io/badge/Pub%2FSub%20API-gRPC%20%2B%20Avro-4285F4)

A loan origination system for a bank, built on **Salesforce** as the system of record and integrated with external **Spring Boot** services through REST callouts and **event-driven messaging** (Platform Events → Kafka).

Loan officers create and manage applications in Salesforce. Each application moves through an enforced lifecycle, is scored by an external credit scoring service, is routed for approval based on configurable thresholds, and publishes every status change as an event for downstream systems.

---

## Architecture

```mermaid
flowchart LR
    subgraph SF["Salesforce org"]
        UI["Loan app UI<br/>(Lightning, LWC)"]
        AG["Agentforce<br/>Loan Assistant agent"]
        APEX["Apex service layer<br/>trigger handler, state machine, Queueable"]
        PE["Platform Event<br/>LoanStatusChanged__e"]
        UI --> APEX
        AG --> APEX
        APEX --> PE
    end

    subgraph VM["Oracle Cloud VM, Ampere ARM (docker-compose)"]
        CADDY["Caddy<br/>HTTPS, Let's Encrypt"]
        CS["credit-scoring<br/>Spring Boot REST"]
        DB[("PostgreSQL")]
        BR["event-bridge ×2<br/>leader + standby"]
        K[["Kafka<br/>loan-events"]]
        NS["notification-service<br/>Kafka consumer"]
        DLT[["loan-events.DLT"]]
        MAIL["Mailpit<br/>(local development)"]
        CADDY --> CS
        CS --> DB
        BR -. "replay ID checkpoint<br/>advisory lock" .-> DB
        BR --> K --> NS
        NS --> DB
        NS -. "dev" .-> MAIL
        NS -. "after 3 retries" .-> DLT
    end

    subgraph OCI["Oracle Cloud services"]
        EMAIL["OCI Email Delivery<br/>SPF, DKIM, DMARC on erez.tech"]
    end

    NS -- "SMTP 587, STARTTLS" --> EMAIL
    EMAIL --> INBOX(["Applicant's inbox"])

    APEX <-- "HTTPS callout<br/>Named Credential" --> CADDY
    PE -- "Pub/Sub API (gRPC)" --> BR
```

**Main flow**

1. A loan officer creates a `Loan_Application__c`. The trigger handler enforces the status lifecycle and stamps lifecycle dates.
2. When the application moves to **Scoring**, a Queueable job calls the credit scoring service through a Named Credential. Every call is recorded as a `Credit_Check__c` audit record.
3. The score and risk tier are written back, and the application is routed by the thresholds in `Approval_Threshold__mdt`: auto-approval, branch manager, or credit committee.
4. Every status change publishes `LoanStatusChanged__e` (published after commit). The event bridge forwards it to Kafka, and the notification service emails the applicant at the steps they care about, through OCI Email Delivery from `loans@erez.tech`.

---

## End-to-end demo

A real run: loan LA-000004 (reference `#QDCAAZ` in the emails), $30,000, moves Draft → Submitted → Scoring → Approved → Funded.
The credit scoring service returns 743 (tier A) through the Named Credential callout, and the
amount and score fall within the auto-approval threshold. Each status change travels
Salesforce → Pub/Sub API → event bridge → Kafka → notification service, and the applicant gets
one email per customer-facing step (internal steps such as Scoring are recorded and skipped).

![Funded loan in Salesforce](docs/images/loan-record-funded.png)

![Customer emails in Mailpit](docs/images/mailpit-inbox.png)

On the live system the same emails reach a real inbox, sent by Erez Bank from `loans@erez.tech` and
authenticated with SPF, DKIM and DMARC:

![Customer emails in Gmail](docs/images/gmail-inbox.png)

The home page of the app is a pipeline dashboard:

![Loan pipeline dashboard](docs/images/loan-pipeline.png)

---

## Live deployment

The whole backend runs on **Kubernetes ([k3s](https://k3s.io))** on an **Oracle Cloud Always Free
Ampere A1 VM** (ARM, 2 OCPU, 12 GB, Ubuntu), and the Salesforce org calls it directly; no tunnel and
no laptop involved. Docker Compose runs the same stack on a laptop.

- **Kubernetes manifests with Kustomize** in [`services/k8s`](services/k8s): StatefulSets with persistent volumes for PostgreSQL and Kafka, Deployments for the services, secrets from the same `.env` as Compose, and startup, liveness and readiness probes on Spring Boot Actuator.
- **One public entry point.** Only [Caddy](services/deploy/Caddyfile) listens on the internet (ports 80 and 443). It gets and renews a Let's Encrypt certificate automatically and forwards just `/api/v1/*` and `/actuator/health` to credit scoring; every other path returns 404.
- **Everything else is private.** PostgreSQL, Kafka, the bridges, the notification service, Kafka UI and Mailpit are cluster-internal services, reached with `kubectl port-forward` over SSH.
- **Defense in depth.** Traffic must pass the VCN security list, the VM's own firewall and then the API key that Salesforce sends from its External Credential.
- **Memory requests and limits** on every pod, so each JVM sizes its heap from its limit instead of the whole machine.
- **Least privilege, debugged rather than switched off.** On this kernel, k3s's AppArmor profile blocked the signals PostgreSQL's processes send each other, so it hung without an error. `dmesg` showed the denial; only that pod runs AppArmor-unconfined, still as a non-root user under the default seccomp filter. [The full story](services/k8s/README.md#why-postgresql-is-apparmor-unconfined).
- **Real email delivery.** The notification service sends through OCI Email Delivery in the same region, so Oracle's block on outbound port 25 doesn't apply and no mail server has to be run on the VM.
- **The event bridge runs as two replicas.** Failover was tested on the live system: stopping the leader made the standby take the PostgreSQL advisory lock and resume the Salesforce subscription within seconds, from the shared replay checkpoint.

Deployment steps are in the [Kubernetes README](services/k8s/README.md); the move from Compose kept all data and replayed the Salesforce events from the downtime from the saved checkpoint.

---

## Tech stack

| Area        | Technologies                                                                                                                                                                         |
| ----------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| Salesforce  | Apex (trigger handler, Queueable, callouts, invocable actions), Platform Events, Custom Metadata Types, Flow, Lightning App Builder, LWC, Agentforce (Agent Script), Permission Sets |
| Integration | REST + Named / External Credentials, Salesforce Pub/Sub API (gRPC, Avro), OAuth 2.0 client credentials (External Client App), Apache Kafka (KRaft), SMTP via OCI Email Delivery      |
| Backend     | Java 25 (virtual threads), Spring Boot 3.5, Spring Data JPA, Spring JDBC, Spring Kafka, Spring Mail, Bean Validation, Actuator                                                       |
| Data        | PostgreSQL 17 (one database per service), Flyway migrations                                                                                                                          |
| Testing     | Apex tests with `System.runAs` and `HttpCalloutMock`, Jest for LWC, JUnit 5, MockMvc, `@DataJpaTest`, `@JdbcTest`, Embedded Kafka, H2 (PostgreSQL mode)                              |
| Tooling     | Salesforce CLI, SFDX source format, IntelliJ IDEA + Illuminated Cloud 2, Docker, docker-compose, kubectl, Kustomize, Kafka UI, Mailpit, Cloudflare DNS, cloudflared, Git             |
| Hosting     | Salesforce, Kubernetes (k3s) on an Oracle Cloud Always Free Ampere A1 VM, Caddy, Let's Encrypt                                                                                       |

---

## Repository layout

```
loan-origination/
├── force-app/main/default/        Salesforce metadata and Apex (SFDX source format)
│   ├── aiAuthoringBundles/        Loan_Assistant Agentforce agent, defined in Agent Script
│   ├── classes/                   Trigger handler, state machine, scoring job, approval router, agent action, controllers, tests
│   ├── lwc/                       Record page (command center, score gauge, status path) and pipeline dashboard
│   ├── triggers/                  One trigger per object, delegating to its handler
│   ├── objects/                   Custom objects, fields, validation rules, platform event, CMDT
│   ├── customMetadata/            Approval threshold records
│   ├── layouts/  tabs/            UI metadata
│   └── permissionsets/            Loan_Officer permission set
├── services/
│   ├── credit-scoring/            REST API Salesforce calls to score applications
│   ├── event-bridge/              Salesforce Pub/Sub API → Kafka, active/standby
│   ├── notification-service/      Kafka → applicant emails, dead-letter topic
│   ├── postgres/init/             Creates the scoring, notifications and bridge databases
│   ├── k8s/                       Kubernetes manifests (k3s, Kustomize) for the live deployment
│   └── docker-compose.yml         PostgreSQL, Kafka, Mailpit, Kafka UI and the three services
├── docs/images/                   Screenshots
├── config/                        Scratch org definition
├── manifest/package.xml           Metadata manifest
└── sfdx-project.json
```

---

## Salesforce data model

| Object                    | Type                                 | Purpose                                                                                                        |
| ------------------------- | ------------------------------------ | -------------------------------------------------------------------------------------------------------------- |
| `Contact`                 | Standard                             | The applicant                                                                                                  |
| `Loan_Application__c`     | Custom                               | The loan request: amount, term, income, purpose, status, score, risk tier, decision. Field history tracked.    |
| `Credit_Check__c`         | Custom, master-detail to application | Audit record of every scoring call: request id, score, status, response time, raw response                     |
| `Loan_Document__c`        | Custom, master-detail to application | Supporting documents (the files themselves are Salesforce Files). Roll-ups count total and verified documents. |
| `LoanStatusChanged__e`    | Platform Event                       | Published on every status change, after commit                                                                 |
| `Approval_Threshold__mdt` | Custom Metadata Type                 | Approval routing by maximum amount and minimum score, changeable without a deployment                          |

### Application lifecycle

```mermaid
stateDiagram-v2
    [*] --> Draft
    [*] --> Submitted: external upsert
    Draft --> Submitted
    Submitted --> Draft
    Submitted --> Scoring
    Scoring --> Submitted: scoring failed, retry
    Scoring --> Pending_Approval
    Scoring --> Rejected
    Pending_Approval --> Approved
    Pending_Approval --> Rejected
    Approved --> Funded
    Rejected --> [*]
    Funded --> [*]
```

Transitions are defined once in `LoanStatusMachine` and enforced in the trigger handler. Invalid transitions are rejected with a message that lists the allowed next statuses. Rejecting an application requires a decision reason.

---

## Credit scoring service

A Spring Boot REST service in [`services/credit-scoring`](services/credit-scoring):

- `POST /api/v1/credit-scores` returns a score from 300 to 850, a risk tier (A–D), the monthly payment, the debt-to-income ratio and the reasons for the score.
- `GET /api/v1/credit-scores?loanId=...` returns a loan's scoring history.
- Requests are authenticated with an API key that Salesforce supplies through an External Credential.
- Every decision is stored in PostgreSQL. A unique `request_id` makes retries **idempotent**, even across restarts and multiple instances.
- An optional failure simulation (`X-Simulate: error | slow`) demonstrates the Salesforce timeout and retry handling.

Details, the API contract and configuration are in the [service README](services/credit-scoring/README.md).

---

## Event bridge

[`services/event-bridge`](services/event-bridge) subscribes to `LoanStatusChanged__e` over the
**Salesforce Pub/Sub API** (gRPC) and publishes each event to the Kafka topic `loan-events`,
keyed by loan ID so all changes to one loan stay in order.

- Authenticates with the OAuth 2.0 client credentials flow of an External Client App; no user password or refresh token.
- Decodes Avro payloads; schemas are fetched once per schema ID and cached.
- **At-least-once delivery:** the replay ID is checkpointed only after Kafka acknowledged the event. A failed publish reopens the stream from the last checkpoint.
- **Checkpoint in PostgreSQL**, not on local disk, so it survives the loss of a container or a server.
- **Active/standby:** two instances compete for a PostgreSQL advisory lock. Only the holder subscribes; if it dies, the lock is released and the standby resumes from the shared checkpoint.

## Notification service

[`services/notification-service`](services/notification-service) consumes `loan-events` and emails
the applicant on Submitted, Pending_Approval, Approved, Rejected and Funded.

- **Idempotent consumer:** every event is stored by its `eventUuid`, so a redelivered event is never emailed twice.
- Every outcome is recorded as `SENT`, `SKIPPED` (internal status or no email) or `FAILED`, and exposed at `GET /api/v1/notifications`.
- Failures are retried 3 times, 2 seconds apart; messages that still fail, or can't be parsed, go to `loan-events.DLT` with the original bytes.
- **Emails follow transitions, not statuses.** A loan reaches Submitted three ways: the customer submits it (receipt email), a loan officer returns it for changes ("needs a few changes" email), or scoring failed and the system retries (no email). The end-to-end run on the live system is what showed the retry case sending the receipt twice.

---

## Agentforce: Loan Assistant

A loan officer opens the Agentforce panel on any page and asks, in plain language, why an
application isn't moving. The **Loan Assistant** (an Employee Agent) answers from the org's live data.

![Loan Assistant answering in the Lightning panel](docs/images/agentforce-panel.png)

_Asked "Why is LA-000003 stuck?", the agent called the action and answered from the record: the loan is funded and nothing is pending._

| Part             | What it does                                                                 | In this project                                                                                                                      |
| ---------------- | ---------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------ |
| Agent            | The assistant: its name, role and audience                                   | `Loan Assistant`, an Employee Agent for bank staff                                                                                   |
| Subagents        | Areas of responsibility, each with its own instructions                      | `loan_status`, plus `off_topic` and `ambiguous_question`                                                                             |
| Router           | Picks the subagent for each question                                         | `agent_router` sends "why is it stuck?" to `loan_status`                                                                             |
| Action           | What the agent can actually do                                               | `diagnose_loan_application` → the Apex invocable [`LoanDiagnosticsAction`](force-app/main/default/classes/LoanDiagnosticsAction.cls) |
| Reasoning engine | Reads the question, calls the action, fills its input and phrases the answer | The reply in the panel                                                                                                               |
| Agent Script     | The agent's definition as code, versioned in git                             | [`Loan_Assistant.agent`](force-app/main/default/aiAuthoringBundles/Loan_Assistant/Loan_Assistant.agent)                              |

**How the diagnosis works.** The action takes a loan number (`LA-000012`) or record Id, reads the
application and its latest credit check in one user-mode query, and checks each status against a
time limit: Scoring 10 minutes, Submitted 24 hours, Pending Approval 48 hours, Approved 72 hours
before funding. It returns structured facts: `stuck`, a summary, the blockers (missing details,
unverified documents, which approver it waits for, why scoring failed) and the next step. If the
loan is in Scoring or its last credit check failed, it also runs a live health check of the
scoring service, so it can tell "the service is down" apart from "the API key was rejected".

- **The model can't invent a reason.** In simulated preview, with mocked actions, the agent made up
  an underwriter review that doesn't exist. With live actions it answers only from what Apex returned;
  the instructions require calling the action before answering.
- **The agent sees what the user sees.** `WITH USER_MODE` applies the user's sharing and field
  access, and the action is granted through the `Loan_Officer` permission set.
- **Built as code.** The agent is written in Agent Script and managed with the Salesforce CLI
  (`sf agent validate`, `preview`, `publish`, `activate`) instead of being clicked together in Setup.
- **Testable.** The diagnosis is a pure `@TestVisible` method that takes the record, the current
  time and the health result, so 14 tests cover every status without callouts or waiting.

---

## Email delivery

Mailpit catches every email in development. On the server the same service sends real email,
with configuration only (`MAIL_*` in `.env`), through **OCI Email Delivery**:

- **A custom domain**, `erez.tech`, with DNS on Cloudflare.
- **DKIM:** a CNAME (`loans-2026._domainkey`) points to the key Oracle signs with; receivers verify the signature against it.
- **SPF:** a single TXT record lists Oracle's sending servers as allowed to send for the domain.
- **DMARC:** `p=none` for now, so receivers report without rejecting while the setup beds in.
- **An approved sender**, `loans@erez.tech`, and SMTP credentials for a dedicated OCI user, sent over port 587 with STARTTLS.

A delivered message shows `dkim=pass header.i=@erez.tech`, `spf=pass` and `dmarc=pass` in its
headers, and Gmail files it under Updates, not spam.

---

## Design decisions

- **One trigger per object, with all logic in a handler.** The trigger only passes `Trigger.new`, `Trigger.oldMap` and the operation type to the handler's constructor. The handler doesn't depend on the `Trigger` context and can be unit tested directly.
- **The state machine is kept separate from the trigger.** The same transition rules can be reused by the trigger, the Agentforce actions and future APIs.
- **Platform Events with `PublishAfterCommit`.** Subscribers only see committed changes, never ones that were rolled back. Salesforce doesn't know about Kafka; the bridge decouples them, and new consumers can be added without touching the org.
- **The callout runs in a Queueable, not in the trigger.** Apex doesn't allow callouts after DML in the same transaction, and asynchronous processing keeps saves fast.
- **Custom Metadata instead of hard-coded thresholds.** Business users can change approval limits without a deployment, and the values move between environments with the code.
- **Idempotency end to end.** Salesforce sends a request id with every scoring call, and the service stores decisions under a unique constraint, so a retry after a timeout never produces a second, different score.
- **Least privilege.** Field access is granted only through the `Loan_Officer` permission set. Tests run as a dedicated Standard User with that permission set, which proves the permission set is sufficient on its own.
- **At-least-once plus idempotent consumers, instead of exactly-once.** The bridge may deliver an event twice after a crash; the notification service drops duplicates by `eventUuid`. This is simpler and more robust than distributed transactions across Salesforce, Kafka and PostgreSQL.
- **Leader election with a PostgreSQL advisory lock.** The database is already there, the lock is released automatically when the leader's connection drops, and no ZooKeeper or Kubernetes lease is needed.
- **A dead-letter topic with an explicit name.** Poison messages never block a partition, keep their original bytes for investigation, and go to `loan-events.DLT` regardless of library defaults.
- **A relay instead of a mail server.** Running mailcow or Postfix on the VM would need port 25 (blocked by Oracle), reverse DNS and several GB of RAM, and would still start with no sending reputation. A regional relay with SPF and DKIM on our own domain gets to the inbox with configuration only.
- **The agent explains, Apex decides.** The Agentforce action `Diagnose Loan Application` works out why a loan is stuck in Apex, from the record, its last credit check and a live health check of the scoring service, and returns structured facts. The model only phrases them, so it can't invent a reason that isn't in the data. The query runs in user mode, so the agent never sees more than the user does.
- **Virtual threads where the work is blocking.** The credit-scoring API and the notification service run on Java 25 virtual threads. Each request or Kafka message waits on PostgreSQL, SMTP or the SMS provider, so a slow call (like the scoring simulation's 15-second delay) parks a cheap virtual thread instead of holding a platform thread. Java 25 matters here: since JDK 24 (JEP 491), a virtual thread no longer pins its carrier thread inside `synchronized`. The event bridge stays on platform threads: it is a single gRPC stream with two dedicated threads, so it has nothing to gain. Database concurrency is still bounded by the HikariCP pool, which is what protects PostgreSQL.
- **Parallel where order allows it.** The notification service runs one Kafka consumer per partition of `loan-events` (3). Events are keyed by loan ID, so one loan's events stay in order while different loans are handled at the same time. Within one event, a client who chose email and SMS gets both at once, one virtual thread per channel. The event takes as long as the slower channel, not the sum. Each channel has its own row and its own idempotency, so a failed SMS is retried without emailing again.
- **Flyway owns the schema.** Hibernate only validates the mapping (`ddl-auto: validate`), so drift between the code and the database stops the app at startup.

---

## Getting started

### Prerequisites

- [Salesforce CLI](https://developer.salesforce.com/tools/salesforcecli) and a free [Developer Edition org](https://developer.salesforce.com/signup)
- Java 25, Maven 3.9+, Docker

### Salesforce

```bash
sf org login web --alias myOrg
sf project deploy start --source-dir force-app --target-org myOrg
sf org assign permset --name Loan_Officer --target-org myOrg
sf apex run test --test-level RunLocalTests --code-coverage --result-format human --target-org myOrg --wait 30
```

Open the App Launcher and search for **Loan Applications**.

To add the Loan Assistant (needs an org with Agentforce, such as an Agentforce Developer Edition):

```bash
sf agent validate authoring-bundle --api-name Loan_Assistant --target-org myOrg
sf agent publish authoring-bundle --api-name Loan_Assistant --target-org myOrg
sf agent activate --api-name Loan_Assistant --target-org myOrg
sf agent preview --api-name Loan_Assistant --use-live-actions --target-org myOrg
```

### Backend services

```bash
cd services
cp .env.example .env          # SCORING_API_KEY, DB_PASSWORD, SF_LOGIN_URL, SF_CLIENT_ID, SF_CLIENT_SECRET
docker compose up -d --build
docker compose ps             # all services healthy
```

Or start only the infrastructure (`docker compose up -d postgres kafka mailpit kafka-ui`) and run each
service from the IDE; their defaults point to `localhost`.

|                                 | URL                                                                          |
| ------------------------------- | ---------------------------------------------------------------------------- |
| Credit scoring                  | http://localhost:8080/actuator/health                                        |
| Event bridge (leader / standby) | http://localhost:8085/actuator/health, http://localhost:8086/actuator/health |
| Notification service            | http://localhost:8082/api/v1/notifications                                   |
| Kafka UI                        | http://localhost:8090                                                        |
| Mailpit                         | http://localhost:8025                                                        |

### Connecting Salesforce to the services

1. **Scoring callout:** set the `Credit_Scoring` Named Credential URL to the server's HTTPS address (see [Live deployment](#live-deployment)); for local development, expose credit scoring with `cloudflared tunnel --url http://localhost:8080` and use the tunnel URL instead. Set the API key on the `Credit_Scoring` External Credential. Check with `System.debug(CreditScoringHealthCheck.check());` in Execute Anonymous.
2. **Event bridge:** create an External Client App with the client credentials flow and a Run As user, and put its consumer key and secret in `.env`. Details in the [event bridge README](services/event-bridge/README.md).

Then submit a loan that has an applicant email and follow it in Kafka UI and Mailpit.

---

## Testing

| Component                   | Tests                                                                                                                                                                                                                                       | Coverage                |
| --------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ----------------------- |
| Apex                        | 8 test classes: transitions, field locking, rejection rules, scoring job with callout mocks, approval routing, controllers, health check, the agent action's diagnosis for every status, 200-record bulk update; run as a Loan Officer user | 96% org-wide            |
| LWC                         | 20 Jest tests: record page components and pipeline dashboard                                                                                                                                                                                | Jest                    |
| Credit scoring: engine      | Scoring rules, risk tier boundaries, amortization, determinism                                                                                                                                                                              | JUnit 5                 |
| Credit scoring: API         | Authentication, validation (RFC 7807), idempotency, 409 on reused request id, history, simulated outage                                                                                                                                     | MockMvc                 |
| Credit scoring: persistence | Flyway migration, JPA mapping, ordering, unique constraint                                                                                                                                                                                  | `@DataJpaTest`          |
| Event bridge                | 19 tests: Avro decoding, checkpoint only after the Kafka ack, resume after restart, JDBC checkpoint store, leader election and failover, OAuth session                                                                                      | JUnit 5, `@JdbcTest`    |
| Notification service        | 17 tests: templates and the three ways into Submitted, deduplication, skipped and failed sends, end-to-end consumption and dead-lettering on Embedded Kafka                                                                                 | JUnit 5, Embedded Kafka |

### Continuous integration

[`.github/workflows/ci.yml`](.github/workflows/ci.yml) runs on every push and pull request:

- **LWC:** ESLint and the Jest tests.
- **Services:** `mvn verify` for each of the three services, in parallel. Nothing external is needed: H2 replaces PostgreSQL and Embedded Kafka replaces the broker.
- **Apex (optional):** when the `SF_AUTH_URL` repository secret holds an org's auth URL (`sf org display --verbose`), the deployment is validated and all local Apex tests run, without changing the org.

---

## Roadmap

- [x] Salesforce data model, validation rules, layouts, permission set
- [x] Status state machine, trigger handler, platform event publisher, tests
- [x] Credit scoring service with PostgreSQL persistence
- [x] Named Credential and Queueable callout to the scoring service
- [x] Approval routing by `Approval_Threshold__mdt`
- [x] LWC record page and pipeline dashboard
- [x] Event bridge (Pub/Sub API → Kafka) and notification service
- [x] Bridge high availability: PostgreSQL checkpoint and leader election
- [x] Agentforce action "Diagnose Loan Application": why an application is stuck and what happens next (Apex invocable, tested)
- [x] Agentforce employee agent (Loan Assistant), written in Agent Script and published from the CLI
- [x] Deployment to Oracle Cloud (Ampere ARM, Docker Compose, Caddy with Let's Encrypt)
- [x] Migration to Kubernetes (k3s) on the same VM, with no data loss
- [x] Real email delivery: OCI Email Delivery on a custom domain with SPF, DKIM and DMARC
- [x] CI with GitHub Actions: ESLint, Jest and Maven tests on every push; Apex validation when an org is connected
- [x] Hebrew translation (Custom Labels, Translation Workbench, RTL), with a per-officer language toggle and the agent answering in Hebrew
- [x] Client notifications in the client's own language (English/Hebrew emails and SMS)
- [x] SMS notifications through Pulseem, provider chosen by configuration (`SMS_PROVIDER`)
- [x] Java 25 virtual threads, one Kafka consumer per partition, email and SMS sent in parallel

---

## Author

**Erez Cohen** · Java backend and integration engineer · [GitHub](https://github.com/cohenerez)
