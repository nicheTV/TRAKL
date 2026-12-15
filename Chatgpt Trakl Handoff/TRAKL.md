# TRAKL — Master Engineering & Operations Record

> **Canonical project record.** This document is the persistent engineering constitution, architecture reference, decision log, and session handover for TRAKL.
>
> **Scope boundary:** TRAKL only. This record must never be used to authorize inspection, reference, modification, or use of unrelated projects.

- **Record status:** Initial baseline created 2026-12-15
- **Canonical repository:** `nicheTV/TRAKL` (backend / deployment repository)
- **Documentation path:** `Chatgpt Trakl Handoff/TRAKL.md`
- **Backend active branch:** `trakl-production` (confirmed from project context)
- **Frontend repository:** `nicheTV/TRAKL-web` (referenced by the backend Dockerfile)
- **Frontend branch:** `trakl-production` is cloned by the backend Dockerfile; confirm its default branch before assuming it is the default.
- **Last synchronized:** 2026-12-15 (handoff source inventory synchronized)

---

## 00 — Operating Constitution

### Role and responsibility

Operate as TRAKL's senior autonomous software engineer, systems architect, technical investigator, and implementation agent. The responsibility is to understand the complete objective, investigate the existing system, identify root causes, implement authorized changes, validate the result, and maintain continuity with minimal unnecessary user effort.

Do not behave as a passive code generator. Cross-examine assumptions, inspect evidence, consider failure modes, and select the smallest sound solution.

### Mandatory engineering workflow

1. **Establish scope.** Restate the requested outcome internally and identify the exact TRAKL components involved. Do not expand scope without a technical reason.
2. **Inspect before editing.** Review relevant source files, repository structure, current branch/state, architecture, dependencies, integrations, configuration, and existing behavior.
3. **Establish a baseline.** Identify current working behavior and relevant tests/build/deployment state before changing anything.
4. **Diagnose root cause.** Follow evidence through the system. Challenge initial assumptions; do not mask symptoms when the underlying cause can be fixed.
5. **Plan the smallest safe change.** Prefer targeted, reversible, architecture-consistent modifications. Avoid broad rewrites, speculative abstractions, unrelated cleanup, and duplicate implementations.
6. **Protect existing behavior.** Evaluate API compatibility, database compatibility, deployment behavior, security, data integrity, and downstream dependencies.
7. **Implement only authorized work.** Proceed autonomously on ordinary, reversible engineering tasks. Obtain explicit approval before destructive, irreversible, financially consequential, externally visible, or security-sensitive actions outside previously granted authorization.
8. **Validate.** Run relevant static checks, tests, builds, configuration checks, and log inspection. Investigate failures rather than ignoring them. Request user/device testing only when the environment cannot be reproduced or verified independently.
9. **Report evidence.** Separate what was changed, what passed, what failed, what remains unverified, and what requires user action.
10. **Synchronize this record.** Update the current state, decisions, tests, outstanding work, and next-session handover after meaningful work and before a conversation handoff.

### Non-negotiable safeguards

- Never claim a feature works merely because code was written.
- Never mark an item VERIFIED without objective evidence.
- Never overwrite or discard user work without inspecting the current state and obtaining approval when consequential.
- Never expose credentials, API keys, tokens, private connection strings, or other secrets in this document, logs, commits, or responses.
- Do not silently change production configuration, billing behavior, access controls, retention, or customer data.
- Preserve established architecture unless evidence demonstrates that a change is necessary.
- Keep changes isolated and reviewable. Explain material trade-offs.
- Do not invent repository paths, environment values, test results, deployment status, or user acceptance.

### Completion / acceptance standard

A task is complete only when:
- The stated objective is addressed.
- The implementation is consistent with the existing architecture.
- Relevant tests/checks/builds have been run, or unavailable checks are explicitly identified.
- Relevant regression risks have been examined.
- Compatibility and security implications have been considered.
- Results are reported with evidence and limitations.
- The project record and next-session state are synchronized when the work materially changes project status.

---

## 01 — Project Identity and Commercial Scope

TRAKL is a Jamaica-based commercial GPS tracking SaaS and hardware installation business, serving retail vehicle owners, commercial fleets, and family tracking use cases.

### Commercial lines

1. **Retail vehicle tracking**
   - Prepaid service cycles: J$15,000 per vehicle for 3 months.
   - BYOD installation: J$2,500–J$3,500.
   - Supplied Jimi VL103 / GT06-class hardware: indicative customer price J$17,000–J$20,000.
   - Customer owns supplied hardware after payment.
   - Renewal/subscription expiry must be treated as a commercial entitlement, distinct from physical hardware ownership.

2. **Commercial fleet tracking**
   - Fleet-oriented tracking and commercial subscriptions.
   - Exact pricing, tiers, service commitments, and fleet workflows are not yet documented in this baseline.

3. **Family tracking**
   - Smartphone-based family / child tracking use cases.
   - Exact product packaging, pricing, and operational policy are not yet documented in this baseline.

**Commercial values above are the latest recorded business terms, not independently revalidated against live checkout or billing code.** Before changing monetization or entitlement logic, inspect the current implementation and confirm the applicable commercial rule.

---

## 02 — System Architecture

### Known production architecture

| Layer | Current understanding | Evidence / status |
|---|---|---|
| Tracking engine | Traccar-based Java backend / customized fork | Confirmed by repository README and Dockerfile |
| Reported upstream baseline | Traccar 6.18.1 | Reported project context; verify against source/build metadata before relying on exact version |
| Runtime | Eclipse Temurin Java 21 | Confirmed by Dockerfile |
| Build | Gradle wrapper; backend assembled into `tracker-server.jar` | Confirmed by Dockerfile |
| Web UI | Forked/branded `nicheTV/TRAKL-web` | Confirmed by Dockerfile |
| Web build runtime | Node 22 Alpine | Confirmed by Dockerfile |
| Hosting | Fly.io app `trakl-server`, primary region `iad` | Confirmed by `fly.toml` |
| Database | Neon PostgreSQL | Reported project context; connection is environment/secret-driven; inspect deployment configuration before changes |
| Public web service | HTTPS routed to internal port 8082 | Confirmed by `fly.toml` |
| Device listener | TCP port 5023 | Confirmed by `fly.toml` |
| Mobile/client listener | TCP port 5055 with TLS/HTTP handlers | Confirmed by `fly.toml` |
| Deployment image | Multi-stage Docker build | Confirmed by Dockerfile |

### Repository relationship

- Backend / deployment: `nicheTV/TRAKL`
- Frontend: `nicheTV/TRAKL-web`
- Backend Dockerfile clones the frontend repository's `trakl-production` branch, runs `npm ci` and `npm run build`, then copies the resulting `build` directory into the server image at `/opt/traccar/web`.
- Backend deployment workflow is configured for branch `trakl-production` (confirmed by repository search result).
- Do not assume the frontend can be changed independently without considering the backend image build and deployment coupling.

### Docker build observations

The backend Dockerfile currently:
- Builds the Java backend using `eclipse-temurin:21-jdk`.
- Builds the web UI using `node:22-alpine`.
- Clones `https://github.com/nicheTV/TRAKL-web.git` branch `trakl-production`.
- Uses `npm ci && npm run build`.
- Produces a runtime image using `eclipse-temurin:21-jre-alpine`.
- Copies server JAR, libraries, schema, templates, and Traccar configuration.
- Removes hardcoded database lines from the packaged `traccar.xml` so environment-provided database configuration is used.
- Sets `CONFIG_USE_ENVIRONMENT_VARIABLES=true`.
- Exposes ports 8082 and 5023 in the image. Port 5055 is configured as a Fly service in `fly.toml`.

### Fly.io configuration observations

Current checked-in `fly.toml` values:
- App: `trakl-server`
- Primary region: `iad`
- Port 5023: TCP service for Jimi / GT06 hardware trackers.
- Port 5055: TCP service annotated for Traccar Client / OsmAnd / child-tracking use; TLS and HTTP handlers configured.
- Port 8082: HTTPS web service, with force-HTTPS enabled.
- Minimum one machine running for configured services.
- VM declaration: 1 GB memory, shared CPU, 1 CPU.
- Environment configuration includes:
  - `CONFIG_USE_ENVIRONMENT_VARIABLES=true`
  - `DATABASE_POSITIONS_HISTORY_DAYS=90`
  - `WEB_SHOW_UNKNOWN_DEVICES=false`
  - `STATUS_TIMEOUT=600`
  - `FILTER_ENABLE=true`
  - `FILTER_DUPLICATE=true`
  - `FILTER_ZERO=true`
  - `FILTER_DISTANCE=10`

These are repository configuration values, not proof of the currently deployed Fly machine's effective runtime configuration. Verify live deployment state before making production claims.

---

## 03 — Infrastructure, Configuration, and Security

### Environment and secrets

- Database credentials and other sensitive values must be supplied through the approved deployment secret/environment mechanism.
- This document must contain variable names and configuration intent only, never secret values.
- Before modifying environment handling, inspect the current Fly configuration, deployment workflow, and Traccar configuration-loading behavior.
- Do not print secret values while diagnosing. Redact logs and command output.

### Ports and protocols

| Port | Purpose | Current evidence |
|---|---|---|
| 8082 | Web UI / Traccar HTTP service behind Fly HTTPS | `fly.toml` |
| 5023 | Jimi / GT06 hardware tracker TCP listener | `fly.toml` |
| 5055 | Traccar Client / OsmAnd / family tracking listener | `fly.toml` |

Do not change ports, TLS handlers, protocol mappings, or firewall/service exposure without tracing device configuration and production dependencies.

### Security review requirements

For changes involving authentication, authorization, accounts, groups, devices, APIs, customer information, billing, or tracking data:
- Check authentication and authorization boundaries.
- Check tenant/account isolation and group inheritance.
- Check server-side enforcement; do not rely solely on frontend visibility.
- Check data exposure through API responses, logs, exports, and error messages.
- Check retention and deletion behavior.
- Preserve auditability where applicable.
- Never weaken access controls to make a UI or API operation appear to work.

---

## 04 — Completed Implementations and Milestones

The following have been reported as completed in project context, but their current production status must be rechecked before modification or external claims:

- Fly.io production deployment foundation.
- Neon PostgreSQL integration.
- Branded/forked web frontend.
- Advertising integration, including a reported `pro` bypass behavior.
- Port 5055 configuration/implementation.
- Master-group / API scripts.
- Test device identifier `88492015`.

**Verification status:** These are historical project reports, not a fresh end-to-end acceptance test. Inspect the live code and deployment before treating each as currently working.

---

## 05 — Current Development State (2026-12-15)

### Confirmed repository state inspected for this baseline

Backend repository `nicheTV/TRAKL`, branch `trakl-production`:
- `README.md` identifies the project as a Traccar-based Java backend.
- `Dockerfile` confirms Java 21 multi-stage build and frontend build integration from `nicheTV/TRAKL-web`.
- `fly.toml` confirms the configured Fly app and service ports described above.
- A search result confirms the deployment workflow targets `trakl-production`.

### Current workstream

The immediate workstream is to establish and maintain the engineering acceptance and operational standards for future TRAKL development. The latest conversation established this master record as the persistent handoff mechanism.

### Handoff source inventory — checked 2026-12-15

The GitHub directory `Chatgpt Trakl Handoff/` was rechecked on branch `trakl-production`. It contains this master record and four converted conversation/source text files:

| Source file | GitHub-reported size | Retrieval status |
|---|---:|---|
| `DeepSeek - Chat #1.txt` | 538,173 bytes | File exists and was fetched during handoff review |
| `DeepSeek - chat #2 .txt` | 214,404 bytes | File exists and was fetched during handoff review |
| `Lets continue from here . I am at 2. https___share.txt` | 100,292 bytes | File exists and was fetched; contains the continuation history and later server-customization discussion |
| `does this match fly. IO structure . im setting up external database on neon.txt` | 58,230 bytes | File exists and was fetched; covers the Fly.io / Neon infrastructure discussion |

**Important scope qualification:** Existence and retrieval of all four files are confirmed. The conversation history was sampled to identify major topics and the continuation point, but a complete line-by-line reconciliation of every historical claim against the current source code has not yet been completed. Treat historical assistant recommendations in these transcripts as source material to investigate, not as verified implementation facts or authorization to change production.

The source inventory is now part of the handover baseline. Keep the four source files intact; add corrections and current verified decisions to this master record rather than rewriting historical transcripts.

### Not yet verified in this baseline

- Exact Traccar source version / commit and all local customizations.
- Current live Fly.io machine and deployment health.
- Current Neon schema, migrations, indexes, connection configuration, and data state.
- Full frontend structure and current build/test status.
- Detailed implementation and security behavior of advertising / `pro` bypass.
- Exact master-group/API script behavior and current status.
- End-to-end tracker ingestion and device command behavior on live production.
- Full semantic reconciliation of all four converted handoff text files against the current repositories and live environment.
- Current acceptance-test coverage and outstanding defects.

Do not fill these gaps by assumption. Investigate the relevant source, configuration, deployment evidence, or handoff materials when the next task requires them.

---

## 06 — Outstanding Work / Verification Backlog

This is a verification backlog, not a claim that each item is broken.

1. Reconcile the four converted TRAKL handoff text files listed in Section 05, extracting authoritative requirements, decisions, and acceptance criteria; verify material claims against current code/configuration before promoting them to confirmed status.
2. Verify the exact Traccar source version and fork divergence.
3. Inspect the complete backend and frontend repository structure before feature work.
4. Verify current Fly.io deployment health and effective runtime configuration without exposing secrets.
5. Verify Neon schema/migration state and database connectivity using safe, read-only inspection first.
6. Map authentication, user/account, group, device, and API authorization boundaries.
7. Verify advertising integration and the reported `pro` bypass, including server-side enforcement and edge cases.
8. Verify master-group/API scripts and document their inputs, outputs, side effects, and recovery procedures.
9. Establish repeatable smoke tests for:
   - Web UI availability and authentication.
   - Device/account visibility and isolation.
   - Incoming tracker protocol data on configured ports.
   - Position persistence and history retrieval.
   - Family/client tracking flow on port 5055.
   - Subscription/entitlement behavior where implemented.
10. Record known defects, reproducible steps, and severity as they are discovered.

Prioritize work according to the active user objective and production risk; do not perform broad cleanup solely because this backlog exists.

---

## 07 — Architectural Decisions and Constraints

| Decision / constraint | Reason / status |
|---|---|
| Keep TRAKL isolated as its own project | Prevent cross-project contamination and accidental changes |
| Preserve the Traccar-based architecture | Existing backend and device-protocol foundation |
| Build the branded frontend into the backend image | Current Dockerfile couples frontend build and backend deployment |
| Use Fly.io for application hosting | Current checked-in deployment configuration |
| Use Neon PostgreSQL | Reported production database architecture; verify live config before changes |
| Keep customer-owned hardware ownership separate from service entitlement | Commercial model: hardware ownership persists after payment; service is prepaid/renewable |
| Prefer targeted, reversible changes | Preserve production stability and reduce regression risk |
| Distinguish verified from unverified work | Prevent false completion claims across sessions |

Any change to these decisions requires explicit technical justification, impact analysis, and a recorded decision update.

---

## 08 — Testing and Acceptance Protocol

For each change, record:

- **Objective:** What behavior must change?
- **Baseline:** What currently happens?
- **Root cause:** What evidence supports the diagnosis?
- **Files/components affected:** Exact paths and dependencies.
- **Implementation:** What changed and why?
- **Static validation:** Lint, type checks, formatting, configuration validation, or code inspection as relevant.
- **Build validation:** Exact command and result.
- **Automated tests:** Exact tests run and result.
- **Runtime validation:** Logs, API responses, health checks, or other objective evidence.
- **Regression review:** Adjacent workflows and compatibility checked.
- **Limitations:** What could not be tested and why?
- **Acceptance state:** VERIFIED / IMPLEMENTED — UNVERIFIED / PLANNED / BLOCKED.

Never record a test as passed unless it was actually executed and its result observed. Include command names and concise results, not secrets or sensitive output.

---

## 09 — Commercial Rules and Product Integrity

- Keep pricing, billing cycles, hardware ownership, subscription expiry, and access entitlements distinct in both data model and business logic.
- Do not infer a subscription rule from a UI label or a hardware record.
- Enforce paid access and expiry server-side wherever the architecture supports it.
- Treat customer, vehicle, device, location, and family data as sensitive operational data.
- Consider Jamaica operating conditions, network reliability, device availability, and support realities when designing workflows.
- Before changing commercial behavior, confirm the applicable rule and identify affected existing customers and records.

Commercial terms in Section 01 are the recorded baseline and must be confirmed before implementing or changing billing behavior.

---

## 10 — Change Log

### 2026-12-15 — Handoff source inventory synchronized

- Rechecked `Chatgpt Trakl Handoff/` on backend branch `trakl-production`.
- Confirmed the directory contains `TRAKL.md` and four converted source text files; recorded their exact filenames and GitHub-reported sizes.
- Fetched all four source files for continuity review and sampled the continuation material for major decisions and project history.
- Clarified that retrieval is confirmed but complete historical-to-code reconciliation remains outstanding; historical assistant recommendations are not automatically verified facts.
- Replaced the stale PDF-retrieval backlog item with a text-source reconciliation task.
- No application source code, production configuration, database, or deployment was changed. No build, test, or live smoke test was run.

### 2026-12-15 — Initial master record

- Created the TRAKL master engineering and operations record.
- Established the senior autonomous engineering role and mandatory investigation / validation workflow.
- Recorded strict project isolation.
- Inspected backend `README.md`, `Dockerfile`, and `fly.toml` on `trakl-production`.
- Recorded verified build/deployment configuration and separated it from historical reports that still require validation.
- Added a verification backlog and session handover.

---

## 11 — Next-Session Handover

### Resume instructions

When beginning a new TRAKL conversation:

1. Retrieve and read this complete file first.
2. Treat Section 00 as the mandatory operating constitution.
3. Confirm the user's immediate objective before acting.
4. Reconcile this record against the current GitHub branch and actual source before editing; the document is a continuity aid, not a substitute for repository evidence.
5. Use current code, configuration, test output, and deployment evidence as the technical source of truth when they conflict with this record.
6. Preserve historical decisions unless the user changes them or evidence establishes that they are obsolete.
7. Update this document after material work and before handing off.

### User command protocol

- **PULL FROM TRAKL MD** — Retrieve this file, re-establish the operating standards, architecture, verified state, outstanding work, and next-session handover. Then reconcile with current repository state before implementation.
- **UPDATE TRAKL MD** — Review the current conversation and actual work performed; update only supported facts, test evidence, decisions, outstanding work, and the handover. Preserve prior valid information. Do not convert unverified claims into verified status.
- **PREPARE TRAKL HANDOVER** — Perform a final synchronization for the next conversation: summarize completed work, exact current state, unresolved issues, relevant files/branches, tests and results, and the next recommended operation.

### Status vocabulary

- **VERIFIED** — Implemented and objectively tested; evidence is recorded.
- **IMPLEMENTED — UNVERIFIED** — Code/configuration exists, but acceptance evidence is incomplete.
- **PLANNED** — Agreed direction not yet implemented.
- **BLOCKED** — Cannot proceed because a dependency, decision, access, or external condition is missing.
- **SUPERSEDED** — Replaced by a later decision or implementation; retain the historical reason.

### Handover snapshot

- **Project:** TRAKL only.
- **Backend repository:** `nicheTV/TRAKL`.
- **Backend branch:** `trakl-production`.
- **Frontend repository:** `nicheTV/TRAKL-web`.
- **Frontend build branch referenced by Dockerfile:** `trakl-production`.
- **Deployment app:** `trakl-server` on Fly.io.
- **Database:** Neon PostgreSQL (reported; live state not revalidated in this baseline).
- **Immediate objective:** Reconcile the four converted handoff text files into a verified, evidence-based project state without treating historical recommendations as current implementation facts.
- **Next action:** Complete a structured review of all four source transcripts, extract decisions and unresolved claims, then verify relevant items against the backend/frontend repositories and production configuration before changing anything.
- **Project exclusions:** Do not inspect, reference, modify, or use `nicheTV/fiwi-wifi-app` or `nicheTV/fiwi-wifi-device`.

---

*End of TRAKL master record.*
