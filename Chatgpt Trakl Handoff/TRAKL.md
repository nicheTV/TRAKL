# TRAKL — Master Engineering & Operations Record

> **Canonical project record.** This document is the persistent engineering constitution, architecture reference, decision log, and session handover for TRAKL.
>
> **Scope boundary:** TRAKL only. This record must never be used to authorize inspection, reference, modification, or use of unrelated projects.

- **Record status:** Initial baseline created 2026-12-15
- **Canonical repository:** `nicheTV/TRAKL` (backend / deployment repository)
- **Documentation path:** `Chatgpt Trakl Handoff/TRAKL.md`
- **Backend production branch:** `trakl-production`.
- **Backend active development branch:** `trakl-phase1-domain-foundation` (current engineering work; do not switch to production without explicit release authorization)
- **Frontend repository:** `nicheTV/TRAKL-web` (referenced by the backend Dockerfile)
- **Frontend branch:** `trakl-production` (confirmed as the frontend repository default branch on 2026-12-15).
- **Last synchronized:** 2026-12-20 (WebSocket rapid-reconnect access revalidation and legacy operator-grant retirement review)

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
| Backend source version | Traccar 6.18.1 | Confirmed by backend build.gradle implementation manifest version |
| Frontend package version | 6.18.1 | Confirmed by frontend package.json |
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
- Backend deployment workflow targets branch `trakl-production`; as of 2026-12-15 it ignores documentation-only changes, supports manual dispatch with a selected frontend ref, and serializes production deployments.
- Do not assume the frontend can be changed independently without considering the backend image build and deployment coupling.

### Docker build observations

The backend Dockerfile currently:
- Builds the Java backend using `eclipse-temurin:21-jdk`.
- Builds the web UI using `node:22-alpine`.
- Clones `https://github.com/nicheTV/TRAKL-web.git` and checks out an explicit frontend commit SHA supplied by the deployment workflow (default selection: latest `trakl-production` branch head resolved at workflow start).
- Uses `npm ci && npm run build`.
- The frontend revision and cache-bust build arguments are consumed by the clone/build stage so a changed frontend SHA invalidates the relevant Docker cache layer.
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


### Historical-source reconciliation — targeted review (2026-12-15)

The four converted source transcripts were reviewed for production-critical decisions and claims. This is a targeted reconciliation, not a complete line-by-line audit of every transcript.

**Verified against current repository source/configuration:**
- Backend and frontend repositories both have trakl-production as their default branch.
- Backend build.gradle declares implementation version 6.18.1; frontend package.json also reports 6.18.1.
- The Dockerfile builds the frontend from nicheTV/TRAKL-web; its older .gitmodules reference to traccar-web is not used by the current Dockerfile and should be treated as stale until removed or documented.
- Fly configuration declares primary_region = iad; older historical references to mia are stale.
- Backend environment configuration uses CONFIG_USE_ENVIRONMENT_VARIABLES, DATABASE_DRIVER, DATABASE_URL, DATABASE_USER, and DATABASE_PASSWORD. Live Neon connectivity and secret values were not inspected.
- WEB_USER, WEB_PASSWORD, and WEB_REGISTRATION are not established as valid configuration keys in this source. Registration is represented by the server record's registration setting/API.
- The initial user creation path grants administrator status when no users exist; first-account creation must be controlled.
- DATABASE_POSITIONS_HISTORY_DAYS is not a recognized retention key in the inspected source. DATABASE_POSITION_PERIOD is a query/history window setting, not proof of automatic database deletion or retention enforcement.
- The historic traccar-billing proposal is not present as a tracked billing service in the reviewed backend/frontend repositories.
- Built-in account expiry/device limits exist, but do not by themselves implement TRAKL's full prepaid commercial billing and entitlement lifecycle.
- The current frontend ad integration loads the Social Bar before its Pro check; the Pro check gates the native banner only. Missing expiry is treated as active. The pro user attribute is not a secure payment entitlement and requires server-side design and enforcement.
- The historical master-group/onboarding scripts are proposals, not evidence of executed setup. The saved examples lack safe rerun/rollback protections and contain assumptions about attributes and customer grouping that must be corrected before use.
- The sample tracker identifier 88492015 remains a historical test value; live device existence was not verified.

**Not verified:** live Neon connection/schema state, current Fly runtime state, production registration state, live tracker ingestion, current customer/device data, and complete payment/entitlement behavior. Do not infer these from source configuration alone.

### Deployment pipeline changes — 2026-12-15

- .github/workflows/fly-deploy.yml now ignores documentation-only changes (Chatgpt Trakl Handoff/**, docs/**, Markdown/text/PDF files, README/LICENSE, and .github/**) on push.
- Added workflow_dispatch input frontend_ref, defaulting to trakl-production, to deliberately rebuild/deploy a selected frontend branch, tag, or full commit SHA.
- The workflow resolves the selected frontend ref to a commit SHA and passes that SHA as both FRONTEND_REF and FRONTEND_CACHEBUST.
- Added a shared concurrency group with cancel-in-progress false to prevent overlapping production deploys from this workflow.
- Dockerfile now checks out the explicit frontend commit SHA and consumes the cache-bust argument in the frontend clone layer. This addresses the previously observed cached frontend clone/build.
- Workflow commit: f6911cbdf0fcc072a41b75997e1f01e65bc50906.
- Dockerfile pin/cache commit: 94126c357e786f616de7dfe710015183a15f1b69; Dockerfile line-continuation correction: d554611b0571e23f9f40ce4a54e075379b6ccf3d.
- First deployment attempt 49675060283 resolved frontend SHA 960d87a23d0b51f39d9bf4d1ed6d9235e529fe00 but failed during Dockerfile parsing because the multiline RUN continuation was not accepted. The Dockerfile was simplified to a single RUN instruction. The intermediate run 49675076131 was superseded by corrected deployment run 49675243605. Run 49675243605 completed successfully; see the verified deployment acceptance record below.
- Five older documentation-triggered deployment runs had completed with failure before cancellation could be performed. Their Fly remote builds ended with builder RPC Unavailable / EOF errors. They were not cancelled; the connected GitHub action set does not expose a workflow-run cancellation operation. Two later documentation-triggered runs completed successfully before the new path filter was committed. The documentation-only TRAKL.md synchronization commit did not create a deployment run, confirming the new path filter is effective for that update.
- No database, customer records, secrets, or tracker configuration were modified by this work.


### Corrected deployment acceptance — 2026-12-15

**Status: DEPLOYMENT PIPELINE VERIFIED; APPLICATION ACCEPTANCE PARTIAL.**

- GitHub Actions run: [49675243605](https://github.com/nicheTV/TRAKL/actions/runs/49675243605) — completed, conclusion `success` (workflow run 26).
- Backend commit deployed: `883b41b7e777b9aa01bf432cf9370c30dfbf80b5`.
- Workflow resolved frontend branch `trakl-production` to commit `960d87a23d0b51f39d9bf4d1ed6d9235e529fe00` and passed that exact SHA as `FRONTEND_REF` and `FRONTEND_CACHEBUST`.
- Docker build log confirms checkout of that exact frontend SHA and execution of `npm ci && npm run build`; the frontend was not merely reused from the prior cached clone/build layer.
- Fly rolling deployment updated machine `83269df7100408`; machine reached started state and passed Fly's machine health check.
- The job and all listed steps completed successfully. DNS configuration checking was initiated in the captured log; do not interpret this as an independent application-level DNS/web test.
- **Verified:** corrected workflow execution, frontend SHA pinning, fresh frontend dependency/build step, Fly deployment completion, and Fly machine health check.
- **Still unverified:** public web rendering and login, production registration state, live Neon connectivity/query, tracker protocol ingestion on ports 5023/5055, customer/device isolation, billing/entitlement behavior, and end-to-end application acceptance.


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

### TRAKL Family Android / mobile-client source audit — 2026-12-15

**Status: SOURCE AUDIT PARTIALLY COMPLETED; NO APPLICATION OR PRODUCTION CHANGES MADE.**

#### User-reported field verification
- User tested the Android Traccar Client against `https://trakl-server.fly.dev:5055`.
- User reports the client status shows service started, online, and location update; the device/position is visible again in the TRAKL administrator UI.
- This is user-observed end-to-end mobile-client ingestion and UI visibility. Exact server-side event logs and the precise installed app version were not independently inspected.
- User reports screen-off/locked tracking works when a stable interval is configured and battery optimization is exempted.
- User reports very short reporting intervals correlate with apparent instability/stale UI updates; cause is not yet isolated. This is not evidence that the server process itself crashed.
- User's provisional product targets: minimum interval 150 seconds; recommended operating value 200 seconds; initial/default value 300 seconds. These are field-test observations and proposed defaults, not cross-device acceptance results.
- User observed Android 16 location permission and battery-usage telemetry (wake-lock time / wakeups); precise foreground/background permission state has not yet been independently verified from OS settings.

#### Official upstream source inspected
- Official client repository: `traccar/traccar-client`.
- Source revision inspected: `1cf50e845f029264bb53cc158afa72f957f2ba23`.
- Its `pubspec.yaml` declares app version `10.3.0+169` and dependency `traccar_client_sdk: ^1.1.3`.
- The repository does not expose a `pubspec.lock` at the inspected path. Therefore the exact SDK version resolved into a particular APK cannot be inferred from the version constraint alone.
- Official SDK tag inspected: `traccar/traccar-client-sdk v1.1.4`. Its Flutter package version is 1.1.4.
- The inspected client Android Gradle file sets compileSdk 37, minSdk 24, and inherits targetSdk from the Flutter toolchain. The exact targetSdk and the version of the APK installed on the user's test phone remain unverified.
- Links: https://github.com/traccar/traccar-client/tree/1cf50e845f029264bb53cc158afa72f957f2ba23 ; https://github.com/traccar/traccar-client-sdk/tree/v1.1.4

#### Android permissions and service lifecycle found in SDK v1.1.4
- SDK manifest declares `ACCESS_FINE_LOCATION`, `ACCESS_BACKGROUND_LOCATION`, `ACTIVITY_RECOGNITION`, `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_LOCATION`, `POST_NOTIFICATIONS`, `RECEIVE_BOOT_COMPLETED`, and `WAKE_LOCK`.
- The tracking service is declared with `android:foregroundServiceType="location"`.
- SDK permission flow requests fine location and background location; notification and activity-recognition permissions are also included in the foreground request flow but the callback's hard failure check is fine-location denial. Activity recognition is skipped if not granted. The foreground service has a non-notification fallback path; reliable transparent foreground operation should retain the persistent notification and user-granted location permissions.
- SDK boot receiver handles `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`; the foreground service returns `START_STICKY` after successful foreground startup. This is supported recovery, not a guarantee against force-stop, user revocation, OEM restrictions, or all Android lifecycle termination.
- Battery optimization helper checks `isIgnoringBatteryOptimizations` and opens Android's battery-optimization settings screen once. It does not silently grant an exemption.
- Partial wake lock is acquired while tracking is enabled and not paused, and released when paused/stopped. It keeps the CPU awake during active tracking; it does not remotely power on or wake a powered-off phone. Default SDK setting is false.

#### Location settings semantics — important implementation detail
- SDK default location config: accuracy MEDIUM, distance 75 metres, interval 300 seconds, angle 0 degrees, stop detection enabled, stop timeout 60 seconds, stationary radius 100 metres, heartbeat interval 0.
- The client UI exposes Interval on Android when Distance is zero (or when accuracy is HIGHEST); Angle is exposed only for HIGHEST accuracy.
- SDK effective config forces distance and interval to zero for HIGHEST accuracy. If distance is greater than zero, interval is forced to zero. Therefore a timed 150/200/300-second reporting mode must use distance=0 and a non-HIGHEST accuracy preset (HIGH or MEDIUM); HIGH maps to high-accuracy provider priority while retaining the timed interval. HIGHEST is a different mode and does not honor the configured time interval.
- Distance is a minimum movement threshold in metres; Angle is a heading-change threshold in degrees. These are upload filters, not remote wake-up controls.
- Location filtering accepts the first position and later positions when a configured time, distance, or angle trigger is met. Heartbeat positions are separately accepted.
- The SDK does not clamp the interval to 150 seconds in the inspected source. The proposed TRAKL minimum would need to be enforced in our own app UI/config validation and managed-configuration path, not assumed to exist upstream.
- Short-interval instability remains unproven as a root-cause issue. Investigate client sampling, filter behavior, buffering/upload queue, server-side position filters, network behavior, and UI refresh separately before attributing it to a server crash.

#### Android push commands and server compatibility
- Official client `lib/push_service.dart` handles incoming Firebase data commands: `positionSingle` (request one fix/upload), `positionPeriodic` (start tracking), `positionStop` (stop tracking), and `factoryReset` (clear the app password).
- Client registers for Firebase messaging and uploads its notification token to the configured server URL using a form POST containing `id` and `notificationToken`.
- TRAKL's OsmAnd decoder accepts `notificationToken` and stores it on the device. TRAKL has Firebase/Traccar push command senders whose supported command lists match the four client command types.
- TRAKL's sender selection requires a device notification token and a configured Firebase service-account setting (`command.client.serviceAccount`) or Traccar push key (`notificator.traccar.key`). Presence/configuration of these values in the live Fly environment has NOT been verified; do not assume remote commands currently work.
- The Android client does not implement a general `wakeUp` command. `positionSingle` is the viable existing remote-refresh primitive, subject to FCM delivery, permissions, OS restrictions, token registration, and server push configuration. It cannot turn on a powered-off phone.
- The SDK HTTP uploader logs HTTP response status and checks success; it does not parse a queued command from the HTTP response body. Treat FCM as the existing client command channel, not a presumed HTTP-response command channel.
- Parent-facing commands must be narrowly authorized and transparent. Do not expose administrator command privileges directly to parent accounts.

#### Relevant upstream fixes and regression history
- SDK changelog includes fixes for a persistent position-queue schema crash loop (1.0.5), permission-revocation crashes (1.0.6), Android tracking stuck active (1.0.12), distance filtering (1.1.2), and stationary heartbeat filtering (1.1.3), plus Android foreground-service sticky restart hardening.
- These fixes exist in the inspected upstream source history; the installed APK's exact SDK resolution is not known until its version/build is identified.

#### Audit boundaries / no changes
- No TRAKL application source, Android client source, Fly configuration/secrets, database, accounts, devices, or production settings were modified.
- No commands were sent to the test phone.
- Live Firebase credential presence, live notification-token registration, and actual command delivery remain unverified.
- Parent/child account creation and tenant isolation remain unconfigured/unverified.

## 06 — Outstanding Work / Verification Backlog

This is a verification backlog, not a claim that each item is broken.

1. Complete deeper semantic review of all four converted TRAKL handoff text files; the production-critical targeted reconciliation is recorded in Section 05, but full line-by-line review remains outstanding.
2. Verify the exact Traccar source version and fork divergence.
3. Inspect the complete backend and frontend repository structure before feature work.
4. Perform safe production smoke tests beyond Fly's deployment health check: public web access, controlled login/registration-state inspection (avoid first-user administrator creation), database connectivity, and tracker listener/ingestion. Confirm effective runtime configuration without exposing secrets.
5. Verify Neon schema/migration state and database connectivity using safe, read-only inspection first.
6. Map authentication, user/account, group, device, and API authorization boundaries.
7. Redesign and verify advertising integration and Pro entitlements; current frontend-only checks are insufficient for commercial enforcement.
8. Rebuild the master-group/onboarding operation as a reviewed, idempotent, preflight-checked procedure with tenant-safe grouping and recovery behavior; do not execute the historical scripts as-is.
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
| Build the branded frontend into the backend image | Current Dockerfile couples frontend build and backend deployment; deployment now pins an explicit frontend commit SHA |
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

### 2026-12-15 — Production smoke tests: web, database health, and TCP listeners

- User executed live checks against `https://trakl-server.fly.dev/`: public web endpoint returned HTTP 200.
- User executed `https://trakl-server.fly.dev/api/health`: returned HTTP/2 200 with body `OK`. Source inspection established that this endpoint checks message-health statistics and performs a database query for the server record; this is positive evidence of application health and database read connectivity at test time.
- User tested `trakl-server.fly.dev:5023`: TCP connection succeeded. This verifies network reachability of the configured tracker listener, not tracker protocol acceptance or GPS ingestion.
- User tested `trakl-server.fly.dev:5055`: TCP connection succeeded. This verifies network reachability of the configured client listener, not protocol-level operation or device ingestion.
- Production smoke-test status: public HTTPS web, application health/database read check, TCP 5023, and TCP 5055 are VERIFIED at the time of testing. End-to-end tracker/client authentication, message ingestion, position persistence, and UI display remain UNVERIFIED.
- No account was created, registration setting changed, customer record modified, or test tracker payload sent during these checks.


### 2026-12-15 — Historical-source reconciliation and deployment pipeline hardening

- Performed targeted review of all four converted source transcripts and compared production-critical claims with current backend/frontend source and deployment configuration.
- Recorded corrections concerning Traccar configuration keys, initial administrator creation, position-history versus data retention, Pro/ad behavior, proposed billing, and master-group scripts.
- Confirmed backend/frontend version alignment at 6.18.1 and frontend default branch trakl-production.
- Updated Fly deployment workflow to filter documentation-only pushes, allow deliberate manual frontend-ref deployments, and serialize production deploys.
- Updated Dockerfile to pin the frontend build to a resolved commit SHA and invalidate the frontend clone cache when that SHA changes.
- Inspected five stale documentation-triggered runs: all had completed with Fly remote-builder RPC EOF failures before cancellation was available/necessary. The connector does not expose a cancellation operation.
- The first corrected deployment attempt (49675060283) failed at Dockerfile parsing; the single-line RUN correction was committed as 883b41b7e777b9aa01bf432cf9370c30dfbf80b5.
- Final corrected deployment run 49675243605 completed successfully. Logs confirm the workflow resolved and checked out frontend commit 960d87a23d0b51f39d9bf4d1ed6d9235e529fe00, executed `npm ci && npm run build`, deployed Fly machine 83269df7100408, and passed Fly's machine health check. DNS configuration checking was initiated; the available log excerpt confirms the machine check passed. This verifies the deployment pipeline and frontend rebuild path, but not full application acceptance or live database/tracker behavior.
- No database, customer data, secrets, or tracker configuration were modified.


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

### 2026-12-15 — TRAKL Family mobile ingestion and Android client source audit

- User reported the Android Traccar Client service started, online, and reporting location updates to the configured production port 5055; the device/position was visible in the TRAKL administrator UI. Record this as user-observed end-to-end mobile ingestion/UI visibility, with exact server logs and installed APK version still uninspected.
- Recorded field observations: very short intervals correlated with apparent stale-update/instability behavior; proposed TRAKL interval targets are 150-second minimum, 200-second recommended, 300-second initial default. Root cause and cross-device behavior remain unverified.
- Inspected official Traccar Client source revision 1cf50e845f029264bb53cc158afa72f957f2ba23 (app version 10.3.0+169) and official traccar-client-sdk tag v1.1.4.
- Confirmed upstream SDK already declares fine/background location permissions, location foreground-service type, boot/package-replacement receiver, sticky service restart, battery-optimization settings prompt, optional partial wake lock, location filters, and Firebase client command handling.
- Identified critical interval semantics: distance > 0 disables timed interval; HIGHEST accuracy forces interval and distance to zero. Timed interval configuration therefore requires distance=0 and a non-HIGHEST preset. HIGH accuracy is a candidate for timed precise-location mode.
- Confirmed existing FCM client command set is positionSingle, positionPeriodic, positionStop, and factoryReset. TRAKL backend contains compatible push senders and notification-token registration logic, but live Firebase credential configuration and token registration were not verified.
- Clarified that remote positionSingle is a possible FCM-triggered refresh, not a generic device wake-up and not a way to power on a phone. Wake lock keeps CPU awake during active tracking.
- No application code, production configuration, database, customer/account/device records, or device settings were changed. No deployment or command test was run.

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
- **Frontend build branch default:** `trakl-production`; workflow resolves and pins the selected frontend commit SHA for each deployment.
- **Deployment app:** `trakl-server` on Fly.io.
- **Database:** Neon PostgreSQL (reported; live state not revalidated in this baseline).
- **Immediate objective:** Complete TRAKL Family Android source/version and FCM runtime-configuration verification; then design the transparent branded client and parent-facing device-health/command architecture. Mobile-client ingestion to port 5055 has been user-observed in the administrator UI.
- **Latest verified deployment:** Run 49675243605 succeeded for backend commit 883b41b7e777b9aa01bf432cf9370c30dfbf80b5. Frontend commit 960d87a23d0b51f39d9bf4d1ed6d9235e529fe00 was explicitly checked out and freshly built; Fly machine health check passed.
- **Next action:** Ask the user for the installed Traccar Client app version shown in its About screen; compare it with upstream source revision 1cf50e845f029264bb53cc158afa72f957f2ba23 and SDK v1.1.4. Inspect live FCM command configuration without exposing secret values, then prepare a bounded TRAKL Family implementation plan. Do not change production configuration or send commands until the command path is verified and approved.
- **Project exclusions:** Do not inspect, reference, modify, or use `nicheTV/fiwi-wifi-app` or `nicheTV/fiwi-wifi-device`.

---

*End of TRAKL master record.*

---

## 12 — Current decision and handover update (2026-12-16)

**This section is the latest authoritative workstream status. Where older next-session checklists conflict with it, follow this section.**

### Product and monetization decisions

- TRAKL is to launch **without advertising anywhere in the product**. This includes Social Bar and native banner surfaces.
- Do not require a pro attribute or paid subscription merely to remove advertising. Treat the historic pro/ad-bypass implementation as legacy and not a launch requirement.
- Advertising and monetization beyond the existing commercial service model are deferred until the product has a substantial onboarded customer base and the owner explicitly reopens the decision.
- Any future premium subscription must provide substantive premium services; ad removal alone is not an acceptable premium proposition.
- This is an approved product direction, not an implemented code change. Source audit and a concrete, reviewed implementation plan must precede ad-loading changes. Inspect all ad injection paths, scripts, SDKs and network requests; hiding a banner or removing a user attribute is insufficient.

### Family tracking and camera boundary

- Further TRAKL Family GPS-tracking changes are **PAUSED** until the owner has a better network connection and can repeat controlled testing. Preserve current app/backend tracking settings for a comparable retest; do not tune intervals, heartbeat, filters, or server settings in the meantime.
- The latest recorded test configuration is location interval **300 seconds**, heartbeat **120 seconds**, and distance threshold **75 m**. The user observed positions arriving in the administrator UI, updated fix times, and position replay; intermittent gaps remain unexplained. Connectivity/VPN is a possible factor, not a confirmed root cause.
- The camera feature is **DEFERRED**. Do not investigate or implement it in this workstream. The dashboard's historical Live View item may refer to a camera attached to vehicle-tracking hardware rather than a phone camera; that interpretation is not yet verified. Any future emergency camera capability must be transparent, permission-based, and visibly active. No covert or silent camera activation.
- Family app tracking and camera work are separate from the current backend customer/security architecture work. Do not conflate or change the Family app while progressing the backend audit.

### Active backend workstream — customer, account and access architecture

The owner has approved moving forward with a security-first design for TRAKL's customer, user, group, fleet and device management. The agreed principle is: **adding the 100th customer should be no harder or less secure than adding the first.**

Conceptual business lines remain retail vehicle tracking, commercial fleets, and Family tracking. The target model must distinguish:
1. **Ownership** — who owns the physical tracker/phone or vehicle relationship.
2. **Access** — which authenticated people can view or manage which resources.
3. **Entitlement** — whether paid service is active, expired, suspended, in grace, renewed or cancelled.

Design requirements:
- Enforce customer/tenant boundaries on the server, not merely in frontend visibility.
- Treat group hierarchy as an organizational primitive until inheritance semantics are proven safe. Do not grant customer access to broad category/parent groups by default.
- Keep customer-specific resource assignments explicit and least-privilege.
- Model retail customers, commercial fleet owners/admins and limited fleet operators, and Family owners/parents/guardians without prematurely overbuilding roles.
- Keep physical hardware ownership distinct from prepaid service expiry and renewal.
- Include auditable device assignment/reassignment and lifecycle transitions.
- Reuse Traccar's existing user, group, device and permission primitives where safe; add only missing TRAKL-specific business layers.
- Do not introduce a custom authentication system or billing service without evidence that existing mechanisms cannot safely support the requirements.

### Audit findings and next engineering action

The read-only review so far identified Traccar's existing administrator/manager model, user/device limits, expiry fields, group hierarchy, and explicit user-to-group/user-to-device permissions. These are useful primitives but do not constitute a complete TRAKL customer, subscription or entitlement model. PermissionsService.java and the user/device/group resource enforcement paths are central to the next review.

The historic master-group/onboarding scripts are proposals, not evidence of executed production setup. They must not be run or copied without a fresh review; prior examples lack adequate idempotency/rollback protections and contain assumptions about attributes and grouping.

**Next action (read-only):** finish source-level review of PermissionsService, UserResource, DeviceResource, GroupResource, user/group models and storage permission conditions; inspect the TRAKL-web user/group/device screens and all ad-loading code; inspect legacy onboarding scripts and relevant permission tests. Then produce a permission matrix, target customer hierarchy, lifecycle design and minimal implementation plan for owner review.

**No production schema, customer data, access control, billing, ad loading, configuration or deployment changes are authorized by this decision or have been made as part of this audit.** Obtain explicit approval before consequential schema, production access-control, customer-data, billing or deployment changes.

### Current handover snapshot

- **Active:** read-only backend security/customer architecture audit and design.
- **Paused:** Family GPS tracking changes pending better connectivity and repeat test.
- **Deferred:** camera feature and all camera investigation.
- **Launch decision:** ad-free product; no Pro tier solely for ad removal.
- **No changes made:** no production DB/schema, customer records, permissions, billing, app source, camera, or deployment changes in this workstream.
- **Do not resume from stale Family FCM checklist as the immediate priority.** The current backend customer/security audit takes precedence; Family runtime work resumes only after the owner can retest and explicitly returns to it.
---

## 13 — Read-only customer and authorization audit checkpoint (2026-12-16)

**Audit scope:** backend authorization/resource paths, group inheritance SQL, user/device models, frontend management surfaces, ad injection path, and historical onboarding examples. This was source inspection only; no code, runtime, database or production state was changed.

### Backend authorization behavior confirmed

Source reviewed on trakl-production:
- src/main/java/org/traccar/api/security/PermissionsService.java
- src/main/java/org/traccar/api/resource/UserResource.java
- src/main/java/org/traccar/api/resource/DeviceResource.java
- src/main/java/org/traccar/api/resource/GroupResource.java
- src/main/java/org/traccar/api/resource/PermissionsResource.java
- src/main/java/org/traccar/api/resource/SessionResource.java
- src/main/java/org/traccar/api/BaseObjectResource.java
- src/main/java/org/traccar/api/SimpleObjectResource.java
- src/main/java/org/traccar/api/ExtendedObjectResource.java
- src/main/java/org/traccar/model/User.java
- src/main/java/org/traccar/model/Device.java
- src/main/java/org/traccar/model/Group.java
- src/main/java/org/traccar/model/GroupedModel.java
- src/main/java/org/traccar/model/Permission.java
- src/main/java/org/traccar/storage/query/Condition.java
- src/main/java/org/traccar/storage/DatabaseStorage.java
- src/main/java/org/traccar/storage/Storage.java

Findings:
- Administrator is a global bypass in the core permission checks. Do not use administrator accounts as ordinary customer or support identities.
- A user is considered a manager when userLimit is non-zero. A positive userLimit caps managed-user creation; a negative non-zero value is effectively uncapped in the reviewed creation path. Manager is a Traccar capability, not a TRAKL business role.
- Manager-created users receive an explicit User-to-ManagedUser permission link. Manager access to another user is checked against that relationship. The session endpoint also uses this check for login-as-user; the frontend exposes that action to managers and the backend logs the login event. Manager status therefore carries account-management and impersonation capability and must not be assigned casually to support staff.
- Sensitive user fields including administrator, temporary, deviceLimit, userLimit and login are administrator-restricted in checkUserUpdate. Other managed-user restriction fields have separate manager checks. Managers cannot simply promote their managed users to administrators or managers through the ordinary update path.
- UserResource creation has two distinct paths: manager-created managed users, or public/self-registration when server registration is enabled. The current live registration setting has not been verified. Verify it before customer onboarding; do not infer it from historical scripts.
- DeviceResource and the generic object resources apply server-side permission conditions. Device lookup/listing is permission-filtered; a frontend-hidden item is not the security boundary.
- PermissionsResource allows administrators to read raw permission links. Link/unlink operations also support non-admin actors when they can access both endpoint objects and are not blocked by read-only restrictions. Link/unlink operations are action-logged and permission caches are invalidated. This is generic object-sharing behavior, not a TRAKL role policy.
- GroupResource is a thin SimpleObjectResource over the generic base CRUD implementation. Group creation, updates and deletion use the shared permission checks and audit logging; there is no separate TRAKL customer/fleet policy in this resource.

### Group inheritance — security-critical confirmed behavior

- Group and device are GroupedModel types. Condition.Permission includes group expansion when either side of the permission relationship is a GroupedModel, unless the caller explicitly requests excludeGroups().
- DatabaseStorage builds the inherited permission query from a group, its direct child groups and its grandchild groups. Storage.MAX_GROUP_DEPTH is 3, and BaseObjectResource rejects group trees deeper than that.
- A user granted access to a parent group can therefore inherit access to descendant groups and devices assigned within that descendant hierarchy. This is intentional Traccar behavior, not a speculative risk.
- Some API list operations deliberately use excludeGroups() when showing direct links; do not confuse those direct-link screens with the effective inherited access set.
- Design consequence: never grant an ordinary customer a shared Retail, Commercial or Family category parent. Use a customer-specific group boundary. A broad parent permission can expose multiple customers beneath it. Internal staff access must be deliberately scoped and audited.
- A workable maximum-depth pattern may be business-line category → customer group → optional customer sub-group, with devices assigned at the customer or sub-group level. A customer should receive permission only to its own customer group, not the business-line parent. Validate the final structure against every API query before implementation.

### Existing model limits — ownership and entitlement are not complete

- User has expiry, disabled, deviceLimit, userLimit and operational restriction fields. Device independently has expiry and disabled fields and belongs to a group through groupId.
- The reviewed User and Device models do not provide a complete TRAKL customer/company/family entity, legal hardware ownership record, paid-service ledger, renewal history, grace-period state, or auditable subscription lifecycle.
- User expiration and Device expiration are separate platform fields. Neither should be assumed to implement the commercial prepaid service lifecycle without tracing the actual enforcement behavior and renewal workflow.
- Device group membership is organizational/access metadata, not proof of legal ownership of the physical tracker or vehicle.
- Preserve the distinction between customer/account, person/login, resource access, physical asset ownership and service entitlement in the target design.

### Frontend management and advertising audit

Frontend repository inspected: nicheTV/TRAKL-web, branch trakl-production.

Management UI findings:
- Existing generic screens include UsersPage/UserPage, GroupsPage/GroupPage, DevicesPage/DevicePage and user/group/device connection pages.
- The user editor exposes platform fields such as expirationTime, deviceLimit, userLimit, disabled and restriction flags. Group and device pages expose group assignment and standard connection management.
- These are generic Traccar administration screens. No complete TRAKL customer onboarding, fleet-company record, guardian relationship, hardware ownership or prepaid entitlement workflow was identified in the inspected screens.
- Frontend permission hooks determine which controls are shown, but server-side PermissionsService/resource checks remain authoritative.

Advertising findings:
- index.html loads /trakl-ads.js as a page-level script before the React application entry point.
- public/trakl-ads.js injects the Social Bar external script immediately, before any Pro check. Its own comment says it appears on login and dashboard pages.
- The script separately checks /api/session and only uses the Pro flag to suppress the native banner. A missing expirationTime is treated as an active subscription for that check. This does not suppress the Social Bar.
- The native banner and its external script are injected later by timers when the user is not considered Pro and is not on the login page. The banner includes an external pause-ad link and browser localStorage state.
- Therefore the historic Pro logic does not provide an ad-free experience. The approved ad-free launch requires removal/disablement of the page-level ad loading path and verification that no other ad injection or external ad requests remain. No ad code was changed in this audit.

### Historical onboarding examples — DO NOT EXECUTE

The continuation transcript contains proposed browser-console scripts that create global business-line groups, a sample fleet group and a sample Android device; modify global server settings including registration; and provide a reusable retail onboarding script.

Risks identified:
- The business-line parent-group design would be unsafe if customer permissions were granted at that broad parent level because group access inherits to descendant groups/devices.
- The scripts mix platform setup, global server configuration, sample-device creation, customer creation, device creation and permission linking in one operation.
- The reusable example includes hardcoded sample identity/credential/device values and a Pro attribute, and assumes a fixed 97-day expiry/grace rule. These are historical examples, not approved current customer data or commercial policy.
- The examples do not provide safe idempotency, reliable duplicate detection, transactional rollback, a dry-run plan, or a reconciliation report. One helper does not consistently check HTTP success before continuing.
- The test device identifier used in the example remains unverified as a live device.
- Do not run, copy, or adapt these scripts. Build a reviewed, idempotent onboarding workflow only after the permission matrix and lifecycle design are approved.

### Test coverage and verification limits

- The recursive source tree review did not identify dedicated API/resource authorization tests under src/test/java/org/traccar/api, nor focused PermissionsService/UserResource/GroupResource/DeviceResource permission tests. The visible test suite is heavily oriented toward protocol decoders, handlers and supporting utilities.
- No automated tests or builds were run as part of this read-only checkpoint. This is a source audit, not a proof of runtime authorization correctness.
- Live database contents/schema, live registration state, current customer/device assignments, effective production permission rows, and production runtime behavior remain unverified.

### Next audit tasks

1. Complete a focused review of remaining API endpoints that expose users, devices, positions, reports, commands, exports and media, identifying where tenant isolation depends on shared permission helpers versus custom endpoint logic.
2. Review frontend permission hooks and all ad-related references/entry points, then prepare a complete ad-free implementation change list without modifying code yet.
3. Prepare the first TRAKL role/resource permission matrix and onboarding lifecycle proposal. Keep customer group permissions isolated; distinguish fleet owner/admin, limited operator, retail owner, Family owner/guardian and internal staff capabilities.
4. Define negative authorization test cases before implementation: customer A cannot enumerate/read/export/control customer B resources; a category parent grant is never accidentally assigned to customers; users cannot elevate their own limits/roles; and expired/suspended service cannot silently be treated as active entitlement.
5. Present the design and implementation sequence for owner approval before any schema, access-control, customer-data, billing, ad-loading or deployment changes.
### Extended API boundary review — 2026-12-16

Additional endpoints inspected after the initial checkpoint:
- PositionResource.java
- ReportResource.java
- CommandResource.java
- EventResource.java
- AuditResource.java
- VideoStreamResource.java
- ShareResource.java
- StatisticsResource.java
- helper/model/DeviceUtil.java
- api/signature/TokenManager.java

Findings and remaining cautions:
- Position endpoints check access to the relevant device before returning or mutating position-related data; position exports also apply report restrictions and device permission checks.
- Report endpoints pass the authenticated user ID and selected device/group IDs to report providers and enforce the disableReports restriction. The provider-level filtering should still be traced before declaring report/export tenant isolation fully audited.
- Event lookup checks permission to the event's device. Video stream playlist and segment endpoints also check permission to the target device.
- Audit and statistics endpoints inspected require administrator access.
- Group-wide command dispatch checks access to the selected group and uses DeviceUtil.getAccessibleDevices(), which first obtains devices accessible to the current user and then narrows them to the selected group hierarchy. This is an important server-side boundary to preserve.
- CommandResource.send applies the limitCommands restriction in the branch that submits a new/custom command (entity id <= 0). In the branch that sends an existing saved command (entity id > 0), the inspected method checks permission to the saved command but does not call the same limitCommands restriction. Treat this as an unresolved authorization-policy question; do not rely on limitCommands alone to block every command path until its intended semantics are confirmed and focused tests cover both branches.
- ShareResource creates temporary, read-only share users with a permission to a device or group. A group share can inherit access to descendant groups/devices, so sharing a broad category parent would expose the resources below it. Share links are separately signed access tokens; TokenManager applies a default seven-day expiry when no explicit expiry is supplied. The share feature also has a server-level disable setting, whose live value has not been verified.
- ShareResource does not call LogAction for share creation/removal in the inspected implementation, unlike the explicit permission-link/unlink paths. Verify whether another audit mechanism captures share lifecycle events before using sharing for customer-facing workflows or support access.
- The ShareResource's temporary share account is marked read-only and has command/report restrictions derived from the source user's restrictions and server configuration. This is a separate access path from normal customer accounts and must be included in the future threat model.

### Revised audit status

- Core user/device/group permission and inheritance behavior: **SOURCE-REVIEWED**; runtime/customer-isolation acceptance remains unverified.
- Position, event and video stream access checks: **SOURCE-REVIEWED** at the endpoint level.
- Report/export provider filtering: **PARTIALLY REVIEWED**; provider internals remain to be traced.
- Command authorization: **PARTIALLY REVIEWED**; saved-command limitCommands behavior requires a deliberate policy decision and focused tests.
- Public share links: **SOURCE-REVIEWED**; group inheritance and auditability need explicit product policy.
- No automated permission tests were run or added. No production settings, data, access rules, ad scripts or deployments were changed.
### Entitlement-related platform expiry behavior — 2026-12-16

Further source inspection traced expiration behavior through LoginService, Disableable, DeviceLookupService, ConnectionManager, TaskExpirations and report providers.

- User expiration is enforced through Disableable.checkDisabled(), which rejects disabled or expired users. LoginService calls this when authenticating/resolving a user session. AsyncSocketServlet also caps the WebSocket lifetime at the earlier of the access-token expiration and the user's expirationTime.
- Device expiration is independently enforced through DeviceLookupService and ConnectionManager.checkDeviceSession(), which call Device.checkDisabled(). An expired/disabled hardware device is rejected during device lookup and checked again for an existing connection session.
- TaskExpirations runs hourly and sends configured user/device expiry notification emails at the expiration moment or reminder offset. It does not create a billing record, payment state, grace period, renewal event, or customer lifecycle record.
- The platform's expirationTime fields are therefore meaningful enforcement controls, but they are not a complete TRAKL entitlement system. User expiry blocks the user account's authentication path; Device expiry blocks the tracker connection path. They do not represent legal hardware ownership, subscription history, partial payments, service reinstatement, grace-period policy or audit-ready commercial transactions.
- Do not set both user and device expiry blindly during onboarding/renewal. The intended behavior must be designed: for example, a customer may own hardware while the service entitlement expires, and an authorized user may need access to account/billing history after tracking service suspension. The correct control may require a TRAKL entitlement layer rather than overloading both Traccar expiry fields.

### Report-provider isolation review completed

- Combined, trips, events, geofence and device report providers were inspected. The providers use DeviceUtil.getAccessibleDevices() or equivalent user-scoped device permission queries before retrieving report data.
- ReportUtils.getObject() resolves related objects such as geofences and maintenance records through a user-scoped Permission condition.
- This confirms source-level tenant filtering for the reviewed report-provider paths. Runtime cross-customer export tests remain outstanding.

### Additional product/security policy items to resolve in design

1. Define whether customer-facing share links are allowed at launch. They are a separate temporary-user/token access path, and group shares inherit to descendants. If retained, restrict shareable scope, require explicit expiry policy, and add auditable create/revoke events.
2. Resolve the saved-command authorization question: limitCommands is not checked in the existing saved-command branch of CommandResource.send(). Establish the intended rule for all command types and add tests before assigning no-command roles.
3. Decide whether expired customers may retain read-only access to historical reports, invoices and account information. Current Traccar expiry controls are account/device connection gates, not a complete commercial service-state policy.
4. Confirm live server registration and device-sharing settings from the deployed server record before onboarding. Source defaults or old scripts are not evidence of live values.

**No tests were run, and no production or application changes were made during this additional source review.**
---

## 14 — Family role clarification and repeatable customer provisioning direction (2026-12-16)

### Owner clarification — Family adults do not manage users

The owner clarified that a Family account does **not** need a Family Owner/Family Manager role with user-management authority. Parents and guardians are the authorized adults; they need access to the family resources they are permitted to see, not broad authority to create/manage other users.

Design direction:
- Represent the household as a customer/account container and its own isolated customer group.
- Represent each parent/guardian as an ordinary authenticated user, associated with the household and explicitly granted access to the appropriate child devices/resources.
- Child phones are device records associated with the household; do not create elevated child user accounts merely to support tracking.
- Parent/guardian users must not receive Traccar manager status or userLimit merely because they are adults in a family account.
- Initial family setup, adult invitations, revocation and changes to adult access should be handled by TRAKL-controlled provisioning/admin workflows initially.
- If a future product requirement calls for parents to invite another guardian, implement a narrowly scoped invitation action with approval/audit controls. Do not solve that by granting broad Traccar manager permissions.
- A household may have multiple parents/guardians. Their access should be independently grantable and revocable without transferring ownership of the physical phone/device.

### Repeatable provisioning — templates, not dummy production accounts

The owner wants adding customers, users, groups and devices to be simple and repeatable. Adopt reusable onboarding templates/profiles rather than pre-creating empty customer records or placeholder users/devices in production.

Initial template types:
1. Retail customer.
2. Commercial fleet.
3. Family household.

A template defines the intended customer/account type, safe group structure, default roles/capabilities, initial user association, resource assignment rules and required setup fields. Selecting a template should eventually create a real customer through an idempotent, auditable provisioning workflow; it must not create cross-customer parent-group permissions.

Template/provisioning requirements:
- Separate the reusable template definition from each real customer instance.
- Use one customer-specific security boundary per customer; category groups are organizational only and are never granted to customer users.
- Make provisioning idempotent: retrying the same request must not create duplicate customers, users, groups or device links.
- Provide a dry-run/preview, validation, explicit confirmation, audit record and recoverable failure handling.
- Allow adding another user or device to an existing customer without rebuilding the customer or changing unrelated permissions.
- Keep user access, device assignment, legal hardware ownership and service entitlement as separate records/concerns.
- Do not seed production with fake customers or placeholder accounts as a shortcut.

### Updated role direction

- TRAKL administrator: global platform administration.
- Internal support/operator: non-admin identity with explicit, least-privilege, auditable customer access; no manager/impersonation capability by default.
- Retail customer: standard user limited to their own customer resources.
- Commercial fleet owner/admin: business role; whether any account-management capability is needed must be defined narrowly. Do not assume Traccar manager is the correct implementation because it includes managed-user and login-as-user capabilities.
- Fleet dispatcher/operator: standard user with explicitly scoped fleet resources and operational restrictions.
- Family parent/guardian: standard user, not manager; explicitly associated with the household and permitted child devices.
- Family child phone/tracker: device record assigned to the household; no elevated login required for the tracking relationship.

These are design decisions/directions, not implemented roles, templates, schema or provisioning code. Continue source/design review and obtain approval before schema, production access-control, customer-data, billing or deployment changes.

---

## 15 — Customer architecture, authorization model and provisioning design checkpoint (2026-12-16)

This section records the next design checkpoint following the read-only continuation audit. It is an architecture proposal, not an implementation approval.

### Additional source-review findings

Frontend:
- `src/common/util/permissions.js` defines `useManager()` as administrator OR non-zero `userLimit`. This is a Traccar platform concept, not a TRAKL business role.
- `UsersPage.jsx` uses manager status for login-as-user and connection actions. `UserPage.jsx` exposes manager-dependent controls; deviceLimit and userLimit editing are administrator-only in the inspected UI.
- `DevicesPage.jsx` and `DevicePage.jsx` use manager status for certain user/connection controls.
- The frontend's visibility checks do not replace backend authorization. A TRAKL business role must be translated into narrowly enforced backend capabilities; do not make a person a Traccar manager merely to reveal a UI action.

Advertising:
- `index.html` loads `/trakl-ads.js` before the application module.
- `public/trakl-ads.js` immediately injects an external Social Bar script, including on login, then separately schedules native banner injection.
- The legacy `pro` check only suppresses the native banner after a session response; it does not prevent the immediate Social Bar injection. A local-storage pause control is also present.
- The approved ad-free launch therefore requires removing/disabling the page-level ad loader and auditing all remaining injection paths/network requests. Hiding a banner or retaining the old Pro check is insufficient. No ad code was changed.

Backend endpoint review:
- Calendar, driver, geofence, maintenance and order resources use Traccar generic object-resource classes whose list/single-object/edit paths apply permission checks. Their effective access still needs customer-isolation tests.
- Notification sending to other users calls `checkManager`; do not give ordinary family guardians or fleet users manager status to obtain notification administration.
- Reviewed report and export entry points apply report restrictions and pass the requesting user ID to providers. Previously reviewed providers use accessible-device permission filtering. Runtime cross-customer export tests remain outstanding.
- Event lookup checks permission to the event's device. Video playlist and segment requests check device permission.
- Command sending checks device access and logs dispatch. The saved-command branch and custom-command branch do not apply `limitCommands` identically; settle policy and test before treating this restriction as comprehensive.
- ShareResource creates temporary read-only share users with device/group permission links. Group shares inherit access to descendants. Create/revoke audit logging was not found in the inspected methods. Recommend customer-facing share links remain disabled/deferred at launch until explicit scope, expiry and audit policy is implemented.
- This is a source review only. It does not prove live settings or runtime tenant isolation.

### Customer and resource architecture — proposed

Preserve Traccar's existing users, groups, devices and permission links as the tracking/resource engine. Add a minimal TRAKL business layer that records customer identity, memberships, explicit resource assignments, asset ownership, service entitlement and reusable templates.

Conceptual entities:
1. `trakl_customers`: stable customer ID, customer type (retail/commercial/family), display/legal identity, lifecycle status and timestamps.
2. `trakl_memberships`: customer ID, Traccar user ID, TRAKL business role, membership status and lifecycle timestamps. A user can have multiple customer memberships only if the product explicitly permits it.
3. `trakl_resource_assignments`: membership (or user) ID, resource type, Traccar resource ID, assignment scope/status and timestamps. Define whether a customer-level group assignment or individual device assignment is appropriate for each role; do not silently widen scope.
4. `trakl_asset_ownership`: customer/owner identity, Traccar device ID, ownership status, acquisition/transfer dates and evidence/reference metadata. This records legal hardware ownership, not tracking permission.
5. `trakl_entitlements`: customer ID, service/product type, entitlement state, effective start/end, renewal/suspension history and audit metadata. It must not be reduced to Traccar user/device expiration fields.
6. `trakl_templates`: template type, version, configuration, activation status and timestamps. Initial templates: Retail, Commercial Fleet and Family Household. Templates are definitions, never dummy customer/user/device rows.
7. `trakl_provisioning_operations` (operational/idempotency record): idempotency key, operation/template/customer reference, status, result metadata, failure/recovery state and audit timestamps. Assess whether this should be a permanent table or an existing job/audit facility can safely provide the same guarantees before implementation.

Use foreign keys to TRAKL customer/membership records and stable Traccar numeric IDs where appropriate. Avoid duplicating Traccar user/device/group core attributes. Define uniqueness constraints, deletion behavior, indexes, retention and migration rollback before writing the migration. Customer and membership records should generally be deactivated/soft-retired rather than hard-deleted when financial, ownership or audit history depends on them.

### Customer isolation and Traccar group rules

- Every actual customer gets a distinct customer-specific Traccar group/security boundary.
- Retail, Commercial and Family category/template names are organizational classifications only. Never grant a normal customer permission to a shared category parent.
- Traccar group permission inheritance includes descendant groups/devices. A permission to a customer-specific root group may intentionally expose that customer's descendants; it must never expose another customer's resources.
- Commercial subgroups may exist beneath the company's own root group. Only the company's authorized memberships may receive that root permission.
- For roles requiring narrower access, use explicit resource assignments rather than broad group permission.
- Group/device assignment is access/organization metadata, not proof of legal ownership.

### Initial role/capability direction

- TRAKL platform administrator: global administration; tightly controlled.
- Internal support/operator: non-admin identity, explicit least-privilege and time/scoped access, auditable; no manager or impersonation by default.
- Retail customer: standard Traccar user scoped to that customer's resources; no user management.
- Commercial owner/admin: TRAKL business role. No broad Traccar manager privileges by default. Staff invitations/user creation remain TRAKL-controlled initially; future self-service invitations must be narrowly scoped and audited.
- Fleet dispatcher/operator: standard user with explicitly assigned fleet resources and role-specific operational restrictions.
- Family parent/guardian: ordinary authenticated user, never manager merely by being an adult; household membership plus explicit child-device/resource assignments. Initial invitation and revocation handled by TRAKL-controlled provisioning.
- Child phone/tracker: device record associated with household; no elevated child login required for tracking.

The capability matrix must separately define viewing devices/positions, reports/exports, commands, device configuration, geofence/notification management, user invitations, resource assignment, billing/account history and sharing. UI capabilities must be backed by server-side checks.

### Provisioning workflow requirements

One controlled backend provisioning service should select a versioned template, validate actual customer data, preview intended resources and permissions, require explicit confirmation, then create/reconcile customer, customer-specific group, authenticated users, memberships, resource links, ownership and initial entitlement records.

Required properties:
- Idempotency: retrying the same operation does not duplicate customers, users, groups, memberships or permission links.
- Dry-run/preview and validation before writes.
- Explicit confirmation for provisioning.
- Per-step result and audit trail.
- Recoverable failure handling; do not report success until all expected links and invariants are verified.
- Safe add/remove user and device operations without rebuilding the customer or mutating unrelated access.
- Permission reconciliation to detect unexpected, missing or cross-customer links.
- No seeded fake customers or placeholder production users/devices.

### Security acceptance tests required before customer onboarding

At minimum, test backend APIs directly:
- Customer A cannot enumerate, read, modify or delete Customer B's users, groups, devices, positions, events, reports, exports, geofences, maintenance records or other related resources.
- A customer cannot grant itself access to another customer's resource or create manager/admin privileges.
- A family guardian cannot access an unassigned child device or another household's device.
- A fleet operator cannot access an unassigned vehicle; a fleet business role cannot acquire global user-management/impersonation authority.
- Revoked membership/resource assignment immediately stops subsequent API access and token/session behavior is understood.
- Parent-group permissions never cross customer boundaries, including descendant inheritance.
- Saved and custom command restrictions are consistent with the approved role policy.
- Sharing is unavailable unless its separate scope, expiry, revocation and audit tests pass.
- Expired/suspended entitlement follows the approved tracking-versus-account-history policy without deleting ownership or billing history.
- Provisioning retries are idempotent and partial failures can be reconciled safely.
- Positive tests prove each legitimate customer can access only its intended resources.

No dedicated focused API permission test suite was identified in the earlier source-tree review; tests must be added/located and run before implementation is considered safe.

### Recommended implementation sequence

1. Close remaining authorization edge cases and settle command, share, support-access and post-expiry history policy.
2. Finalize exact entity relationships, uniqueness constraints, foreign keys, deletion/retention rules and indexes.
3. Review Traccar storage conventions and Liquibase migration/rollback approach.
4. Implement backend customer/membership/resource-assignment services and deny-by-default authorization integration.
5. Add negative and positive tenant-isolation tests; run them against a controlled test database.
6. Implement idempotent provisioning and reconciliation.
7. Build customer onboarding and management UI using backend capability responses.
8. Implement entitlement/renewal enforcement as a separate lifecycle feature.
9. Complete the approved ad-free launch cleanup and verify no ad scripts or requests remain.

### Approval boundary and statusThis is a proposed design checkpoint only. No database migration, schema change, production data change, permission modification, customer provisioning, billing change, source-code change, advertising change or deployment was made as part of this audit/design step. Obtain explicit owner approval of the detailed schema and authorization policy before implementing them.
Family location/tracking tuning remains paused; camera work remains deferred; iOS push delivery remains bypassed/deferred pending Apple Developer access. This customer architecture work does not authorize changes to those paused workstreams.


---

## 16 — Detailed customer data model and migration design proposal (2026-12-16)

This is a detailed design proposal derived from the current Traccar 6.18.1 source and Liquibase conventions. It is not approval to apply a migration or change authorization behavior.

### Repository and migration findings

- The canonical migration directory is the repository-root `schema/`.
- `schema/changelog-master.xml` includes versioned changelog files through `changelog-6.18.0.xml`.
- `DatabaseModule.provideDataSource()` loads the configured Liquibase changelog and runs `liquibase.update(new Contexts())` during datasource initialization.
- Existing Traccar tables use `tc_*` names and numeric generated IDs. Model persistence is driven by `@StorageName`, JavaBean getters/setters and the generic `Storage` / `DatabaseStorage` layer.
- TRAKL business tables should use the `trakl_*` namespace and should not be represented as Traccar `BaseModel` objects until a deliberate storage/API integration is designed.
- The master changelog is an ordered include list. A future TRAKL migration must be a new uniquely named changelog, added as the final include; never edit historical Traccar changelogs.
- The checked-in migration examples use Liquibase changeSets, named constraints and foreign keys. PostgreSQL-specific SQL is already used behind DBMS/precondition guards where required.
- The live database changelog state and actual Neon schema were not inspected. The checked-in repository is not proof of which migrations have run in production.

### Recommended normalized schema

Use seven business tables initially. Do not create a separate provisioning table until the operational transaction/retry design is implemented; the existing Traccar action log is not sufficient as an idempotency ledger because it does not represent a complete multi-step provisioning transaction.

#### 1. `trakl_customers`

One row per real retail customer, commercial fleet account or family household.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `customer_type VARCHAR(24) NOT NULL CHECK IN ('retail','commercial','family')`
- `display_name VARCHAR(200) NOT NULL`
- `legal_name VARCHAR(200) NULL`
- `external_reference VARCHAR(100) NULL` (optional TRAKL-generated/customer-facing reference; never an authentication secret)
- `status VARCHAR(20) NOT NULL CHECK IN ('pending','active','suspended','closed')`
- `traccar_root_group_id INT NULL UNIQUE REFERENCES tc_groups(id) ON DELETE RESTRICT`
- `created_at TIMESTAMP NOT NULL`, `updated_at TIMESTAMP NOT NULL`, `closed_at TIMESTAMP NULL`

Constraints/indexes:
- Unique `external_reference` when non-null.
- Index `(customer_type,status)`.
- Root group is nullable only during controlled provisioning; an active customer must have a verified customer-specific root group.
- Do not hard-delete customers with financial, ownership, entitlement or audit history.

#### 2. `trakl_memberships`

Associates a Traccar authenticated user with one TRAKL customer and a business role.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `customer_id BIGINT NOT NULL REFERENCES trakl_customers(id) ON DELETE RESTRICT`
- `traccar_user_id INT NOT NULL UNIQUE REFERENCES tc_users(id) ON DELETE RESTRICT`
- `role_code VARCHAR(40) NOT NULL` (e.g. `retail_owner`, `fleet_owner`, `fleet_operator`, `family_guardian`)
- `status VARCHAR(20) NOT NULL CHECK IN ('invited','active','suspended','revoked')`
- `created_at TIMESTAMP NOT NULL`, `updated_at TIMESTAMP NOT NULL`, `activated_at TIMESTAMP NULL`, `revoked_at TIMESTAMP NULL`

Constraints/indexes:
- Unique `(customer_id,traccar_user_id)` is logically redundant with globally unique `traccar_user_id`, but may be retained only if useful for composite foreign keys; otherwise prefer a named unique constraint on `(id,customer_id)` for downstream integrity.
- Index `(customer_id,status)` and `(role_code,status)`.
- Initial policy: one Traccar login belongs to one customer. This prevents a single Traccar user's permission union from unintentionally spanning multiple customers. Cross-customer staff/support access is a separate audited grant, not a second ordinary membership.
- A guardian is an ordinary Traccar user. No manager/userLimit is implied by `family_guardian`.

#### 3. `trakl_customer_resources`

Canonical ownership/tenant registry for each Traccar resource. This is the critical link that makes resource assignment tenant-verifiable.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `customer_id BIGINT NOT NULL REFERENCES trakl_customers(id) ON DELETE RESTRICT`
- `resource_type VARCHAR(24) NOT NULL CHECK IN ('group','device','geofence','driver','calendar','maintenance','notification')`
- `traccar_resource_id BIGINT NOT NULL`
- `is_active BOOLEAN NOT NULL DEFAULT TRUE`
- `created_at TIMESTAMP NOT NULL`, `retired_at TIMESTAMP NULL`

Constraints/indexes:
- Unique `(resource_type,traccar_resource_id)`: a Traccar resource can belong to only one customer at a time.
- Unique `(id,customer_id)` to support composite foreign keys.
- Index `(customer_id,resource_type,is_active)`.
- Because Traccar uses separate resource tables and this is a polymorphic reference, a normal SQL foreign key cannot point `traccar_resource_id` at several possible tables. The backend must validate the target table, existence and resource/customer association in a single controlled transaction.
- A customer root group and all its customer-owned descendants must be registered to the same customer. Group hierarchy reconciliation must reject a parent/child relationship that crosses customer boundaries.
- Shared category/template groups are not registered as customer-owned resources and are never granted to customer users.

#### 4. `trakl_membership_resource_grants`

The explicit customer-user-to-resource assignment ledger. Traccar permission links are a derived enforcement projection, not the only record of why access exists.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `customer_id BIGINT NOT NULL`
- `membership_id BIGINT NOT NULL`
- `customer_resource_id BIGINT NOT NULL`
- `access_level VARCHAR(16) NOT NULL CHECK IN ('read','operate','manage')`
- `status VARCHAR(16) NOT NULL CHECK IN ('active','revoked')`
- `created_at TIMESTAMP NOT NULL`, `revoked_at TIMESTAMP NULL`, `created_by_user_id INT NULL REFERENCES tc_users(id) ON DELETE RESTRICT`

Constraints/indexes:
- Composite FK `(membership_id,customer_id)` to `trakl_memberships(id,customer_id)`.
- Composite FK `(customer_resource_id,customer_id)` to `trakl_customer_resources(id,customer_id)`.
- Unique `(membership_id,customer_resource_id)` so re-granting reactivates/reconciles the existing row rather than duplicating it.
- Indexes `(membership_id,status)`, `(customer_resource_id,status)`, and `(customer_id,status)`.
- Access levels are TRAKL business intent, not a direct mapping to Traccar's manager flag. Backend policy maps a grant to the narrow Traccar permission links and endpoint capabilities.
- Revocation changes status and removes the corresponding Traccar permission link in a controlled transaction/reconciliation process. Do not delete the grant history.

#### 5. `trakl_asset_ownership`

Legal ownership history for physical tracking hardware, separate from account access and service status.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `customer_id BIGINT NULL REFERENCES trakl_customers(id) ON DELETE RESTRICT`
- `traccar_device_id INT NOT NULL REFERENCES tc_devices(id) ON DELETE RESTRICT`
- `owner_type VARCHAR(20) NOT NULL CHECK IN ('customer','trakl','third_party')`
- `owner_reference VARCHAR(200) NULL` (for named third-party/legal owner where no TRAKL customer row applies)
- `ownership_status VARCHAR(20) NOT NULL CHECK IN ('current','transferred','returned','written_off','disputed')`
- `valid_from TIMESTAMP NOT NULL`, `valid_to TIMESTAMP NULL`
- `evidence_reference VARCHAR(500) NULL`, `notes TEXT NULL`
- `created_at TIMESTAMP NOT NULL`, `created_by_user_id INT NULL REFERENCES tc_users(id) ON DELETE RESTRICT`

Constraints/indexes:
- Index `(traccar_device_id,valid_from)` and `(customer_id,ownership_status)`.
- Ownership transfer is append/history-preserving: close the previous interval and insert the next owner record in one transaction.
- Enforce at most one current ownership interval per device in the service transaction; add a PostgreSQL partial unique index only if database portability requirements are explicitly accepted. A cross-database-safe alternative is a dedicated current-owner pointer table.
- BYOD hardware can be represented as third-party/customer-owned without claiming TRAKL sold it.
- Never infer ownership from Traccar group membership or device assignment.

#### 6. `trakl_entitlements`

Commercial service periods and entitlement state, distinct from hardware ownership and Traccar's user/device expiration fields.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `customer_id BIGINT NOT NULL REFERENCES trakl_customers(id) ON DELETE RESTRICT`
- `product_code VARCHAR(40) NOT NULL` (e.g. vehicle_tracking, fleet_tracking, family_tracking)
- `status VARCHAR(20) NOT NULL CHECK IN ('pending','active','grace','suspended','expired','cancelled')`
- `effective_from TIMESTAMP NOT NULL`, `effective_to TIMESTAMP NULL`
- `recorded_at TIMESTAMP NOT NULL`, `recorded_by_user_id INT NULL REFERENCES tc_users(id) ON DELETE RESTRICT`
- `source_reference VARCHAR(200) NULL` (receipt/payment/order reference; no card/bank secrets)
- `supersedes_entitlement_id BIGINT NULL REFERENCES trakl_entitlements(id) ON DELETE RESTRICT`

Constraints/indexes:
- Index `(customer_id,product_code,status)` and `(effective_to,status)`.
- Renewal creates a new term or explicit renewal event; do not overwrite the old effective dates.
- The exact overlap/renewal policy for multiple active terms must be enforced transactionally per customer/product.
- Do not automatically set Traccar user and device `expirationTime` from this table until the service-versus-account-history policy is approved and implemented.
- Ownership, invoices/payment records and historical entitlement terms remain available after service suspension/expiry.

#### 7. `trakl_templates`

Versioned onboarding definitions, not production customers or placeholder Traccar records.

- `id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY`
- `template_code VARCHAR(40) NOT NULL`
- `version INT NOT NULL CHECK (version > 0)`
- `customer_type VARCHAR(24) NOT NULL CHECK IN ('retail','commercial','family')`
- `configuration_json TEXT NOT NULL` (validated JSON configuration; use JSONB only if PostgreSQL-specific storage is accepted)
- `status VARCHAR(16) NOT NULL CHECK IN ('draft','active','retired')`
- `created_at TIMESTAMP NOT NULL`, `created_by_user_id INT NULL REFERENCES tc_users(id) ON DELETE RESTRICT`

Constraints/indexes:
- Unique `(template_code,version)`.
- Index `(customer_type,status)`.
- Published versions are immutable. Changes create a new version. Provisioning operations store the exact template ID/version used.
- Initial codes: `retail`, `commercial_fleet`, `family_household`.

### Provisioning operations and audit decision

Do not rely on `tc_events`, `tc_actions` or the general Traccar action log as the sole provisioning ledger. Those records do not guarantee a unique idempotency key, a durable operation state machine, per-step completion or safe replay.

Before production onboarding, implement a dedicated `trakl_provisioning_operations` table with:
- generated ID; unique caller-supplied idempotency key;
- operation type, customer ID nullable until creation, template ID/version;
- canonical request hash (to reject reuse of the same key with a different payload);
- status (`previewed`, `confirmed`, `running`, `succeeded`, `failed`, `needs_reconciliation`, `cancelled`);
- requesting/confirming actor IDs, timestamps, structured result/error metadata, and recovery attempt count.

A separate append-only `trakl_provisioning_steps` table may be needed if each Traccar resource/permission mutation must be individually replayable. Decide after the transaction boundary and external side-effect model are designed. Never store passwords, tokens or secrets in request/result JSON.

### Deletion, retention and foreign-key policy

- Customer, membership, resource registry, grants, ownership, entitlement, template and provisioning history use RESTRICT/no-cascade semantics for business parents.
- Revocation, closure, transfer and retirement are status/timestamp transitions; do not hard-delete financial or access history.
- Traccar core resource deletion must be blocked while a live TRAKL registry/ownership/grant record references it. A deliberate archival workflow must first retire/revoke dependent TRAKL records and preserve audit evidence.
- `created_by_user_id` is an actor reference, not the owner of the business record. Keep it nullable only for system-generated events; do not cascade-delete audit history when a staff account is removed.
- Avoid storing duplicated Traccar names, unique IDs, phone numbers or device state in TRAKL tables. Join to Traccar core records for current operational attributes.

### Authorization and capability matrix — proposed launch defaults

The server must enforce these capabilities independently of frontend visibility. The table below is a safe starting policy; unresolved command and expiry semantics remain explicit approval items.

| Capability | Retail customer | Fleet owner | Fleet operator | Family guardian | Internal support |
|---|---|---|---|---|---|
| View assigned devices/positions | Yes | Yes, fleet scope | Yes, assigned scope | Yes, assigned child devices | Only explicit temporary grant |
| Reports/exports | Own devices | Fleet scope | Assigned scope, restricted | Assigned child devices, limited | Only explicit temporary grant |
| Send device commands | Deny by default pending policy | Deny by default pending policy | Deny | Deny | Deny unless separately approved |
| Change device configuration | Deny | Deny by default | Deny | Deny | Deny by default |
| Manage geofences/notifications | Own-scope only after API audit | Fleet-scope only after API audit | View/use only unless delegated | No broad manager functions | Scoped only |
| Invite/create/revoke users | No | TRAKL-controlled initially | No | TRAKL-controlled initially | Only authorized provisioning staff |
| Assign resources | No | TRAKL-controlled initially | No | TRAKL-controlled initially | Only authorized provisioning staff |
| Billing/account history | Own customer | Own customer | No | Household account view, narrowly scoped | Explicit support grant |
| Share links | Disabled at launch | Disabled at launch | Disabled | Disabled | Disabled |
| Login-as-user / impersonation | No | No | No | No | No by default |

- `manage` on a resource assignment must not mean Traccar manager status or administrator status.
- Command permissions require a specific approved list of allowed command types and consistent enforcement for both saved and custom commands. Until then, deny customer commands.
- Device configuration and remote immobilization/security-sensitive commands require separate explicit policy, audit and confirmation.
- Customer-facing sharing remains disabled until scope, expiry, revocation and audit behavior is implemented and tested.
- Support access should be time-bounded, ticket/reason-bound, customer/resource-scoped and fully audited; support identities remain non-admin and do not use login-as-user.
- The entitlement policy must distinguish tracking access from access to receipts, ownership, invoices and account history after expiry. This is not yet approved.

### Migration and rollback plan

When the schema is approved:
1. Add one new `schema/changelog-trakl-1.0.xml` file with Liquibase changeSets and named PK/FK/unique/check/index constraints.
2. Add it as the final include in `schema/changelog-master.xml`; do not edit prior changelog files.
3. Create business tables empty. No production customer/device/user backfill in the first schema migration.
4. Use portable identity/sequence syntax supported by the exact Liquibase/database matrix. Validate PostgreSQL first and retain H2/MySQL/MariaDB/SQL Server compatibility only if those databases are still supported deployment targets.
5. For constraints that cannot be expressed portably, use DBMS-specific preconditions and explicit alternate changeSets rather than silently making the whole migration PostgreSQL-only.
6. Test fresh database creation, upgrade from a copy of the current Traccar schema, rollback on a disposable database, and repeated application behavior. Liquibase changesets should be forward-only in production; rollback scripts are for controlled recovery, not routine downgrade.
7. Before production application, take/verify a Neon backup, inspect the live `DATABASECHANGELOG`, run the migration on a production-like clone, and schedule a controlled deployment. Do not run Liquibase manually against production as an experiment.

### Decisions still required before implementation

1. Confirm the one-Traccar-login/one-customer rule or explicitly approve a supported cross-customer identity model.
2. Confirm whether retail customers may view reports/exports and which report types.
3. Define allowed device commands, if any; saved/custom command enforcement must be made consistent.
4. Decide if any customer can change device settings or manage geofences/notifications.
5. Define support access grant duration, approval and audit requirements.
6. Decide post-expiry read-only access to account history and tracking history.
7. Confirm whether customer share links remain disabled for initial launch (recommended).
8. Confirm database portability targets; current production is reported as Neon PostgreSQL, but the backend build includes multiple JDBC drivers.

### Status

Repository source and migration conventions were inspected. The schema above is a proposal only. No migration file, Java model, API, test, database object, production record, permission, deployment or customer data was changed. The next engineering checkpoint is owner review of this relationship model and the listed policy decisions; only then should implementation planning become an approved migration.



---

## 17 — Recommended resolution of outstanding customer policy decisions (2026-12-16)

The following are proposed launch defaults to close the eight policy questions in Section 16. They are intentionally conservative. They do not constitute owner approval or authorize implementation.

### 1. Traccar login identity boundary

**Recommendation: one ordinary Traccar login belongs to exactly one TRAKL customer.**

- Enforce one active customer membership per Traccar user.
- Do not use one login to combine unrelated retail, fleet and family customers.
- Internal staff/support identities are not ordinary customer memberships; access is through separately recorded, time-bounded support grants.
- If a person legitimately owns more than one customer account, use separate login identities initially. Revisit unified identity only with an explicit cross-customer authorization design.

Reason: Traccar permissions are cumulative. A shared login across customer boundaries creates a high-risk permission-union problem.

### 2. Retail reports and exports

**Recommendation: allow scoped reports for the customer's own registered devices; disable bulk export initially.**

- Permit only reports whose device scope is enforced server-side from the customer's active grants.
- Do not allow arbitrary device IDs, group IDs or report parameters to bypass the scope.
- Initially disable bulk CSV/Excel export and scheduled report delivery until their complete authorization paths are tested.
- Re-enable specific export formats only after negative cross-customer tests prove the same scope as on-screen reports.
- Historical tracking visibility after service expiry is governed separately by decision 6.

### 3. Device commands

**Recommendation: deny all customer-originated device commands at initial launch.**

- This includes saved commands and custom commands.
- The backend must enforce denial consistently in both command paths; frontend hiding is not security.
- Do not expose immobilization, engine cut-off, output control, reboot, configuration, SMS or other remote-control actions to ordinary customer roles at launch.
- A later allowlist requires command-by-command risk review, device/protocol compatibility checks, confirmation UX, audit records and runtime authorization tests.
- Staff command access, if operationally necessary, must be a separate privileged workflow with explicit authorization and audit.

### 4. Device configuration, geofences and notifications

**Recommendation: keep device configuration TRAKL-controlled; permit only narrow customer-owned geofence and notification workflows after endpoint audit.**

- Device configuration and remote settings changes: TRAKL-controlled; customer read-only access to safe display metadata.
- Geofences: fleet owner may create/update/delete geofences registered to that same customer only, once all API paths and object relationships are tenant-checked. Fleet operators and family guardians receive view/use only. Retail geofence editing can be enabled only if the same checks are proven.
- Notifications: customers may manage only notification preferences/objects that belong to their own customer and are explicitly assigned. They may not administer notification delivery to other users or use manager-only endpoints.
- Until the relevant backend checks and tests exist, these capabilities remain disabled rather than relying on UI restrictions.

### 5. Internal support access

**Recommendation: explicit, ticket/reason-bound, time-limited, least-privilege access.**

- Support staff remain non-admin and have no Traccar manager status or login-as-user capability.
- Each grant names the customer, specific resources, permitted read/operation capabilities, reason/ticket reference, granting staff actor and expiry.
- Default maximum grant duration: 60 minutes; extensions require a new recorded approval.
- Initial policy: a designated support supervisor or TRAKL administrator authorizes the grant; the support operator cannot self-approve.
- Access automatically expires and revocation immediately removes derived Traccar permission links and invalidates/restricts active sessions/tokens as technically required.
- Record grant, use, extension, expiry and revocation events. Do not expose passwords or impersonate the customer.
- Start with read-only access. Any support command or device configuration capability requires separate explicit approval and audit design.

### 6. Service expiry and historical/account access

**Recommendation: separate service entitlement from customer account and hardware ownership.**

- On service expiry, suspend live tracking service and device command capability according to the agreed service terms; do not delete the customer, Traccar history, ownership evidence, invoices or entitlement history.
- Preserve customer login for account, receipts, payment and hardware ownership information.
- Default expired account access to read-only account/history views; no new device activation, command, configuration, user invitation or resource assignment until entitlement is active.
- Do not automatically set Traccar `tc_users.expirationTime` or `tc_devices.expirationTime` from entitlement dates. Those fields can block access at a lower layer and may unintentionally remove access to billing/ownership history.
- Historical location retention and customer visibility must follow an explicit privacy/contract retention schedule. No arbitrary retention period is introduced in this proposal.
- Grace period, if offered, is a commercial policy and must be represented explicitly in entitlement state and service terms; do not silently infer it from Traccar expiry behavior.

### 7. Customer share links

**Recommendation: disabled for all customer roles at initial launch.**

- Do not expose ShareResource or public share-token creation in customer workflows.
- Do not rely only on a frontend feature flag; enforce denial server-side.
- Revisit only after explicit scope, recipient, expiry, revocation, audit and data-minimization requirements are implemented and tested.
- Existing Traccar share behavior includes group inheritance and default token expiry behavior; it is not an adequate TRAKL customer sharing policy by itself.

### 8. Database portability

**Recommendation: treat Neon PostgreSQL as the initial TRAKL production target, while avoiding unnecessary PostgreSQL-only schema features.**

- Design standard TRAKL table DDL and constraints to remain portable where practical.
- Use PostgreSQL-specific features only when they materially improve integrity and have an explicit alternative or accepted portability decision.
- Before adding any Liquibase migration, verify the backend's supported database matrix and test the new changelog against the actual required targets. The current repository includes Traccar's generic migration machinery; the fact that production uses Neon does not by itself prove other targets have been dropped.
- Do not introduce PostgreSQL-only JSONB, partial indexes, triggers or procedural functions into the first schema unless their value and portability impact are explicitly accepted.

### Combined launch policy

The resulting recommended launch posture is:

- One customer boundary per ordinary login.
- Customer-scoped read access to assigned devices and positions.
- Scoped reports, with bulk export initially disabled.
- No customer device commands or device configuration.
- Narrow geofence/notification management only after endpoint-level tests pass.
- No customer user provisioning or resource assignment; TRAKL controls onboarding initially.
- Time-limited, supervisor-approved, read-only support access.
- Expired customers retain account, ownership and billing history; tracking entitlement is suspended independently.
- Customer share links disabled.
- Neon PostgreSQL is the initial production target; migration remains portable where practical.

### Approval checkpoint

Owner approval is still required for these policy defaults before implementation. In particular, the owner should confirm:
1. one login per customer;
2. reports allowed but bulk exports initially disabled;
3. all customer device commands denied at launch;
4. device configuration controlled by TRAKL, with geofence/notification controls enabled only after audit;
5. 60-minute supervisor-approved support grants;
6. expired accounts retain read-only account/ownership/billing history, with tracking history governed by a separately approved retention schedule;
7. share links disabled;
8. Neon PostgreSQL as the initial target while preserving practical portability.

No migration, schema, Java source, API, test, production data, permission, deployment or customer onboarding changes have been made by this policy proposal.

---

## 18 — Owner-approved launch policy and operating limits (2026-12-17)

**Status: OWNER-APPROVED POLICY.** The owner approved the eight recommendations in Section 17, subject to the amendments below. This section supersedes conflicting proposed defaults in Sections 16–17. It records policy approval only; it does not authorize or claim implementation.

### Approved customer and account boundaries

1. One ordinary Traccar login belongs to one TRAKL customer.
2. Retail reports are permitted only for the customer's own registered vehicle and only through server-enforced scope checks.
3. Each retail customer is limited to **one vehicle**. Enforce this in TRAKL provisioning and entitlement logic, not only in the user interface. Additional retail vehicles require a separate approved commercial/product policy.
4. Fleet customers may have multiple vehicles within their own customer boundary.
5. Device configuration remains TRAKL-controlled. Customer geofence and notification management may be enabled only after endpoint-level authorization audits and positive/negative tests prove tenant isolation.
6. Customer invitations, user creation, resource assignment and household/fleet membership changes remain TRAKL-controlled initially.
7. Internal support remains non-admin and non-manager, with no impersonation. Access is read-only by default, ticket/reason-bound, limited to named customer/resources, supervisor-approved, and capped at 60 minutes per grant. Extensions require a new approval.
8. Expired customers retain login access to read-only account, receipts/payment and hardware-ownership history. Tracking service and command capability are suspended independently. Historical tracking visibility follows a separately approved privacy/contract retention schedule.
9. Customer share links remain disabled at launch and must be denied server-side.
10. Neon PostgreSQL is the initial production target; preserve portability where practical and verify the actual database support matrix before migrations.

### Device-command policy — narrow retail shutdown exception

The owner does **not** approve unrestricted customer device commands. The launch policy is a narrow, explicit exception:

- A retail customer may be permitted to issue **one approved vehicle immobilization / engine-disable command** for that customer's single registered vehicle, but only if the installed Jimi model, firmware, protocol and physical installation support the function safely and reliably.
- This is not a guarantee that every Jimi device or installation supports engine cut-off. Confirm the exact model's supported command, relay/output wiring, acknowledgement behavior and installation requirements before enabling the control for that vehicle.
- The backend must enforce the allowlist. Do not rely on hiding other commands in the frontend. Saved and custom command paths must be tested so that no alternate command route bypasses the policy.
- The retail customer's authorization is limited to their own vehicle. No access to another customer's vehicle, group-wide dispatch, arbitrary output control, reboot, configuration, SMS or custom commands.
- Fleet owners/operators and family guardians receive **no customer command capability at launch** under this approval. Any fleet command privilege requires a separate explicit policy decision and role-specific risk review.
- Internal support remains command-denied by default. Any exceptional staff command workflow requires separate approval, a named actor, customer/vehicle scope, reason/ticket, confirmation and audit record.
- Before dispatch, require a fresh, trustworthy stationary-state check. If speed/ignition/location telemetry is stale, contradictory, unavailable or indicates movement, fail closed and do not send the immobilization command. Do not treat an unverified UI speed value as sufficient proof.
- Use explicit confirmation that identifies the vehicle and explains the consequence. Record actor, customer, device, command type, request time, device response/acknowledgement, outcome and relevant safety-state evidence. Prevent accidental duplicate dispatch and provide a clear pending/failed state.
- The initial customer allowlist is limited to the approved immobilization/engine-disable operation. A separate engine-enable/restore operation is not implicitly granted by this decision; its authorization and recovery workflow must be designed and approved before exposing it.
- Device-specific compatibility, safe installation, legal/insurance requirements and operational recovery procedures must be validated before enabling the feature. Never claim that a vehicle has been disabled merely because a command was queued or sent; distinguish accepted, acknowledged and confirmed outcomes.

### Vehicle data-usage operating target

- Plan and optimize both retail and fleet tracking so each vehicle uses **no more than 100 MB of mobile data per 24-hour day** under the intended normal tracking configuration.
- Treat 100 MB/vehicle/day as an operating budget and acceptance target, not as a verified current measurement or an automatic hard cutoff.
- Instrument and measure actual tracker/SIM data consumption where the carrier or device telemetry makes it available. Distinguish device cellular usage from app/web dashboard traffic, server-to-server traffic and any camera/video traffic.
- Validate representative Jimi models and configurations over multiple days, including normal movement, stationary periods, reconnects and poor-network recovery. Include protocol overhead, retransmissions and command traffic in the device/SIM budget where measurable.
- Alert and investigate sustained or anomalous usage before changing reporting intervals or filtering. Do not silently reduce safety-critical tracking frequency or compromise tracking reliability to meet the budget.
- Apply the same per-vehicle target to retail and fleet; fleet aggregate planning is the per-vehicle budget multiplied by the number of active vehicles, with actual usage monitored per device.

### Bulk database exports — deferred paid company feature

- Bulk database export is **disabled at launch**.
- A future paid export service may be offered to company/fleet customers when there is a legitimate business need. Pricing, formats, frequency, retention, support and eligibility remain to be defined.
- Any future export must be scoped to the requesting company's own data and must not expose TRAKL's platform-wide database, other customers' data, credentials, secrets or internal operational records.
- Before launch of paid exports, implement explicit authorization, export audit logs, data minimization, secure delivery, expiry/revocation, size/rate limits and tested tenant-isolation controls.
- This approval does not authorize direct database credentials or unrestricted SQL access for customers.

### Explicit approval record and implementation boundary

The owner has approved the Section 17 defaults with the modifications in this section. Section 16 remains the proposed schema/design reference, subject to the approved policy above and further technical validation.

No database migration, Java source, API, frontend, command allowlist, device configuration, test, production data, permission, deployment, billing or customer onboarding change has been made by recording this approval. The next step is a detailed implementation plan and test design, followed by separately controlled implementation. In particular, do not enable immobilization until device compatibility, safe stationary checks, command-path enforcement, acknowledgement handling and recovery procedures have been validated.

---

## 19 — Owner-approved fleet command amendment (2026-12-17)

**Status: OWNER-APPROVED POLICY AMENDMENT.** This section amends Section 18's device-command policy. It does not authorize implementation or production activation.

- Retail vehicle owners may use the approved shutdown/immobilization and engine-restore commands for their single registered vehicle, subject to device compatibility and the safeguards in Section 18.
- Fleet owners may use the same two approved commands for vehicles registered to and assigned within their own fleet customer boundary. They may not target another fleet/customer's vehicles.
- Fleet operators and family guardians remain command-denied at launch.
- Internal support remains command-denied by default; exceptional staff access requires a separate approval and audited workflow.
- Engine restore is an explicitly approved command capability, not an accidental side effect of shutdown permission. It must be separately represented in the command allowlist and audit trail.
- Both command types require vehicle-specific authorization, explicit confirmation, duplicate-dispatch protection, and clear queued/sent/acknowledged/failed status. Shutdown must fail closed if a fresh, trustworthy stationary-state check is unavailable or indicates movement.
- Restore must be targeted to the exact selected vehicle and must not be sent through group-wide or arbitrary custom-command paths. Its implementation must verify device/relay compatibility and provide a safe recovery path if acknowledgement is missing.
- The backend, not frontend visibility, is the security boundary. Saved and custom command routes must not permit bypass of the two-command allowlist.
- No command capability is enabled until implementation, compatibility verification, safety review and positive/negative authorization tests are complete.

This amendment supersedes the Section 18 statement that engine-enable/restore was not yet approved. All other Section 18 safeguards remain in force.

---

## 20 — Customer architecture implementation plan (2026-12-17)

**Status: implementation plan; not an implementation authorization.** This plan translates the owner-approved policy in Sections 18–19 into sequenced engineering work. No schema, source, API, frontend, customer data or production permission changes are made by this plan.

### A. Target architecture

TRAKL becomes the commercial/customer policy layer around Traccar:

- Traccar remains the tracking engine and device-protocol layer.
- TRAKL owns customer identity boundaries, commercial roles, vehicle ownership, fleet membership, entitlements, provisioning, command policy, audit and data-usage reporting.
- Every authenticated customer request is resolved to one active TRAKL customer membership. Resource access is derived from that customer boundary and explicit membership/resource grants.
- Traccar permissions are provisioned as a constrained implementation detail; they are not the sole source of commercial entitlement or legal ownership.
- The backend is authoritative. Frontend controls are presentation only.

### B. Data model and integrity requirements

Retain the seven proposed core tables in Section 16, with these policy-driven refinements:

1. trakl_customers: customer type/status and customer-specific Traccar root group. Retail and fleet are separate customer types.
2. trakl_memberships: one ordinary Traccar login maps to one customer. Role codes include retail owner, fleet owner, fleet operator and family guardian; roles never imply Traccar administrator/manager status.
3. trakl_customer_resources: customer ownership registry for Traccar groups, devices and other explicitly supported resources. Enforce one customer boundary per resource.
4. trakl_membership_resource_grants: explicit resource grants and access levels. Fleet operators receive only assigned resource grants; fleet owner scope is the fleet's registered resources.
5. trakl_asset_ownership: legal hardware ownership history, separate from service entitlement and Traccar group assignment.
6. trakl_entitlements: service plan, term and state. Retail entitlement permits at most one active vehicle/device assignment per retail customer; fleet entitlements support multiple vehicles.
7. trakl_templates: versioned retail, commercial fleet and family onboarding templates.
8. trakl_provisioning_operations: durable idempotency and recovery ledger as described in Section 16.
9. Add a dedicated command-operation/audit record design before exposing customer commands. It must persist requester, customer, vehicle/device, command type, idempotency key, confirmation, safety-check evidence and timestamps/status/response. Do not rely solely on generic Traccar action logs for the complete business audit.
10. Add a daily per-device data-usage record only after confirming a trustworthy source (carrier/SIM provider, device-side counter, or clearly labelled estimate). Store source, measurement period, bytes, completeness and ingestion time so measured and estimated values cannot be confused.

Retail one-vehicle integrity must be enforced transactionally in the backend, including concurrent onboarding/assignment attempts. A UI limit is insufficient. Define the authoritative relationship between a retail entitlement, its single active device assignment and historical device replacements/transfers before DDL. Fleet vehicle count is governed by the fleet entitlement/commercial plan, not the retail constraint.

### C. Authorization model

- Resolve the authenticated Traccar user to exactly one active TRAKL membership/customer before serving customer-scoped APIs.
- Deny by default when membership is missing, inactive, ambiguous or inconsistent with the requested resource.
- Verify every resource against the customer registry and membership grant; do not infer legal ownership from group membership.
- Keep ordinary customer accounts non-admin and non-manager. No customer userLimit, broad user administration, impersonation or category-parent grants.
- Retail owner: one registered vehicle, scoped positions/reports/account history and the two approved vehicle commands where compatibility and safety gates pass.
- Fleet owner: all registered vehicles within their own fleet, scoped reports and the two approved vehicle commands on individually selected fleet vehicles.
- Fleet operator: only explicitly assigned vehicles and read/use capabilities; no device commands at launch.
- Family guardian: only assigned child devices and approved family views; no device commands.
- Support: separately approved, time-limited, ticket/reason-bound, read-only grant by default.
- Expired/suspended entitlement blocks live tracking service and commands while preserving permitted account, payment and ownership history.
- Share links and bulk exports remain disabled at launch.

### D. Command authorization and safety workstream

The current Traccar source has Command.TYPE_ENGINE_STOP and Command.TYPE_ENGINE_RESUME. This confirms generic command type identifiers exist; it does not establish support by any particular Jimi model, firmware, protocol, relay installation or vehicle.

The current CommandResource.send has an important policy gap: the inspected custom-command branch applies limitCommands, while the saved-command branch checks saved-command permission but does not apply the same restriction. The customer policy must not depend on that restriction. Centralize TRAKL authorization so every command dispatch route is covered.

Implementation requirements:

1. Create a TRAKL command policy service that accepts only the authenticated actor, one explicit device ID and one enumerated command type. It independently verifies membership, role, customer boundary, active entitlement, device registration and command capability.
2. Permit only engineStop and engineResume for retail owners and fleet owners, after the device-specific capability has been approved. Reject all other command types, custom payloads, arbitrary output control and group-wide dispatch for customer identities.
3. Apply the same checks to saved commands, custom commands, group dispatch, queued commands, API clients and any alternate command endpoint. For customer requests, require an explicit single device target; do not translate a fleet-owner action into a bulk group command.
4. Use server-maintained device capability records or an equivalent verified compatibility registry. Capability must be specific to device model, firmware/protocol and installation state, not inferred merely from the presence of a generic Traccar command type.
5. For shutdown, require a fresh, trustworthy stationary-state assessment. Define and test telemetry freshness, speed/ignition consistency and fail-closed behavior before implementation; do not invent a threshold without reviewing available device telemetry and protocol behavior.
6. Require a clear confirmation step identifying the exact vehicle and consequence. Use idempotency/duplicate protection and record queued, sent, acknowledged, failed and indeterminate outcomes distinctly.
7. Treat engine restore as its own allowlisted operation with exact-device targeting, confirmation, compatibility validation and a recovery path if no acknowledgement arrives.
8. Record a durable audit event before/at dispatch and update it with transport and device response. A queued command is not proof of execution; an acknowledgement is not necessarily proof of physical relay state unless the protocol/device provides that evidence.
9. Add rate limits, per-device command lock/concurrency handling, replay protection and monitoring for repeated failures.
10. Do not enable customer commands until protocol-specific integration tests and a controlled physical-device test prove the intended behavior. Never test engine cut-off on a moving or road-going vehicle.

### E. Onboarding and lifecycle workflows

Build a preview-confirm-confirm/reconcile workflow using versioned templates:

- Retail onboarding creates one customer, one customer root group, one owner membership, one registered vehicle/device assignment, ownership record where applicable, entitlement and initial resource grants.
- Fleet onboarding creates one company customer, its own root group, owner membership and fleet-specific resources. Additional operators are provisioned by TRAKL and receive explicit vehicle grants.
- Family onboarding creates a household boundary and guardian memberships; child phones/devices are assigned explicitly without giving guardians manager privileges.
- Every workflow validates unique identifiers, resource ownership, group hierarchy and entitlement limits before writing.
- A dry-run preview shows the exact Traccar and TRAKL objects/permission links to be created.
- Confirmation creates an idempotent operation. Retries reuse the same idempotency key and request hash; changed payload with the same key is rejected.
- Partial failure enters a recoverable reconciliation state. Never create duplicate users/devices/groups or silently broaden permissions.
- Add/remove a vehicle or operator as a scoped operation; do not rebuild the customer or alter unrelated grants.
- Expiry, renewal, suspension, transfer and closure are explicit state transitions preserving ownership and financial history.

### F. Data-usage budget and observability

The approved operating target is at most 100 MB per vehicle per 24-hour day for both retail and fleet.

- First identify what the carrier/SIM provider exposes: per-SIM daily usage API/export, monthly-only counters, device counters or no reliable usage data.
- Prefer measured carrier/SIM usage as the billing/network source of truth. If only estimates are available, label them as estimates and do not report them as measured usage.
- Normalize units and day boundaries, account for SIM timezone/billing timezone, missing intervals and late-arriving records.
- Build per-device daily usage, 7/30-day trends, fleet aggregate and anomaly alerts.
- Separate tracker cellular data from app/dashboard traffic, server traffic and camera/video traffic.
- Benchmark representative hardware over multiple days in stationary, moving, reconnect and weak-coverage conditions. Include protocol overhead, retransmissions and command traffic when measurable.
- Investigate sustained over-budget use before adjusting reporting intervals. Do not silently compromise safety or tracking service to meet the budget.
- No automatic data cutoff is authorized by the 100 MB target.

### G. Reporting, exports and support

- Customer reports are scoped server-side to registered resources and role grants.
- Test every report provider and export path for cross-customer leakage before enabling it.
- Bulk database export remains disabled at launch. A future paid company export is a separate product with scoped datasets, approval, audit, secure expiring delivery, rate/size controls and explicit pricing/terms. It is not direct SQL or platform database access.
- Support grants are read-only by default and automatically expire; revocation must remove derived Traccar links and restrict active sessions/tokens as technically required.

### H. Sequenced delivery gates

| Phase | Deliverable | Exit criteria |
|---|---|---|
| 0 — Baseline and compatibility inventory | Confirm current branch/build, DB matrix, API routes, command protocols, Jimi model/firmware/install details and available SIM usage data | Evidence-backed compatibility and dependency matrix; no production changes |
| 1 — Schema and domain foundation | Portable Liquibase changelog and TRAKL models/services for customer, membership, resources, grants, ownership, entitlement, templates and provisioning | Fresh DB + upgrade-clone + repeatability + rollback tests; schema review passed |
| 2 — Tenant authorization | Customer resolver, scoped API enforcement, resource/grant lifecycle and role capabilities | Cross-customer negative tests and valid-access positive tests pass across API/report endpoints |
| 3 — Provisioning and lifecycle | Preview/confirm/idempotent onboarding, vehicle assignment, renewal/expiry, operator grants and reconciliation | Retry/partial-failure tests pass; retail one-vehicle concurrency invariant proven |
| 4 — Command safety | Central command policy, audit/idempotency, exact-device command flow, protocol/device compatibility | Saved/custom/group bypass tests pass; physical tests on controlled stationary test setup; no unresolved safety failure |
| 5 — Customer frontend | Retail/fleet account and vehicle views, reports, confirmation UI and restricted command controls | UI matches server policy; API tests prove hiding controls is not relied upon |
| 6 — Usage monitoring | Per-device daily usage ingestion, trends and alerts | Data source quality documented; measured/estimated values distinguished; representative usage tests completed |
| Deferred — Paid company exports | Secure, scoped bulk export product | Separate owner approval, pricing and security acceptance; not part of launch |

### I. Test and acceptance matrix

At minimum, automate:

- Retail user cannot see, report on, command or export another retail customer's device.
- Retail user cannot register or assign a second active vehicle; concurrent attempts cannot bypass the limit.
- Fleet owner can access only resources registered to their own fleet and can command only individually selected compatible vehicles.
- Fleet operator cannot command any vehicle and cannot access unassigned vehicles.
- Guardian cannot command vehicles or view unassigned household resources.
- Saved command, custom command, group dispatch, queued-command and alternate API routes cannot bypass the allowlist.
- Unsupported model/firmware/installation cannot expose shutdown/restore controls or accept the command server-side.
- Stale, contradictory, unavailable or moving-vehicle telemetry blocks shutdown.
- Restore targets only the selected vehicle and has correct acknowledgement/timeout/retry behavior.
- Expired entitlement blocks tracking/commands but preserves authorized account and ownership history.
- Revoked membership/resource grant and expired support grant cease access, including relevant active sessions/tokens.
- Provisioning retries are idempotent; partial failures are recoverable without duplicate resources or cross-customer grants.
- Reports and export endpoints cannot be manipulated through device/group IDs or parameters to cross customer boundaries.
- Usage ingestion handles missing, delayed, duplicate and estimated measurements without falsely asserting compliance with the 100 MB target.

### J. Immediate next engineering action

Start Phase 0 as a read-only investigation: inspect all command dispatch routes and command sender/protocol encoders; identify the exact Jimi hardware models and firmware actually used by TRAKL; establish whether engine stop/resume are implemented for those protocol variants; inspect current device telemetry fields suitable for a stationary-state check; and determine available SIM usage measurement sources. In parallel, map current schema/database compatibility and existing API authorization test infrastructure.

Do not create the migration, enable command permissions, alter customer data or deploy until Phase 0 evidence and the Phase 1 schema/API design have been reviewed. The 100 MB/day figure is an acceptance target to measure, not a claim about current usage.

---

## 21 — Phase 0 read-only findings: command and GT06/Jimi path (2026-12-17)

**Status: PARTIAL SOURCE REVIEW.** This is a read-only source inspection on branch trakl-production. It is not a hardware compatibility certification, physical test or production behavior verification.

### Confirmed in current source

- Command.java defines the generic command types engineStop and engineResume.
- Gt06Protocol advertises engineStop and engineResume as supported data commands, alongside custom.
- Gt06ProtocolEncoder contains both command encoders:
  - engineStop: G109 model uses DYD#; the alternative protocol setting uses DYD,<password>#; otherwise it emits Relay,1#.
  - engineResume: G109 model uses HFYD#; the alternative protocol setting uses HFYD,<password>#; otherwise it emits Relay,0#.
- Gt06ProtocolEncoderTest currently contains an engine-stop encoding test for the default Relay,1# form. The inspected test file does not contain a corresponding engine-resume test or model/alternative-variant coverage.
- Gt06ProtocolDecoder.decodeGps records speed and, when the relevant status flags are present, ignition state. This is a potential input to a stationary-state policy, not proof that every device sends fresh/reliable ignition and speed data.
- The GT06 decoder includes VL103 in its VL model family set. That is a model-family parsing classification, not a guarantee of engine cut-off wiring, relay installation, firmware behavior or correct command configuration.
- CommandResource.send has separate saved-command and new/custom-command paths. The saved-command branch does not apply the same limitCommands restriction used in the custom-command branch. Group dispatch is also implemented in the same resource and must be denied to customer command requests by the TRAKL policy layer.
- CommandResource.get(types) and get(send) can expose protocol-supported commands. The customer frontend must use a TRAKL-filtered capability response, and the backend must independently reject disallowed commands.

### What this proves — and what it does not

The repository has a GT06 command encoding path for engine stop and engine resume. This is a credible implementation starting point for compatible GT06/Jimi-family devices.

It does **not** prove that every Jimi VL103, GT06-labelled unit or other tracker variant supports remote engine control. The output command string changes with model and protocol-alternative configuration. Physical relay wiring, vehicle electrical installation, device firmware, SIM/network reachability and device acknowledgement behavior remain to be verified for each supported hardware configuration.

The single existing encoder test proves only that the default engine-stop command is encoded into the expected frame in that test fixture. It does not prove a live device receives or executes the command, and it does not test engine restore.

### Required Phase 0 follow-up

1. Inspect the complete GT06 encoder/decoder behavior for command responses and acknowledgement correlation.
2. Add test cases for engineResume and every supported model/alternative encoding branch before enabling commands.
3. Identify the actual model, firmware, protocol selection and alternative-command setting for each Jimi unit TRAKL intends to support.
4. Verify relay output wiring and installation records; do not infer them from device model alone.
5. Establish whether the latest position's fix time, server receive time, speed and ignition are populated consistently enough for a fail-closed stationary check. Missing or stale telemetry must block shutdown.
6. Confirm whether the live tracker configuration uses the GT06 protocol path and inspect current device attributes without exposing passwords or other secrets.
7. Perform physical command/acknowledgement testing only on a controlled stationary test vehicle or bench setup with a safe relay load; do not conduct moving-vehicle cut-off tests.

### Scope and change record

No source code, tests, protocol configuration, device record, relay configuration, customer permission, database schema or production deployment was changed during this inspection. The next work remains Phase 0 evidence gathering, followed by a review of the schema/API design before any implementation.



---

## 22 — Phase 0 update: first Jimi hardware identified (2026-12-17)

**Owner-confirmed first intended tracker model: Jimi JM-VL103.** This is the first target model for compatibility investigation; it is not yet a certified command-capable configuration.

### Additional public manufacturer-documentation findings

- The Jimi VL103 LTE Vehicle Terminal user manual describes the standard 8-pin interface and identifies a relay lead for fuel-supply cut-off. The manual's command table documents `RELAY,A#`, where `A=0` restores the connection and `A=1` cuts it off, plus a `RELAY#` status query. This establishes that a documented VL103 variant has a relay-control feature; it does not establish that the owner's particular unit has the relay installed or that its firmware/protocol matches this command set.
- A separately surfaced VL103-series command reference describes a relay command with speed judgment and a configurable low-speed threshold. This suggests some firmware/command variants may provide a device-side speed interlock. The reference is not yet authenticated against the exact firmware on the owner's unit and must not be treated as a configuration instruction.
- The current TRAKL GT06 encoder's default branch emits `Relay,1#` and `Relay,0#`, which differs in spelling/case and argument form from the user-manual command `RELAY,A#`. The encoder also has G109 and protocol-alternative branches. Do not assume these strings are interchangeable or that the JM-VL103 will accept the current default encoder output.
- The public manual documents a relay-status query, but the inspected TRAKL source review has not yet established whether its GT06 decoder parses the relevant VL103 relay status and correlates it to a specific queued command. A textual response or transport acknowledgement must not be treated as proof of physical relay state without protocol-level evidence.

### Current JM-VL103 compatibility status

| Item | Status |
|---|---|
| Owner-confirmed model family | JM-VL103 |
| VL103 family recognized by TRAKL GT06 decoder | Source-confirmed |
| Manufacturer documentation describes relay-control capability | Public manual evidence; exact unit unverified |
| Exact hardware revision / connector variant | Unknown |
| Firmware version | Unknown |
| Actual protocol and TRAKL device model attribute | Unknown |
| Alternative-command setting | Unknown |
| Relay physically installed and wired | Unknown |
| TRAKL default encoder syntax accepted by this firmware | Not verified |
| Command response parsing / relay-state confirmation | Further source and device verification required |
| Safe stationary interlock on exact unit | Not verified |

### Next evidence required

1. Read the label and identify the exact hardware/revision variant (standard 8-pin versus another connector variant).
2. Retrieve firmware/version and current protocol/command settings through an approved read-only method. Do not expose device passwords or SIM identifiers in the handoff.
3. Confirm whether the relay output is actually wired, and document the installation using a qualified installer. Do not energize or alter vehicle wiring as part of this software investigation.
4. Trace GT06 command response parsing and relay-status attributes in TRAKL. Determine whether a response is merely a command-text result, a protocol acknowledgement, a reported relay state, or actual physical confirmation.
5. Compare the exact firmware's documented command syntax with the current encoder output. Any required encoder change must be tested with protocol fixtures first and approved before production deployment.
6. If the device supports speed-judged relay control, determine whether TRAKL can use that exact command safely and whether its threshold and execution semantics are documented for the installed firmware. Do not substitute it for server-side stationary-state validation.
7. Do not send stop/restore commands to a live customer vehicle during this phase. Use a bench setup or controlled stationary test vehicle only after the protocol and installation are identified.

### Scope and change record

This update records the owner's model identification and public documentation findings only. No source code, tests, tracker configuration, customer data, permissions, schema or production deployment was changed.


---

## 23 — Phase 0 update: command outcome, authorization test and usage-source review (2026-12-17)

**Status: READ-ONLY SOURCE REVIEW.** No source, tests, configuration, customer data or deployment changed.

### A. GT06 command outcome and queue semantics

Further inspection of `CommandResource`, `CommandsManager`, `QueuedCommand` and `Gt06ProtocolDecoder` confirms:

- `CommandResource.send` has three material dispatch forms: saved command by command ID, newly submitted command (including custom), and group dispatch. The saved-command branch checks permission to the saved command and loads its stored command definition; it does not apply the same `limitCommands` restriction as the new/custom branch. Device permission is then checked for single-device dispatch. Group dispatch checks group permission and expands the group to accessible devices.
- `CommandResource.get(send)` filters saved commands against protocol-supported commands, but this is a listing/filtering behavior, not a server-side TRAKL command allowlist.
- `CommandResource.get(types)` returns sender/protocol-supported command types. The all-types branch enumerates generic command constants. Neither is a TRAKL customer capability boundary.
- `CommandsManager.sendCommand` sends immediately through a configured sender or live device session when available. Otherwise, unless `noQueue` is set, it persists a `QueuedCommand` and returns it.
- `CommandsManager.readQueuedCommands` reads queued commands and removes them from `tc_commands_queue` before returning them for transmission. It emits a `queuedCommandSent` event. That event and queue removal establish dispatch to the device session, not device execution or relay-state confirmation.
- The queue record contains device, command type, channel and attributes. It is not a durable command lifecycle/audit record with customer actor, confirmation, safety evidence, transport result and correlated device acknowledgement.
- In the inspected GT06 decoder, `MSG_STRING` stores a returned text string in generic `Position.KEY_RESULT` (except ICCID identification strings). The decoder does not establish a durable correlation between that result and a specific command operation.
- GT06 packet types `MSG_COMMAND_0`, `MSG_COMMAND_1` and `MSG_COMMAND_2` (0x80–0x82) are declared. The inspected decoder's terminal fallback skips their payload and deliberately does not send the ordinary acknowledgement response for those message types. No command-success or relay-state interpretation was established in this review.
- The decoder does send protocol-level packet responses for ordinary packets. A protocol packet response is not evidence that an engine relay physically changed.
- No inspected source establishes a command-to-device-ack correlation or a confirmed physical relay-state result for the JM-VL103.

**Engineering consequence:** TRAKL needs its own durable command-operation state machine and audit record. At minimum, queued, dispatched/sent, protocol-acknowledged, device-reported result, failed, timed-out and indeterminate must remain distinct. A generic position result or queue-sent event must never be upgraded to "executed". A device-reported relay status, if supported and correctly decoded, must also be labelled as device-reported rather than independent physical verification.

### B. Stationary-state telemetry inputs

The source model provides:
- `Position.fixTime`, `Position.serverTime`, `Position.speed` (stored in knots) and an ignition attribute.
- The common GT06 GPS decoder reads speed from the GPS packet and sets ignition only when the relevant status flag indicates it is present.
- Some GT06 status packet paths also decode ignition, but the exact behavior depends on packet type and model/variant.
- `Device.positionId` points to the latest position, and `Device.lastUpdate` is a separate device update timestamp.

These are candidate inputs only. The review does not prove that the target JM-VL103 firmware consistently supplies valid ignition, GPS speed, timestamps or a sufficiently fresh fix. A fail-closed policy must reject absent/unknown ignition, stale fix time, implausible timestamps, contradictory movement evidence and unavailable location. Server receive time and fix time must both be retained and evaluated; device last-update alone is not a substitute for a fresh GPS fix.

### C. API authorization test infrastructure

- The inspected test tree is organized under `src/test/java/org/traccar` with protocol, storage, session, reports and other unit/integration-oriented packages.
- The root test tree does not expose a dedicated `api` test package, and the reviewed directory inventory did not show a focused API-resource authorization test suite.
- A storage test package exists and contains `QueryBuilderTest`; protocol tests include `Gt06ProtocolEncoderTest`.
- This is not proof that no authorization tests exist anywhere; it means no dedicated API authorization test suite was found in the inspected test-tree structure. A repository-wide search and test harness inspection remain required before Phase 2.

**Engineering consequence:** Add a TRAKL API integration-test harness before implementing tenant authorization. It must exercise real authenticated request paths and both positive and negative cross-customer cases, including reports, permissions, shares, command endpoints and alternate dispatch routes. Unit-testing a policy helper alone is insufficient.

### D. Database compatibility evidence

- The backend build declares JDBC dependencies for H2, MySQL, MariaDB, PostgreSQL and Microsoft SQL Server.
- This is evidence that the project includes drivers for those database families; it is not proof that every current Liquibase changelog and every query is fully portable across all five.
- The target deployment database remains Neon PostgreSQL. H2 can support fast tests, but a real PostgreSQL integration test is required for migration and query behavior.
- Before adding TRAKL tables, inspect the existing Liquibase changelog, column types, generated-key behavior, indexes, constraints and dialect-specific SQL. Preserve portability where practical, but do not claim five-database support without executing the migration/test matrix.

### E. SIM / tracker data usage source

- The inspected GT06 decoder can capture an ICCID from a particular string-information packet and stores it as `Position.KEY_ICCID`. This is a SIM identifier, not a data-usage counter.
- No carrier/SIM-provider usage API, per-SIM byte counter, or daily data-usage ingestion integration was identified in the reviewed source paths.
- The build's presence of general integrations or database support does not establish access to a carrier's billing/usage records.

**Engineering consequence:** The 100 MB/vehicle/day target cannot currently be reported as measured from the reviewed backend source. The next investigation is operational/provider-side: identify the SIM carrier/provider, account portal/API/export availability, whether usage is available per SIM and at what granularity, and the applicable timezone/billing-day boundary. Until then, any estimate must be explicitly labelled estimated and kept separate from app/server/camera traffic.

### F. Updated Phase 0 status and next actions

| Area | Finding | Remaining evidence |
|---|---|---|
| JM-VL103 model | Owner confirmed model family | Exact hardware revision, firmware, protocol and installation |
| GT06 command encoder | Stop/resume encodings exist | Verify exact firmware syntax; add branch-specific tests |
| GT06 command outcome | No reliable command correlation/physical relay confirmation established | Inspect full protocol behavior and design durable TRAKL command lifecycle |
| Queue behavior | Queue removal/event means dispatched for sending | Durable operation record and explicit device outcome semantics |
| Stationary telemetry | Fix time, server time, speed and conditional ignition are available in model/protocol paths | Confirm target firmware telemetry quality and fail-closed policy |
| API authorization tests | No dedicated API test package found in inspected test-tree inventory | Full test-harness search and integration-test design |
| DB portability | JDBC drivers declared for H2, MySQL, MariaDB, PostgreSQL, SQL Server | Verify Liquibase/query portability; Neon PostgreSQL integration tests |
| SIM usage | ICCID parsing exists; no usage counter/provider integration found in reviewed paths | Identify SIM provider and per-SIM usage data source |

No migrations, source changes, tests, device commands, customer permissions or production deployment are authorized by these findings. Continue Phase 0 read-only work, then present the evidence-backed Phase 1 schema/API design for review.


## Section 24 — Phase 0 API permission, sharing, reporting and migration review (2026-12-17)

This is a read-only source review of the current `trakl-production` repository. No production settings, permissions, source code, schema or deployment were changed.

### A. Permission service and ordinary user management

- `PermissionsService.checkAdmin` requires the Traccar administrator flag. `checkManager` allows administrators or users with a non-zero `userLimit`. These are Traccar platform concepts and are not TRAKL's retail-owner, fleet-owner, fleet-operator or guardian roles.
- `checkPermission` authorizes an object through Traccar's permission-link model. It does not know TRAKL customer membership, commercial entitlement or legal asset ownership.
- `UserResource.get` can list managed users for a manager and can filter users associated with a device after a manager check. `UserResource.add` includes registration/manager user-limit logic. This is why customer accounts must not be granted Traccar manager status or userLimit.
- Generic `BaseObjectResource` permits object creation/update/deletion subject to Traccar object permissions and restrictions. Creating an object automatically links it to the current user. That generic behavior is not a sufficient TRAKL provisioning or customer-scope workflow.
- `SessionResource` supports ordinary login, access-token issuance and token revocation. Customer suspension/revocation design must account for already-issued sessions/tokens and not merely remove a frontend session.

**Engineering consequence:** TRAKL roles and membership must be resolved independently of Traccar's administrator/manager flags. Customer-facing user creation, resource assignment, role changes and lifecycle must go through controlled TRAKL services. Ordinary customers must not receive manager privileges or user-administration limits.

### B. Permission-link endpoint

- `PermissionsResource.get` is administrator-only and returns raw permission links for the requested owner/property pair.
- The add/remove operations check the read-only restriction. For non-admins, the private `checkPermission` method verifies access to both the permission owner and property objects; it does not impose a TRAKL role-specific allowlist or customer-boundary policy.
- Bulk add/remove uses the same path for each submitted link. Link/unlink operations invalidate permission caches and action-log the changes.
- This is generic Traccar object-sharing functionality, not a TRAKL-safe membership/resource-grant API.

**Engineering consequence:** TRAKL must prevent customer identities from using generic permission-link endpoints to create, alter or remove resource grants. This must cover single and bulk variants, alternate object/resource paths and direct API calls. Only the TRAKL provisioning/authorization service should create customer resource grants.

### C. Share links

- `ShareResource` supports device and group share-link creation, retrieval and deletion.
- Share creation is controlled by the server configuration key `DEVICE_SHARE_DISABLE`; the share flow also refuses temporary users.
- A share creates a temporary, read-only user with a permission to the selected device or group. Group access follows Traccar group/resource inheritance and can expose descendants.
- Share users can inherit report/command capabilities according to source-user restrictions and global configuration keys `WEB_SHARE_DEVICE_REPORTS` and `WEB_SHARE_DEVICE_COMMANDS`.
- Share tokens are access tokens for the temporary user. Removing the share deletes that user and invalidates the object cache; the reviewed method does not establish a TRAKL-specific share audit/revocation lifecycle.

**Engineering consequence:** Customer share links remain disabled at launch. Enforce this server-side, not only in the UI, and verify the live configuration plus direct API denial. Do not rely on the current share flow for TRAKL customer sharing without a separately approved design for scope, expiry, revocation, audit and session/token invalidation.

### D. Reports and export paths

- `ReportResource` applies the Traccar `disableReports` restriction to the inspected JSON report methods and Excel report methods.
- Report providers receive the authenticated Traccar user ID alongside requested device/group IDs. This is a useful existing permission-scoped foundation, but it does not itself prove TRAKL customer isolation; provider query behavior and cross-customer negative tests remain necessary.
- Excel output and asynchronous email delivery share the report execution paths. The common `executeReport` method checks the global `REPORT_EXCEL_ENABLED` configuration before streaming or mailing an Excel report.
- Device Excel/email reporting has its own endpoint and passes the authenticated user ID to the devices report provider.
- The inspected report endpoints log report activity for several report types. The device Excel path did not show the same explicit report action log in the inspected method.
- CSV/bulk export behavior and all other report/resource routes still require a repository-wide endpoint inventory; this pass is not a claim that every possible export path has been exhausted.

**Engineering consequence:** Keep bulk exports disabled at launch. Treat Excel and scheduled/email report delivery as export surfaces, not just ordinary screen reports. Before enabling any report, audit every provider and endpoint for TRAKL customer scope, including device/group/geofence IDs, report definitions, email delivery, and direct API requests. Add positive and negative cross-customer tests. Confirm the global Excel setting is disabled in the deployed environment until approved.

### E. Liquibase conventions observed

- The master changelog is `schema/changelog-master.xml`, and the current final include is `changelog-6.18.0.xml`.
- `DatabaseModule.provideDataSource` resolves the configured changelog path, opens the configured Liquibase database and runs `liquibase.update(new Contexts())` during datasource initialization. It also clears Liquibase checksums before update; this behavior should be understood and treated carefully in migration/release planning.
- The 6.18 changelog uses Liquibase `createTable`, `addForeignKeyConstraint`, `autoIncrement`, and standard column types for ordinary schema changes.
- The same changelog includes a PostgreSQL/Timescale-specific SQL block guarded by DBMS and extension preconditions. Therefore, the schema already demonstrates a mix of portable Liquibase changes and explicitly database-specific changes.
- This source review did not execute migrations against Neon or a database compatibility matrix.

**Engineering consequence:** Add TRAKL schema as a new final changelog include; do not rewrite historical changesets. Prefer portable Liquibase definitions for core tables and explicit DBMS/precondition branches only where required. Validate the new changeset against a disposable PostgreSQL instance compatible with Neon before any production migration. Confirm the effect of checksum clearing and startup migration behavior in release procedure.

### F. Corrected internal tracker data-usage target

The owner clarified that the target of **100 MB or less per vehicle per day is strictly an internal engineering/operations target**.

- It is not a customer-facing allowance, quota, contractual limitation, advertised service limit or customer violation threshold.
- It must not be shown as a customer usage cap or used to warn, throttle, suspend or disconnect a customer's tracking service.
- It is for internal measurement, anomaly detection and optimization of tracker/SIM data consumption.
- If a device exceeds the target, TRAKL investigates the cause and optimizes without silently compromising tracking reliability or safety.
- Tracker/SIM cellular usage remains distinct from customer app, dashboard, backend/server and camera/video traffic.

### Section 24 summary

| Area | Source finding | TRAKL requirement / remaining work |
|---|---|---|
| Traccar roles | Admin and manager are platform privileges | Customer roles must be independent; ordinary users non-manager |
| Permission links | Non-admin link/unlink can be allowed when both objects are accessible | Deny generic customer link changes; TRAKL-controlled grants only |
| Generic object CRUD | Base resource uses Traccar permissions/restrictions | Customer provisioning must be controlled by TRAKL services |
| Shares | Temporary read-only users; device/group links and token access | Disabled at launch; verify live config and API denial |
| Reports | Providers receive authenticated user ID; JSON and Excel/email paths exist | Audit provider scoping and every export path; keep bulk exports disabled |
| Liquibase | Master changelog ends at 6.18.0; startup runs Liquibase | Add new final changeset, preserve history, validate PostgreSQL |
| Data usage target | Internal-only target clarified by owner | No customer-facing cap, warning, throttle or suspension |

No migrations, source changes, tests, device commands, customer permissions or production deployment are authorized by these findings.


## Section 25 — Phase 0 API surface completion and Phase 1 design refinement (2026-12-17)

This checkpoint extends the read-only audit across the checked-in API resource directory and refines the Phase 1 domain model. It does not implement the design.

### A. API resource inventory and customer-boundary implications

The checked-in `src/main/java/org/traccar/api/resource/` directory was enumerated. The relevant customer-data and management surfaces include:

- `devices`, `groups`, `geofences`, `drivers`, `calendars`, `maintenance`, `notifications`, `attributes/computed`, `points`, `positions`, `events`, `reports`, `commands`, `permissions`, `users`, `share`, `stream`, and session/token resources.
- Platform/administrative surfaces include `audit`, `statistics`, `server`, `protocols`, `health`, and OpenID-related routes.
- Other routes include password reset/update and notification unsubscribe endpoints. These have token-based or public access patterns and must remain purpose-scoped.

This is an inventory of the checked-in resource package, not a proof that every API route, filter, websocket, static asset or deployment proxy path has been exhaustively tested.

### B. Confirmed endpoint patterns and required TRAKL controls

1. **Generic resource CRUD is not a TRAKL role system.**
   - `GroupResource`, `GeofenceResource`, `DriverResource`, `CalendarResource`, `MaintenanceResource`, `NotificationResource`, `PointResource` and similar resources inherit generic Traccar object-resource behavior.
   - Their list queries use Traccar permission conditions, including group expansion in applicable `GroupedModel` relationships.
   - Their create/update/delete behavior uses Traccar permission and edit restrictions, not TRAKL membership role, customer entitlement or legal ownership.
   - `DeviceResource` inherits generic device update/delete behavior; its additional endpoints include accumulator updates and device image/icon upload. Generic device edit permissions do not prove that a retail owner or fleet operator should be able to modify those fields.

   **Requirement:** Customer-facing write access must be deny-by-default. TRAKL should explicitly allow only the customer actions approved for each role. Device configuration, device CRUD, group hierarchy, geofence/notification management and provisioning remain TRAKL-controlled until separate endpoint-level authorization is implemented and approved.

2. **Group inheritance is a material tenant-boundary control.**
   - Traccar's `Condition.Permission` can include group inheritance for grouped models.
   - `ExtendedObjectResource` uses group/device filters and checks access to the selected group/device, while group hierarchy is managed through generic object CRUD.
   - A permission on a group can therefore grant visibility to descendant resources.

   **Requirement:** Every customer gets a separate root group; no customer is granted a shared category parent. Validate every parent/child move server-side so no group or device crosses customer boundaries. Root-group and descendant registry reconciliation must be tested, including maximum-depth and attempted cross-tenant nesting.

3. **Positions and export routes.**
   - Position retrieval and KML/KMZ, CSV and GPX export routes are separate API methods.
   - The CSV and GPX methods explicitly check device permission and the `disableReports` restriction. KML/KMZ uses the device permission check in its route; export providers also scope selected geofences by user permission where applicable.
   - `PointResource` KML export uses a user-scoped point query.
   - These checks are useful Traccar controls but do not replace TRAKL tenant registry checks and tests.

   **Requirement:** Keep customer report/export capability disabled until each route/provider has a TRAKL tenant-scope audit and positive/negative integration tests. This includes position exports, not just `ReportResource` Excel reports.

4. **Report providers.**
   - The inspected trip provider uses `DeviceUtil.getAccessibleDevices`, which starts from devices accessible to the authenticated user and narrows selected device/group filters against that set.
   - The devices report provider queries devices with a user permission condition.
   - These patterns reduce obvious cross-user exposure, but they still rely on Traccar permissions. Every report provider, geofence association, group expansion and email/Excel execution path requires explicit tenant-boundary tests.

5. **Event detail and video stream.**
   - Event detail fetches the event by ID and then checks permission to its associated device.
   - Video playlist and segment routes each check permission to the requested device.
   - Camera/video access is not part of the current customer architecture launch scope and remains deferred. If later enabled, it needs TRAKL customer-scope checks and separate camera authorization/retention/bandwidth policy.

6. **Notifications and related writes.**
   - Notification list/CRUD inherits generic extended-object behavior.
   - The test-notification endpoints send to the authenticated user; the broadcast send endpoint requires Traccar manager status.
   - Manager-only is not an acceptable TRAKL fleet-owner/operator/guardian capability mapping.

   **Requirement:** No customer receives Traccar manager status. Customer notification management remains disabled until its exact role capabilities and endpoint tests are approved.

7. **Platform and account endpoints.**
   - Audit and statistics endpoints require Traccar administrator access.
   - Server mutation routes and protocol-setting updates require administrator access. The protocol settings read route does not show the same explicit admin check in its resource method; it should be assessed for whether customer accounts need this platform configuration data.
   - Health is intentionally `PermitAll` and returns a simple health result.
   - Password reset/update and unsubscribe use purpose-specific tokens; OIDC/session/token routes must be reviewed as part of identity lifecycle and revocation tests.

   **Requirement:** Keep platform administration endpoints inaccessible to customer roles. Test purpose, ownership, expiry and revocation of every token-based public route. Do not treat Traccar admin checks as a substitute for TRAKL staff authorization.

### C. Important implementation implication: generic edit flags

Traccar's `PermissionsService.checkEdit` uses broad flags such as user/server `readonly`, `deviceReadonly` and `limitCommands`. It does not evaluate TRAKL roles, entitlements, ownership or per-customer business state.

- A read-only customer configuration can be useful defense-in-depth for generic CRUD.
- It must not be the only authorization mechanism: it does not express the TRAKL role matrix, and command authorization is handled through separate paths.
- Customer account policy must explicitly deny generic resource mutation, permission-link mutation, manager functions and configuration changes while allowing only the narrow, separately approved customer actions.
- The retail/fleet engine stop/resume exception must be enforced by a central TRAKL command policy service across saved, custom, queued, group and alternate command routes; it must not be inferred from broad Traccar flags.

### D. Phase 0 status

| Workstream | Status |
|---|---|
| Customer/account role and permission source review | Reviewed; TRAKL-specific enforcement required |
| Generic CRUD and group inheritance | Reviewed; customer write paths must be restricted |
| Command and queue semantics | Reviewed; no proven JM-VL103 physical outcome correlation |
| Report and position export surfaces | Main routes/providers reviewed; tenant tests required before enabling |
| Share-link endpoints | Reviewed; disabled at launch and must be denied server-side |
| API resource directory inventory | Enumerated; websocket/proxy/static and deployed runtime paths remain separate verification |
| Liquibase conventions | Master changelog and 6.18.0 inspected; no production migration run |
| SIM/carrier usage source | Not identified; requires carrier/provider details or account-level usage export |
| Deployed configuration | Not inferred from repository; live settings still need explicit verification |

The remaining SIM-provider identification is not a blocker to designing the customer/account schema. It is a blocker only to implementing measured tracker-SIM data-usage reporting.

---

## Section 26 — Phase 1 domain and service design draft (for owner review)

This is the proposed implementation blueprint following the Phase 0 source review. It is not approval to create tables, alter APIs, change permissions, backfill records or deploy.

### A. Architectural boundary

Use three deliberately separate layers:
1. **Traccar core:** device protocol ingestion, positions, events, maps, existing device/session engine and its internal resource model.2. **TRAKL domain layer:** customer identity mapping, memberships/roles, customer-resource ownership, fleet/household assignments, entitlements, legal hardware ownership, provisioning, command policy, support grants and audit.
3. **Customer API layer:** authenticated operations that resolve the TRAKL customer context first, authorize the requested business action, then call Traccar services with server-derived resource IDs.
The authenticated Traccar user ID is an identity key only. It is not proof of TRAKL customer membership, customer ownership or entitlement.

### B. Request authorization sequence

For every authenticated customer request:

1. Resolve the authenticated Traccar user ID from the trusted server principal.
2. Load exactly one active TRAKL membership. Missing, revoked, suspended or ambiguous membership fails closed.
3. Resolve the customer and require an eligible customer/account state for the requested operation.
4. Resolve the requested resource through `trakl_customer_resources`; reject any resource not currently registered to that customer.
5. Check role, explicit membership grant and entitlement for the requested action.
6. Apply any action-specific controls (report scope, command allowlist/safety evidence, support grant expiry, etc.).
7. Execute using server-derived IDs; never trust a client-supplied customer ID as authority.
8. Write an audit event for sensitive operations and preserve correlation IDs.

Traccar permission links remain a defense-in-depth projection to limit what its existing query paths can return. They are not the source of commercial entitlement or customer ownership.

### C. Refined schema proposal

Retain the core business entities from Section 16, with these refinements before DDL:

| Table | Purpose | Key design notes |
|---|---|---|
| `trakl_customers` | Retail, commercial fleet or family household | Customer type/status; unique customer reference; root Traccar group; no hard deletion |
| `trakl_memberships` | One Traccar login mapped to one customer and role | Unique Traccar user ID; status lifecycle; no manager/admin flag |
| `trakl_customer_resources` | Current tenant registry for Traccar groups/devices/geofences and approved resource types | Unique current resource identity; customer transfer must be controlled and separately audited |
| `trakl_membership_resource_grants` | Explicit resource access for operators/guardians and other scoped roles | Customer-consistent foreign keys; revocation history retained; regrant semantics must not erase prior history |
| `trakl_asset_ownership` | Legal hardware ownership history | Separate from service assignment; preserve transfers and BYOD/third-party ownership |
| `trakl_entitlements` | Service product/term/state | Separate from ownership and Traccar expiration fields; append renewals/terms |
| `trakl_templates` | Versioned retail/fleet/family onboarding definitions | Published versions immutable |
| `trakl_provisioning_operations` | Idempotent provisioning request and recovery ledger | Unique idempotency key; request hash; durable operation state |
| `trakl_provisioning_steps` | Individual external side effects within a provisioning operation | Step key, target type/ID, state, retry count, error code and timestamps; enables safe reconciliation |
| `trakl_command_operations` | Durable command state and business audit | Actor/customer/device/command, idempotency, confirmation, safety evidence, transport and device-reported outcome |
| `trakl_audit_events` | Append-only business security and lifecycle audit | Actor, customer, action, target, reason/correlation, timestamp and minimized structured metadata |
| `trakl_support_access_grants` | Temporary support access | Ticket/reason, customer/resource scope, supervisor approver, start/expiry, read-only capability and revocation |
| `trakl_device_usage_daily` | Optional daily per-device/SIM usage measurements | Implement only after a trustworthy provider/source is identified; distinguish measured from estimated |

**Integrity refinements:**

- Keep customer root-group reference nullable only during controlled provisioning; an active customer must have a verified root group.
- Customer resource registration must be unique for a live Traccar resource. If a device/resource moves between customers, revoke derived grants, record the transfer, and update the current registry atomically. Do not silently overwrite the customer association without a history event.
- Membership-resource grants need explicit regrant semantics. A revoked grant must not be silently overwritten in a way that destroys its previous validity period; use append-only grant events or a history-preserving validity model.
- Retail one-device enforcement must serialize assignment attempts by locking the customer row inside a database transaction, then verifying there is no other active device resource for that retail customer before committing. The same operation must be idempotent and tested under concurrent requests.
- A device can be assigned to a service customer without implying that the customer legally owns the hardware. Asset ownership remains independent.
- Fleet vehicle count is entitlement-controlled. Fleet operator access is an explicit grant, not automatic access to the whole customer.
- Do not use client-supplied customer IDs in inserts or authorization decisions; derive customer ID from the authenticated membership.
- Use named PK/FK/unique/check constraints and indexes. Use PostgreSQL-native `JSONB` only if Neon PostgreSQL remains the production target; keep portable representations where practical.
- Use UTC timestamps consistently. Prefer explicit `created_at`, `updated_at`, `valid_from`, `valid_to`, `revoked_at` and actor references where lifecycle/audit needs them.
- Use `RESTRICT` for business-history relationships. Prefer status transitions over hard deletes.

### D. Service boundaries

1. **CustomerContextService**
   - Resolves user → active membership → customer.
   - Rejects zero/multiple/inactive memberships.
   - Never accepts customer identity from the client as an authority.

2. **CustomerAuthorizationService**
   - Central role/resource/entitlement decision point.
   - Supports read, operate and narrowly scoped management actions without translating `manage` into Traccar manager status.
   - Denies unsupported resource types and actions by default.

3. **CustomerResourceService**
   - Registers and retires Traccar resources.
   - Enforces customer root-group hierarchy and one-customer ownership.
   - Reconciles derived Traccar permission links.
   - Blocks cross-customer group/device moves.

4. **ProvisioningService**
   - Preview → confirm → execute → reconcile workflow.
   - Idempotency key and canonical request hash.
   - Step-level persistence for Traccar user/group/device/permission operations.
   - Safe retries and explicit `needs_reconciliation` state; never blindly repeat a partially completed side effect.

5. **EntitlementService**
   - Resolves active service terms and customer lifecycle.
   - Retail one-device and fleet vehicle caps.
   - Does not equate service expiry with hardware ownership or erase financial history.

6. **CommandPolicyService**
   - Exact role, entitlement, model/firmware capability, single-device target, allowed command and safety checks.
   - Retail and fleet owners only; `engineStop` and `engineResume` only after JM-VL103 compatibility gates.
   - Fleet operators and guardians denied.
   - Durable operation status; queue/sent is not execution confirmation.

7. **SupportAccessService**
   - Ticket-bound, customer/resource-scoped, read-only, supervisor-approved, 60-minute maximum.
   - Revoke temporary grants and derived Traccar permissions/tokens on expiry/revocation.
   - No impersonation.

8. **AuditService**
   - Append-only TRAKL business/security events.
   - Sensitive operations carry actor, customer, target, reason, correlation and result.
   - Do not store credentials, access tokens, SIM secrets or unnecessary personal data in audit metadata.

### E. Customer role matrix at initial launch

| Action | Retail owner | Fleet owner | Fleet operator | Family guardian |
|---|---|---|---|---|
| View own assigned tracking resources | Yes | Yes, fleet scope | Yes, explicit assigned scope | Yes, explicit household scope |
| Manage customer users / invite | TRAKL-controlled | TRAKL-controlled | No | TRAKL-controlled |
| Add/remove devices | TRAKL-controlled | TRAKL-controlled initially | No | TRAKL-controlled |
| Change device configuration | No | No | No | No |
| Create/edit groups | No | No | No | No |
| Manage geofences/notifications | Disabled pending endpoint audit and separate approval | Disabled pending endpoint audit and separate approval | No | No |
| Reports/exports | Disabled until scoped endpoint tests and separate enablement | Same | Same | Same |
| Engine stop/resume | Own single device, only after hardware/safety approval | Individual selected fleet device, only after hardware/safety approval | No | No |
| Share links | Disabled | Disabled | Disabled | Disabled |
| User/resource permission management | No | No | No | No |

Internal support is not a customer role and uses the separate temporary support-grant workflow.

### F. Phase 1 delivery order (no production mutation yet)

1. Finalize field definitions, enum values, foreign-key types against actual Traccar schema, resource type allowlist, and history/regrant rules.
2. Define Java domain records/models and repository interfaces for TRAKL tables, separate from generic Traccar `BaseModel` resources.
3. Define transaction boundaries and idempotency for customer creation, root group creation, membership creation and resource registration.
4. Prepare an additive Liquibase changeset and master include on a non-production branch or isolated development environment only after explicit implementation approval.
5. Add PostgreSQL integration tests for fresh install, migration from current schema, constraints, concurrent retail device assignment and idempotent provisioning.
6. Implement customer context and authorization services with unit tests before exposing customer routes.
7. Add authenticated API integration tests for cross-customer access, generic CRUD denial, permissions bulk denial, report/export denial, share denial, command denial/allowlist and token revocation.
8. Only after tests pass, plan a controlled migration and deployment with backup/restore verification and a separate production approval.

### G. Phase 1 design questions to close before DDL

The owner-approved policies settle most business rules. The following are technical choices that should be made in the design review rather than guessed during migration:

1. **Customer identity lifecycle:** keep the one-Traccar-login/one-customer rule. If a login needs access to a second customer in future, implement a separately approved staff/partner model rather than silently adding a second ordinary membership.
2. **Resource transfer history:** use a dedicated append-only history event for device/group reassignment while maintaining one current customer-resource row per Traccar resource.
3. **Grant history:** use an append-only grant/revoke event trail so revocation and later regrant remain auditable.
4. **Audit retention:** choose retention periods for security/command/provisioning audit records before launch; no arbitrary tracking-history retention is inferred from this design.
5. **Staff identity:** keep support staff outside customer memberships and map staff privileges through a separate internal role/grant model.
6. **Database portability:** production is Neon PostgreSQL. Retain portability where practical, but do not let untested cross-database abstraction weaken PostgreSQL constraints or concurrency guarantees.

### Status

Phase 0 has produced an evidence-backed source inventory and a Phase 1 design draft. The design is ready for owner review; it is not yet a production implementation authorization. No DDL, Java source, customer records, permissions, tests, device commands or deployment were changed in this checkpoint.


---

## Section 27 — Owner clarification: SIM economics, data efficiency and Phase 1 go-ahead (2026-12-17)

### A. Meaning of the 100 MB/day design target

The owner clarified that approximately **100 MB per vehicle/device per 24-hour day** is derived from the data allowance included in the SIM pricing TRAKL receives. Staying within this level is important to preserve the intended gross margin on each vehicle subscription.

This is therefore a **commercial unit-economics and engineering design target**, not merely an optional diagnostic benchmark.

Requirements:
- Design normal tracking operation to remain comfortably within the target where hardware, protocol, reporting frequency and network conditions permit.
- Prefer efficient protocol use, sensible reporting/configuration intervals, compact data handling, and avoidance of unnecessary transmissions.
- Evaluate data consumption as part of architecture and feature design, before adding traffic-heavy functionality.
- Preserve a reasonable operating margin below the nominal target where practical; do not intentionally design normal operation at the ceiling.
- Do not impose customer-facing quotas, usage warnings, throttling, tracking suspension, disconnection or feature restrictions when a device exceeds the target.
- Do not silently reduce tracking quality or compromise safety to meet the target.
- An over-target device triggers internal investigation and optimization, not automatic enforcement.
- Separate tracker/SIM traffic from app, dashboard, backend, camera/video and other network consumption. Camera/video functionality requires its own bandwidth and commercial assessment.
- Prefer measured per-SIM carrier data where available. Clearly distinguish measured values from estimates and identify the measurement period/source.
- Do not make a per-device 100 MB/day monitoring subsystem, dashboards, alerts or usage enforcement a launch requirement. Design normal vehicle tracking configuration and protocol behavior to stay comfortably within the target as far as practical. If a concrete operational issue later suggests abnormal data use, investigate it using available carrier evidence; routine daily metering is not required for the initial product. The target is not a customer allowance or contractual cap.

The target is based on current SIM pricing/allowance assumptions. If those commercial terms change, the target should be reviewed against actual cost and subscription revenue rather than treated as a permanent technical constant.

### B. Owner go-ahead and implementation boundary

The owner has confirmed that the overall TRAKL customer/fleet/security architecture and planned build-out are approved to proceed, with the clarification in Section 27A incorporated.

This authorizes the team to continue Phase 1 work, including:
1. Close the remaining technical design details against the actual Traccar schema and Neon PostgreSQL environment.
2. Prepare and implement the TRAKL domain foundation, additive schema and Java services in a controlled non-production development context/working branch.
3. Build migration, constraint, concurrency, provisioning and authorization tests, including PostgreSQL integration tests.
4. Continue the phased implementation of tenant authorization, provisioning/lifecycle, command policy, customer API and internal usage-cost visibility according to the approved architecture and test gates.

This is not blanket authorization to:
- Apply schema changes or data migrations to the production Neon database.
- Change live customer records, permissions, entitlements, billing or access.
- Deploy to the production Fly application or expose customer-facing features.
- Send physical engine-stop/restore commands or conduct unsafe vehicle testing.
- Enable camera/video, customer exports, sharing or other deferred capabilities without their stated separate controls and approvals.

Production migration/deployment remains a separate release decision after test evidence, backup/restore verification and a clear change plan. Physical engine control remains blocked until exact device/firmware/protocol/relay compatibility, stationary safety logic, command outcome handling and controlled testing have been verified.

### C. Working interpretation

Proceed proactively with the approved engineering program; do not repeatedly ask for approval for ordinary design, non-production implementation and testing steps already covered by this go-ahead. Stop and seek explicit approval before any production mutation, production deployment, live customer/access/billing change, physical vehicle command or separately deferred feature enablement.

No production system was changed by recording this clarification.


---

## Section 28 — Family tracking data model is separate from vehicle SIM economics (2026-12-17)

The owner clarified that the approximately 100 MB/device/day target in Section 27 applies to TRAKL vehicle/fleet tracking where TRAKL's supplied SIM/data pricing creates a per-vehicle operating-cost and margin constraint. It does **not** apply to family tracking.

Family tracking has a different connectivity model:
- A parent/guardian may use the family app over Wi-Fi or their own mobile-data service.
- A child device may use its own mobile-data SIM and data plan, which is not necessarily supplied or paid for by TRAKL.
- Do not impose the vehicle SIM target as a family-tracking quota, engineering ceiling, warning threshold, throttle or feature restriction.
- Do not reduce family location-update quality, safety behavior or functionality to meet the vehicle SIM commercial target.
- Continue to engineer efficient network use as good practice, but evaluate family tracking on its own functional, reliability, safety, privacy and actual operating-cost requirements.
- Keep vehicle/fleet SIM usage economics and family-app/device network traffic distinct in internal cost analysis and product assumptions. Do not attribute a parent's Wi-Fi or a child's independently supplied mobile-data usage to TRAKL's vehicle SIM allowance.

This distinction does not change the approved family role/security model, guardian permissions, customer isolation or other family safety requirements.

### Phase 1 commencement

The owner has confirmed this distinction and reaffirmed that Phase 1 may proceed under the Section 27B implementation authorization. Phase 1 work may now begin in a controlled non-production development context. Production schema/data changes, production deployment, live customer/access/billing changes, physical vehicle commands and separately deferred feature enablement remain subject to the release gates already documented.

No production system was changed by this documentation update.


---

## Section 29 — Phase 1 baseline inspection (2026-12-17)

Read-only inspection of the current trakl-production codebase, carried into the isolated Phase 1 working branch. No production database was accessed or changed.

### A. Repository and build conventions
- Backend is Java 21, built with Gradle; current source declares Traccar 6.18.1.
- Liquibase changelog master is schema/changelog-master.xml; the current final include is changelog-6.18.0.xml.
- Main.run installs MainModule, DatabaseModule and WebModule through Guice.
- DatabaseModule provides the JDBC DataSource and runs Liquibase during application startup when a changelog is configured.
- The startup path calls liquibase.clearCheckSums() immediately before liquibase.update(). This is a material migration-operational behavior and must be considered in release controls; do not casually alter historical changelogs or rely on startup as a safe production migration mechanism.
- Build includes H2, PostgreSQL, MySQL, MariaDB and SQL Server JDBC drivers. This confirms driver dependencies only, not verified migration portability.
- Existing tests use JUnit 5 and H2 for focused storage tests. A real PostgreSQL integration test remains required for TRAKL migration constraints and transaction behavior.

### B. Confirmed Traccar identity/resource key types
- tc_users.id is INT; tc_devices.id is INT; tc_groups.id is INT.
- tc_devices.groupid is INT and references tc_groups.id.
- tc_groups.groupid is INT and represents the parent group relationship.
- tc_user_device and tc_user_group store userid and resource IDs as INT.
- Java User, Device and Group models use Traccar storage names tc_users, tc_devices and tc_groups.
- User.getManager() derives manager status from non-zero userLimit; this is not a TRAKL role.
- Device and Group inherit groupId from GroupedModel; Traccar group hierarchy supports inheritance/descendant access and must not be used as the TRAKL tenant boundary by itself.

Schema consequence: TRAKL-owned primary keys may use BIGINT, but every direct FK to existing Traccar user/device/group IDs must match their actual INT type. Do not model those foreign keys as BIGINT and rely on implicit database casts.

### C. Persistence integration consequence
- Traccar DatabaseStorage maps Java model properties to database columns using reflection and uses generated-key JDBC inserts.
- TRAKL domain records should not be added as generic Traccar BaseModel/StorageName resources unless a concrete reason is established. Initial domain persistence should use explicit, parameterized JDBC repositories and explicit transaction boundaries.
- DatabaseModule already provides a DataSource; the Phase 1 service/repository wiring should reuse that datasource rather than opening a second pool.
- The domain layer should be isolated from generic Traccar CRUD and permission behavior.

### D. Initial schema design decisions
1. TRAKL-owned entity IDs use BIGINT; direct references to tc_users, tc_devices and tc_groups use INT.
2. Membership has a unique traccar_user_id and exactly one customer; Traccar manager/admin flags are not used to encode TRAKL roles.
3. Resource registry uses explicit typed references for devices and groups (rather than an unvalidated polymorphic ID), with database constraints preventing a row from representing both or neither.
4. Resource ownership/assignment history is retained; one current customer assignment per device/group is enforced with PostgreSQL partial unique indexes.
5. Membership-resource grants retain grant/revoke history and enforce same-customer consistency through composite foreign keys.
6. Asset ownership remains separate from service/resource assignment.
7. Customer entitlements remain separate from Traccar expiration and hardware ownership.
8. Provisioning idempotency and step history are durable.
9. Command operations and security audit are separate durable records; queue/sent is not treated as physical execution.
10. Usage-by-SIM schema is deferred until the actual provider measurement source and reporting semantics are known. Vehicle SIM economics and family device/app connectivity remain separate as Sections 27–28 specify.

### E. Migration safety
- Add new TRAKL changesets after the existing 6.18.0 include; do not rewrite historical changesets.
- Production startup currently runs Liquibase automatically when configured. The new changeset must first be tested against a disposable PostgreSQL database using the same schema baseline, followed by a migration rehearsal from a representative current schema.
- Do not point a development build at production Neon. No production migration/deployment is authorized by this baseline work.

### F. Working branch
- Phase 1 work branch created: trakl-phase1-domain-foundation.
- Branch base: the then-current trakl-production head containing Sections 27–28 and the owner-approved Phase 1 go-ahead.
- All implementation changes in this phase are isolated to the working branch until reviewed and separately released.


---

## Section 30 — Phase 1 initial domain foundation implementation (2026-12-17)

All changes below are isolated to branch trakl-phase1-domain-foundation. No production Neon database, production Fly app, live customer record, live permission, billing record or physical tracker was changed.

### A. Additive Liquibase foundation drafted
- Added schema/changelog-trakl-1.0.xml.
- Added the new include after changelog-6.18.0.xml in schema/changelog-master.xml on the working branch only.
- Initial domain tables:
  - trakl_customers
  - trakl_memberships
  - trakl_customer_resources
  - trakl_membership_resource_grants
  - trakl_entitlements
  - trakl_templates
  - trakl_provisioning_operations
  - trakl_provisioning_steps
  - trakl_asset_ownership
  - trakl_command_operations
  - trakl_audit_events
- TRAKL-owned primary keys use BIGINT. Direct Traccar references use the inspected INT type.
- Customer-resource rows use explicit device/group reference columns and a shape check; partial unique indexes are PostgreSQL-specific and enforce one current tenant assignment per device/group.
- Composite foreign keys enforce that membership grants and command operations refer to resources/memberships in the same customer. Command-operation resource FK also ties the target device ID to the registered device resource.
- Customer, role, resource, provisioning and command state checks are included in a PostgreSQL-specific Liquibase changeset.
- SIM usage ingestion table intentionally not included until the SIM provider's measured usage source and billing-day semantics are known.
- Dedicated support-access grant table remains a subsequent schema step after the internal staff identity mapping is finalized.

### B. Initial Java domain context
Added:
- org.traccar.trakl.domain.TraklCustomerType
- org.traccar.trakl.domain.TraklRole
- org.traccar.trakl.domain.TraklCustomerContext
- org.traccar.trakl.domain.CustomerContextRepository

The repository uses the existing injected JDBC DataSource, resolves the authenticated Traccar user ID to exactly one active TRAKL membership/customer, returns no context for missing/inactive membership/customer, and throws on ambiguous active membership rather than selecting one. It is not yet wired into API request authorization and does not expose customer endpoints.

Added H2/JUnit tests for active resolution, missing membership, ambiguous membership and suspended customer behavior.

### C. CI and validation status
- Updated the Gradle workflow on this working branch to run on trakl-phase1-domain-foundation pushes (and retained the existing master trigger). This does not change production deployment workflow.
- GitHub Actions Gradle build for source commit dce19642b44e0a3940477581ad23675886343bd2 completed successfully. The configured ./gradlew build task passed, covering compilation, JUnit tests and Checkstyle for that source state. The later 201c8510 documentation-only commit has its own workflow run in progress; it did not change Java or schema files.
- No local Gradle execution was possible in the current environment because GitHub network access was unavailable to the local container.
- The Liquibase changeset has not yet been executed against PostgreSQL. H2 unit tests, even if they pass, do not validate PostgreSQL partial indexes, composite FK creation, Liquibase SQL splitting, or migration from the current production schema.
- The migration must be rehearsed on a disposable PostgreSQL database before any production release decision.

### D. Next Phase 1 work
1. Fetch final GitHub Actions result and resolve any compile/test/Checkstyle failures.
2. Validate the Liquibase XML and run it against a disposable PostgreSQL 16/Neon-compatible database, including FK/index/check constraints.
3. Add PostgreSQL integration tests for migration, tenant constraints, concurrent retail device assignment and idempotent provisioning.
4. Implement transaction-aware repositories and services for customer context, authorization, resource registry and provisioning.
5. Add staff/support grant model after internal staff identity mapping.
6. Continue API integration tests before any customer route is enabled.

### Status
This is the first Phase 1 implementation slice, not a completed or production-ready tenant authorization system. The schema and Java context resolver are on an isolated branch; API enforcement, provisioning execution, support access, full authorization, PostgreSQL migration validation and release gates remain outstanding.


---

## Section 31 — Phase 1 customer authorization foundation (2026-12-17)

### A. PostgreSQL migration validation
- A PostgreSQL 16 service was added to the isolated branch's Gradle CI workflow.
- The first migration-test run exposed an XML parsing error caused by an unescaped SQL comparison operator in the Liquibase XML. The XML was corrected by escaping the operator.
- GitHub Actions run 50017191767 for commit 74f1ea6dc1e7c3c642841bdaf84a39e2d9aa80c0 completed successfully. The configured ./gradlew build passed, including the full test task, Checkstyle, Liquibase master changelog application against a clean PostgreSQL 16 database and the migration test's cross-customer resource/grant constraint assertions.
- This is a clean PostgreSQL 16 migration test, not yet a migration rehearsal from a production-shaped Neon backup. It does not authorize or perform any production migration.

### B. Customer authorization service foundation
Added:
- TraklAction
- CustomerAuthorizationSnapshot
- CustomerAuthorizationRepository
- CustomerAuthorizationService
- CustomerAuthorizationServiceTest

The repository evaluates the active customer resource, active entitlement and explicit resource grant in one SQL statement, so the authorization decision is based on one database snapshot rather than multiple independently opened connections.

Initial policy enforced by the service:
- Retail owner: resources registered to their retail customer; only the two enumerated engine commands on a device resource.
- Fleet owner: resources registered to their fleet customer; only the two enumerated engine commands on an individually addressed device resource.
- Fleet operator: only explicitly granted resources; view-only.
- Family guardian: only explicitly granted family resources; view-only.
- Customer type/role mismatch denied.
- Missing/inactive resource, missing/expired entitlement, or missing required grant denied.
- Group resources cannot be targeted by engine commands.

The service is not yet wired into API request filters/resources, so existing Traccar endpoints are not yet protected by it. No customer-facing route has been enabled.

### C. Remaining verification
- Latest authorization-service commits have queued/running Gradle CI checks; do not mark the latest source state as passed until the latest branch-head workflow is complete and successful.
- Add integration coverage for revoked grants, group hierarchy/tenant boundaries, entitlement vehicle limits, customer status lifecycle, and transaction-safe resource assignment.
- Add a dedicated transaction-aware resource/provisioning repository/service. Retail one-device assignment must lock the customer row and enforce the limit in the same PostgreSQL transaction, including concurrent attempts.
- Add authenticated API integration enforcement before the service is treated as an effective security boundary.
- Add full production-shaped Neon migration rehearsal only in a disposable restored database; never use the live production database for test migrations.

### D. 100 MB/day operational interpretation refinement
The owner clarified that normal vehicle tracker traffic should be engineered to remain comfortably below the SIM-plan economic target, but routine per-device 100 MB/day monitoring is not a launch requirement. The architecture should achieve the target through sensible protocol/configuration/reporting choices rather than adding a complicated monitoring or enforcement subsystem. No customer-facing quota, warning, throttle, suspension, disconnection or tracking-quality compromise. Family tracking remains entirely outside this vehicle-SIM target as specified in Section 28.


### E. Idempotent provisioning-operation foundation
Added:
- TraklProvisioningState
- TraklProvisioningOperation
- ProvisioningOperationRepository
- ProvisioningService
- ProvisioningServiceTest

Initial behavior:
- Begins a durable PENDING operation with request payload and SHA-256 request hash.
- Idempotency keys are hashed and scoped by customer, or by actor for customer-less operations; the same scoped key and same request returns the original operation.
- Reusing a scoped key for a different operation/request is rejected.
- State transitions are allowlisted and persisted with compare-and-set semantics (expected prior state in the UPDATE), preventing two workers from both successfully claiming the same PENDING operation.
- Supported initial transitions: PENDING to RUNNING/CANCELLED; RUNNING to RECONCILE_REQUIRED/COMPLETED/FAILED; RECONCILE_REQUIRED to RUNNING/FAILED/CANCELLED. Terminal states cannot restart.
- Request/result payloads are size-limited to the current schema column capacity.

This is an operation-ledger foundation only. It does not yet create Traccar users/groups/devices or execute provisioning side effects. Step-level operation execution, recovery/reconciliation workers, transactionally safe retail/fleet resource assignment and Traccar permission reconciliation remain to be implemented.

### F. Latest CI status
- The clean PostgreSQL 16 migration test passed in workflow run 50017191767.
- The customer authorization code passed Gradle build, tests and Checkstyle in workflow run 50017902711 (source commit ecba3fda71ee7a0ff1db27eb37c0ea5a6669cdb8).
- Provisioning classes and tests were added afterward. The initial provisioning CI run identified two Checkstyle-only issues (import grouping and a fully qualified Connection type); both were corrected.
- GitHub Actions run 50018518795 for source commit 9593ebec9e4ff2be0bec7c4db5a4c74cf933dc17 completed successfully. Its configured ./gradlew build passed compilation, all JUnit tests, Checkstyle and the PostgreSQL 16 migration integration test. This commit contains the authorization and provisioning source/tests after the Checkstyle and test-literal corrections. Later commits 0a1754c8 and 616cbbb6 changed only the branch CI concurrency configuration and this handoff document; no Java or schema source changed after the passing source commit. A later workflow run for the documentation/workflow-only commits may still be pending.


---

## Section 32 — Transactional resource assignment and vehicle entitlement limits (2026-12-17)

### A. Internal assignment implementation
Added:
- CustomerResourceAssignmentRepository
- CustomerResourceAssignmentService
- CustomerResourceAssignmentServiceTest

The assignment service method is package-private within the TRAKL domain package and is intended for TRAKL-controlled provisioning only. It is not a customer endpoint and does not give retail owners, fleet owners, operators or family guardians device-management capability.

For each assignment:
1. Lock the active customer row with SELECT ... FOR UPDATE.
2. Return the existing active resource for an idempotent repeat assignment to the same customer.
3. Reject a device already actively registered to another customer.
4. Require an active customer entitlement.
5. For retail, enforce exactly one active device regardless of any higher entitlement field.
6. For fleet, require a positive active entitlement vehicle_limit and enforce the active device count against it.
7. For family, do not apply the vehicle/fleet SIM vehicle limit. Family resources still require an active family entitlement and remain provisioned by TRAKL-controlled workflow.
8. Insert the active device resource and commit in the same transaction.

The customer-row lock serializes simultaneous assignments for the same customer. The PostgreSQL partial unique index independently prevents a device from being actively registered to two customers.

### B. PostgreSQL constraints and concurrency test
- Added PostgreSQL check constraint chk_trakl_vehicle_limit_positive: a configured vehicle_limit must be NULL or greater than zero.
- Extended TraklSchemaMigrationTest to create a retail customer with a one-vehicle entitlement and concurrently attempt to assign two different devices. Exactly one assignment must succeed.
- Added H2 tests for retail one-device enforcement, fleet entitlement limit, family assignment without vehicle-SIM cap, inactive-customer rejection, idempotent same-device assignment and cross-customer device reassignment denial.

### C. Validation
- GitHub Actions run 50019752536 for commit 026036734acc1f00f29cbb1edae21c0a6882e875 completed successfully.
- The configured ./gradlew build passed, including Java compilation, JUnit tests, Checkstyle, clean PostgreSQL 16 Liquibase migration, tenant FK/unique checks and the concurrent retail assignment integration test.
- No production database or deployment was changed.

### D. Remaining boundaries
- This assignment foundation does not yet create Traccar groups/users, set tc_devices.groupid, create Traccar permission links, or reconcile resource hierarchy. Those operations must be part of the idempotent provisioning workflow and tested before any customer can use tracking.
- It does not expose customer self-service device addition/removal.
- The 100 MB/day vehicle SIM target remains an engineering configuration objective, not a usage quota or monitoring requirement. Family traffic remains outside it.


---

## Section 33 — Durable provisioning step ledger (2026-12-17)

### A. Step-level execution foundation added

Added on `trakl-phase1-domain-foundation`:
- `TraklProvisioningStepState`
- `TraklProvisioningStep`
- `ProvisioningStepRepository`
- `ProvisioningStepRepositoryTest`

The step repository now provides:
- Idempotent creation of a named step within a provisioning operation.
- Atomic compare-and-set transition from PENDING to RUNNING; concurrent workers cannot both claim the same step.
- Attempt counting and start timestamps.
- Completion with a recorded Traccar-side target type/ID.
- Separate handling for a known failure (FAILED) versus an uncertain external result (RECONCILE_REQUIRED).
- Conditional updates so a step cannot be completed, failed or marked uncertain unless it is currently RUNNING.
- Bounded error/result fields aligned with the existing schema.

### B. Important recovery behavior

If a process stops after contacting Traccar and the result is uncertain, the step must not be blindly repeated. It is marked RECONCILE_REQUIRED so the next workflow stage can inspect the actual Traccar state before deciding whether to complete or retry. This avoids creating duplicate groups/users or assigning resources twice when a network timeout occurs after the remote system may already have applied the change.

The current implementation is a durable step ledger and state-transition repository. It does not yet execute provisioning handlers, automatically recover abandoned RUNNING steps, create Traccar users/groups, write permission links, or reconcile device group membership. Those are subsequent integration tasks. In particular, automatic retry of an uncertain external side effect is deliberately not implemented.

### C. Validation status

- Added H2/JUnit tests for idempotent step creation, exclusive start, successful completion, known failure and uncertain-result reconciliation.
- Latest branch-head workflow run for source commit `672c56bb6cce53cac788e427ff975ca534db5919`: GitHub Actions run `50022814149`, status IN_PROGRESS at the time this section was recorded.
- Do not mark the new step repository/tests as CI-verified until that run completes successfully.
- Previous branch baseline remains verified by successful run `50020130624`; the new step code was added after that run.
- No production database, deployment, customer record, Traccar account/group, permission or physical tracker was changed.

### D. Next implementation stage

Build the controlled workflow executor and Traccar provisioning adapters. The executor will run named steps in a defined order, persist each result, stop safely on failure/uncertain outcomes, and resume only after reconciliation. Traccar group/user creation, device group assignment and permission-link creation must each be independently idempotent and tested before any customer API is enabled.


---

## Section 34 — Traccar provisioning integration review (2026-12-17)

### A. Source-level integration findings

Reviewed the Traccar 6.18.1 APIs used for groups, users, devices and permissions:
- `Storage` is the supported internal abstraction for creating/updating Traccar models and permission links.
- `Group` is a `GroupedModel`; a customer root group must have no parent group (`groupId = 0`).
- Traccar permission conditions include group descendants for grouped models unless explicitly excluded. This supports a customer-specific root group with devices placed beneath it, but actual positive/negative authorization tests are still required.
- The generic `GroupResource` inherits unrestricted object CRUD patterns from `SimpleObjectResource`; customer-facing group creation must not be exposed through that route.
- The generic `UserResource` has special registration and manager logic. TRAKL must create customer users through an internal provisioning service, never by granting customers Traccar manager status or user administration.
- Permission links are represented by Traccar `Permission` objects and are written through `Storage.addPermission`; raw customer access to `PermissionsResource` remains prohibited.
- A customer root group can be granted to a customer user so group-descendant resource access is available through Traccar's existing permission mechanism. This must be reconciled against the TRAKL registry and tested for cross-tenant isolation.

### B. Identity and recovery safeguards

- Customer user creation needs a deliberate invitation/credential activation flow. Do not generate or log a plaintext password, and do not silently enable an account with an unknown credential.
- Traccar user records must remain ordinary non-administrator, non-manager identities. The TRAKL role/membership tables remain the authoritative business-role source.
- Group creation, customer root-group registration, membership/user creation, permission linking and device group assignment are separate external/database side effects. Each must have a durable provisioning step and a reconciliation rule.
- An uncertain create/link result must be inspected before retry; deterministic customer markers and exact target checks are required to avoid adopting an unrelated pre-existing Traccar object.
- Traccar `Storage` methods and TRAKL JDBC repositories do not expose one shared transaction. The workflow therefore uses a recoverable sequence with explicit reconciliation, not a false claim of cross-system atomicity.

### C. CI correction

- Workflow run `50022884661` reached Java compilation and test execution; tests ran, but Checkstyle failed on indentation and an unnecessary fully-qualified type in `ProvisioningStepRepository`.
- Those Checkstyle issues were corrected in commit `2e49a0f5eb47b8ebe96adaed87568dd58cd2a861`.
- Workflow run `50023456499` for that corrected source commit was still running when this section was recorded. Do not mark the latest step-repository code verified until its run succeeds.
- No Traccar user, group, device, permission, production database or deployment has been changed by this source review.

### D. Next implementation slice

Implement the internal customer root-group adapter first, including deterministic ownership markers, duplicate detection, safe registration into `trakl_customers.root_group_id`, and reconciliation tests. Then add user invitation/activation and permission linking. Device group assignment must be integrated with the existing customer-resource assignment rules and verified against group inheritance before enabling customer tracking routes.


---

## Section 35 — Customer root-group provisioning adapter (2026-12-17)

### A. Internal adapter added

Added on `trakl-phase1-domain-foundation`:
- `CustomerRootGroupRepository`
- `CustomerRootGroupService`

The service is an internal provisioning component; it is not exposed as a customer API.

Behavior:
- Uses Traccar's `Storage` abstraction to create and inspect `Group` records.
- Creates each customer root group with `groupId = 0`.
- Adds a deterministic `traklCustomerId` custom attribute to identify ownership. Group names are display labels, not ownership proof.
- On retry, searches for the exact customer marker and reuses only one matching root-level group.
- If the database already records a root group, verifies that the referenced Traccar group exists and carries the correct customer marker and root hierarchy.
- Rejects duplicate markers, wrong hierarchy, missing registered groups and conflicting ownership rather than adopting or silently repairing them.
- Registers the Traccar group ID in `trakl_customers.root_group_id`.

### B. Cross-system retry protection

The repository locks the customer row with `SELECT ... FOR UPDATE` while the Traccar group is inspected/created and the resulting ID is registered. This serializes root-group provisioning for the same customer across application instances. If Traccar creates the group but the database registration fails, the deterministic marker allows a later attempt to locate and reconcile that same group instead of creating another.

The Traccar storage write and TRAKL database update still do not share one distributed transaction. The marker-and-reconcile behavior is the recovery mechanism; it is not described as atomic across both systems.

### C. Validation status and limits

- Source files were committed as `abeea973eaaa3a72b0e209ec6465bcb843089d79` and `15e955da62af526b36fd6660ff3cd77da7f97ff1`.
- The first commit's workflow was cancelled when the next commit was pushed. Workflow run `50024297902` for the latest service commit was queued at the time this section was written. Do not treat this adapter as build- or test-verified until CI completes successfully.
- Dedicated tests for first creation, idempotent retry, registered-group reconciliation, duplicate-marker rejection and database registration remain to be added.
- The adapter has not been wired into an API or live provisioning endpoint.
- No production database, deployment, Traccar group, user, permission, device or customer record was changed.

### D. Next work

Complete tests and CI validation for the root-group adapter. Then integrate it with the durable provisioning step executor so the operation's RUNNING/COMPLETED/RECONCILE_REQUIRED states accurately track the external Traccar write and database registration. Only after that should customer-user invitation/activation and permission-link adapters be implemented.


---

## Section 36 — Root-group provisioning step orchestration (2026-12-17)

### A. Durable workflow integration added

Added on `trakl-phase1-domain-foundation`:
- `CustomerRootGroupProvisioningStepService`
- An explicit `RECONCILE_REQUIRED -> RUNNING` compare-and-set transition in `ProvisioningStepRepository.startReconciliation`.

The orchestration service now:
1. Validates the operation/customer identifiers and display name.
2. Ensures the durable `customer-root-group` step exists as `PENDING`.
3. Claims a new step with the existing atomic `PENDING -> RUNNING` transition.
4. Calls the root-group adapter, which verifies or creates the marked Traccar root group and registers its ID in `trakl_customers.root_group_id`.
5. Records target type `GROUP` and the Traccar group ID, then conditionally marks the step `COMPLETED`.

### B. Recovery and fail-closed behavior

- A step already in `COMPLETED` is not blindly trusted: the service re-verifies the registered Traccar root group and checks that its ID matches the durable step result.
- A step in `RECONCILE_REQUIRED` can only be re-entered through the explicit atomic reconciliation transition. The root-group adapter then inspects actual Traccar records and reuses only the unique exact customer marker; it rejects duplicates, wrong ownership and non-root hierarchy.
- A step left in `RUNNING` is not automatically taken over. It may belong to a live worker or a process that stopped at an uncertain point. It must be reconciled deliberately; no timeout-based retry or lease takeover has been added.
- A step in `FAILED` is not automatically retried.
- Any exception during the root-group adapter call is conservatively recorded as `RECONCILE_REQUIRED`, because the caller cannot safely prove whether the external Traccar write or TRAKL registration already occurred.
- If the Traccar operation succeeds but ledger completion cannot be recorded, the service attempts to mark the step for reconciliation. If the ledger itself is unavailable, the step remains in its last durable state and the error is surfaced; the system does not pretend the two systems share one transaction.

This is recoverable orchestration, not distributed atomicity. The existing customer-row lock serializes root-group inspection/creation/registration for one customer. The longer external call inside that database transaction remains a design tradeoff for later review.

### C. Tests added

- Step repository test for explicit `RECONCILE_REQUIRED -> RUNNING` restart, attempt count increment and rejection of a second concurrent restart.
- Orchestration tests for PENDING execution and completion, COMPLETED re-verification, mismatched recorded group ID, explicit reconciliation re-entry, refusal to repeat RUNNING or FAILED steps, and uncertain root-group errors being marked for reconciliation.

### D. Validation and limits

- Source and tests are committed to the isolated development branch. GitHub Actions validation for the latest branch head is pending; do not treat this slice as verified until the latest workflow completes successfully.
- No customer-facing API route, user invitation, Traccar permission link or device group assignment has been added.
- No production database, deployment, customer record, Traccar user/group, permission or physical tracker has been changed.


---

## Section 37 — Customer invitation foundation (2026-12-17)

### A. Additive invitation schema

Added `changelog-trakl-1.1.xml`, included after the existing TRAKL 1.0 domain migration. It creates:
- `trakl_invitations`: customer, normalized email, intended role, lifecycle status, one-way token hash, inviter, expiry and acceptance metadata.
- `trakl_invitation_resource_grants`: explicit customer-scoped resource IDs intended for a future fleet-operator or family-guardian membership.

Composite foreign keys bind each invitation grant to the same customer as both its invitation and resource. The PostgreSQL migration also adds a pending-invitation lookup index and prevents duplicate pending invitations for the same customer/email.

### B. Invitation issuance service

Added:
- `TraklInvitationStatus`
- `TraklInvitation`
- `TraklCreatedInvitation`
- `CustomerInvitationRepository`
- `CustomerInvitationService`

Issuance behavior:
- Generates a 256-bit random URL-safe token; stores only its SHA-256 hash.
- Returns the raw token once to the trusted caller for later delivery; it must never be logged or stored in plaintext.
- Normalizes email addresses.
- Enforces a lifetime between one hour and fourteen days.
- Requires an active customer, a registered root group and a currently active entitlement.
- Enforces role/customer-type compatibility: retail owner for retail, fleet owner/operator for fleet, family guardian for family.
- Owner invitations cannot carry resource grants. Fleet operators and family guardians must be invited with at least one explicit resource.
- Resource grants are limited to active `DEVICE` resources registered to the same customer. No group-wide inheritance is introduced.
- Expired pending invitations for the same customer/email are marked `EXPIRED` before a replacement is inserted.
- Customer locking and one transaction cover invitation creation and all associated resource-grant rows.

### C. Security boundary and unfinished work

This is the internal invitation-issuance foundation, not a public invitation endpoint or completed activation workflow.
- No email is sent yet. Delivery must use a configured mail workflow and must not expose tokens in logs or API responses to unrelated users.
- No public invitation-preview or acceptance endpoint exists yet.
- No Traccar user is created or activated by invitation issuance.
- `CustomerInvitationRepository.acceptInvitation` now provides an atomic database activation operation for an already-created Traccar account: it locks the pending unexpired invitation, rechecks customer/root-group/entitlement status, verifies exact account email and rejects administrator, manager and disabled accounts, creates one active TRAKL membership, copies only the invitation's still-active same-customer device grants, and marks the invitation accepted in the same transaction.
- The activation operation is single-use. A second attempt with the same token is rejected.
- No Traccar permission link is created; TRAKL's explicit membership and resource-grant records remain the authorization source.
- New Traccar account creation, authenticated linking of an existing account, and the public activation endpoint are not implemented yet.
- The service currently trusts its internal caller. Any future API must derive the inviter from the authenticated server principal, enforce TRAKL staff authorization, and never trust a client-supplied actor ID.
- Activation must verify token hash, pending status and expiry atomically; bind the verified email to the account; create/link a non-admin, non-manager Traccar user; and activate the membership plus all explicit grants transactionally. Cross-system user creation must use the durable provisioning ledger and safe reconciliation.
- Existing Traccar accounts require a separate authenticated-linking path; they must not be silently taken over by an email-only invitation.

### D. Validation

- Added PostgreSQL migration assertions for both invitation tables.
- Added H2 repository tests for normalized email, one-way token storage, role/customer compatibility, active entitlement/root-group requirements, explicit same-customer device grants, expiry/email validation, and atomic membership activation with one-time token use.
- Latest GitHub Actions validation is pending. No production migration, invitation email, customer account, membership, Traccar user, permission link or deployment has been created.


---

## Section 38 — Customer roles, delegated management and controlled tracking visibility (2026-12-17)

### A. Approved operating model

The customer access model distinguishes account ownership, delegated business management, vehicle operation, tracking visibility and TRAKL-provided management. These are separate concepts and must not be collapsed into Traccar administrator/manager flags.

#### Fleet customer

- **Fleet owner** is the ultimate customer-side authority for the business account and its fleet. The owner can appoint and remove business managers, subject to TRAKL policy and the purchased service.
- **Business manager** receives delegated fleet-management authority. A manager cannot appoint/remove other managers, transfer ownership, remove the owner, or elevate their own privileges. The owner may separately authorize a manager to invite/remove fleet operators; that authority is not automatic and must be represented explicitly.
- **Fleet operator** has no vehicle-location visibility by default and has no invitation ability. Vehicle operators normally report theft, loss or operational incidents to appointed management. Management uses TRAKL to locate vehicles and take any separately authorized action.
- **Exceptional operator tracking visibility** is permitted only where an operational use case requires it (for example, taxi fleets coordinating nearby vehicles). It is read-only and must be explicitly approved and assigned by TRAKL. A customer owner or manager may request this capability but cannot grant it themselves. An operator cannot grant it to another operator.
- Operator tracking visibility must be limited to explicit device resources, never inherited from a customer root group or broad category group. It does not include commands, configuration, user management or invitation rights.

#### TRAKL-provided paid management

- Paid management is a separate commercial service/entitlement, not a transfer of customer ownership and not an ordinary customer membership role.
- Authorized TRAKL personnel receive an internal staff identity and a separately recorded, customer-scoped management assignment appropriate to the purchased service and staff authority level.
- Staff access must be named, scoped, audited and least-privilege. Support remains read-only by default and ticket/reason-bound under the existing support-access policy. No unrestricted impersonation.
- Internal staff invitations/assignments use an internal authorization workflow, not the customer invitation workflow.

#### Retail customer

- Retail is a single-vehicle customer model. No ordinary customer invitation or delegated management capability is required at launch.
- Exceptional additional access, if ever needed, is handled by TRAKL rather than exposed as a retail self-service invitation feature.

#### Family customer

- The subscribing/initial parent is the **primary guardian** and remains the household authority.
- At launch, the primary guardian receives one complimentary additional-guardian invitation as a promotional entitlement.
- The additional guardian receives the same approved household tracking visibility as the primary guardian, but cannot invite or revoke guardians, manage the subscription, or change the primary guardian.
- Only the primary guardian may revoke the additional guardian. Replacing/reinstating the complimentary guardian or obtaining further guardian access requires TRAKL assistance/authorization.
- The primary guardian role must remain explicitly identifiable and must not transfer automatically if that membership is revoked or becomes inactive.
- The complimentary invitation allowance is a one-time promotional entitlement, separate from customer identity and tracking-resource authorization.

### B. Invitation policy

| Customer / role | Who may initiate | Invitation scope |
|---|---|---|
| Retail owner | TRAKL-controlled onboarding | No ordinary customer invitations |
| Fleet owner | Owner | Business manager; fleet operator |
| Fleet manager | Only when owner has explicitly enabled operator administration | Fleet operator only; never another manager |
| Fleet operator | Nobody acting as operator | No invitation capability |
| Family primary guardian | Primary guardian | One complimentary additional guardian |
| Family additional guardian | Nobody acting as additional guardian | No invitation capability |
| TRAKL internal staff | Authorized TRAKL approver | Separate internal staff/customer assignment workflow |

A customer invitation is an access offer; membership activation establishes the actual customer relationship. Neither is a commercial trial. Trials and paid service periods remain customer entitlements and are independent of invitations and membership roles.

### C. Authorization implementation requirements

The current Phase 1 implementation has only the initial roles `RETAIL_OWNER`, `FLEET_OWNER`, `FLEET_OPERATOR`, and `FAMILY_GUARDIAN`. The current authorization service permits an operator to view a device when any active membership resource grant exists. That is not sufficient for the newly approved policy: an ordinary owner-issued operator invitation must not create tracking visibility.

Before customer-facing endpoints are enabled, the domain model/schema must be extended to distinguish at least:
- Fleet owner and fleet manager.
- Fleet operator membership from separately TRAKL-approved operator tracking visibility.
- Family primary guardian and additional guardian.
- Manager capabilities for operator administration, explicitly enabled by the owner.
- TRAKL internal staff identities and customer-scoped staff assignments, separate from customer memberships.
- The one-time family additional-guardian promotional allowance.
- Commercial management-service entitlements, separate from roles and identity.

Operator location access must be fail-closed unless an active, explicit, TRAKL-authorized visibility grant exists for the exact device. Invitation acceptance alone must never create that exceptional grant. Owner/manager authority to manage business users must be enforced server-side and must not be inferred from UI visibility or Traccar `userLimit`.

Do not implement staff roles by assigning Traccar administrator/manager flags. Do not create broad Traccar permission links as a substitute for TRAKL membership, capability and resource authorization.

### D. Scope and implementation sequence

1. Extend the role and capability model, preserving the existing customer/resource tenant boundary.
2. Add explicit grant provenance/authority so TRAKL-approved operator visibility cannot be created through customer invitations.
3. Add primary/additional guardian identity and the one-time promotional allowance with revocation rules.
4. Add owner-controlled manager capabilities, including operator administration, without manager-of-manager authority.
5. Design the separate internal staff/customer assignment and paid-management entitlement model.
6. Add repository and authorization tests, including negative tests proving that customer-issued invitations cannot enable operator tracking.
7. Only then implement invitation actor authorization, Traccar account creation/linking, email delivery and public activation endpoints.

No pricing tiers are being finalized in this phase. No production migration, deployment, customer account, staff assignment, membership, Traccar permission link or live tracking visibility has been created by this decision record.


---

## Section 39 — Default-deny fleet operator tracking visibility (2026-12-17)

### A. Authorization behavior changed

The customer authorization path now distinguishes ordinary membership resource grants from the exceptional TRAKL-approved operator tracking grant.

- A fleet operator cannot view vehicle locations merely because a customer invitation or ordinary membership resource grant references a device.
- Fleet operator `VIEW_TRACKING` requires a matching active row in `trakl_operator_tracking_grants` for the exact membership, customer and device.
- The grant must be active, not revoked, and have a grant timestamp no later than the current time.
- Operator commands remain denied, including when the exceptional tracking grant exists.
- Family guardian access continues to use the ordinary explicit membership resource grant.
- Fleet owner and retail owner command rules remain unchanged.

### B. Invitation behavior tightened

A customer-issued `FLEET_OPERATOR` invitation must contain no tracking resource grants. It can establish the operator membership identity, but it cannot grant location visibility. Any employment/vehicle assignment record and any exceptional tracking authorization are separate concepts.

### C. Additive database migration

Added `changelog-trakl-1.2.xml`, included after TRAKL 1.1. It creates `trakl_operator_tracking_grants` with:
- Customer, membership and exact resource identity.
- Active/revoked lifecycle.
- Required approver Traccar user ID and non-empty approval reason.
- Grant timestamp and revocation timestamp.
- Composite foreign keys that ensure membership and resource belong to the same customer.
- An index for membership/resource/status/revocation lookups.

### D. Important limitation — staff approval is not yet enforceable

The current migration records an approver user ID but does not yet prove that the approver is an authorized TRAKL staff member. No public or customer-facing method creates these rows, and no operator visibility should be enabled until the separate internal staff identity/authorization model and a staff-only grant/revocation service are implemented.

The table is an authorization ledger foundation, not a completed staff approval workflow. Do not insert grants manually or expose a route for customers to create them.

### E. Tests and validation status

- Authorization tests now assert that ordinary customer resource grants do not enable operator tracking.
- Positive test asserts exact matching TRAKL approval enables read-only tracking but still does not enable commands.
- Negative test asserts approval for a different resource does not grant visibility.
- PostgreSQL migration integration test asserts the new table exists.
- Latest branch commits include this implementation. GitHub Actions validation must complete successfully before marking it build-verified.
- No production database migration, customer-facing route, staff authorization workflow, operator visibility grant or deployment has been created.


---

## Section 40 — Approved fleet operator service and fleet-wide read-only visibility (2026-12-18)

**This section supersedes any conflicting operator invitation, per-operator assignment, or exceptional per-device visibility wording in Sections 38 and 39.** The default-deny security principle remains, but the approved commercial and access model is now the following.

### A. Standard fleet service

- The standard fleet product is designed for the owner and business management team.
- The owner has ultimate authority. The owner may invite business managers. Managers cannot appoint/remove managers, elevate themselves, transfer ownership or override the owner.
- Managers receive the fleet-management capabilities delegated by the owner, subject to TRAKL policy. They can oversee vehicles and operational/driver records through the business interface.
- A business may prepare its operational setup in TRAKL, including vehicle records and internal driver/operator records or associations, without creating operator user accounts.
- No operator invitation, operator account, or operator tracking access is included automatically in the standard fleet service.
- Registering a driver/operator internally or associating that person with a vehicle does not create a TRAKL login or grant tracking visibility.

### B. One optional fleet operator service entitlement

- Operator onboarding and operator tracking are one optional, commercially enabled fleet service. There are not separate operator-account and vehicle-visibility allowances.
- The fleet owner must request the service from TRAKL. Neither the owner nor a business manager can activate it, purchase/expand it, or bypass TRAKL's enablement controls through the customer UI.
- TRAKL enables the service against the fleet's agreed commercial entitlement and covered-vehicle allowance.
- The agreed vehicle allowance is the commercial capacity basis for the service. It is not a separate per-operator device-assignment counter.
- Once TRAKL enables the service, the owner and only those managers explicitly authorized for operator administration may issue operator invitations under that service. Do not invent a separate invitation quota unless a later commercial agreement explicitly introduces one.
- Without the entitlement, customer-side operator invitations must be denied server-side. No operator account is created merely because a driver/operator record exists.

### C. Fleet-wide read-only access after activation

- An operator who accepts an authorized invitation under an enabled operator service receives read-only tracking visibility across the vehicles in that operator's own fleet that are covered by the fleet's active service entitlement.
- There is no per-operator-to-vehicle assignment workflow and no requirement for management to allocate individual vehicle viewing grants.
- The service is for the fleet's operational tracking purpose. It does not expose vehicles belonging to another customer or another fleet.
- The operator receives no vehicle commands, configuration access, customer/user administration, manager appointment/removal, invitation authority, billing/subscription management, or permission-granting capability.
- The owner retains ultimate authority. Manager operator-administration capability, where enabled by the owner, is limited to issuing/removing operator invitations and cannot create managers or change the commercial entitlement.
- Revoking an operator's membership or operator-service access removes that operator's fleet tracking visibility.

### D. Commercial and authorization interpretation

- Keep one operator-service entitlement and its covered-fleet-vehicle allowance as the source of truth.
- Do not implement separate paid counters for operator accounts and operator-visible vehicle assignments.
- Do not charge or count the same fleet vehicle differently merely because the business has a different number of operators.
- The entitlement must be checked server-side when issuing an operator invitation, activating an operator membership, and authorizing operator tracking reads. Expired, suspended, revoked, or insufficient entitlement fails closed.
- The backend derives the operator's customer/fleet scope from the authenticated TRAKL membership. A client-supplied customer or group ID is never authoritative.
- Operator tracking visibility is read-only and fleet-scoped. It must not be implemented by granting a broad shared category group or by trusting frontend hiding.
- TRAKL remains responsible for enabling, changing, suspending and commercially authorizing the service. Customer-side management only operates within the enabled entitlement and delegated capability.

### E. Implementation consequences and status

The existing trakl_operator_tracking_grants table and exact-device approval path are an earlier technical foundation and do not yet implement this approved fleet-wide commercial model. Do not expose or populate that mechanism as the final customer workflow. Reassess whether it should be replaced or adapted to a fleet-level operator-service entitlement and fleet-scoped read-only authorization.

The existing invitation implementation must also be revised: its current FLEET_OPERATOR path is not yet a complete entitlement-gated operator onboarding workflow. Customer-issued operator invitations must be denied unless TRAKL has enabled the operator service for that fleet. Internal TRAKL enablement and the owner-authorized manager invitation capability must be represented explicitly and enforced server-side.

This is an approved product/security decision, not a claim that the feature is implemented. No production migration, deployment, operator account, invitation, or tracking permission has been created by recording this decision.

### F. Next implementation sequence

1. Inspect and resolve current development-branch CI failures before further feature commits.
2. Model the fleet-level operator-service entitlement and covered-vehicle allowance.
3. Add an explicit TRAKL-controlled enablement workflow and owner-authorized manager operator-administration capability.
4. Gate operator invitation issuance and activation on that entitlement.
5. Implement fleet-scoped, read-only operator authorization across covered fleet vehicles, with negative tenant-isolation and entitlement-expiry tests.
6. Reconcile or replace the earlier exact-device trakl_operator_tracking_grants mechanism only after reviewing all references and migration implications.
7. Update this record with verified implementation and CI evidence. No production migration or deployment without separate authorization.

### Section 40 implementation progress — 2026-12-18

- Development-branch CI checkpoint resolved: commit `86f8867c70dae56534eee1ecd423ab65736cde8c`, Build Project run `50213453052` (#111), completed successfully. The `./gradlew build --no-daemon --stacktrace` step passed.
- Initial source review confirms the current operator authorization still relies on `trakl_operator_tracking_grants` exact-resource rows. This is superseded by the fleet-wide entitlement model in Section 40 and must not be treated as the final workflow.
- The current invitation repository recognizes `FLEET_OPERATOR` but does not check a dedicated `FLEET_OPERATOR_SERVICE` entitlement or its covered-vehicle allowance at issuance and activation.
- Current `TraklRole` does not yet include `FLEET_MANAGER`; no explicit owner-delegated operator-invitation capability exists in the membership model.
- Current invitation validation also permits a `RETAIL_OWNER` invitation, which conflicts with the approved no-ordinary-retail-invitations-at-launch rule and must be corrected when invitation authorization is revised.
- Existing family guardian resource-grant behavior is separate and must be preserved while fleet operator authorization is changed.
- No implementation migration or production change has been made for the Section 40 model yet. The next code phase must address entitlement modeling, trusted actor authorization, manager delegation, invitation/activation gating, and fleet-wide read-only authorization with tenant-isolation tests.

#### Follow-up source audit — entitlement and inviter trust boundaries

- The existing `trakl_entitlements` table already contains `product_code` and `vehicle_limit`. These can represent a distinct `FLEET_OPERATOR_SERVICE` entitlement and its covered-vehicle allowance; do not create a second operator-specific paid counter or duplicate allowance table without a demonstrated need.
- Existing generic customer authorization checks for any active entitlement. Operator authorization must additionally require an active, in-period `FLEET_OPERATOR_SERVICE` entitlement with a positive covered-vehicle allowance. The general customer service entitlement remains independently required.
- The current `CustomerInvitationService.createInvitation` accepts `customerId` and `invitedByUserId` as caller-supplied values. It is currently an internal foundation, not a safe customer-facing invitation authorization boundary. Future owner/manager invitation actions must derive customer, membership, role and actor from trusted authenticated server context, then verify owner authority or explicit manager delegation before repository writes.
- The invitation repository's acceptance path must re-check operator-service entitlement and allowance at activation, not rely on issuance-time approval. If entitlement has expired, been suspended, or no longer covers the fleet, activation must fail closed.
- Fleet-wide operator authorization must be evaluated against the authenticated operator's active membership and the customer's active fleet resources, with the fleet operator entitlement and allowance checked server-side. Resource IDs supplied by the client cannot establish fleet scope.
- Manager delegation should be stored as an explicit owner-controlled membership capability (default false), with database constraints limiting it to active fleet-manager memberships. Manager invitation authority must never include manager creation/removal or entitlement modification.
- The current generic `validateRole` allows `RETAIL_OWNER` invitations. That is inconsistent with Section 38's retail no-invitations launch rule. Correct the policy in the invitation service/repository layer and add a negative regression test.
- Family guardian invitations must retain their existing explicit resource grants and primary/additional guardian distinction; do not broaden family authorization while implementing fleet operator access.
- No code or migration was changed in this follow-up audit. These are verified source-level requirements for the implementation sequence.

---

## Section 41 — Owner-delegated fleet manager vehicle-command authority (2026-12-18)

**This section refines the fleet manager command policy in earlier sections.** Fleet owner authority remains ultimate. A fleet manager does not receive vehicle-command capability merely by being appointed; the owner may explicitly delegate that capability to an individual manager.

### A. Manager invitation choice

- During the fleet owner's manager invitation workflow, present an optional, unchecked-by-default checkbox: "Allow this manager to issue authorized vehicle commands."
- If selected by the owner, the permission is attached to that specific manager membership when the invitation is accepted/activated.
- If not selected, the manager receives the ordinary delegated management capabilities but no vehicle-command capability.
- Do not allow a manager to grant this permission to themselves or another manager.
- Manager appointment and vehicle-command delegation are separate permissions. Existing operator-administration delegation is also separate and must not imply command authority.

### B. Owner-controlled lifecycle

- The fleet owner can later grant, revoke, or restore vehicle-command authority for each individual manager without removing the manager's membership or issuing a replacement invitation.
- A revocation must take effect server-side for subsequent command authorization checks.
- Re-enabling the permission requires an explicit owner action and must be audited.
- The permission is scoped to the manager's active membership in that one fleet. It cannot be transferred across customers or memberships.
- If the manager membership is suspended, revoked, or otherwise inactive, command authority is unavailable regardless of the stored delegation setting.

### C. Command scope and safety

- A fleet owner retains authorized vehicle-command capability for the fleet.
- A fleet manager may issue only the TRAKL-allowlisted commands on individual vehicles in their own fleet when the owner has explicitly delegated command authority.
- A manager without that delegation is denied commands. Fleet operators remain unable to issue commands, and operator-service entitlement does not confer command authority.
- No group-wide or fleet-wide command dispatch.
- All existing command safety requirements remain mandatory: fresh trustworthy stationary evidence before immobilization; deny when status is stale, contradictory, unavailable or untrustworthy; explicit confirmation identifying the exact vehicle and consequence; idempotency/duplicate-dispatch protection; durable audit; and truthful queued/sent/acknowledged/failed/indeterminate states.
- Restoration remains separately allowlisted, separately confirmed, exact-device targeted and subject to safe recovery requirements.
- Delegated authority does not expand the allowlist or bypass device compatibility, relay, firmware/protocol, acknowledgement or safe-recovery gates.

### D. Backend enforcement and audit

- Store command delegation as a distinct owner-controlled membership capability, default false. Do not reuse `operator_admin_enabled`; operator invitation administration and vehicle command authority are different powers.
- Enforce the capability in the backend command authorization path for every command, not only in the user interface.
- Derive the actor, customer and membership from trusted authenticated server context. Client-supplied IDs or checkbox values cannot establish owner authority.
- Record the owner, target manager membership, grant/revocation action, reason where required, and timestamp in the audit trail.
- Command audit records must continue to identify the actual manager who issued a command and the exact vehicle and command outcome.

### E. Decision and implementation status

This is an approved product/security design decision. The invitation checkbox and subsequent owner grant/revoke control are requirements for the eventual customer workflow. The existing manager delegation foundation currently implements the separate operator-administration capability only; it does not yet implement vehicle-command delegation. Do not treat this decision as a live feature or reuse the operator-administration flag as a shortcut.

The manager delegation foundation commit `fb648501579590eac5a6a7f09cda661ccc7c5541` passed GitHub Actions Build Project run `50275447562` on 2026-12-18. That CI result verifies the code present in that commit, not this newly approved command-delegation feature.
No production migration, deployment, invitation, permission grant, or production command authorization change is authorized by this decision. Implement and test the distinct capability on the development branch, then update this handoff with exact code and CI evidence.

### Section 41 implementation progress — development branch (2026-12-18)
- Development commit `66b7a20db46820b901520adf5767846d587d9a99` adds Liquibase migration 1.4, a separate `vehicle_command_enabled` capability on manager memberships and invitations, and backend command authorization lookup. Both database flags default false and are constrained to fleet-manager records.
- Development commit `a4f963782bbd285a36cbb88f4c259b67d27384de` adds owner-controlled grant/revoke service and repository behavior. The owner is revalidated against the database; the target must be an active manager in the same fleet; the permission update and audit event are transactional.
- Development commit `e63b13bb1d18c20bab625a0cc983bb395867b5ef` carries the owner's optional command-authority choice through manager invitation creation and acceptance into the manager membership. Existing invitation callers default to false. Non-manager invitations cannot carry this capability.
- Authorization and delegation tests cover default denial, grant, revocation and audit. Invitation tests cover transfer of the selected flag during activation and reject non-manager delegation. PostgreSQL migration assertions are being expanded. GitHub Actions run 50363865647 was pending at the time of this note; do not treat the changes as build-verified until it completes successfully.
- No production migration, deployment, manager invitation or production permission change has occurred. The user-facing checkbox and subsequent manager-management control still require frontend integration.


#### Section 41 implementation progress — command barrier and owner API (2026-12-18)

**Verified backend checkpoint:** commit `28c2a4d850df9e25190229d1b57ad5a7bb4a3062`; GitHub Actions Build Project run `50385835231` completed successfully. The full `./gradlew build --no-daemon --stacktrace` step passed.

- The separate `vehicle_command_enabled` membership and invitation capability remains independent of `operator_admin_enabled`; both default false and database constraints restrict command delegation to fleet managers.
- Owner grant/revocation is database-revalidated, limited to an active manager in the same fleet, and audited transactionally. New grants require an active TRAKL entitlement; revocation remains available after entitlement expiry.
- The authenticated `/api/trakl` resource now exposes current membership context, active fleet-manager listing, owner-issued manager invitations, authenticated invitation acceptance, and owner grant/revocation of manager vehicle-command authority.
- Manager invitation lifetime is seven days. The owner’s command-authority choice is included in the invitation and copied to the manager membership only on successful acceptance. The invitation token is stored as a hash and returned once for the owner to share through the UI.
- The frontend manager workflow is being built separately in `nicheTV/TRAKL-web`, branch `trakl-fleet-manager-ui`, latest commit `07a41929d611ccbf981d271ee0efa5e75a27d671`. It includes the unchecked-by-default invitation checkbox, active-manager list, reason-required grant/revoke control, and invitation acceptance page. Frontend lint/build has not yet been verified by CI; the existing workflow configuration did not generate a run for this branch.
- A generic `CommandDispatchPolicy` extension point is bound to the TRAKL policy at the application composition root. The policy blocks unrestricted Traccar command dispatch to any device recorded in TRAKL's resource registry. It is checked before direct dispatch, notification dispatch (through the shared command manager), and queued-command delivery. Group dispatch preflights every device before sending any command, preventing partial group execution.
- Previously queued commands for TRAKL-managed devices are discarded at queue-drain time rather than delivered. This prevents a queued command from disrupting protocol reporting or being delivered after a device enters TRAKL service.
- Ordinary non-TRAKL Traccar devices retain the standard command flow. TRAKL-managed devices remain blocked from all command dispatch, including owner and delegated-manager requests, until the dedicated TRAKL command workflow has complete safety evidence, confirmation, idempotency, audit and device-compatibility controls.
- The new owner API and frontend do not activate engine immobilization. The command policy is intentionally fail-closed. Device/firmware/relay validation and safe recovery testing remain outstanding.
- No production migration, production permission change, deployment, or live vehicle command has occurred. All implementation remains on development branches pending further verification and explicit release approval.

---

#### Section 41 follow-up — independent operator-administration delegation (2026-12-18)

**Development implementation status:** backend implementation verified by GitHub Actions; frontend integration is implemented but not yet CI-verified. This follow-up clarifies that operator administration and vehicle-command authority are separate capabilities.

- Manager membership and invitation records carry separate `operator_admin_enabled` and `vehicle_command_enabled` flags. Both default to false. Existing database constraints continue to restrict each capability to `FLEET_MANAGER`.
- Liquibase migration `changelog-trakl-1.5.xml` adds `operator_admin_enabled` to `trakl_invitations`, with a false default, non-null constraint and a role constraint. The master changelog includes migration 1.5.
- Fleet-owner manager invitations accept the two optional flags independently. On successful invitation acceptance, each flag is copied to the new manager membership in the same membership-creation transaction. Existing invitation-service callers retain a compatibility overload that defaults operator administration to false.
- The owner-only API now exposes `PUT /api/trakl/fleet/managers/{membershipId}/operator-administration`. It uses the existing delegation service/repository pattern: the owner is revalidated against the database, the target must be an active manager in the same fleet, a reason is required, and the change is audited transactionally. The existing `vehicle-command` endpoint remains separate.
- Active-manager summaries expose `operatorAdministrationEnabled` and `vehicleCommandEnabled`. The frontend consumes those exact response field names.
- Invitation tests cover operator-administration being transferred independently of command authority. Existing tests continue to cover command-only delegation, rejection of capabilities on non-manager invitations, and manager operator-inviter authorization.
- **Backend verification:** commit `0ba30e3551a433316a3e3de365dfef683ae9ed9e`; GitHub Actions Build Project run [50434650405](https://github.com/nicheTV/TRAKL/actions/runs/50434650405) completed successfully. The full `./gradlew build --no-daemon --stacktrace` step passed. The preceding run exposed two Checkstyle line-length violations; both were corrected before this successful run.
- **Frontend implementation:** `nicheTV/TRAKL-web`, branch `trakl-fleet-manager-ui`, latest recorded commit `b90184a7e5dbbf42bc95c6dbc9e12717b4258776`. Manager invitation UI has separate unchecked-by-default checkboxes; the active-manager list has independent reason-required controls for each capability. The UI explains that operator-administration delegation does not itself enable or purchase the separately TRAKL-controlled operator service. No frontend Actions run or local build/lint result was available in this session; frontend verification remains outstanding.
- **Scope limitation:** this completes the owner-controlled manager capability and its invitation-transfer foundation. It does not complete the Section 40 fleet operator-service enablement, customer-facing operator invitation/removal workflow, or fleet-wide operator tracking authorization. Those remain separately gated implementation work and must not be treated as live functionality merely because a manager capability flag is enabled.
- No production migration, production permission change, deployment, operator-service activation, customer invitation, or live vehicle command occurred. All changes remain on development branches.

---

## Section 42 — Commercial Unit Economics and Database Efficiency Standard (2026-12-19)

This section records the user's explicit requirement that TRAKL engineering optimize for security, reliability, maintainability **and sustainable contribution margins**. Security is mandatory, but unnecessary infrastructure, storage, database writes, query load and operational complexity are costs that must be justified.

### A. Connectivity economics — internal planning information

The user supplied the following current business assumptions:

- Internal vehicle-data planning target: keep normal usage below **100 MB per vehicle per day**. This is an internal engineering/economics target, not a customer-facing quota, promise, or routine throttle.
- Reported wholesale data cost: approximately **J$3,000 per vehicle for a three-month period** at the stated 100 MB/day allowance.
- Reported comparison: standalone data packages commonly cost approximately **J$16,000–J$18,000** for a comparable period, before tracking service costs.
- TRAKL's commercial proposition bundles connectivity and tracking into one localized, convenient package priced below the user's stated market comparison.

These are user-provided commercial assumptions, not independently audited carrier tariffs or a complete net-margin calculation. Do not publish the wholesale cost or internal daily target. Do not describe the difference between standalone retail data pricing and TRAKL's reported wholesale cost as net profit: hardware, installation, hosting, payment fees, support, taxes, replacements, chargebacks and other operating expenses must also be accounted for in a complete contribution-margin model.

### B. Engineering acceptance principle

For every material technical design, evaluate:

1. Security and tenant isolation.
2. Correctness, availability and operational resilience.
3. Database storage footprint and write amplification.
4. Query frequency, query cost, indexes and connection usage.
5. Mobile-network data consumption and device reporting overhead.
6. Hosting and third-party service costs.
7. Maintainability, migration burden and support cost.

Do not add tables, persisted state, background jobs, audit events, duplicate data stores, polling loops or extra API round trips without a concrete requirement and a proportionate benefit. Prefer the smallest architecture that meets the security and reliability requirement.

### C. Database and telemetry rules

- Traccar remains the system of record for protocol ingestion, positions, events and tracking history unless a documented TRAKL requirement justifies a separate authoritative copy.
- Do not mirror high-volume GPS position history into TRAKL domain tables merely to make customer authorization easier.
- Keep TRAKL domain persistence focused on lower-volume business state: customer identity, membership, resource ownership, entitlements, invitations, provisioning, command operations, support grants and security-relevant audit events.
- Do not write a TRAKL audit event for every routine GPS packet, position update or read request. Audit meaningful security/business transitions and sensitive actions.
- Avoid per-operator/per-vehicle grant rows where the approved fleet-wide operator model can safely derive visibility from active membership, fleet resources and entitlement.
- Prefer set-based SQL and bounded queries over N+1 lookups. Ensure authorization queries have supporting indexes and are measured against realistic row counts.
- Avoid redundant state that can be derived safely and efficiently from authoritative records. Do not denormalize without a measured performance reason and a consistency strategy.
- Any retention or deletion policy must distinguish high-volume tracking history from low-volume business/audit records. Do not assume a history-window setting automatically deletes stored data.
- Optimize device reporting and filtering only after checking the effect on tracking freshness, alert behavior, protocol reliability and the user's actual service requirements. Never reduce useful telemetry blindly to save data.
- Keep PostgreSQL integration tests isolated to disposable test schemas/databases. Production Neon credentials and data must never be used by CI tests.

### D. Free-tier-first scaling policy

- Start with the approved Neon free-tier/database arrangement while usage and limits permit.
- Measure actual storage, write volume, compute, connection usage, query latency and growth before upgrading.
- Scale when real workload, reliability requirements, backup/recovery needs or service limits justify it—not merely because a larger tier exists.
- Maintain a credible migration/backup path and avoid coupling application logic to a paid-tier-only feature unless its value is established.
- Do not compromise tenant isolation, integrity, backups or security to remain on a free tier. Profitability means efficient operation, not accepting unacceptable risk.

### E. Design review checklist

Before accepting a new table, index, job or persistence path, record:
- What authoritative fact does it store?
- Can it be derived from existing records without material query cost?
- How frequently is it written and read?
- What is its expected row growth and retention requirement?
- Which indexes are essential, and what write overhead do they add?
- What happens on retries, duplicate events, revocation and partial failure?
- Does it duplicate Traccar or another authoritative source?
- What measurable customer, security or operational benefit justifies its ongoing cost?

This is an engineering standard, not authorization to change live retention, billing, device reporting or production database configuration.

---

## Section 43 — Fleet Operator Permission Query Integration: Current Verification State (2026-12-19)

### Development implementation checkpoint

- Backend development branch: `trakl-phase1-domain-foundation`.
- Latest operator permission-query integration commit at this checkpoint: `7d28b30e715432c3c6348ad25e1a74545d1c6463` — `Run operator permission query tests on PostgreSQL`.
- Earlier operator-management backend commit: `6e32d1e475d19ac0588e51f41f2cfb0fcb2bfe36`; its full backend build passed in GitHub Actions run `50436951897`.
- The permission-query adapter integrates TRAKL fleet-operator device visibility into Traccar's `Condition.Permission` SQL generation. The intended policy requires an active operator membership, active fleet customer, active `FLEET_OPERATOR_SERVICE` entitlement, and a positive covered-vehicle allowance sufficient for all active fleet devices. It suppresses legacy Traccar permission fallback for users with operator memberships, including revoked memberships, to avoid stale legacy grants restoring access.
- This permission-query integration is not yet accepted as verified. Do not claim the full operator tracking experience is complete.

### PostgreSQL CI test setup and latest result

- Workflow `.github/workflows/gradle.yml` was inspected. It starts PostgreSQL 16 with a disposable `trakl_test` database and supplies `TRAKL_TEST_POSTGRES_URL`, `TRAKL_TEST_POSTGRES_USER` and `TRAKL_TEST_POSTGRES_PASSWORD` to the build. The latest run confirms the service became healthy and the environment variables were present; the test environment was not the production Neon database.
- Latest run: [50446712248](https://github.com/nicheTV/TRAKL/actions/runs/50446712248), commit `7d28b30e715432c3c6348ad25e1a74545d1c6463` — **FAILED**.
- The full test task reported 705 tests completed, 4 failed and 26 skipped. All four failures were in `TraklOperatorPermissionQueryTest` and surfaced as PostgreSQL `PSQLException` at test line 104. The precise underlying SQL exception message has not yet been extracted, so the root cause remains unresolved.
- Checkstyle also failed because the `Assumptions` import in `TraklOperatorPermissionQueryTest.java` is not in the required lexicographical order.
- The PostgreSQL environment variables and service configuration are present; do not spend another change merely adding those values. Diagnose the actual failing SQL/schema/query and correct the import ordering.
- Do not treat skipped tests as passing. Determine whether each skip is expected and ensure the PostgreSQL integration tests actually execute in CI.

### Required next steps

1. Extract the detailed PostgreSQL exception from the test report or add narrowly scoped diagnostics that report SQLState, message and failing statement without exposing secrets.
2. Correct the Checkstyle import ordering.
3. Verify placeholder count/order and the generated permission SQL for both direct device permissions and group-expanded permissions.
4. Add/retain negative tests for revoked membership, inactive/expired service, insufficient vehicle allowance and legacy permission suppression.
5. Verify standard Traccar Device, Position, Event and Report read paths and ensure operator access is read-only.
6. Add explicit backend operator write-denial checks where standard Traccar write endpoints are reachable; do not rely solely on frontend hiding or the command-dispatch barrier.
7. Measure query plans and confirm suitable indexes before accepting the implementation as production-ready.
8. Review references to `trakl_operator_tracking_grants` before any removal or migration. Do not delete or replace it until dependent code, migrations and data implications are understood.
9. Update this record with the next exact commit and CI evidence.

No production branch merge, Neon migration, production deployment, retention change, or live customer permission change is authorized by this progress record.


---

## Section 44 — Fleet Operator API and Live-Update Isolation Checkpoint (2026-12-19)

### Verified development checkpoint

- Backend branch: `trakl-phase1-domain-foundation`.
- Checkpoint commit: `627143c0d39230b01a0ee13d7d774b8c2fb0df24` — `Refresh operator live access on websocket keepalive`.
- GitHub Actions Build Project run [50501749228](https://github.com/nicheTV/TRAKL/actions/runs/50501749228) completed successfully. Job `build` completed with conclusion `success`; the full `./gradlew build --no-daemon --stacktrace` task completed with `BUILD SUCCESSFUL`.
- CI supplied disposable PostgreSQL 16 test connection variables to the build. The job log confirms the PostgreSQL service was healthy and the Gradle test task ran. No production database was used.
- This verifies compilation, Checkstyle, and the repository test suite for this commit. The job log does not expose individual JUnit test names or results. The synthetic query-plan test is present in the suite and its PostgreSQL prerequisites were configured, but its individual execution/output was not independently extracted. Do not treat its EXPLAIN plan as a measured production benchmark.

### Live operator subscription refresh

- `ConnectionManager.sendKeepalive()` now rechecks connected users who have any historical `FLEET_OPERATOR` membership record using `TraklOperatorAccessGuard.isFleetOperator()`.
- For those users, it refreshes the device subscription set through the existing `Condition.Permission(User.class, userId, Device.class)` storage query. The central TRAKL operator permission query therefore re-evaluates active membership, fleet status, operator-service entitlement, allowance and active fleet device resources.
- Removed device IDs are removed from the reverse `deviceUsers` subscription map; newly authorized device IDs are added. This prevents a revoked or expired operator from retaining old live device subscriptions indefinitely, subject to the existing keepalive refresh cycle.
- If the refresh throws, the code logs the failure and removes all device subscriptions for that user (fail closed).
- This adds no new database table, persisted state, scheduled job or per-position query. It reuses the existing keepalive cycle and performs a permission refresh for connected operator users.
- The scheduler is `TaskWebSocketKeepalive`, which invokes `ConnectionManager.sendKeepalive()` every **55 seconds** after an initial 55-second delay. Under normal scheduler operation, the keepalive-based refresh therefore gives a nominal maximum wait of approximately 55 seconds after a membership/entitlement change before the next refresh. Scheduler delays, database latency and network delivery can extend the observed time; this is not instantaneous revocation.
- This code-level review confirms the refresh path exists and is covered by the successful build. A dedicated integration test proving revocation and entitlement expiry against an already-connected WebSocket session is still outstanding.

### API and permission review status

- The central operator permission query suppresses legacy Traccar direct-device and group-expanded permissions for operator accounts and derives permitted device visibility from TRAKL fleet membership, fleet resources and operator-service entitlement.
- Earlier PostgreSQL regression tests cover direct and nested-group legacy permission suppression, revoked operator membership, invalid entitlement windows, insufficient allowance and ambiguous active memberships. The group-expanded query regression was included in a successful CI build before this checkpoint.
- Report exporters that directly resolve a device's group metadata now include the user's Group permission condition, preventing operator access to group names through those report outputs.
- Operator write denial is enforced through the shared write guard and additional custom endpoint checks, including user creation, notification test/broadcast operations, command submission, permission mutation, share-link management and position mutation.
- Linked-device lookup explicitly denies fleet operators to prevent a linked-device permission path from exposing devices outside the TRAKL fleet scope.
- Elevated Traccar administrator status must not expand operator read scope: `notAdmin` and `checkPermission` now explicitly recognise operator membership. The operator restriction is applied even where the underlying Traccar user has an administrator flag.
- Standard resource classes such as groups, geofences, calendars, maintenance, drivers and orders inherit Traccar's common resource authorization behavior; this review did not identify custom endpoint overrides in those classes. This is not a claim that every optional plugin or external integration has been exhaustively audited.
- Video playlist and segment endpoints explicitly check device permission, so their access depends on the central TRAKL device permission query.
- Reports continue to use Traccar's accessible-device resolution and permission filtering. Report group metadata lookups were separately hardened as described above.

### Remaining acceptance work

1. Add an integration test that keeps an operator session connected, revokes the operator membership or expires/removes the operator-service entitlement, advances or invokes the keepalive refresh, and asserts that subsequent live device updates are no longer delivered.
2. Verify the actual scheduler cadence that invokes `sendKeepalive()`; document the resulting maximum expected live-revocation delay.
3. Exercise operator access through representative standard REST device, position, event, report, video and group endpoints using authenticated sessions, not only helper-query tests.
4. Confirm no permission cache or alternate WebSocket/broadcast path can retain or reintroduce unauthorized operator device subscriptions.
5. Extract the PostgreSQL synthetic EXPLAIN plan output or run a separate controlled diagnostic before making any query-performance or index-change decision. Do not add indexes based only on synthetic assumptions.
6. Continue reviewing optional/custom API resources and external integrations for non-standard authorization paths.
7. Review all references and migration dependencies for `trakl_operator_tracking_grants` before any retirement. Do not delete the transitional table until replacement and compatibility are proven.

### Release boundary

All work in this section remains on the development branch. No production merge, migration, deployment, live membership change, operator-service activation, retention change or vehicle command was performed or authorized. Operator tracking must not be declared launch-ready until the outstanding live-session revocation and end-to-end endpoint acceptance tests pass.


### Connected-session regression tests — CI verified

- Added `src/test/java/org/traccar/session/ConnectionManagerOperatorAccessTest.java`.
- The first test keeps a listener registered (representing an authenticated connected session), confirms an authorized device update is delivered, changes the authoritative permission-query result to an empty device set, invokes the existing keepalive refresh, and asserts subsequent position updates are no longer delivered.
- The second test simulates a permission-query failure during refresh and asserts the fail-closed behavior clears the operator's device subscriptions while leaving the listener connected.
- These tests exercise the `ConnectionManager` listener-routing layer with mocked storage and dependencies. They are not a full network/WebSocket integration test and do not replace authenticated endpoint acceptance testing.
- Initial test commit: `dfdfaeb574378e2de7719ad930ea1114805fabba`.
- Assertion correction: `3c6abfbc752536109a680cd00b9ddb98ec07614b`.
- CI verification: GitHub Actions run [50552798316](https://github.com/nicheTV/TRAKL/actions/runs/50552798316) completed successfully on commit `653ab6ee2716d0355ac522e09bf08173521a8915`. The full `./gradlew build --no-daemon --stacktrace` step passed with the disposable PostgreSQL 16 service and all configured test environment variables present. The log confirms `compileJava`, `compileTestJava`, `checkstyleTest`, `checkstyleMain`, `test`, `check` and `build` completed successfully. The two connected-session tests therefore passed as part of the full test task.


### Follow-up audit — export, broadcast and legacy grant review (2026-12-19)

- Reviewed `PointResource` and `KmlExportProvider.generatePoints`. The points KML endpoint streams only `Point` records selected through `Condition.Permission(User.class, userId, Point.class)`; it is not an alternate device-position export path. The ordinary `/positions/{kml|kmz}` export checks device permission and the report restriction before invoking the KML provider.
- The separate KML provider's internal device lookup is not itself permission-filtered, but the inspected public call path is guarded in `PositionResource.getKml`. Do not expose or reuse that provider method through a new route without adding equivalent authorization at the resource boundary.
- The connected-session test commit is now verified by run `50552798316`; the tests exercise listener routing with mocked storage, not a full HTTP/WebSocket handshake.
- `TaskWebSocketKeepalive` confirms the refresh scheduler runs every 55 seconds after a 55-second initial delay. The nominal revocation refresh interval remains approximately 55 seconds, subject to scheduler, database and delivery delays.
- Reviewed Redis and multicast broadcast implementations: they relay broadcast messages between server instances; user/device authorization remains in the receiving `ConnectionManager` listener/device subscription maps. No independent user-facing device subscription store was identified in these implementations.
- Migration `schema/changelog-trakl-1.2.xml` creates `trakl_operator_tracking_grants` and its index. The current fleet-wide operator permission query derives visibility from active membership, fleet resources and the service entitlement; the old exact-resource grant model is not used by that query. Do not drop the table yet: finish a branch-wide source/test reference scan and confirm no deployed schema or compatibility dependency before designing a forward-only retirement migration.
- Synthetic PostgreSQL query-plan test `TraklOperatorPermissionQueryPlanTest` is part of the full Gradle test task and asserts that PostgreSQL returns an EXPLAIN plan containing execution-time output while using a synthetic dataset (10,001 customers, 10,001 memberships, 50,002 active device resources and 10,001 entitlements). GitHub Actions captures test stdout only on failure, so this run verifies the test passed but does not expose the actual plan text for review. This is a synthetic diagnostic, not a production benchmark. No index change is justified from it alone.
- No production merge, migration, deployment, customer permission change, retention change, operator-service activation or vehicle command was performed.


### Batched operator refresh and recovery hardening — CI verified (2026-12-19)

- Latest backend development commit: `35792b6d88b08a6df110e31ac045d393242f1c43` — `Keep device subscriptions closed until operator refresh recovers`.
- GitHub Actions run [50557709243](https://github.com/nicheTV/TRAKL/actions/runs/50557709243) completed successfully. The PostgreSQL 16 test container initialized successfully and the full `./gradlew build --no-daemon --stacktrace` step passed.
- `TraklOperatorAccessGuard.getFleetOperatorUserIds(Collection<Long>)` performs a deduplicated, bounded batch lookup (maximum 500 IDs per SQL batch) for users with any historical `FLEET_OPERATOR` membership. Historical membership remains relevant to suppressing legacy Traccar permissions and enforcing read-only restrictions after revocation.
- `ConnectionManager.sendKeepalive()` now batches operator-status lookup for connected listeners instead of issuing a separate membership lookup for each connected user. It refreshes operator device subscriptions through the central TRAKL permission query.
- Initial operator-status lookup failure does not grant live device subscriptions. A refresh failure closes device subscriptions and restricts unknown-device log delivery. While refresh remains failed, permission-change events cannot re-add subscriptions from potentially stale state.
- After a successful refresh, subscriptions are rebuilt for all connected users, including ordinary Traccar users, so a temporary database failure does not permanently leave ordinary users without live updates.
- Unknown-device logs are not broadcast to fleet operators. Ordinary Traccar users retain the configured unknown-device log behavior.
- Regression tests cover operator revocation, refresh failure, ordinary-user subscription recovery, initial lookup failure, unknown-device log isolation, and batch lookup including historical operator memberships.
- The implementation adds no database tables, indexes, persisted state, scheduled jobs or writes. It reuses the existing 55-second WebSocket keepalive and uses bounded membership reads.
- Expected revocation refresh latency remains nominally about 55 seconds after a membership or entitlement change, plus scheduler, database and delivery delays; revocation is not instantaneous. During a database/permission-refresh failure, live device subscriptions for connected users may be temporarily suspended until a successful refresh rebuilds them.
- These tests exercise connection-manager listener routing with mocked storage and PostgreSQL-backed guard/query tests. They are not a full network-level WebSocket handshake or authenticated end-to-end REST acceptance test.
- The successful build verifies the latest code and configured test suite. It does not expose a production-scale query benchmark or the actual synthetic EXPLAIN plan text. No index change is justified without reviewing representative PostgreSQL plans and realistic workload measurements.
- No production merge, Neon migration, deployment, customer permission change, operator-service activation, retention change or vehicle command was performed.


### REST authorization and connection failure follow-up — CI verified (2026-12-20)

- Backend development checkpoint: commit `ecc90bef0be020ef5330168dd54e75d61a22a7d4`.
- GitHub Actions run [50558843069](https://github.com/nicheTV/TRAKL/actions/runs/50558843069) completed successfully; PostgreSQL service initialization, checkout, Java setup and the full `./gradlew build --no-daemon --stacktrace` step all passed.
- `PermissionsService.checkUser` now explicitly denies cross-user access to fleet operators even when their underlying Traccar account has the administrator flag. Self-access returns before the operator-membership lookup. Non-operator Traccar administrators retain existing cross-user access; manager access continues to require the managed-user permission.
- `SessionResource.revokeToken` now checks authorization for a token belonging to another user. Self-token revocation remains available; cross-user revocation requires the normal managed-user authorization path and is denied to fleet operators. This closes the prior gap where a caller could submit another account's signed token for revocation without an ownership/management check.
- `ServerResource.get` no longer exposes storage-space metadata to fleet operators through an underlying Traccar administrator flag. Ordinary non-admin users avoid an unnecessary operator-membership query on this read path.
- `PermissionsService.notAdmin` and `checkPermission` now load the actor first and only query operator membership when the actor is a Traccar administrator. This preserves operator restrictions while avoiding an extra membership read for ordinary non-admin users. A unit regression test verifies the ordinary non-admin path does not invoke the guard.
- `ConnectionManager.addListener` now fails closed for all connected users if the initial operator-status lookup fails: existing live device subscriptions are removed and remain closed until the next successful batched refresh rebuilds them. This is intentionally conservative and can temporarily suspend live device updates for otherwise valid sessions during a permission-database failure; it avoids retaining potentially stale subscriptions.
- Added a connected-session regression test for initial lookup failure, closure of an already-connected ordinary user's subscription, and restoration after successful keepalive refresh.
- The synthetic query-plan test now drops its uniquely named temporary PostgreSQL schema in `@AfterEach`, avoiding test-schema accumulation on repeated runs.
- The CI run verifies compilation, configured tests and Checkstyle for this checkpoint. It does not constitute a full authenticated REST/WebSocket end-to-end acceptance test or a production performance benchmark.
- A GitHub code-search attempt for `trakl_operator_tracking_grants` returned no indexed matches; this is not sufficient evidence for table retirement. The confirmed migration and schema-test references remain. Keep the table and migration unchanged until a reliable branch-wide reference/deployment compatibility review is completed.
- No new production tables, indexes, jobs or business-state writes were added by this checkpoint. No production merge, migration, deployment, customer permission change, operator-service activation, retention change or vehicle command was performed.


### Additional custom REST endpoint review — 2026-12-20

- Reviewed custom endpoint behavior in `AuditResource`, `HealthResource`, `ProtocolResource`, `OidcResource`, `UnsubscribeResource`, `SessionResource`, `PasswordResource`, `UserResource`, `ServerResource` and `TraklApiResource`.
- `AuditResource`, protocol-setting updates, server configuration/file/cache/reboot operations and other administrative paths use `PermissionsService.checkAdmin`; the central operator-aware guard denies fleet operators, including accounts carrying a Traccar administrator flag.
- `ProtocolResource.get`, public health/timezone/geocode information and ordinary server capability metadata are read-only endpoints. The server storage-space metric is separately restricted as recorded in the REST authorization checkpoint.
- OIDC authorize/userinfo paths issue or return identity for the authenticated user; they do not themselves grant additional Traccar resource permissions. OIDC token exchange validates the authorization code, client credentials, redirect URI and PKCE verifier through the existing session manager.
- Notification unsubscribe is a purpose-specific self-service token flow scoped by the token's user ID and that user's Notification permission. It removes only the selected notification resource; it is not a fleet/device permission grant. Whether fleet operators should be allowed to alter their own notification subscriptions remains a product-policy detail, not an identified cross-tenant tracking leak.
- Password reset/update and TOTP self-service paths are account-security flows; they do not grant fleet/device visibility. Session creation/login remains a public authentication workflow.
- TRAKL fleet manager/operator endpoints derive customer context from the authenticated principal and use role-specific service methods; no new client-supplied customer-scope bypass was identified in this pass.
- This was a targeted custom-resource review, not a proof of exhaustive authorization coverage across every Traccar extension, plugin, websocket message, or deployment integration. Keep the remaining acceptance checklist active.


### MCP API surface review — 2026-12-20

- Reviewed `McpAuthFilter`, `McpServerHolder`, `McpApiInvoker`, `McpToolRegistry`, `LoginService`, `WebServer` and the root `openapi.yaml` tool declarations.
- MCP requests require a Bearer token. `McpAuthFilter` validates it through `LoginService.login(token)`; `LoginService` verifies the ACCESS token, checks revocation/expiry through `TokenManager`, resolves the user and rejects disabled accounts.
- `McpApiInvoker` forwards the same Authorization header into a separately constructed Jersey API application. Therefore MCP tools pass through the normal API resource methods and central TRAKL/Traccar authorization checks; the MCP transport's user-ID attribute is not treated as an authorization source.
- The currently MCP-exposed API operations in `openapi.yaml` are primarily reads (devices, groups, positions, reports, users, notifications and related resources). The exposed write operation is command submission at `POST /commands/send`; it routes to the same `CommandResource` path protected by the TRAKL operator write guard and the central command-dispatch safety barrier.
- No separate MCP command execution implementation or MCP-specific resource permission store was found in the inspected code. This review does not replace an authenticated MCP protocol integration test for an operator account.
- MCP is conditional on `WEB_MCP_ENABLE`; its servlet/filter is registered only when enabled. No configuration change was made.
- Potential efficiency note: the MCP filter authenticates once and the internal API invocation authenticates the forwarded Bearer token again. This is bounded per MCP tool call, not per GPS packet. Do not optimize or cache authorization without measurement and a clear revocation/expiry design.


### WebSocket event delivery authorization — CI verified (2026-12-19)

- Backend development commit: `4383667ff9981a89e4a1a1f0ab14da0cfc6c7aca`.
- GitHub Actions run [50571808757](https://github.com/nicheTV/TRAKL/actions/runs/50571808757) completed successfully. The PostgreSQL test service initialized and the full `./gradlew build --no-daemon --stacktrace` step passed.
- Review identified that web notification events can be routed through Traccar's notification/cache permission graph, while the final `ConnectionManager.updateEvent` listener delivery previously did not independently verify the recipient's current device subscription.
- `ConnectionManager.updateEvent` now broadcasts a local event to other server instances first, preserving cluster propagation, then delivers it to a local listener only when that user is present in the in-memory `deviceUsers` subscription set for the event's device. Each receiving node applies its own local subscription check.
- Regression test `webNotificationEventsRequireCurrentDeviceSubscription` verifies delivery for a subscribed device, denial for an unsubscribed device, and preservation of cluster broadcast for an event denied to the local listener.
- This is a final-delivery defense-in-depth check. It adds no database reads, writes, tables, indexes, jobs or persisted state; it reuses the existing device-subscription map.
- Operator event-notification capability remains unresolved. The change prevents unauthorized event delivery but does not create notification recipients for operators based solely on TRAKL fleet visibility. Do not add legacy notification grants or per-event database authorization checks without an explicit product decision and design.
- Additional `ConnectionManager` / `AsyncSocket` callback review: device, position, event and device-log payloads are routed through the device subscription map; unknown-device logs are excluded for fleet operators. User updates and token-revocation notifications are account/session lifecycle signals, not device tracking payloads. Initial latest-position payload is obtained through the standard permission-filtered latest-position query before listener registration.
- This remains a code-level review plus mocked listener-routing regression coverage, not a full authenticated network WebSocket handshake/integration acceptance test. The notification cache graph and every optional extension/integration have not been exhaustively proven.
- The nominal live permission refresh interval remains approximately 55 seconds through the existing keepalive cycle, subject to scheduler, database and delivery delays. Event delivery uses the currently established subscription set; it does not introduce a separate event-specific refresh.
- No production merge, migration, deployment, customer permission change, operator-service activation, retention change or vehicle command was performed.



### Fleet operator notification suppression and permission-refresh fail-closed handling — CI verified (2026-12-20)

- Backend development commit: `a2bd71940be9eeb99e6ed2807653634dd286102f`.
- GitHub Actions run [50574830203](https://github.com/nicheTV/TRAKL/actions/runs/50574830203) completed successfully. The PostgreSQL test service initialized and the full `./gradlew build --no-daemon --stacktrace` step passed.
- `ConnectionManager.updateUserDevices` now closes live device subscriptions for connected users immediately when a permission-refresh query fails, rather than allowing stale subscriptions to remain until the next keepalive. The existing recovery path rebuilds subscriptions after a successful refresh. Regression coverage verifies immediate closure and recovery.
- `NotificationManager` now filters fleet operators from external email/SMS/web notification recipients. It obtains candidate recipients from the existing notification cache, then makes one batched `TraklOperatorAccessGuard.getFleetOperatorUserIds(...)` lookup for the candidate user IDs. Historical operator memberships are included so revoked operators with stale legacy Traccar permission rows remain suppressed.
- If the notification-recipient membership lookup fails, external notification delivery for that event is skipped (fail closed). Ordinary non-operator recipients continue through the existing notification path.
- Regression tests cover operator suppression, ordinary-user delivery and fail-closed behavior on membership lookup failure.
- The test suite also verifies the immediate permission-refresh failure behavior. The successful full build includes these tests and Checkstyle.
- Efficiency: no new table, index, persisted state, scheduled job or per-recipient query was introduced. The notification check is one bounded batch membership query per event that has candidate notification recipients; the existing guard deduplicates IDs and chunks large input sets. This is not a per-GPS-packet audit/write path.
- Product limitation: fleet operators currently receive no external event notifications, including for devices they are authorized to track. Supporting operator notifications is a separate product-policy and authorization design decision; do not restore legacy notification permissions or add per-event authorization queries without that decision.
- This CI result verifies compilation, configured tests and Checkstyle for this development commit. It is not a full authenticated REST/WebSocket end-to-end acceptance test, a production-scale query benchmark, or proof of every third-party notification integration.
- No production merge, migration, deployment, customer permission change, operator-service activation, retention change or vehicle command was performed.


### Indirect device-associated resource access restriction — CI verified (2026-12-20)

- Backend development commit: `34750f6aa7c958691de9f4e869c4847cfad1c076`.
- GitHub Actions run [50576348507](https://github.com/nicheTV/TRAKL/actions/runs/50576348507) completed successfully; the full `./gradlew build --no-daemon --stacktrace` step passed.
- Audit identified that `ExtendedObjectResource` accepts a `deviceId` filter and then queries legacy device-to-resource permission links. A fleet operator with permission to track a TRAKL fleet device could therefore use that device as a lookup key for associated legacy resource records, even though TRAKL's operator visibility policy only grants tracking access to covered fleet vehicles.
- Added `PermissionsService.checkDeviceAssociationAccess` before the generic device-associated lookup. Any account with a historical `FLEET_OPERATOR` membership is denied this indirect lookup, including revoked operators, so stale legacy links cannot restore access.
- The guard applies to the shared extended-resource API path used by geofences, drivers, maintenance records, computed attributes, notifications and related resources. Ordinary non-operator behavior is unchanged. The dedicated command-resource GET path was separately reviewed: its query also requires the operator-suppressed user-to-command permission, so the device association alone does not return legacy commands.
- Regression tests cover the central guard for operators and non-operators. The full Gradle build, PostgreSQL-backed configured tests and Checkstyle passed.
- Efficiency: the guard adds one indexed membership existence lookup only to REST requests that explicitly use the generic `deviceId` association filter. It adds no tables, indexes, writes, scheduled jobs or per-position checks.
- No production merge, migration, deployment or customer permission change was performed.

### Operator restriction handling for Traccar-administrator-flag accounts — CI pending (2026-12-20)

- Implementation commit: `64378fb21ab2ccdeac4719c6ef3d1155a28629d5`; Checkstyle correction: `8255da74f8270a930cfa64d0386ccb476cafd3a4`.
- The audit found that `PermissionsService.checkRestriction` treated every Traccar administrator as unrestricted, even when that account also had a TRAKL `FLEET_OPERATOR` membership. This was inconsistent with the operator-aware `notAdmin`, `checkPermission`, `checkAdmin` and `checkManager` behavior.
- Updated `checkRestriction` so a fleet operator with an underlying Traccar administrator flag is treated as a restricted operator, while ordinary Traccar administrators retain the existing bypass.
- Added regression coverage for administrator-flag operator restrictions, ordinary administrator behavior, and the generic extended-resource device-ID lookup path.
- The first CI attempt, run [50576511311](https://github.com/nicheTV/TRAKL/actions/runs/50576511311), failed only because Checkstyle required the nested test helper class to be declared `final`. That was corrected in `8255da74...`.
- The first corrective run [50576686232](https://github.com/nicheTV/TRAKL/actions/runs/50576686232) was cancelled when the handoff-document commit superseded it. The replacement full build is running as GitHub Actions run [50576835028](https://github.com/nicheTV/TRAKL/actions/runs/50576835028) against the updated branch head. Do not mark this checkpoint CI-verified until that run completes successfully.
- No production merge, migration, deployment, customer permission change, operator-service activation, retention change or vehicle command was performed.


---

## WebSocket rapid-reconnect revalidation and legacy operator-grant retirement review — CI verified (2026-12-20)

### Rapid reconnect authorization defect

- Development branch: `trakl-phase1-domain-foundation`.
- Code commit: `265a6ab24243360558141a948e01c0f0d5b32f38` — `Revalidate device access on rapid WebSocket reconnect`.
- Regression-test commit: `7b38c6f9df20f7ace1a2b36a79faef57f3bc4e21` — `Test operator access revalidation after rapid reconnect`.
- The listener-registration path previously treated an existing but empty listener set as an already-registered session. That could allow a rapid reconnect to inherit the previous session's device-subscription state without the expected reinitialization.
- `ConnectionManager.addListener` now treats a missing **or empty** listener set as a new session. If an empty set remains from a previous session, it removes that user's prior device subscriptions before creating the new listener set; normal registration then rechecks operator status and rebuilds authorized subscriptions.
- Regression test `rapidReconnectRevalidatesOperatorDeviceAccess` verifies that the first session receives its authorized device update, then the second session does not receive it after the mocked permission result is revoked; it also verifies the operator check and device-permission query run again.
- Full GitHub Actions run [50577596018](https://github.com/nicheTV/TRAKL/actions/runs/50577596018) completed successfully. The build job, PostgreSQL service initialization, `./gradlew build --no-daemon --stacktrace`, and Checkstyle all passed.
- This verifies the targeted regression test and full configured build. It is not a full multi-node authenticated WebSocket integration test or a production revocation test.

### Legacy operator-grant table retirement review

- Migration `schema/changelog-trakl-1.2.xml` creates `trakl_operator_tracking_grants` with membership/resource/approver foreign keys and an active-grant index.
- `schema/changelog-master.xml` includes the 1.2 migration as part of the ordered TRAKL changelog history.
- The current schema migration integration test explicitly asserts that this table exists.
- The current operator visibility path is instead derived from active fleet membership, active fleet customer resources, and the active `FLEET_OPERATOR_SERVICE` entitlement in `TraklOperatorPermissionQuery`. The current access guard uses membership history to retain read-only/write-denial and stale-permission suppression.
- A targeted runtime-source review found no active application read/write path using the old grant table; its known current references are the historical Liquibase creation and the schema migration assertion. GitHub code search did not provide a branch-complete proof, so this is not recorded as an exhaustive repository-wide reference scan.
- **Retirement decision: do not drop or rewrite the table yet.** The production row count/content and any historical approval/audit value have not been inspected, and production inspection/cleanup has not been authorized. Keep the table inert for now; no new application writes or reads are introduced by this checkpoint.
- Before any future removal, perform a complete branch-source reference scan and a separately authorized, read-only production inventory (row count, status distribution, dependencies, and backup/recovery position). If records have historical value, preserve/export them under an approved retention policy before considering a drop migration. Do not edit the already-applied 1.2 migration; any eventual schema change must be a new forward-only Liquibase changeset.

### Current boundary

- Rapid reconnect revalidation: **CI verified**.
- Old exact-device operator grant runtime path: **not found in the targeted scan; exhaustive proof outstanding**.
- Legacy grant table: **retained, not dropped**.
- Production database, migrations, deployment, customer permissions, operator service and command dispatch: **untouched**.


## Multi-node missed-invalidation recovery test — CI verified (2026-12-20)

- Development branch: `trakl-phase1-domain-foundation`.
- Test commit: `67544d766228ccc6fbdd36ccc7010bb377e6e758`; Checkstyle-only spacing correction: `461fc415be389ac0c3c5266ed570fa0f1c40e57b`.
- GitHub Actions run [50580967197](https://github.com/nicheTV/TRAKL/actions/runs/50580967197) completed successfully against exact commit `461fc415be389ac0c3c5266ed570fa0f1c40e57b`; the full `./gradlew build --no-daemon --stacktrace` passed.
- Regression test `missedClusterInvalidationIsRecoveredByEachNodePermissionRefresh` models two independent `ConnectionManager` instances. Both initially authorize and deliver a fleet-device update; one node receives local invalidation, the other deliberately misses it; the second node's next authoritative DB-backed keepalive refresh removes the revoked device subscription and subsequent updates are not delivered.
- This is a two-node behavior simulation with an intentionally omitted invalidation. It is **not** an actual Redis Pub/Sub integration test and does not prove Redis reconnect, subscriber recovery, or network partition behavior.
- Redis broadcast receiver currently subscribes once; a post-start Jedis subscription failure terminates the receiver task without a reconnect loop. Initial Redis connection remains fail-fast at construction. This is the next infrastructure reliability task.
- CI currently provides PostgreSQL but no Redis service. A real Redis-backed test requires an isolated Redis CI service and bounded integration tests.
- No production merge, migration, deployment, Redis configuration change, customer permission change, operator-service activation, retention change or vehicle command was performed.

## Redis broadcast receiver recovery — lifecycle integration CI verified (2026-12-20)

- Development branch: `trakl-phase1-domain-foundation`.
- Receiver recovery implementation: `b4324d5497a57a41b28c1a20b4e1ba48b1c421fc` — `Recover Redis broadcast subscriber after connection failures`.
- CI integration setup: `e037e97a6a5e139e4d4b083c2458419ca460b1f8` installs a disposable Redis server in the GitHub Actions runner. The lifecycle test starts and stops its own Redis process on a dynamically selected local port; it does not connect to production Redis.
- Lifecycle test: `dae88864c69b9356101bf5a5c1eb4d990713d3c9`, with RESP escaping correction `f14f15c64b1a1eea615229390c71128af5e6e7e5`.
- Retry-backoff refinement: `546acf29ca4165481ee0b719ad1db6c392e6744a` and `cce888a05bccfb7e5d55761262066072cb6b57a5`; stable subscriptions reset the retry delay, and jitter remains capped by the 30-second maximum.
- GitHub Actions Build Project run [#307](https://github.com/nicheTV/TRAKL/actions/runs/50583510214) completed successfully against exact branch head `cce888a05bccfb7e5d55761262066072cb6b57a5`. The Redis installation step, PostgreSQL service initialization, and full `./gradlew build --no-daemon --stacktrace` all passed.
- Integration test `recoversFromRedisStartupOutageSubscriberLossAndServerRestart` uses two independent `RedisBroadcastService` instances and a real local Redis process. It verifies: (1) both services can start while Redis is unavailable and resume cross-instance delivery after Redis starts; (2) Redis Pub/Sub subscriber connections can be killed and re-established; (3) the Redis server process can be stopped and restarted at the same address and cross-instance broadcast delivery resumes; and (4) receiver executors terminate after service shutdown.
- The test also exercises publishing again after Redis restarts, so recovery is checked on both the subscriber and publisher paths. The test is bounded by explicit connection and delivery deadlines.
- Publisher-outage regression enhancement: commit `3746c48052fd71bc094d43a0b6c02a479fad542f` — `Verify publisher recovery after Redis outage`. GitHub Actions run [#309](https://github.com/nicheTV/TRAKL/actions/runs/50584883224) completed successfully against that exact commit. During the Redis process outage, the test now attempts `updateCommand` through the publisher, then restarts Redis and verifies a subsequent publish is received by the remote subscriber. This confirms the failed outage-time publish does not permanently poison the publisher path; it does not add queuing or replay for messages attempted while Redis is unavailable.
- Retry behavior: fresh subscriber connection per attempt; exponential retry starting at one second, capped at 30 seconds, with jitter. After a subscription remains stable for at least one minute, the retry delay resets to the initial interval.
- Startup no longer establishes the subscriber connection in the service constructor. The receiver starts asynchronously from `start()`, so Redis unavailability does not synchronously prevent server startup. Publisher failures are logged and not queued; broadcasts missed while Redis is unavailable are not replayed.
- **Verified scope:** local single-runner Redis process lifecycle, Pub/Sub disconnect/reconnect, publisher recovery, service stop/executor termination, and full configured CI build.
- **Not established by this test:** Redis Sentinel/Cluster failover, TLS/authenticated Redis, multi-host network partitions, long-duration soak behavior, Redis data durability, or guaranteed delivery of broadcasts published during an outage. Redis Pub/Sub remains transient notification transport, not a durable message queue.
- No production Redis endpoint/configuration, production database, production deployment, customer permission, migration, tracking retention, or vehicle command was changed.

---

## TRAKL standard API authorization audit — locked findings and implementation queue (2026-12-20)

**Status: AUDIT CHECKPOINT RECORDED; IMPLEMENTATION NOT YET STARTED.**

- Development branch: `trakl-phase1-domain-foundation`.
- Scope: standard REST resources, inherited Traccar CRUD/query paths, tracking history/reports, linked-resource access, account/permission administration, sharing, notifications, and command dispatch.
- This checkpoint records code-level findings from source inspection. It is not a claim that every route has been exhaustively audited or that a customer-data exploit has been demonstrated.
- No application source, schema, production configuration, customer data, or deployment was changed as part of this audit checkpoint.

### A. Confirmed findings

1. **No uniform TRAKL authorization boundary across standard APIs**
   - `ExtendedObjectResource` constructs list filters using legacy `Condition.Permission` queries.
   - `BaseObjectResource` / `SimpleObjectResource` provide inherited object CRUD and Traccar permission checks.
   - The inspected inherited paths do not visibly resolve and enforce the TRAKL customer context, entitlement, resource ownership and lifecycle policy for every ordinary customer role.
   - `CustomerAuthorizationService` exists as a domain decision service, but the inspected standard REST paths do not demonstrate its uniform integration. This is a confirmed integration gap, not proof that every endpoint is exploitable.

2. **The current SQL permission override is fleet-operator-specific**
   - `DatabaseStorage.formatPermissionQuery` routes `Condition.Permission` through `TraklOperatorPermissionQuery`.
   - That override specially suppresses legacy permissions for fleet operators and derives operator device visibility from active fleet membership, active fleet resources and the operator-service entitlement.
   - It does not, by itself, implement equivalent customer isolation for retail owners, fleet owners, managers and family guardians.
   - Preserve this existing operator behavior and its tests while designing the general boundary.

3. **Direct device CRUD is not integrated with TRAKL provisioning**
   - `DeviceResource` inherits standard Traccar CRUD behavior.
   - The inspected inherited create/update/delete path does not use TRAKL device provisioning/resource-assignment workflows.
   - Customer-facing device lifecycle operations must not create, transfer, reassign or delete Traccar devices outside the TRAKL-controlled provisioning and ownership lifecycle.

4. **Standard share-link feature conflicts with launch policy**
   - `ShareResource` creates temporary Traccar users and permission links for device/group sharing.
   - The inspected route uses Traccar write and permission checks, not a TRAKL launch-policy check.
   - Customer share links and bulk exports are disabled at launch. The share routes must be denied for ordinary TRAKL customer accounts unless a future separately approved product decision changes this policy.

5. **Standard user creation is separate from TRAKL onboarding**
   - `UserResource.add` contains Traccar registration/manager account-creation behavior.
   - TRAKL onboarding, invitations, customer mapping and membership activation must remain TRAKL-controlled.
   - Public registration or manager-created accounts must not create unmanaged customer identities or bypass TRAKL membership/invitation rules.

6. **Standard permission mutation is a privileged access path**
   - `PermissionsResource` exposes permission-link creation/removal and currently uses Traccar admin/write checks and object checks.
   - This must be reconciled with TRAKL's rule that customer membership, resource ownership and grants are authoritative. Ordinary customer APIs must not create alternate Traccar permission paths that expand customer access.

7. **Reports and position history depend on device authorization**
   - Report providers generally resolve accessible devices before querying positions/events; this avoids per-row authorization queries and is a useful performance pattern.
   - `PositionResource` checks device permissions for device-based history and individual-position lookups, but some paths load a position/event first and then authorize its associated device.
   - Keep bulk history queries set-based and SQL-filtered. Add cross-customer, missing-record, and indirect-ID tests; do not add authorization queries per position/event.

8. **Command dispatch is currently fail-closed for TRAKL devices**
   - `TraklCommandDispatchPolicy` rejects dispatch to devices registered as TRAKL-managed.
   - It is bound through `MainModule`.
   - This is a safety barrier, not the completed command authorization workflow. Preserve it until approved owner/manager delegation, explicit confirmation, durable command operations, telemetry safety gates, exact-device dispatch and safe restore are implemented and tested.
   - Generic group dispatch is inconsistent with TRAKL's approved exact-device command policy and must remain unavailable for TRAKL customers.

### B. Existing protections to preserve

- Fleet-operator SQL permission override and its active service/coverage checks.
- Operator read-only restrictions, including historical operator membership handling.
- Indirect device-associated resource lookup restrictions for fleet operators.
- Notification recipient suppression for fleet operators and fail-closed behavior on lookup failure.
- WebSocket device-subscription checks, rapid-reconnect revalidation and permission-refresh fail-closed behavior.
- Redis receiver reconnection work and its verified lifecycle tests.
- TRAKL-device command-dispatch block.

Do not remove or weaken these protections while broadening authorization to other roles.

### C. Audit paths still requiring complete endpoint verification

The following are explicitly open until route-by-route source tracing and acceptance tests are complete:

- All REST resource classes and inherited CRUD methods, including special overrides.
- Device, group, driver, geofence, calendar, maintenance, notification, computed-attribute, command and other linked-resource APIs.
- Report providers, exports (CSV/KML/KMZ/GPX), position/event history and individual-ID lookup paths.
- User creation, user listing, session/token operations, registration and account lifecycle.
- Permission-link APIs, group hierarchy and indirect device-associated lookups.
- Notification test/send endpoints and external notification recipient resolution.
- Video/streaming, points/KML, statistics, audit, server and other specialized endpoints.
- WebSocket subscriptions and event delivery for every role, including revocation and stale-cache cases.
- MCP and other optional API surfaces when enabled.
- Authentication and support-access interactions, including underlying Traccar administrator flags on ordinary TRAKL customer accounts.

A code-level check in one resource does not establish safety for sibling resources or inherited endpoints.

### D. Locked implementation sequence

**Phase 1 — Complete the route inventory and authorization matrix**
- Enumerate every registered REST resource, HTTP method, inherited method and special route.
- Record authentication, current Traccar permission check, TRAKL context check, resource lookup order, mutation side effects and response data.
- Classify each operation as customer-readable, customer-manageable, TRAKL-staff-only, provisioning-only, platform-admin-only or disabled.
- Map each route against retail owner, fleet owner, fleet manager, fleet operator, family guardian, expired/revoked member and scoped TRAKL support access.

**Phase 2 — Design the shared authorization boundary**
- Resolve one trusted TRAKL customer context per request; reject missing, ambiguous, inactive or revoked membership.
- Extend SQL-level resource filtering so each customer role sees only its authorized TRAKL resources.
- Use the existing resource/entitlement/grant model as the source of truth; do not duplicate ownership or add per-device grant rows where access can be derived safely.
- Add a shared object/action guard for single-resource reads and mutations.
- Ensure list queries and bulk history/report queries remain bounded and filtered in SQL, not post-filtered after loading large datasets.
- Preserve compatible Traccar behavior only where it does not conflict with TRAKL policy.

**Phase 3 — Close policy-conflicting inherited routes**
- Restrict direct customer device CRUD to TRAKL provisioning workflows.
- Disable customer share-link routes.
- Restrict public/customer user creation to TRAKL onboarding and invitation workflows.
- Restrict customer permission-link mutation to explicitly approved TRAKL-controlled operations.
- Deny generic group command dispatch for TRAKL customers.
- Review all other Traccar administrative and linked-resource operations for an explicit TRAKL policy decision.

**Phase 4 — Implement and test role-by-role**
- Retail owner: only the one registered retail vehicle and its authorized history/events/reports.
- Fleet owner: only resources in that owner's active fleet.
- Fleet manager: only own fleet; operator administration and vehicle-command authority require separate owner delegation.
- Fleet operator: only covered fleet vehicles while operator service is active; read-only; no indirect resource, group, account, permission, command or configuration access.
- Family guardians: only household-authorized devices; no command or administration privileges.
- Expired, suspended or revoked memberships: tracking and commands denied; explicitly permitted billing/receipt/hardware-ownership records remain independently accessible.
- Traccar administrator flag: must not bypass TRAKL customer boundaries for an ordinary customer identity.
- TRAKL staff: only separately approved, scoped support grants; read-only default, no impersonation.

**Phase 5 — Validate cost, reliability and release readiness**
- Add PostgreSQL integration tests for tenant isolation, role boundaries, revocation, entitlement expiry, duplicate/ambiguous memberships, indirect lookup and concurrent changes.
- Add endpoint-level tests for every route family and inherited operation.
- Add WebSocket/MCP acceptance tests where those surfaces are enabled.
- Inspect query plans and indexes for realistic fleet sizes; measure query count, latency and result cardinality.
- Avoid per-position/per-event authorization queries, new persisted state, redundant audit events, polling loops or duplicated tracking data.
- Run the full Gradle build, PostgreSQL integration suite and Checkstyle; record exact CI run and commit.
- No production migration, deployment, customer permission change or command activation without separate authorization.

### E. Engineering constraints for the fix

- Traccar remains the source of truth for positions, events, tracking history and protocol ingestion.
- TRAKL remains the source of truth for customer identity, memberships, roles, entitlements, resource ownership and business authorization.
- Prefer one request-scoped context plus SQL-level tenant filtering and bounded authorization snapshots over repeated per-record database calls.
- Do not trust client-supplied customer IDs, user IDs, group IDs or device IDs as authorization proof.
- Do not use post-query filtering as the primary tenant-isolation control for large lists/history.
- Do not create a second copy of positions/events or per-position authorization/audit records.
- Any schema change must be justified by a missing fact or measured query need, implemented as a new forward-only Liquibase changeset, and tested against disposable PostgreSQL test data.
- Preserve Traccar upstream compatibility and keep TRAKL policy in explicit adapters/guards where practical.

### F. Current checkpoint and next action

- Audit findings above: **RECORDED / LOCKED FOR FOLLOW-THROUGH**.
- Full route inventory: **IN PROGRESS**.
- Shared enforcement design: **NOT YET IMPLEMENTED**.
- Code changes for this audit: **NONE**.
- Schema changes: **NONE**.
- Production changes/deployment: **NONE**.
- Command dispatch for TRAKL devices: **BLOCKED / FAIL-CLOSED**.

**Next action:** continue Phase 1 route inventory, then produce the endpoint/role matrix and minimal shared enforcement design before changing application code. Treat this section as the authoritative checklist so no identified fix is dropped during implementation.

### G. REST resource inventory checkpoint (2026-12-20)

The first source-tree inventory on `trakl-phase1-domain-foundation` identified **28 REST resource classes** under `org.traccar.api.resource`. This is a fixed audit checklist, not a declaration that every method has passed security review.

| Resource class | Route family | Initial audit classification |
|---|---|---|
| `AttributeResource` | `/attributes/computed` | Extended CRUD plus test endpoint; device-scoped read/write review |
| `AuditResource` | `/audit` | Audit data read; actor/customer scope and platform-only policy |
| `CalendarResource` | `/calendars` | Inherited simple CRUD |
| `CommandResource` | `/commands` | Single-device send, group send, command type listing; preserve TRAKL block |
| `DeviceResource` | `/devices` | Device CRUD, accumulator update, image upload; provisioning-only lifecycle |
| `DriverResource` | `/drivers` | Extended CRUD and indirect device association review |
| `EventResource` | `/events` | Event lookup and history scope |
| `GeofenceResource` | `/geofences` | Extended CRUD and device association review |
| `GroupResource` | `/groups` | Inherited simple CRUD; tenant hierarchy isolation |
| `HealthResource` | `/health` | Public/service health disclosure review |
| `MaintenanceResource` | `/maintenance` | Extended CRUD and device association review |
| `NotificationResource` | `/notifications` | CRUD, test, notificator listing and send-to-user paths |
| `OidcResource` | `/oidc` | Authorization, token, userinfo and JWKS authentication boundary |
| `OrderResource` | `/orders` | Inherited simple CRUD; ownership and business-policy review |
| `PasswordResource` | `/password` | Reset and authenticated password update |
| `PermissionsResource` | `/permissions` | Permission-link read/create/delete; TRAKL-controlled restriction |
| `PointResource` | `/points` | Point CRUD and KML export |
| `PositionResource` | `/positions` | History, individual position, update/delete, KML/KMZ/CSV/GPX exports |
| `ProtocolResource` | `/protocols` | Protocol settings read/update; platform-admin boundary |
| `ReportResource` | `/reports` | All report providers and Excel/mail export paths |
| `ServerResource` | `/server` | Server config, geocoding, files, cache, GC, reboot; platform-admin boundary |
| `SessionResource` | `/session` | Login/session, user lookup, account creation, token issue/revoke, OpenID |
| `ShareResource` | `/share` | Device/group share creation/removal; disabled for customers at launch |
| `StatisticsResource` | `/statistics` | Platform statistics and device statistics; admin-only review |
| `TraklApiResource` | `/trakl` | Customer context, manager/operator invitations, delegation and acceptance |
| `UnsubscribeResource` | `/unsubscribe` | Token-scoped notification unsubscribe |
| `UserResource` | `/users` | User list/create/delete and TOTP; onboarding and identity lifecycle |
| `VideoStreamResource` | `/stream` | Live playlist and segment access; device authorization on every fetch |

**Shared inherited endpoint families to include in route testing:**
- `BaseObjectResource`: object read/create/update/delete paths.
- `SimpleObjectResource`: collection read and inherited CRUD.
- `ExtendedObjectResource`: collection queries and inherited CRUD for linked objects.
- `BaseResource`: shared authentication, actor, permission and response helpers.
- `PermissionsService`: Traccar user/object permission checks and special operator handling.
- `DatabaseStorage.formatPermissionQuery`: SQL permission-query enforcement seam.
- `DeviceUtil.getAccessibleDevices`: device and group-derived device resolution used by report and other paths.

**Inventory caveat:** the resource tree gives the registered resource-class candidates and declared route annotations. The next pass must verify actual Jersey registration, inherited HTTP methods, subresource/parameter behavior, filters, and any non-resource API surfaces (WebSocket, MCP, streaming and notification delivery). Each row remains open until its concrete methods and authorization sequence are recorded.

**Immediate next action:** build the method-level route matrix from these 28 classes, starting with identity/session and permission administration, then device/group lifecycle, tracking/history/report/streaming, linked resources, notifications and platform administration. Record the actor, resource-resolution order, permission check, TRAKL context/entitlement check, mutation side effect and role outcome for each operation.

### H. Method-level identity and permission-administration audit checkpoint (2026-12-20)

**Source files inspected on the phase-one branch:** `ApiResourceConfig`, `SecurityRequestFilter`, `PermissionsService`, `SessionResource`, `UserResource`, and `PermissionsResource`.

1. **Global authentication is Traccar authentication, not TRAKL membership authorization.**
   - `ApiResourceConfig` registers `SecurityRequestFilter` for the API resource package.
   - The filter authenticates through `LoginService` and sets a Traccar `UserPrincipal`.
   - It enforces authentication unless the resource method has `@PermitAll`.
   - The inspected filter does not resolve an active TRAKL customer context or membership.
   - Therefore the filter currently establishes identity, not the complete TRAKL customer authorization boundary. A shared solution must preserve public authentication/recovery endpoints while requiring valid TRAKL context for customer tracking/business APIs.

2. **Session and token lifecycle is separate from TRAKL membership lifecycle.**
   - `SessionResource` supports login, token-based login, current-user lookup, logout, token issuance and token revocation.
   - Managed-user lookup uses `PermissionsService.checkUser`.
   - Token revocation for another user checks Traccar write and managed-user access.
   - The reviewed paths do not demonstrate a TRAKL membership/entitlement check before returning an authenticated customer session or authorizing tracking APIs.
   - Future design must distinguish authentication/session validity from current customer membership and resource authorization. Revocation/expiry must deny customer tracking even if a valid Traccar session/token remains.

3. **Standard user registration and creation remains exposed as a separate lifecycle.**
   - `UserResource.add` is annotated `@PermitAll`.
   - It invokes Traccar write restrictions and account-update rules, supports first-user administrator bootstrap and server registration behavior, and can create manager-linked users.
   - These are Traccar account controls, not TRAKL invitation/customer provisioning.
   - TRAKL customer onboarding must be integrated or this route restricted for customer-facing use. Preserve any explicitly required secure initial platform bootstrap and password/account recovery behavior; do not simply disable authentication routes indiscriminately.

4. **Standard permission-link administration is not TRAKL membership administration.**
   - `PermissionsResource.get` requires Traccar administrator.
   - Add/remove paths check Traccar write/read-only restrictions, validate object access for non-admin users and mutate Traccar permission links.
   - The checks do not establish that the resulting link is valid under TRAKL customer ownership, role, entitlement and invitation rules.
   - Treat this API as platform-internal or route mutations through TRAKL-controlled workflows. Ordinary customer membership/resource grants must not be bypassed by direct Traccar permission mutation.

5. **Administrator semantics require explicit TRAKL separation.**
   - `PermissionsService.notAdmin`, `checkAdmin`, `checkManager`, `checkEdit` and `checkPermission` use the underlying Traccar administrator/manager flags, with special fleet-operator overrides.
   - The reviewed generic service methods do not establish a general rule that a Traccar administrator who is an ordinary TRAKL customer remains constrained to their TRAKL customer boundary.
   - The approved TRAKL rule remains: a customer identity cannot gain cross-customer access merely because its underlying Traccar account has an administrator flag. Platform administration and customer membership must be represented and authorized separately.

**Implementation implication:** do not rely on a global filter that blindly rejects all requests without TRAKL membership; login, password reset, OIDC, health and other intentionally public/platform flows have different requirements. Define explicit route classes/policies (public authentication, authenticated customer, platform admin, scoped support, disabled) and enforce TRAKL context on customer routes. Session authentication remains Traccar-compatible, but every customer data/action request must revalidate current TRAKL authorization using bounded, request-scoped resolution and SQL resource filtering.

**Status:** identity/session/permission route family is partially traced. Exact authorization behavior of OIDC, password reset, TOTP, registration bootstrap, session user serialization, token invalidation, and all filter/interceptor interactions remains open for detailed review and tests. No source or schema changes.

### I. Shared CRUD and device/group lifecycle audit checkpoint (2026-12-20)

**Source files inspected:** `BaseObjectResource`, `SimpleObjectResource`, `ExtendedObjectResource`, `DeviceResource`, and `GroupResource`.

- `BaseObjectResource.getSingle` calls `PermissionsService.checkPermission`, then loads the object by ID.
- `BaseObjectResource.add/update/remove` use Traccar `checkEdit` and `checkPermission` rules before writing to Traccar storage.
- `SimpleObjectResource.get` and `ExtendedObjectResource.get` build collection queries with Traccar `Condition.Permission`.
- `ExtendedObjectResource` also accepts user, group and device filters and checks Traccar permissions before constructing corresponding query conditions.
- `DeviceResource.get` uses permission-filtered queries for device listing and linked-device paths. Device accumulator updates and image uploads have their own Traccar permission/edit checks.
- `GroupResource` inherits simple CRUD, including generic group creation/update/deletion.

**Confirmed architectural finding:** these shared paths provide a useful common integration point, but the inspected implementations use Traccar permission/edit semantics rather than a uniform TRAKL customer context/resource/entitlement decision. `PermissionsService.checkWrite` delegates to the operator access guard, which is an operator-specific control, not a complete role-aware TRAKL policy for retail, fleet owner, fleet manager and family guardian.

**Implementation direction retained:** integrate a request-scoped TRAKL context and role-aware resource authorization with the shared API/storage enforcement seams. Keep SQL-level filtering for collection reads and bulk queries. Add endpoint-specific restrictions for device lifecycle/provisioning, accumulator writes, image uploads, group hierarchy and linked-resource operations. Do not scatter repeated membership queries through individual resource classes.

**Test obligations:** direct and inherited single-object reads; list queries with user/group/device filters; create/update/delete; linked-device traversal; group hierarchy and nested group cases; retail one-device invariant; fleet ownership and vehicle limits; family visibility; operator-service coverage; manager capabilities; membership revocation/expiry; and Traccar administrator-flag non-bypass. No source or schema changes.

### J. Tracking history, reports, exports and live-stream authorization checkpoint (2026-12-20)

**Source files inspected:** `PositionResource`, `EventResource`, `ReportResource`, `VideoStreamResource`, `PointResource`, `DeviceUtil`, `ReportUtils`, `CombinedReportProvider`, `RouteReportProvider`, and `EventsReportProvider`.

1. **Position history uses device-level permission checks.**
   - Device-based history checks access to the requested device before calling `PositionUtil`.
   - Individual position-ID lookup loads the position, then checks permission to its associated device before returning it.
   - Position update/delete and CSV/KML/KMZ/GPX export paths also perform device permission checks.
   - The query pattern avoids per-position authorization queries, but the permission decision currently depends on Traccar permissions rather than general TRAKL customer context.

2. **Event lookup is similarly device-scoped.**
   - Individual event lookup resolves the event and checks permission for its associated device before returning it.
   - Confirm cross-customer IDs, missing IDs and indirect association cases in tests.

3. **Report providers share a useful set-based device-resolution path.**
   - `DeviceUtil.getAccessibleDevices` first retrieves devices using `Condition.Permission(User, userId, Device)`.
   - It separately retrieves permitted groups and traverses group descendants to derive devices.
   - Report providers then run bulk position/event queries for the resolved device set.
   - This avoids per-position/per-event authorization queries and should be preserved. The central TRAKL SQL permission filter must make the initial device and group resolution tenant-safe.
   - Requested device/group IDs are intersected with the accessible device/group-derived result rather than being treated as authorization proof.

4. **Report output includes multiple data paths requiring shared enforcement.**
   - Route, event, combined, geofence, summary, trip, stop and device report endpoints use provider methods and Excel/mail export variants.
   - Event reports additionally resolve linked geofence/maintenance objects through `ReportUtils.getObject`.
   - Each provider and export path must use the same authorized device set, including asynchronous email delivery; no export path may accept raw client IDs as proof of access.
   - Some provider paths were inspected for pattern confirmation; complete provider-by-provider tracing remains open.

5. **Live video stream checks device access on each request.**
   - Playlist and segment endpoints call `PermissionsService.checkPermission(Device, userId, deviceId)`.
   - This is a useful per-request gate, but still depends on the legacy permission service and must be replaced/extended with TRAKL customer resource authorization.
   - Validate that segment URLs cannot be fetched after membership revocation or device reassignment, and that no token/cache path bypasses the check.

6. **Point/KML and specialized export routes remain open.**
   - `PointResource` exposes point CRUD and KML output; its complete method-level authorization path remains to be traced.
   - Review all export providers, file/stream caching and mail delivery for actor/customer revalidation.

**Performance rule:** retain one bounded authorized device resolution per report request and set-based history queries. Do not introduce per-position/event TRAKL membership queries or duplicate tracking data. Any request-context cache must not outlive the request; cross-request permission caches require explicit invalidation/revocation guarantees.

**Status:** history/report/live-stream access patterns partially mapped; complete provider/export and cache/token tests remain outstanding. No source or schema changes.

### K. Linked-resource, notification and platform-control route checkpoint (2026-12-20)

**Source files inspected:** `NotificationResource`, `AttributeResource`, `UnsubscribeResource`, `PasswordResource`, `ShareResource`, `ProtocolResource`, and `ServerResource`.

1. **Notification test/send routes use Traccar write and manager rules.**
   - Test-notification methods call `checkWrite`.
   - Send-to-user calls `checkWrite` and `checkManager`; recipient lists are derived from managed-user permission links for non-admin managers, while administrators can address all users.
   - Fleet-operator write blocking is an existing protection.
   - TRAKL needs an explicit decision for which customer roles can test notifications, manage notification configuration, or send messages; customer recipient scope must be derived from active TRAKL customer membership, not only Traccar managed-user links.
   - Preserve the existing event-notification recipient suppression protections for operators.

2. **Computed attributes are Traccar-admin-only in the inspected resource.**
   - Test/add/update/delete require `checkAdmin`; test also checks device permission.
   - This is a platform administration feature unless TRAKL explicitly designs a customer-facing capability. Underlying Traccar administrator status must not silently elevate an ordinary TRAKL customer.

3. **Unsubscribe is token-scoped and intentionally public.**
   - GET/DELETE use a notification-purpose token to resolve the user and filter notification records by that user's Traccar permission.
   - Preserve this narrow public unsubscribe capability; verify token purpose, revocation, expiration and whether TRAKL membership revocation should invalidate notification tokens.

4. **Password reset is intentionally public and account-scoped.**
   - Reset looks up account email and sends a password-reset token; update verifies password token and updates the Traccar account password.
   - Preserve recovery behavior while ensuring password recovery does not itself restore expired/revoked TRAKL tracking access. Authentication can succeed while customer tracking authorization remains denied.

5. **Share links directly create temporary Traccar identities and permission links.**
   - Device/group sharing creates temporary read-only users and attaches Traccar permissions; removal deletes the temporary share user.
   - This is a confirmed conflict with the launch decision disabling customer share links. Ordinary TRAKL customer routes must deny this feature; no replacement share mechanism is authorized.

6. **Platform control endpoints need explicit classification.**
   - `ProtocolResource.update` requires Traccar admin; protocol settings read is available to authenticated callers in the inspected method.
   - `ServerResource.update`, file listing/upload/delete, garbage collection, cache inspection and reboot require Traccar admin.
   - `ServerResource.get` is `@PermitAll` and returns server configuration/status fields; verify its disclosure contract and ensure no sensitive operational values are exposed.
   - Geocoding and timezone routes are utility endpoints; classify whether they are public or authenticated by policy.
   - These routes must use a distinct platform-admin policy rather than customer role elevation through the Traccar administrator flag.

**Open follow-up:** finish method-level review for OIDC, health, statistics, audit, point/KML, event details, driver/geofence/maintenance/calendar/order CRUD specializations, notification CRUD, invitation APIs, and WebSocket/MCP. Verify each endpoint's actual Jersey route, filters, token semantics and authorization order. No source or schema changes.

### L. OIDC, health, statistics, audit and TRAKL invitation route checkpoint (2026-12-20)

**Source files inspected:** `OidcResource`, `HealthResource`, `StatisticsResource`, `AuditResource`, `TraklApiResource`, `CustomerContextRepository`, `FleetOperatorManagementService/Repository`, and `FleetManagerDelegationService/Repository`.

1. **OIDC route classification**
   - `/oidc/authorize` is authenticated; it resolves the Traccar user and validates client configuration and redirect URI before issuing an authorization code.
   - `/oidc/token` is `@PermitAll` and exchanges a one-time authorization code after client/secret/redirect/PKCE validation; it issues an ordinary Traccar access token.
   - `/oidc/userinfo` is authenticated and returns user ID, name and email.
   - `/oidc/jwks` is intentionally public.
   - OIDC is an authentication surface, not proof of TRAKL customer entitlement. Tokens issued to users whose TRAKL membership later expires/revokes must not retain customer API access. Preserve OIDC compatibility while applying current TRAKL authorization on customer data routes. Review token audience/scope semantics and client registration separately.

2. **Health endpoint**
   - `/health` is `@PermitAll`; it checks tracking message activity and database availability and returns a simple OK/error response.
   - It does not expose detailed operational metrics in the inspected method. Keep health response minimal; do not make it a customer data API.

3. **Statistics endpoint**
   - Both statistics routes require `checkAdmin`.
   - Device statistics accepts an optional `userId`, then resolves devices with Traccar `Condition.Permission`; platform-admin status therefore controls access to another user's device statistics.
   - The implementation then runs a separate position count query for each device (N+1 query pattern). This is an administrative analytics path, not customer tracking ingestion. Measure actual scale before changing it; if it becomes material, replace with a bounded grouped aggregate query over authorized device IDs and validate the query plan/indexes. Do not introduce a new persisted statistics table solely to optimize this path.

4. **Audit endpoint**
   - `/audit` requires `checkAdmin`.
   - It loads all Traccar users into an in-memory ID/email map, then streams matching actions for the requested date range.
   - This may be memory/query-costly at scale and the request range is not visibly bounded in the inspected method. Measure and consider bounded date ranges or a join/projection if needed. Keep this platform audit distinct from TRAKL's targeted business/security audit events; do not duplicate every GPS event or packet.

5. **TRAKL customer context and invitation routes**
   - `CustomerContextRepository.findActiveContext` queries by Traccar user ID, requires active membership and active customer, limits to two rows and fails on ambiguity. This is a strong fail-closed context resolver.
   - `/trakl/context` uses that active context.
   - Fleet manager listing/invitation and manager capability routes require fleet-owner context.
   - Fleet operator listing/invitation/revocation routes accept owner or manager at the API/service boundary; the repository rechecks the exact actor membership and `operator_admin_enabled = TRUE` for managers. Revocation locks actor and target rows, restricts target to active operator in same fleet, and writes a business audit event transactionally.
   - Manager capability changes are owner-only; repository rechecks active owner, same-fleet active manager and entitlement when enabling, then updates capability and writes audit in one transaction.
   - Invitation acceptance requires authenticated user ID plus token; the invitation service remains responsible for token, recipient, expiry, user and entitlement validation.
   - These domain routes have a stronger TRAKL-specific boundary than standard Traccar APIs. Their existence does not close the wider standard API gap.

6. **Important remaining verification**
   - Verify invitation actor authorization at the service/repository layer, including manager invitation eligibility and operator service entitlement, not merely API context.
   - Test acceptance replay, expired/revoked invitation, email mismatch, disabled/admin/manager Traccar user, duplicate membership and entitlement revocation.
   - Confirm current active membership is rechecked for every customer request after token issuance and during long-lived WebSocket/stream sessions.
   - OIDC/password-reset/session tokens must not cache TRAKL role/entitlement indefinitely.

**Efficiency findings:** two admin-only paths have potential avoidable cost (per-device statistics count queries; full-user audit map). They are recorded for measurement, not immediate optimization. Core high-volume GPS/position/event data remains in Traccar; no duplicate TRAKL telemetry store is proposed.

**Status:** OIDC/health/admin analytics/TRAKL domain route families partially traced. Exact invitation service edge-case tests, TOTP/password/OIDC integration, remaining resource specializations and WebSocket/MCP audit remain open. No source or schema changes.

### M. Invitation service and remaining linked-resource route checkpoint (2026-12-20)

**Source files inspected:** `CustomerInvitationService`, `CustomerInvitationRepository`, `DriverResource`, `GeofenceResource`, `MaintenanceResource`, `CalendarResource`, `OrderResource`, and `EventResource`.

1. **Invitation role validation is enforced in the repository transaction.**
   - Customer must be active, have a registered root group and at least one active entitlement.
   - Retail-owner and fleet-owner invitations are denied.
   - Fleet-manager invitations require fleet customer type, no device grant list and an active fleet owner inviter.
   - Fleet-operator invitations require fleet customer type, no per-device grant list, active operator-service entitlement, and an active owner or manager with `operator_admin_enabled`.
   - Family-guardian invitations require family customer type, non-empty resource grants and no command delegation.
   - Manager capability flags are accepted only for fleet-manager invitations.
   - Invitation acceptance locks/revalidates the pending invitation and eligible customer, rechecks role/service eligibility and recipient identity, creates membership, copies grants and marks invitation accepted in one transaction. Operator acceptance writes a business audit event.
   - The service returns the raw token only to its caller; repository stores the token hash. Email delivery and public account creation remain outside this foundation.

2. **Operator-service entitlement validation is deliberately strict.**
   - The repository requires exactly one active `FLEET_OPERATOR_SERVICE` entitlement with a positive covered-vehicle allowance.
   - Its covered-vehicle allowance must cover the fleet's active registered device count.
   - The entitlement is rechecked at invitation creation and acceptance. This matches the approved fleet-level service model and avoids per-operator/per-device grant counters.

3. **Linked resource route inheritance**
   - `DriverResource`, `GeofenceResource` and `MaintenanceResource` inherit `ExtendedObjectResource`; their collection queries support user/group/device filters and their object CRUD inherits `BaseObjectResource`.
   - `CalendarResource` and `OrderResource` inherit `SimpleObjectResource` and generic CRUD.
   - These classes do not add visible TRAKL-specific checks in the inspected source. They therefore remain dependent on the shared Traccar permission path and must be included in the eventual role-aware boundary.
   - `EventResource.get` loads an event by ID, returns 404 if absent, then checks permission to the event's associated device. This is the expected device-scoped pattern but needs TRAKL resource ownership enforcement and cross-tenant ID tests.

4. **Specific policy decisions still needed before enabling these APIs**
   - Which roles can manage driver records, geofences, maintenance schedules, calendars and orders.
   - Whether family guardians can manage any linked objects or are read-only tracking users.
   - Whether fleet operators remain strictly read-only across all linked resources.
   - Whether retail owners may manage linked objects for their single registered vehicle.
   - Until those policies are explicitly mapped, do not infer that a Traccar CRUD permission means the customer role is entitled to that feature.

**Status:** invitation role/entitlement validation has been traced at service and repository level; linked-resource classes are confirmed inherited CRUD. Full tests for replay, races, invitation expiry, membership revocation, entitlement changes, family guardian model and all role/route combinations remain outstanding. No source or schema changes.

### N. WebSocket and MCP API-surface authorization checkpoint (2026-12-20)

**Source files inspected:** `AsyncSocketServlet`, `AsyncSocket`, `ConnectionManager`, `McpAuthFilter`, `McpServerHolder`, `McpApiInvoker`, `McpToolRegistry`, `WebServer`, and `openapi.yaml`.

1. **WebSocket authentication and lifetime**
   - `/api/socket` authenticates using a token or authenticated HTTP request through `LoginService`.
   - The socket lifetime is capped by the earlier of token expiration and Traccar user expiration.
   - It closes on token revocation and on user disable/delete/expiry update paths.
   - This is Traccar session authentication/lifecycle. It does not by itself prove current TRAKL membership or entitlement remains active.

2. **WebSocket device subscriptions**
   - `AsyncSocket.onWebSocketOpen` sends latest positions for the user and registers a listener with `ConnectionManager`.
   - `ConnectionManager.updateUserDevices` derives a set of currently accessible device IDs using the Traccar permission query, then maintains reverse device-to-user subscriptions.
   - Device/group permission invalidation updates subscriptions; reconnect removes old subscriptions and resolves a fresh set.
   - Position/device/event delivery is restricted to users in the current local device subscription set. Event delivery also checks the event's target user.
   - The TRAKL operator guard refreshes connected-user operator status during keepalive, refreshes device subscriptions, and fails closed by removing device subscriptions if refresh fails. Reconnect also rechecks operator status.
   - This preserves the targeted operator isolation work. However, the subscription query is still based on Traccar `Condition.Permission` plus the operator-specific override, not the complete TRAKL customer-role authorization model.
   - TRAKL membership/entitlement changes do not necessarily produce a Traccar permission invalidation event. Revocation freshness for an already-open socket must therefore be explicitly tied to a reliable TRAKL invalidation/revalidation mechanism; periodic operator refresh alone is not a universal membership revocation mechanism.

3. **MCP is an additional API transport, not a separate authorization system.**
   - MCP is enabled only when `web.mcp.enable` is true; `WebServer` mounts `/api/mcp` and applies `McpAuthFilter`.
   - The filter requires a Bearer token and validates it through `LoginService`.
   - `McpApiInvoker` creates an internal Jersey request through the same `ApiResourceConfig`, forwarding the original Authorization header. This means the standard API request filters and resource methods execute again; MCP authentication does not bypass the REST resource checks.
   - `McpToolRegistry` exposes every OpenAPI operation marked `x-mcp: true`. The current manifest marks 22 operations, including read operations for devices, groups, positions, users, notifications, geofences, reports and linked objects, plus saved-command listing/type listing and command dispatch.
   - MCP therefore inherits the same standard API authorization gaps and must be included in endpoint acceptance tests. It must not be treated as safe merely because the MCP transport requires a Bearer token.
   - The generic command-send tool remains blocked by the current TRAKL fail-closed command dispatch policy; do not activate it through MCP.

4. **Transport-specific test obligations**
   - REST and MCP must produce equivalent authorization outcomes for the same actor, route, resource and current membership state.
   - WebSocket tests must cover initial snapshot, every device/position/event update, group/device permission mutation, membership revocation, entitlement expiry, device transfer, token revocation, reconnect, keepalive, Redis/node broadcast recovery and failed authorization refresh.
   - Test that stale WebSocket subscriptions are removed promptly on TRAKL membership revocation, not only after unrelated Traccar permission changes.
   - Test that all roles, including underlying Traccar administrator-flagged customer identities, remain within their TRAKL customer boundary.

**Status:** WebSocket/MCP transport and enforcement flow traced at code level. Full multi-node authenticated acceptance, immediate membership revocation behavior, and equivalent REST/MCP role tests remain unverified. No source or schema changes.

### O. Consolidated role-by-endpoint authorization matrix — policy baseline (2026-12-20)

This matrix distinguishes approved TRAKL product policy from current Traccar implementation behavior. A route is not customer-enabled merely because Traccar currently permits it. Where product policy is not yet approved, customer access remains deny-by-default until a decision is documented.

#### O.1 Global authorization invariants

Every authenticated customer data/action request must:
1. Resolve the trusted Traccar principal; never trust a client-supplied user/customer ID as actor identity.
2. Resolve exactly one current active TRAKL membership/customer context; deny missing, revoked, suspended, expired, ambiguous or inconsistent context.
3. Enforce customer/account state and the relevant active entitlement.
4. Resolve requested resources through TRAKL customer ownership and role grants; deny cross-customer, unregistered, transferred or inactive resources.
5. Apply the action-specific role/capability policy.
6. Execute with server-derived resource IDs and bounded SQL filtering.
7. Revalidate authorization for long-lived connections and asynchronous jobs at the appropriate execution boundary.

Underlying Traccar administrator/manager flags are not TRAKL authority. An ordinary TRAKL customer cannot gain platform privileges or cross-customer access from those flags. Platform staff/admin and scoped support require separate identity/policy paths.

#### O.2 Role baseline

| Role | Tracking reads | Resource management | Invitations/admin | Commands |
|---|---|---|---|---|
| Retail owner | Own registered vehicle only, while entitled | No generic device/group provisioning; linked-object capabilities remain unapproved | No ordinary customer invitations | No activation until command safety workflow is complete |
| Fleet owner | Own fleet resources, subject to entitlement | Fleet business capabilities only where explicitly enabled; generic Traccar CRUD is not authority | Appoints/removes managers; operator administration only when service enabled | Own fleet vehicles, subject to approved safety gates |
| Fleet manager | Own fleet resources | Only delegated management functions; cannot appoint/remove managers or transfer ownership | Operator administration only when owner enables it and service entitlement is active | Only when owner separately enables vehicle-command capability |
| Fleet operator | Read-only tracking across covered vehicles in own fleet | None | None | None |
| Family primary guardian | Approved household tracking resources | No generic linked-object administration approved | May invite one complimentary additional guardian; may revoke that guardian | None |
| Family additional guardian | Same approved household tracking visibility | None | No invitation, revocation or subscription authority | None |
| Expired/revoked/suspended member | No tracking access | No tracking/resource mutations | No delegated administration | None |
| TRAKL support | No access by default; ticket/reason/resource-scoped read-only grant only | No customer administration or commands | No impersonation; no privilege escalation | Denied by default |
| TRAKL platform administrator | Separate platform staff authorization, not ordinary customer membership | Platform operations under least privilege and audit | Platform-controlled onboarding/provisioning | Exceptional separate workflow only; no ordinary customer bypass |

#### O.3 Endpoint-family disposition

| API / transport family | Customer disposition | Enforcement requirement |
|---|---|---|
| `/session` login/logout/token | Preserve authentication | Authentication alone never confers TRAKL tracking access; check current membership on every customer API request |
| `/users` registration/create/delete | Restrict customer lifecycle | TRAKL-controlled onboarding/invitation; preserve secure initial platform bootstrap only |
| `/password`, OIDC, TOTP | Preserve narrowly scoped identity/recovery functions | No membership/entitlement restoration; current TRAKL authorization required on customer data routes |
| `/trakl/context`, invitation and delegation routes | TRAKL-controlled | Existing service/repository checks retained; test role, actor, entitlement, replay and revocation |
| `/devices` | Read only through authorized customer resource filter; lifecycle mutations restricted | TRAKL provisioning/assignment only; no generic customer create/delete/transfer; review accumulator and image operations separately |
| `/groups` | No shared parent or cross-customer group access | Customer roots and hierarchy server-controlled; generic group mutation restricted |
| `/permissions` | No direct customer permission-link mutation | Platform/TRA KL-controlled workflow only; never let Traccar links bypass TRAKL grants |
| `/share` | Disabled for customers at launch | Deny link creation/removal for customer identities |
| `/positions`, `/events`, `/reports`, exports | Read only for authorized device set and permitted history window | One bounded SQL-filtered device resolution; no per-position/event authorization query; revalidate asynchronous mail/export execution |
| `/stream` and video segments | Read only for authorized device | Authorize every playlist/segment fetch; no stale token/cache bypass after revocation |
| `/commands` | Denied for TRAKL devices until full approved command integration | Keep current fail-closed policy; no group dispatch; exact-device only after safety, delegation, confirmation and durable operation flow |
| `/notifications` | Role/feature policy not yet fully approved | Customer recipients must be derived from current TRAKL customer membership; preserve operator recipient suppression |
| Drivers, geofences, maintenance, calendars, orders, computed attributes, points | Customer CRUD not yet approved by role | Deny by default until explicit role/entitlement capability matrix is approved; no inference from Traccar permissions |
| `/server`, `/protocols`, `/statistics`, `/audit` | Platform-only or narrowly public status/health | Distinct platform-admin policy; no customer elevation from Traccar admin flag |
| `/health`, public JWKS, unsubscribe and recovery routes | Narrow public functions | Minimal disclosure; token purpose/expiry/revocation checks; never expose customer tracking data |
| WebSocket | Customer tracking events only for current authorized resource set | TRAKL membership/entitlement invalidation and revalidation; promptly remove stale subscriptions; fail closed |
| MCP | Same policy as equivalent REST operation | Every exposed tool must execute the same route authorization; REST/MCP outcome parity tests |

#### O.4 Shared implementation boundary — proposed, not yet approved for coding

The smallest coherent enforcement design should be evaluated around these seams:
- Request-scoped customer context resolver using authenticated principal.
- Shared action/object authorization guard for single-resource reads and mutations.
- TRAKL-aware SQL permission predicate for collection and bulk queries, using customer resource ownership, membership grants, role and entitlement.
- Explicit route-policy classification: public identity/recovery, customer data, platform admin, scoped support, disabled.
- Controlled exceptions for login, recovery, health, OIDC token/JWKS, unsubscribe and platform bootstrap.
- A revocation/invalidation mechanism for WebSocket subscriptions and asynchronous exports.

Do not perform a TRAKL membership query per position/event. Do not copy GPS positions/events into TRAKL tables. Keep request-scoped resolution bounded. If cross-request caches are proposed, require proven invalidation semantics for membership, entitlement, role, device transfer and resource-grant changes.

#### O.5 Implementation order derived from the matrix

1. Finalize exact route inventory, inherited method mapping, Jersey registration and route policy classifications.
2. Implement/test current-membership context enforcement and customer-vs-platform identity separation at the shared request boundary.
3. Implement TRAKL-aware SQL resource filtering and object/action guards.
4. Close bypass paths: user creation, direct permission mutation, share links, generic device/group CRUD, generic group commands and platform-admin routes.
5. Integrate reports/history/exports, linked resources and notifications without N+1 authorization queries.
6. Integrate WebSocket revocation and REST/MCP parity.
7. Run role-by-route, cross-tenant, expiry/revocation, admin-flag, performance and multi-node acceptance tests.

**Status:** this is a policy baseline and proposed implementation design derived from the approved product decisions and inspected code. Rows marked unapproved remain deny-by-default. No application code, schema, production settings or deployment changed. A separate explicit approval is required before production changes or deployment.

### P. Shared authorization enforcement design — code-level recommendation (2026-12-20)

The existing code supports a two-path design. This is the recommended implementation direction for the development branch; it is not a production deployment authorization.

#### P.1 Keep the existing identity resolver, strengthen request context

- Retain `SecurityRequestFilter` as the Traccar authentication boundary.
- Add a separate authorization/context stage after authentication for routes classified as customer-data or customer-action routes.
- Resolve `CustomerContextRepository.findActiveContext(authenticatedUserId)` once per request and attach the immutable `TraklCustomerContext` to a request-scoped context/property.
- Do not require a customer context for explicitly public authentication/recovery/health/JWKS/unsubscribe routes or separate platform-admin routes.
- Missing/ambiguous/inactive customer context must fail closed on customer routes.
- Do not cache the context beyond the request. Long-lived WebSocket and async work require explicit revalidation.
- Do not let an ordinary customer with Traccar `administrator=true` enter platform-admin policy. Platform identity/authorization must be distinct.

#### P.2 Single-object/action authorization

- Extend the existing `CustomerAuthorizationService` rather than create a parallel authorization service.
- Preserve its current ownership, membership, entitlement, operator-service, guardian-grant and manager-command checks.
- Add explicit action/resource policy only after the role matrix is approved. Unknown action/resource combinations remain denied.
- Use this guard for single-object reads, updates, deletes, linked-resource access, exports with a single target, and sensitive side effects.
- For device-backed position/event records, resolve the associated device and authorize that device before returning or mutating the record.
- Device provisioning/assignment remains a TRAKL domain workflow; generic Traccar device CRUD must not create or transfer customer ownership.

#### P.3 Set-based SQL authorization for collection/bulk paths

**Do not** loop over returned devices and call `CustomerAuthorizationService.authorize` once per row. Do not query TRAKL once per position/event.

Recommended extension:
- Add a typed `Condition.TraklResourceAccess` (or equivalently typed storage-query condition) carrying the immutable request context identifiers and the requested action.
- Teach `DatabaseStorage.formatCondition` and `getConditionVariables` to compile this condition into a parameterized SQL predicate against `trakl_customer_resources`, `trakl_memberships`, `trakl_customers`, and active `trakl_entitlements`.
- For owner/manager tracking reads, include only active resource rows owned by the resolved customer, with matching active membership and customer entitlement.
- For fleet operators, additionally require exactly one active `FLEET_OPERATOR_SERVICE` entitlement whose covered-vehicle allowance covers the active fleet device count; restrict resource type to DEVICE.
- For family guardians, additionally require a non-revoked active membership-resource grant for the exact resource.
- For retail, constrain to the customer's one active registered device; retain the database-enforced retail invariant.
- Bind all IDs/roles as prepared-statement parameters; never interpolate client values into SQL.
- Keep requested ID, keyword, date, and other ordinary query predicates combined with the TRAKL predicate using AND.
- For Position/Event queries, use a correlated device ownership predicate or a subquery over the authorized device set so the filter remains set-based and avoids per-record TRAKL lookups.
- For groups, linked objects and non-device resources, use explicit resource-type and ownership rules; do not infer access from a shared Traccar parent group.

This is preferable to modifying every Traccar permission query globally: internal/platform operations and existing Traccar permission semantics must not be silently changed. Customer endpoints should deliberately opt into the TRAKL-aware condition, and the route audit must identify every customer-facing collection path that needs it.

#### P.4 Route policy enforcement

Use a small explicit route policy mechanism (annotation or centrally maintained route registry) with at least:
- `PUBLIC_IDENTITY`: login, password recovery, token exchange/JWKS, unsubscribe, health.
- `CUSTOMER_CONTEXT`: requires active TRAKL context; resource/action checks remain mandatory.
- `PLATFORM_ADMIN`: separate platform staff/admin authorization.
- `SCOPED_SUPPORT`: valid ticket/reason/resource grant, read-only and time-limited.
- `DISABLED_FOR_CUSTOMERS`: share, generic permission mutation, customer user creation, generic device/group provisioning and unapproved management endpoints.

Avoid an implicit rule that every authenticated route is a customer route. Also avoid allowing an unclassified route to become customer-accessible by default. During rollout, authenticated routes not explicitly classified should be treated as unavailable to customer identities until reviewed.

#### P.5 Query efficiency and consistency

- Context resolution: one bounded membership/customer lookup per request.
- Single-object guard: one bounded authorization snapshot per protected object/action.
- Collection/history/report: one set-based SQL predicate per query; no N+1 checks.
- Existing Traccar report providers and position/event storage remain source of truth.
- Do not create a second telemetry store, per-position audit rows, per-operator per-device grant table, or periodic polling job for this design.
- Review indexes from actual SQL and EXPLAIN plans. Candidate access paths include membership by Traccar user/status, resources by customer/status/type, grants by membership/resource/revocation, and entitlements by customer/status/product/date. Add indexes only after checking existing schema/indexes and measured plans.
- Ensure all query predicates include active customer/resource/membership/entitlement status and time windows where applicable.
- Async export jobs must carry actor and customer identifiers, then re-resolve current membership/entitlement before execution and before delivery where practical.

#### P.6 Critical implementation caveats

- `CustomerAuthorizationService` currently supports `VIEW_TRACKING`, `ENGINE_STOP` and `ENGINE_RESUME`; it does not yet encode the approved per-role management policy for linked-resource CRUD.
- `Condition.Permission` and `TraklOperatorPermissionQuery` currently preserve Traccar permission semantics with an operator-specific override. Do not replace or weaken that behavior before the TRAKL-aware condition has equivalent regression coverage.
- The current operator subscription refresh uses Traccar permission queries. It must be switched to TRAKL-authorized device resolution or reliably invalidated/revalidated on membership, grant, entitlement and device ownership changes.
- MCP invokes the same Jersey API and should inherit route policy and SQL filtering; add parity tests rather than a second MCP authorization implementation.
- No new database table is required for the proposed query condition. Existing TRAKL membership/resource/grant/entitlement tables are sufficient for the first implementation.
- Do not add a new schema index until existing index definitions and representative query plans have been reviewed.

**Recommended first implementation slice:** add request-scoped TRAKL context resolution for explicitly customer-classified routes and tests for missing, ambiguous, expired/revoked membership plus Traccar-admin-flagged customer identities. Then implement the typed set-based storage condition with PostgreSQL integration tests before migrating individual list/history/report endpoints. Keep generic share/permission/device provisioning/command paths blocked throughout.

#### P.7 Schema-grounded query correction (verified against Liquibase 1.0–1.4)

The implementation design must use the live repository schema, not older generic handoff terminology:
- `trakl_customer_resources` has `id`, `customer_id`, `resource_type`, `device_id`, `group_id`, `status`, `assigned_at`, `retired_at`; it does **not** have a generic `traccar_resource_id` column.
- The registry row `id` is the TRAKL resource ID used by membership grants; `device_id` / `group_id` are the corresponding Traccar IDs.
- The single-device authorization snapshot currently looks up the registry row by its TRAKL `id` and uses `resource_type` to validate resource class.
- Set-based DEVICE filtering must select `device_id` from active registry rows, joined to active customer/membership/entitlement state. Family guardian filtering must join grants by registry `id`, then project the registry `device_id`.
- Group access must use `group_id` and explicit customer root/descendant rules. Do not treat Traccar group permissions as ownership.
- Liquibase 1.2 contains the legacy `trakl_operator_tracking_grants` exact-resource table. It remains transitional and must not be used to reintroduce per-device operator assignment under the approved fleet-wide Section 40 model.
- Liquibase 1.3 adds `operator_admin_enabled`; Liquibase 1.4 adds `vehicle_command_enabled` to memberships and invitations, both constrained to manager role.
- No new table is required for the proposed query condition. Check all existing indexes in the full migration chain and actual query plans before proposing an index.

This correction supersedes the generic `traccar_resource_id` wording in P.3. No schema change is proposed.

#### P.8 Existing index coverage and measured-cost watchlist

Verified against the PostgreSQL index definitions in Liquibase 1.0–1.2:
- `trakl_memberships.traccar_user_id` is unique, so it already has a supporting unique index for active-context lookup by authenticated Traccar user.
- `trakl_customer_resources.device_id` and `group_id` have partial unique indexes for active registrations, preventing the same active Traccar device/group from being registered twice.
- `trakl_customer_resources(customer_id, status)` supports customer resource enumeration; no separate resource-type index is currently defined.
- `trakl_membership_resource_grants(membership_id, resource_id)` has a partial unique index for non-revoked grants, supporting exact guardian-grant lookup.
- `trakl_entitlements(customer_id, status, starts_at, ends_at)` supports active entitlement resolution.
- The legacy operator tracking table has a membership/resource/status/revocation index but remains transitional under Section 40.

No additional index is justified from source inspection alone. After implementing the SQL condition, capture PostgreSQL `EXPLAIN (ANALYZE, BUFFERS)` against representative fleet sizes and inspect:
- active resources by customer/status/type;
- active membership and entitlement predicates;
- exact family guardian grant lookup;
- operator-service coverage check, which currently counts active fleet device registry rows;
- Position/Event device ownership subqueries.

**Cost watch:** `CustomerAuthorizationRepository.findSnapshot` currently calculates active operator-service coverage using a fleet active-device count inside its authorization snapshot. This is a bounded single-resource query today, but a future per-resource loop would repeat that count and is prohibited. The set-based condition should calculate/express operator coverage once per SQL statement where the database planner can reuse it. Add a resource-type composite index only if measured query plans show the existing customer/status index is insufficient.

### Q. Platform identity boundary — verified implementation gap and design checkpoint (2026-12-20)

#### Q.1 What exists now

Code inspection on `trakl-phase1-domain-foundation` confirms:
- `SecurityRequestFilter` authenticates a Traccar user through `LoginService` and creates a `UserPrincipal`. It does not resolve a TRAKL customer context or distinguish a TRAKL platform-staff identity.
- `ApiResourceConfig` registers the authentication filter and scans the standard REST resource package. No TRAKL request-context authorization filter is currently registered.
- `CustomerContextRepository.findActiveContext` resolves exactly one active membership/customer for a Traccar user and fails on ambiguity. The membership table's `traccar_user_id` is unique, so a user cannot simultaneously be represented as a customer member and a separate staff identity through the current membership model.
- The current TRAKL Liquibase chain (1.0–1.4) does **not** create `trakl_support_access_grants` or a platform-staff identity/role table. Those were previously described in the architecture as planned domain concepts, not implemented schema.
- No `SupportAccessService` or `SupportAccessRepository` exists at the inspected domain path.
- Traccar's `administrator` flag is part of the underlying user model and is used by inherited Traccar permission checks. It is not a safe substitute for a TRAKL platform-staff identity.
- Therefore, the separate platform-staff and scoped-support authorization paths are **not implemented**. They must not be implied by the role matrix as existing capabilities.

#### Q.2 Required identity classes

The shared authorization boundary must distinguish these identities explicitly:
1. **Customer member:** authenticated Traccar principal plus exactly one active TRAKL customer membership. Customer access is limited by TRAKL role, resource ownership/grants and entitlements. Traccar administrator/manager flags never elevate this identity.
2. **Platform staff:** authenticated principal with a separately provisioned TRAKL staff authorization, not inferred from the Traccar administrator flag alone. Platform actions require least-privilege staff capability and audit.
3. **Scoped support:** platform staff identity plus an active ticket/reason-bound support grant, supervisor approval, exact customer/resource scope, read-only capability, maximum 60-minute duration and revocation. No impersonation.
4. **Public/identity flow:** narrowly enumerated unauthenticated or authenticated identity operations such as login, recovery, OIDC token/JWKS, unsubscribe and health; these do not confer customer data access.

A user matching none of the authorized classes must be denied protected customer/platform routes. Do not silently classify a missing customer membership as staff.

#### Q.3 Design decision still required before schema/code

Do not create a staff table or support-grant table merely to make the filter compile. First inspect the complete user provisioning and operational bootstrap path, then choose the smallest auditable staff model:
- How a staff identity is initially authorized and recovered if all staff access is lost.
- Which staff capabilities exist (platform administration vs read-only support vs operational provisioning).
- Whether staff status is stored in a dedicated TRAKL table or supplied by a tightly controlled external identity/configuration source.
- How staff grants are revoked and invalidated across API requests, WebSockets and async jobs.
- How supervisor approval and ticket references are validated and audited.
- How ordinary customer Traccar administrator accounts are prevented from entering the staff path.

A dedicated TRAKL staff-capability relation is likely cleaner than overloading `tc_users.administrator`, but its shape and bootstrap/recovery model remain unapproved. The existing `trakl_audit_events` can record meaningful staff lifecycle and access transitions; do not log routine reads or GPS telemetry.

#### Q.4 Safe implementation sequence

1. Preserve the existing Traccar authentication filter; add a separate authorization layer only after identity class is resolved.
2. Implement customer-member classification using the existing active-context repository.
3. Add a platform-staff classifier backed by an explicitly approved staff authority source; never infer it from `administrator=true`.
4. Add scoped-support grants only after the staff model and approval/revocation lifecycle are defined.
5. Apply route policy after identity classification: public identity, customer context, platform admin, scoped support, or deny.
6. Add tests proving:
   - ordinary customer with Traccar administrator flag is still only a customer and cannot call platform routes;
   - user with no customer membership and no staff authorization is denied;
   - revoked/suspended customer cannot use existing session/token for tracking;
   - platform staff does not gain customer tracking access without a customer membership or a valid scoped-support grant;
   - support grant expiry/revocation immediately blocks subsequent requests;
   - customer, platform and support identities cannot cross-tenant enumerate/read/export resources.
7. Only then proceed to the set-based SQL condition and route-by-route migration.

**Status:** identity boundary inspected; missing implementation recorded. No code, schema, production settings or deployment changed. Platform-staff bootstrap and support-grant storage remain explicit design decisions, not assumed capabilities.

#### Q.5 Initial-user bootstrap finding

Further inspection of `UserResource.add` found a material bootstrap edge case:
- `POST /users` is annotated `@PermitAll`.
- The method calls Traccar `checkWrite`, then, when no current user exists and the Traccar user store is empty, it marks the first created user `administrator=true`.
- When the user store is non-empty and public registration is disabled, anonymous creation is rejected.
- This is inherited Traccar first-user bootstrap behavior, not a TRAKL staff-provisioning workflow.

Consequences:
- Do not globally disable or break first-user bootstrap without an explicit replacement/bootstrap plan; that could lock out a fresh installation.
- Do not treat every account with `administrator=true` as TRAKL platform staff. The bootstrap account must be explicitly enrolled/authorized through the future TRAKL staff authority model.
- After bootstrap, customer-facing public registration must remain disabled; customer account creation belongs to TRAKL-controlled onboarding.
- Add tests for empty-store first-user bootstrap, second anonymous registration rejection, ordinary customer attempts to create users, and an administrator-flagged customer attempting platform-only routes.
- Review whether a configured one-time bootstrap secret or out-of-band enrollment is needed for secure first staff enrollment. Do not invent a permanent public bootstrap route.

#### Q.6 Confirmed legacy administrator bypass surface

Repository search and source inspection confirm that Traccar's `administrator` flag is not an isolated server-settings check. It changes inherited authorization behavior:
- `PermissionsService.notAdmin` returns the inverse of `User.administrator`.
- `SimpleObjectResource`, `ExtendedObjectResource` and `DeviceResource` omit ordinary permission-link filtering when the caller is a Traccar administrator.
- `PermissionsResource` has administrator-specific permission-link behavior.
- `ServerResource`, `ProtocolResource`, `StatisticsResource`, `AuditResource` and `AttributeResource` include administrator-gated operations.
- `ServerResource.get` also conditionally exposes storage-space information to an administrator.
- `UserResource.add` treats an administrator differently from ordinary/manager users.

This means a customer account carrying `administrator=true` could bypass inherited Traccar object filtering on routes that have not yet opted into TRAKL policy. The future shared boundary must classify a customer membership before invoking inherited resource logic and must not allow the Traccar administrator flag to select platform policy. For customer-classified requests, either enforce TRAKL authorization independently of the inherited flag or reject the inconsistent customer/admin account until safely corrected. Do not silently downgrade or mutate the account in a request.

**Priority raised:** administrator-flagged customer identities and inherited list/object filtering are a first-wave regression suite, not a later cleanup item. Test both collection and single-object routes, including inherited CRUD, reports and linked resources.



## TRAKL identity classification groundwork — 2026-12-20

**Implementation checkpoint:** added an explicit identity resolver on `trakl-phase1-domain-foundation`.

- `src/main/java/org/traccar/trakl/domain/TraklIdentityResolver.java`
- `src/test/java/org/traccar/trakl/domain/TraklIdentityResolverTest.java`

The resolver combines the authenticated Traccar user ID, the current Traccar user record and the existing `CustomerContextRepository` result. It returns an explicit classification:
- `ANONYMOUS`
- `UNRESOLVED_PRINCIPAL`
- `CUSTOMER`
- `CUSTOMER_ADMIN_FLAGGED`
- `UNASSIGNED_USER`
- `UNASSIGNED_ADMIN`

**Security invariant:** an administrator-flagged user with an active TRAKL membership is classified as a customer with an inconsistent legacy administrator flag, not as platform staff. An administrator with no active TRAKL membership is classified as unassigned, never as staff. The resolver contains no platform-staff or support classification because no approved staff authority source or support-grant implementation exists.

The resolver is deliberately not yet registered as a global Jersey request filter and does not change route behavior. This avoids breaking public identity operations and first-user bootstrap before route policy is ready. It is groundwork for the next explicit route-policy stage, not a claim that the REST API is now protected.

### Verified wiring constraints

- `ApiResourceConfig` registers `SecurityRequestFilter` as the authentication filter and scans standard REST resources.
- `SecurityRequestFilter` authenticates the Traccar user and establishes `UserPrincipal`; it does not resolve TRAKL membership.
- Jersey injection is bridged to the application's Guice injector by `WebInjectionManagerFactory`.
- `CustomerContextRepository` uses the existing TRAKL membership/customer tables and fails on ambiguous active memberships.
- The existing first-user `UserResource.add` bootstrap remains unchanged.
- No new table, index, migration, persisted state, polling or per-position query was added.

### Tests added; verification pending

The new unit tests cover ordinary customer classification, administrator-flagged customer classification, unassigned administrator, unassigned ordinary user, missing Traccar user record and anonymous/non-positive user ID. They use an isolated H2 context schema and a mocked Traccar `Storage`; they do not access production data.

**Status:** source changes committed; CI/build result not yet verified. Do not treat this slice as route enforcement or production-ready authorization. Next: verify the branch build, fix any compile/test failures, then design the route-policy integration and bootstrap exceptions before enabling enforcement.


### Verification update — identity resolver CI passed

The implementation and test commit `d2aba55836d234a5c5897b36fc889179d319e366` completed GitHub Actions **Build Project run #329** successfully:
- Run: https://github.com/nicheTV/TRAKL/actions/runs/50586925864
- Full `./gradlew build --no-daemon --stacktrace`: success.
- Redis lifecycle CI setup and all build/test steps: success.

This verifies compilation and the repository test suite for the resolver slice. It does not prove request-level enforcement because the resolver is not yet registered in a route filter or called by standard Traccar resource routes. The resolver remains groundwork only.

## Platform staff identity authority — implementation checkpoint (2026-12-21)

**Approval:** The dedicated TRAKL platform-staff authority with controlled out-of-band initial enrollment is approved.

**Implemented on `trakl-phase1-domain-foundation`:**
- Liquibase `changelog-trakl-1.6.xml` creates `trakl_platform_staff`, separate from `trakl_memberships`.
- Staff records reference an existing `tc_users.id`; a partial unique index allows at most one active staff row per Traccar user while retaining revoked enrollment rows as history. Re-enrollment creates a new row rather than overwriting the revoked record.
- Staff roles are constrained to `PLATFORM_ADMIN`, `PLATFORM_OPERATIONS`, and `SUPPORT_AGENT`.
- Staff status is `ACTIVE` or `REVOKED`; revoked rows retain history and require `revoked_at`.
- Enrollment source is recorded as `OUT_OF_BAND` for the first controlled enrollment or `PLATFORM_ADMIN` for a future approved staff-admin workflow.
- No staff row is inserted by migration, first-user Traccar bootstrap, public registration, customer invitation or the Traccar administrator flag.
- `TraklIdentityRepository` resolves active customer context and active staff identity in one bounded SQL lookup / database connection per request. It detects a simultaneous active customer and staff identity as `IDENTITY_CONFLICT`, which must fail closed.
- `TraklIdentityResolver` classifies explicitly enrolled staff as `PLATFORM_STAFF` independently of the Traccar administrator flag. A revoked staff row does not confer staff authority.
- Unit coverage includes ordinary customer, admin-flagged customer, explicit staff without Traccar admin flag, revoked staff, simultaneous customer/staff conflict, unassigned admin, unassigned user and anonymous identity.
- PostgreSQL migration test now asserts the staff table and key columns exist.

**Controlled first enrollment runbook (not automated):**
1. Create or verify a dedicated Traccar login for the human platform administrator through the controlled installation/operator process. Do not reuse a customer identity.
2. Verify account ownership out of band and require strong authentication; enable the existing TOTP/MFA capability where supported.
3. Apply the Liquibase migration through the normal deployment process.
4. Insert exactly one `trakl_platform_staff` row for the verified `tc_users.id`, with `staff_role='PLATFORM_ADMIN'`, `status='ACTIVE'`, `enrollment_source='OUT_OF_BAND'`, and no `created_by_user_id` for the initial row. Keep the SQL operation restricted to trusted database operators and record the change in the deployment/change log.
5. Verify the identity resolver recognizes that account as `PLATFORM_STAFF`; verify an administrator-flagged customer and an unassigned Traccar administrator remain non-staff.
6. Do not expose a public bootstrap endpoint or self-enrollment UI. Later staff enrollment/revocation must be implemented as a platform-admin-only audited workflow before using `PLATFORM_ADMIN` as an in-app enrollment source.

**Important limitations / not yet complete:**
- The migration has been committed to the development branch only. It has not been applied to production or any live database.
- No initial staff account has been enrolled.
- Staff role values are identity classifications, not yet a complete capability matrix. `PLATFORM_OPERATIONS` and `SUPPORT_AGENT` must not receive implicit broad access.
- Platform route policy, staff administration/revocation service, supervisor-approved ticket/resource-bound support grants, audit integration and WebSocket/MCP revocation remain outstanding.
- The existing customer-only filter continues to reject staff identities; no platform access has been opened by this slice.
- CI verification for the latest implementation is pending. Do not describe this work as production-ready or as complete platform authorization.

**Efficiency constraint:** identity classification uses one set-based lookup rather than separate customer and staff reads. No per-position query, telemetry duplication, polling loop or additional GPS persistence was introduced.


### Platform staff identity — CI correction checkpoint (2026-12-21)

The first full build for the staff identity implementation, run #369 (`50747291281`), completed with a Checkstyle failure limited to three import-order violations in `TraklIdentityRepository.java`. The build log identified the exact file and rule; no migration, SQL, compilation or test assertion failure was reported in the captured failure details.

Corrected the import grouping in commit `a8f30bc39b84a383e12fdd42c16335f654a4d126` on `trakl-phase1-domain-foundation`. A fresh full CI result is still required before this implementation is considered verified. No production migration, enrollment or deployment has occurred.


### Platform staff identity — build findings and correction (2026-12-21)

The first full build for this implementation, run #369 (`50747291281`), failed for two concrete reasons:
- Three stale `TraklIdentityResolver.Identity` test constructors in `TraklCustomerAccessFilterTest` still supplied two arguments after the record gained the `TraklPlatformStaff` field.
- Three Checkstyle import-order violations in `TraklIdentityRepository.java`.

Corrections are committed on `trakl-phase1-domain-foundation`:
- `a8f30bc39b84a383e12fdd42c16335f654a4d126` — correct repository import grouping.
- `7b12599bce9ef01a20dbe3ce2b960a115af4220e` — update the three customer-filter test fixtures with a null staff identity.

The failing run did not establish a migration or SQL failure; however, the updated code and tests still require a fresh full Gradle CI run. The available GitHub Actions lookup has not yet returned a run for the correction commits, so do not mark the build as passed. No production migration, staff enrollment or deployment has occurred.


### Platform staff identity — test-fixture correction (2026-12-21)

The corrected full build exposed a test-isolation defect rather than an implementation defect:
- Checkstyle passed and the H2 type-inference/database errors were resolved.
- Two identity resolver tests failed because the shared fixture enrolled Traccar user 100 as both an active customer and active platform staff. That made customer-only assertions inconsistent with the fixture; the separate identity-conflict test also relied on the same shared row.
- Corrected in commit `257662204b87f563534dca4d0eb65348a894019f` on `trakl-phase1-domain-foundation`: shared setup now contains only independent customer user 100, explicit staff user 200, and revoked staff user 201. The identity-conflict test inserts its own active staff row for user 100 immediately before resolving the identity.
- This preserves all eight behavioral cases while removing cross-test contamination.

**Verification status:** a fresh full Gradle CI run is required for commit `257662204b87f563534dca4d0eb65348a894019f`. Do not mark the platform identity slice verified until that run passes. No production migration, deployment or staff-account enrollment has occurred.


### Platform staff identity — full build verified (2026-12-21)

The corrected identity resolver and test fixture passed GitHub Actions **Build Project run #376**:
- Run: https://github.com/nicheTV/TRAKL/actions/runs/50750225191
- Commit under test: `257662204b87f563534dca4d0eb65348a894019f`
- Full `./gradlew build --no-daemon --stacktrace`: success.
- Redis lifecycle integration-test setup and all build steps: success.

The test-fixture isolation correction is verified. The platform staff identity schema/resolver implementation now passes the repository's full build and test suite on the development branch. This does **not** mean staff route authorization or operational enrollment is complete: no production migration, staff enrollment, deployment, or broad platform access has occurred. The existing top-level Traccar administrator account remains untouched and is to be explicitly enrolled later after identity verification.

## Platform staff capability boundary — next authorization design (2026-12-21)

This section defines the least-privilege baseline to implement before any platform-staff route is opened. The staff identity resolver is verified, but identity classification alone grants no route capability.

### Staff role matrix

| Capability area | PLATFORM_ADMIN | PLATFORM_OPERATIONS | SUPPORT_AGENT |
|---|---|---|---|
| Platform configuration and global policy | Allow; sensitive changes audited | Deny | Deny |
| Staff enrollment, role changes and revocation | Allow only through controlled audited workflow | Deny | Deny |
| Customer creation, suspension, provisioning and entitlement administration | Allow; audited | Deny | Deny |
| Cross-customer account overview | Allow for platform administration; access audited where sensitive | Deny | Deny |
| Customer tracking positions, routes, reports and personal data | Platform administrator may inspect customer tracking data through explicitly guarded routes; sensitive reads are audited. Vehicle commands remain denied | Deny | Deny by default |
| Infrastructure health, service status and non-customer diagnostics | Allow | Allow, read-only by default | Deny unless needed for an approved support case |
| Device connectivity/technical diagnostics | Allow | Allow only operational metadata needed to diagnose platform/device service; no location/history or customer content | Only within active support grant and named resource |
| Customer configuration or resource mutation | Allow only through TRAKL-controlled audited workflows | Deny | Deny |
| Customer impersonation or credential/session takeover | Deny | Deny | Deny |
| Vehicle commands, including engine stop/resume | No ordinary staff bypass; deny unless a separate, explicit, safety-approved workflow is later designed | Deny | Deny |
| Support grant creation/approval | Supervisor/platform-admin controlled; no self-approval | Deny | Cannot grant or approve own access |
| Audit/security records | Full platform security audit access | Operational audit subset only | Only records directly relevant to the active scoped case |

### Enforcement rules

1. **Default deny:** an authenticated PLATFORM_STAFF identity is not sufficient by itself. Each platform route must declare the exact capability it requires; unannotated routes remain inaccessible to staff.
2. **No Traccar-admin shortcut:** administrator=true is not a TRAKL capability. It cannot satisfy a platform-staff policy check or bypass customer/staff identity conflict detection.
3. **No implicit customer membership:** staff identity must not be converted into a customer context. A principal with both active customer membership and active staff enrollment remains IDENTITY_CONFLICT and is denied.
4. **Support is grant-based:** a support agent receives no customer data access until a separate grant is active and validated for the named customer/resource, ticket/reason, permitted read-only actions, approver, start/expiry and revocation state. Initial maximum duration remains 60 minutes; extensions require fresh approval. Support grants do not allow commands, customer administration, privilege changes, impersonation or broader resource discovery.
5. **Operations is not support:** PLATFORM_OPERATIONS may inspect platform health and narrowly defined technical metadata, but cannot browse customer positions/history, change customer subscriptions/roles/resources, or issue commands.
6. **Platform administration is auditable:** high-impact staff actions require actor, target, action, reason, outcome and correlation context in the TRAKL audit trail. Read access to sensitive customer data must also be auditable.
7. **Long-lived access is revocable:** REST checks current authority per request; WebSocket subscriptions and MCP calls must revalidate staff identity/capability and close or deny on revocation. Cache invalidation cannot be the only enforcement layer.
8. **No production enablement:** this matrix is a development authorization design. It does not enroll the existing administrator, apply migrations, deploy, or enable any live staff route.

### Implementation sequence

- Add a central staff capability enum/policy service with explicit role-to-capability decisions and unit tests; no route gets access merely by adding a staff annotation.
- Add a platform route annotation/filter that resolves identity once per request and requires the declared capability.
- Add scoped support-grant schema/service and approval/audit lifecycle only after its data model and query paths are reviewed.
- Integrate revocation with REST, WebSocket and MCP; test stale subscriptions and reconnect behavior.
- Add route-by-route tests for staff/customer separation, default-deny behavior, role boundaries and revocation before exposing any platform endpoint.

**Data minimization:** do not duplicate positions, create per-position staff authorization queries, or add polling. Resolve staff authority once per request and enforce customer/resource scope with bounded set-based queries.


### Platform staff capability policy — first implementation slice (2026-12-21)

**Implemented on the development branch:**
- Added TraklPlatformCapability with explicit capabilities for platform configuration, staff identity management, customer account administration/overview, infrastructure diagnostics, device technical metadata, audit visibility and scoped support reads.
- Added TraklPlatformAuthorizationService as the single role-to-capability decision point.
- Added unit tests for the three staff roles, null identity/capability denial, and the intended separation between platform administration, operations and support.
- PLATFORM_ADMIN receives explicit platform administration and customer tracking-read capabilities for oversight, with sensitive reads audited; vehicle commands remain denied.
- PLATFORM_OPERATIONS is limited to infrastructure diagnostics, device technical metadata and operational audit visibility.
- SUPPORT_AGENT is eligible only for SUPPORT_SCOPED_READ; this is not sufficient by itself to read customer data. A separately validated, active, ticket/reason/resource-bound support grant is still mandatory and has not yet been implemented.
- No customer route or platform route was annotated or opened by this slice. No staff account was enrolled.

**Important boundary:** the service is a pure policy decision point. It does not resolve identity, validate support grants, write audit records, or provide endpoint enforcement. Every future route must be explicitly guarded and must call the appropriate policy plus any resource/grant checks. The staff record represents an active identity because TraklIdentityRepository returns active rows only; revoked staff resolve as non-staff before this service is reached.

**Next:** add an explicit platform route annotation/filter that resolves identity once, rejects customer/staff conflicts and unassigned administrators, checks the declared capability, and leaves unannotated routes inaccessible. Then build scoped support grants and revocation enforcement. Full Gradle CI verification is pending for this capability-policy slice.


**Owner-alignment clarification:** PLATFORM_ADMIN is the owner's top-level platform authority and may oversee customer accounts and inspect customer tracking data through explicitly guarded, audited routes. This is not a Traccar administrator-flag bypass and does not authorize vehicle commands. PLATFORM_OPERATIONS and SUPPORT_AGENT do not inherit this cross-customer visibility.


## Platform capability route guard — first enforcement slice (2026-12-21)

Implemented on `trakl-phase1-domain-foundation`:
- Added opt-in `@TraklPlatformAccess(TraklPlatformCapability)` route annotation and registered `TraklPlatformAccessFilter` in `ApiResourceConfig`.
- Filter requires an authenticated `UserPrincipal`, resolves the explicit TRAKL identity (never trusts the Traccar administrator flag as staff authority), requires `PLATFORM_STAFF`, and checks the requested capability through `TraklPlatformAuthorizationService`.
- Customer/staff conflicts, customers, admin-flagged customers, and unassigned administrators fail closed. Identity resolution failure returns 503; missing authentication returns 401; authorization denial returns 403.
- On success, the active `TraklPlatformStaff` identity is attached to the request so the protected resource can consume the verified identity without another lookup.
- Added focused filter tests for platform-admin success, operations-role denial for customer tracking, support-agent denial absent scoped-grant enforcement, identity conflict denial, missing principal, and OPTIONS handling.
- Registered the filter without annotating/opening any existing route. No existing endpoint gains staff access in this slice.

Important boundary: `SUPPORT_SCOPED_READ` is only a capability policy placeholder. This filter does not yet evaluate a ticket-bound, resource-scoped, time-limited support grant. No support-agent data route may be annotated until that grant check exists. Likewise, `CUSTOMER_TRACKING_READ` is not yet attached to a tracking endpoint; future tracking routes must add SQL-level customer/device scope and audit sensitive reads rather than relying on this identity gate alone.

Validation: CI run #403 exposed two follow-up defects: the test fixture still referenced the unsupported UriInfo.getMatchedResourceMethod() API, and Checkstyle found an extra blank line. Both were corrected in commits 42522a509914a563cf4993a3cbe4f2dfd5ebe516 and af53a9dc7fbe9d8f59ab341cff1e59422929d821. Full Gradle CI run #405 passed against the final code commit af53a9dc7fbe9d8f59ab341cff1e59422929d821. The corrected implementation uses Jersey DynamicFeature to detect the route annotation at resource registration and register a filter instance carrying that route's exact capability; it does not depend on unsupported request-time route reflection. The filter remains opt-in: no existing route has been annotated or opened. No production migration, deployment, staff enrollment, or route exposure has occurred.


## Platform-admin tracking oversight — repository review checkpoint (2026-12-21)

The platform route guard has passed full CI (run #406, commit f855c476b0a620bcdd94627dc2464df16b8503d0). The next feature remains opt-in and is not exposed yet.

### Findings from the existing Traccar API and TRAKL schema

- The inherited `PositionResource` is not a suitable platform-admin entry point. Its read methods authorize through Traccar `Device` permissions and its history path delegates to `PositionUtil`; those checks do not establish TRAKL customer ownership or platform staff capability.
- The inherited `AuditResource` is Traccar's user/action audit API, not the TRAKL business/security audit trail. It must not be treated as the audit implementation for platform customer-data reads.
- `trakl_audit_events` already exists with actor, customer, event type, target, reason, correlation ID, details and timestamp fields. No TRAKL `AuditService` or `AuditRepository` exists in the current branch tree. Reuse this table through a small repository/service; do not add another audit table.
- `trakl_customer_resources` is the authoritative active assignment mapping. A device is eligible only when its registry row is `resource_type='DEVICE'`, `status='ACTIVE'`, and its customer is active. The registry row's `id` is the TRAKL resource ID; `device_id` is the Traccar device ID.
- The platform identity filter verifies staff identity and capability, but it does not scope customer/device data and does not audit reads. A tracking endpoint must enforce all three independently.

### Locked implementation constraints

1. Add a dedicated, read-only platform oversight route; do not annotate or broaden inherited `/positions`, `/devices`, reports, exports, or WebSocket routes.
2. Resolve a requested customer and its active device assignments in one bounded SQL query, then join the existing `tc_positions` data by the assigned Traccar device IDs. Do not copy GPS positions into TRAKL tables.
3. Enforce active customer, active resource, and active staff/capability conditions in the data query itself; do not rely only on a preflight authorization check followed by a separately scoped read.
4. Require a bounded time interval for history, cap page size server-side, and return only the fields needed for oversight. No unbounded cross-customer history or arbitrary client-supplied device IDs.
5. Write one meaningful audit event per oversight request (including actor, customer, requested scope, reason and correlation context) using the existing `trakl_audit_events` table. Fail closed if the audit write cannot be committed; do not stream sensitive rows before the audit succeeds.
6. Do not add indexes until query plans and realistic data volume demonstrate a need. Do not add schema or deployment changes for this feature without separate approval.

### Current status

Repository review and constraints are complete. The dedicated oversight repository/service, transactional audit write, route, and tests are **not implemented yet**. No customer positions are exposed; no production changes have occurred.


## Platform-admin tracking oversight — first implementation slice (2026-12-21)

Implemented on `trakl-phase1-domain-foundation`; CI verification is pending.

### Added
- `PlatformTrackingResource`: opt-in read-only route at `GET /platform/customers/{customerId}/devices/{deviceId}/positions`, protected by `@TraklPlatformAccess(CUSTOMER_TRACKING_READ)`.
- `PlatformTrackingRepository`: reads the existing `tc_positions` table and joins through active `trakl_customer_resources` and active `trakl_customers`. Client-supplied device IDs are accepted only in the exact customer path and must match the active TRAKL registry assignment.
- `PlatformTrackingPosition`: minimal response record containing position ID, fix time, validity, coordinates, speed, course and accuracy. No raw device identifier, arbitrary attributes, network payload or commands are returned.
- One audit row in existing `trakl_audit_events` per successful read request, recording actor, customer, device target, required reason and requested time/pagination scope. Audit insert and position read share one database transaction; audit failure, staff revocation, inactive customer or inactive assignment fails closed and returns no position data. The transaction locks the active PLATFORM_ADMIN staff row for its duration, serializing the read against a concurrent staff revocation.
- Repository tests cover correct customer/device scoping, successful audit recording, revoked staff, retired assignment and inactive customer.
- Access reason is supplied through `X-TRAKL-Access-Reason`, not a URL query parameter, to avoid putting the reason into URL logs.

### Limits and boundaries
- Required time range, maximum seven days; default page size 200, maximum 500; offset capped at 5,000.
- The endpoint does not expose inherited Traccar `/positions`, reports, exports, device APIs, WebSocket or MCP.
- No positions are copied into TRAKL tables; no new schema, index, polling or per-position authorization lookup was added.
- This remains a development-only implementation. No production migration, deployment, staff enrollment or customer data exposure has occurred.

### Verification still required
- Full Gradle CI must pass.
- Review endpoint behavior and transaction semantics against PostgreSQL as well as H2 tests.
- Confirm API-level 401/403/400/404 behavior and route discovery through Jersey; current tests cover repository behavior, not a live HTTP integration path.
- Review operational query plans against realistic position volume before considering any index.


## Platform-admin tracking oversight — CI verification checkpoint (2026-12-21)

The first platform-admin tracking oversight implementation passed GitHub Actions **Build Project run #415**:
- Run: https://github.com/nicheTV/TRAKL/actions/runs/50757758346
- Commit under test: `07924db07ce2fb6debdfeff0bf239e088febc10a`
- Full `./gradlew build --no-daemon --stacktrace`: success.
- Redis lifecycle integration-test setup and all build steps: success.

This verifies compilation, Checkstyle, and the repository's full automated test suite for the tracking oversight implementation, including its H2 repository tests and staff-revocation transaction lock.

**Remaining validation:** no live PostgreSQL integration test or HTTP/Jersey end-to-end route test has yet been run. The endpoint remains development-only and opt-in. The query plan has not been benchmarked against realistic production position volume; do not add indexes without evidence. No production migration, deployment, staff enrollment, or customer data exposure has occurred.

The revocation lock protects a single audited tracking-read transaction: a concurrent staff-row revocation must wait for that transaction to finish, or the read observes the revoked state first. This does not replace the broader outstanding REST/WebSocket/MCP revocation and subscription invalidation work.

**Next:** add route-level/API integration coverage and PostgreSQL-compatible verification for the new endpoint before considering broader platform oversight access. Keep the existing administrator account untouched until the separately documented, controlled first-staff enrollment procedure is approved and executed.


## Platform tracking route registration and HTTP error handling — CI checkpoint (2026-12-22)

The platform tracking endpoint received a narrow HTTP error-mapping correction and route-registration coverage.

- `PlatformTrackingResource` now translates repository authorization denial into HTTP 403 and repository availability failure into HTTP 503. The global `ResourceErrorHandler` was deliberately left unchanged so unrelated endpoints retain existing behavior.
- Added `TraklPlatformAccessDynamicFeatureTest` to verify Jersey route registration reads method-level capability annotations (overriding class-level annotations) and otherwise applies the class-level capability. The test captures the registered filter and exercises the capability check.
- GitHub Actions **Build Project run #425** passed:
  - Run: https://github.com/nicheTV/TRAKL/actions/runs/50952357136
  - Commit: `d192fa59439e42bc468034279bfecf7495e0ceb2`
  - Full Gradle build: success, including Checkstyle, test compilation and automated tests.

This verifies the tested DynamicFeature registration behavior and the repository build at that commit. It does **not** establish live HTTP/Jersey end-to-end behavior, PostgreSQL transaction compatibility, or production query-plan performance. Those remain explicit validation items. The tracking endpoint remains development-only; no production migration, deployment, administrator enrollment, or customer data exposure has occurred.

**Next:** continue with the remaining route/API integration and PostgreSQL-compatible verification. Keep platform oversight opt-in and do not broaden inherited Traccar APIs.


## Platform capability filter registration — duplicate-registration correction (2026-12-22)

- Removed `@Provider` and the class-level `@TraklPlatformAccess` annotation from `TraklPlatformAccessFilter`.
- `TraklPlatformAccessDynamicFeature` is now the sole registration mechanism. It binds a filter instance to the exact capability declared on each protected resource method or class.
- Added a regression test asserting that the filter is not independently discoverable as a provider and does not carry a second class-level capability annotation. Existing DynamicFeature tests cover method-level override and class-level fallback.
- Full Gradle build passed in GitHub Actions run #428, head commit `4424b9f400f3a38891a15e548a84b8105416bffb`.
- Verification boundary: this confirms annotation/registration logic through unit tests and mocked Jersey feature registration. It is not a live HTTP/Jersey end-to-end test. Repository transaction tests remain H2-based; PostgreSQL behavior and production query performance have not been verified.
- No production migration, deployment, administrator enrollment, or customer data exposure occurred.


## Platform tracking Jersey runtime authorization integration — CI checkpoint (2026-12-22)

The tracking endpoint now has an in-process HTTP/Jersey runtime test, not only isolated filter and route-registration tests.

- Added `TraklPlatformAccessRuntimeTest`, which starts embedded Jetty with a real Jersey `ResourceConfig`, registers `PlatformTrackingResource` and `TraklPlatformAccessDynamicFeature`, and sends HTTP requests through the running endpoint.
- The test principal filter supplies authenticated test principals; the Guice injector supplies controlled test doubles for identity resolution and the tracking repository.
- A `PLATFORM_OPERATIONS` request is expected to receive HTTP 403, and the repository must not be called for that request.
- A `PLATFORM_ADMIN` request is expected to receive HTTP 200 and invoke the repository with the exact customer/device scope, bounded dates, pagination defaults and required access reason.
- Test invocation history is cleared before each test so one test cannot contaminate another test's repository-call assertion.
- GitHub Actions **Build Project run #433** passed:
  - Run: https://github.com/nicheTV/TRAKL/actions/runs/50955108945
  - Head commit: `3d3c1cc475f1e5b8ae9b510ee59ae4864ac7d52f`
  - Full `./gradlew build --no-daemon --stacktrace`: success.
  - Redis integration-test setup and all build steps: success.

**What this verifies:** actual embedded Jetty/Jersey route dispatch, DynamicFeature filter registration, HTTP status behavior, dependency injection path, and role-based gate before repository access.

**What it does not verify:** real production authentication/session integration, live identity database resolution, PostgreSQL transaction semantics, real position-data reads, or query performance at production volume. Identity resolver and tracking repository are mocked in this runtime test; H2 repository tests remain separate. Those limitations must be addressed before production release.

The route remains a narrowly scoped, read-only development endpoint. No production migration, deployment, administrator enrollment, or customer data exposure has occurred. The existing top-level administrator account remains untouched.

**Next:** add PostgreSQL-compatible integration verification for the audited tracking repository transaction and review query behavior without adding speculative indexes. Keep inherited Traccar position/report APIs and all other platform routes closed to staff unless separately scoped, guarded and tested.



## Platform tracking PostgreSQL transaction integration — CI checkpoint (2026-12-22)

Added `PlatformTrackingPostgresIntegrationTest` on the development branch. The existing GitHub Actions workflow provisions a PostgreSQL 16 service and supplies dedicated test-only connection variables; the test uses an isolated, randomly named schema and drops it after each test.

Coverage:
- Successful tracking read returns only the requested active customer/device's position and commits one audit event.
- A retired assignment is rejected and leaves no audit event.
- Revoked staff is rejected and leaves no audit event.
- Exercises the production repository's PostgreSQL transaction, `SELECT ... FOR UPDATE`, parameter binding and audit/position query path against PostgreSQL rather than H2.

GitHub Actions **Build Project run #435** passed:
- Run: https://github.com/nicheTV/TRAKL/actions/runs/50956938169
- Commit: `cc0c509e4b0c52984d1c67bef2f4bad2f6a4390d`
- Full `./gradlew build --no-daemon --stacktrace`: success.
- PostgreSQL 16 service initialization, Redis setup, build and cleanup steps: success.

The workflow sets `TRAKL_TEST_POSTGRES_URL`, `TRAKL_TEST_POSTGRES_USER` and `TRAKL_TEST_POSTGRES_PASSWORD`, so the integration test's environment assumptions are satisfied in this run. The test schema is isolated from the default database schema and is removed after each test.

**Remaining limitations:** this test creates a minimal PostgreSQL schema matching the repository's queried columns; it does not apply the full Liquibase migration chain or test against a copy of production data. No realistic-volume query-plan benchmark has been performed. Production Neon compatibility is not directly tested. The embedded Jetty/Jersey test still uses mocked identity/repository dependencies.

No Neon or production database was accessed. No production migration, deployment, administrator enrollment, or customer data exposure occurred. The existing top-level administrator account remains untouched.

**Next:** review query-plan behavior with representative synthetic position volume using the PostgreSQL test environment; do not add indexes unless measured plans show a material need. Continue to keep platform oversight routes narrowly scoped and development-only.


## Platform tracking history query-plan verification — CI checkpoint (2026-12-22)

- GitHub Actions run #438: https://github.com/nicheTV/TRAKL/actions/runs/50957605659
- Verified head commit: `1df44c2ba9aa803c45a81be4c7b7065d54064f7e`
- The PostgreSQL 16 integration test created 200,000 synthetic position rows and ran `EXPLAIN (ANALYZE, BUFFERS, FORMAT TEXT)` against the selective platform tracking-history query.
- The planner selected Traccar's existing `position_deviceid_fixtime` composite index on `tc_positions(deviceid, fixtime)`. The current ordinary PostgreSQL schema therefore has a suitable index for the query shape tested; no duplicate production index is justified by this evidence.
- Scope limits: synthetic data distribution and scale, not production workload; PostgreSQL 16 CI, not Neon; ordinary PostgreSQL path, not TimescaleDB hypertable path; not a guarantee that every customer/date-range/data distribution will produce the same plan. No production index, migration, or deployment was performed.
- Next performance validation should use representative production-like cardinality and distribution, and separately inspect the TimescaleDB path if that deployment mode is retained. Continue to avoid new indexes unless measured plans demonstrate a real need.


## TimescaleDB position-index path — source review (2026-12-22)

- Reviewed `schema/changelog-6.8.0.xml`: when the TimescaleDB extension is available, the migration drops the ordinary `position_deviceid_fixtime` index and converts `tc_positions` to a hypertable partitioned by `fixtime` with `deviceid` as the hash/space partitioning column (8 partitions).
- The migration does not explicitly recreate a named device/time index. It relies on `create_hypertable` default index creation. Current Timescale documentation describes default indexes on time and partitioning columns: https://docs.timescale.com/api/latest/hypertable/create_hypertable/ and https://docs.timescale.com/use-timescale/latest/hypertables/
- This source review is not proof of the exact index definition or query plan produced by the TimescaleDB version used in any deployment. The existing PostgreSQL 16 query-plan test does not load TimescaleDB and does not cover this migration path.
- No migration or index change was made. Before relying on the Timescale path for platform tracking, verify the installed extension version, inspect the actual indexes after the migration, and run `EXPLAIN (ANALYZE, BUFFERS)` against representative device/time queries. Keep this as an explicit verification item rather than assuming ordinary PostgreSQL test results transfer to TimescaleDB.


## TimescaleDB hypertable index/query-plan integration — CI checkpoint (2026-12-22)

- GitHub Actions **Build Project run #444** passed: https://github.com/nicheTV/TRAKL/actions/runs/50965309915
- Verified workflow head: `8be0c622a4d7dca8b96e510de1278e63ddbcd308` (test change: include `_timescaledb_functions` in the isolated test connection search path).
- The preceding run #443 failed before hypertable creation because the custom-schema test connection search path omitted the schema where this TimescaleDB image exposes `create_hypertable`. This was a test-harness namespace issue, not evidence of a failed index plan.
- Run #444 used the dedicated TimescaleDB service (`timescale/timescaledb:latest-pg16`), supplied the Timescale test URL/user/password, and completed the full Gradle build successfully. The test converts a synthetic `tc_positions` table using the same `create_hypertable` call shape as Liquibase, inspects the generated device/time index, then runs the selective device/time history query with `EXPLAIN (ANALYZE, BUFFERS)` and asserts index use.
- The test's isolated search path now includes the custom test schema, `public`, and `_timescaledb_functions`, allowing the extension function to resolve without changing the production Liquibase migration.
- This is CI evidence against the moving `latest-pg16` TimescaleDB image, not a pinned extension version or a production/Neon test. The synthetic row volume and distribution are not a production workload benchmark. It does not apply the complete Liquibase chain to a production-like Traccar database or verify a managed Timescale service.
- No production migration, schema/index change, deployment, or staff enrollment occurred. No extra production index was added.

**Conclusion:** the test environment's TimescaleDB hypertable conversion creates a usable device/time index and the tested selective history query uses it. Keep the extension version and full migration-chain compatibility as release checks if TimescaleDB is selected for deployment; do not generalize this synthetic CI plan to all workloads.


## WebSocket and MCP platform-identity boundary — investigation checkpoint (2026-12-21)

### Confirmed source behavior
- `AsyncSocketServlet` authenticates the WebSocket using the Traccar `LoginService` and constructs `AsyncSocket` with the Traccar user ID, token expiry, and token ID. It does not resolve a TRAKL identity or inspect the authenticated user's administrator flag before accepting the socket.
- `AsyncSocket` sends latest positions on open, registers a user listener, and closes on Traccar user disablement, token revocation, or token/user expiry. It has no TRAKL membership/staff revalidation of its own.
- `ConnectionManager` builds live device subscriptions from Traccar `Condition.Permission`. It has a TRAKL-specific fleet-operator overlay and refreshes operator device access on keepalive, permission changes, and rapid reconnect. That overlay is not a complete customer/staff identity boundary.
- The periodic `ConnectionManager.sendKeepalive` path batch-refreshes fleet-operator membership only. Ordinary customer membership revocation and newly enrolled/revoked platform-staff identity are not independently revalidated there.
- Traccar administrator permissions can produce a broad device set through the inherited permission query. The WebSocket path currently has no TRAKL role-specific block or audited tracking-read path for platform staff. Platform-admin tracking oversight is implemented separately as an audited REST endpoint; the WebSocket must not become an unaudited alternative.
- `McpAuthFilter` validates the bearer token and stores the Traccar user ID. `McpApiInvoker` forwards the Authorization header into a Jersey `ApplicationHandler` created from `ApiResourceConfig.create()`. Consequently, registered Jersey authentication and TRAKL route filters apply to MCP-invoked REST operations; MCP is not a separate route-level authorization bypass in this path.
- MCP tools are exposed only for OpenAPI operations marked `x-mcp`. The current platform tracking endpoint is not assumed to be MCP-exposed unless its OpenAPI operation is explicitly marked.

### Security conclusion
The WebSocket channel remains an authorization gap for TRAKL identity lifecycle changes. It is not enough to validate only at socket creation or only for fleet operators. A connected user whose TRAKL membership is revoked, whose customer becomes inactive, or whose identity becomes platform staff/conflicted must not retain an inherited Traccar device subscription. Platform staff tracking oversight must continue through the separately scoped and audited platform tracking route, not the generic WebSocket stream.

### Next implementation sequence
1. Add a fail-closed TRAKL identity check at WebSocket handshake. Only a single valid active customer identity may use the customer tracking socket; platform staff, Traccar-admin-flagged customer identities, ambiguous identities, unassigned users, and identity-resolution failures must be rejected.
2. Add bounded, batched revalidation for all connected WebSocket users on the existing keepalive cycle. Do not perform one identity query per position/event or add a new polling loop.
3. On loss of valid customer identity, remove that user's device subscriptions immediately and close the associated socket(s); on lookup failure, fail closed for affected connected users.
4. Preserve the existing fleet-operator entitlement/device-capacity overlay and its regression tests.
5. Add tests for handshake denial, ordinary customer revocation, platform-staff enrollment/revocation, identity conflict, refresh failure, reconnect, and no data delivery after revocation.
6. Confirm MCP route-guard inheritance with runtime tests for both allowed and denied principals, without duplicating the authorization policy in MCP.

### Scope and release status
This is an evidence-backed source audit only. No WebSocket behavior, MCP behavior, schema, production configuration, deployment, or staff enrollment was changed in this checkpoint. The existing top-level Traccar administrator account remains untouched.

## WebSocket customer-identity handshake guard — CI checkpoint (2026-12-21)

- Added a handshake-time TRAKL identity resolution check in `AsyncSocketServlet`, after Traccar authentication and before a WebSocket is created.
- Only an identity classified exactly as `CUSTOMER` with a non-null customer context is allowed to open the generic customer tracking socket.
- Platform staff, administrator-flagged customers, unassigned users, identity conflicts, and identity-resolution failures are denied. Platform staff must use explicitly scoped/audited platform endpoints instead of the generic tracking socket.
- Added `TraklWebSocketIdentityPolicy` and focused policy tests.
- Code commit: `eb3a98f1f8a2215b1779997bd32e76da607b70fb`.
- GitHub Actions run #450 (`50966985525`) passed. The full `./gradlew build --no-daemon --stacktrace` step and all job steps completed successfully.
- This is handshake protection only. It does not yet revoke already-open sockets when a customer's membership is suspended/revoked or identity changes. The next implementation must add set-based identity revalidation to the existing WebSocket keepalive cycle, remove all affected device subscriptions, and close every socket for the affected user. No new polling loop should be introduced.
- No production deployment, migration, staff enrollment, or account change occurred.


## Connected WebSocket identity revalidation — CI checkpoint (2026-12-22)

Implemented connected-session identity revalidation on the existing `ConnectionManager.sendKeepalive()` cycle. No new polling job, table, or index was introduced.

- `TraklIdentityRepository.findActiveCustomerUserIds(...)` performs one bounded, set-based SQL lookup for the connected Traccar user IDs. It returns only unambiguous active customer identities; inactive customers, revoked/missing identities, platform staff, and customer/staff conflicts are excluded. The batch is capped at 5,000 user IDs and fails closed above that bound.
- `TraklIdentityResolver` exposes the batch operation to the connection manager.
- `ConnectionManager` revalidates connected users before its existing fleet-operator entitlement refresh. Invalid identities have their device subscriptions removed and every associated listener is instructed to close. If identity lookup fails, all affected connected customer sockets are revoked and the operator refresh is skipped. The operator refresh is also skipped when the active-user set is empty.
- `AsyncSocket` handles the revocation callback through its existing session invalidation/close path.
- Regression tests cover multiple sockets for a revoked identity, continued delivery to a still-valid customer, no position delivery after revocation, fail-closed lookup failure, and batch resolver behavior for active, unknown, revoked-staff, staff-only, and conflicting identities.
- Initial CI run #463 exposed one test-only issue: after revoking every socket on lookup failure, the manager still called the operator-access service with an empty list. The correction skips that call when there are no active users.
- Corrected code commit: `c29f65868104fc4d1bdd5471cbbbb0792b5ad7b6`.
- GitHub Actions **Build Project run #464** passed: https://github.com/nicheTV/TRAKL/actions/runs/50969788673 . The run completed successfully at the corrected commit; the full `./gradlew build --no-daemon --stacktrace` step, Redis lifecycle integration-test setup, and all job steps succeeded.

**Revocation timing:** already-connected sockets are revalidated on the next existing keepalive cycle. This is not instantaneous push-based revocation. No new polling loop was added. The batch cap is a deliberate fail-closed bound; a larger connected-user population would require a separately measured design decision.

**Verification boundary:** automated CI tests and full build passed. This does not constitute a live production WebSocket/Neon test or production deployment. No production migration, deployment, staff enrollment, or customer data access was performed. The existing top-level administrator account remains untouched.

**Next:** continue with MCP runtime authorization coverage and remaining inherited REST route enforcement. Keep generic WebSocket access limited to active customer identities; platform tracking oversight remains through the separate audited REST path.


## MCP platform tracking route exposure — corrected verification scope (2026-12-22)

- The platform tracking oversight route `GET /platform/customers/{customerId}/devices/{deviceId}/positions` is not marked `x-mcp: true` in the root `openapi.yaml`; it is therefore not included in `McpToolRegistry` and is not callable by an ordinary MCP client through the published tool surface.
- The previous direct `McpApiInvoker` test attempted to invoke an arbitrary route that is not an MCP tool. It failed before demonstrating an authorization result and has been removed; it must not be reported as proof of an MCP authorization bypass or proof that the route's guard works over MCP.
- Replaced it with a focused registry test asserting the platform tracking route is absent from the published MCP tool list. This verifies exposure exclusion, not general MCP authorization inheritance.
- `McpApiInvoker` still constructs its internal Jersey application from `ApiResourceConfig.create()`, which registers the standard authentication filter and TRAKL customer/platform route enforcement components. This is source-level wiring evidence only; it does not close inherited Traccar API authorization gaps for other `x-mcp: true` routes.
- MCP tools that are exposed remain subject to the same REST route authorization actually present on their underlying resource. Any unguarded inherited REST route remains an MCP risk if exposed as a tool. The broader route-by-route authorization audit and shared customer boundary work remain required.
- Test replacement and cleanup are committed on `trakl-phase1-domain-foundation`. GitHub Actions run #476 (`50980272743`) completed successfully at head `9b18d6de09fbae3bf54d68f63b7fcc7e171256ec`; the full Gradle build passed. This confirms the registry exclusion test and build checks, not authorization of every other MCP-exposed route. No production changes.


## MCP published-tool authorization inventory — initial review (2026-12-22)

- Parsed the development-branch `openapi.yaml` using the same `x-mcp: true` selection rule implemented by `McpToolRegistry`. It currently publishes 22 operations:
  - Commands: `GET /commands`, `POST /commands/send`, `GET /commands/types`
  - Orders: `GET /orders`
  - Devices: `GET /devices`
  - Groups: `GET /groups`
  - Positions: `GET /positions`
  - Server: `GET /server`
  - Users: `GET /users`
  - Notifications: `GET /notifications`
  - Points of interest: `GET /points`
  - Geofences: `GET /geofences`
  - Reports: `GET /reports/combined`, `GET /reports/events`, `GET /reports/geofences`, `GET /reports/summary`, `GET /reports/trips`, `GET /reports/stops`
  - Calendars: `GET /calendars`
  - Computed attributes: `GET /attributes/computed`
  - Drivers: `GET /drivers`
  - Maintenance: `GET /maintenance`
- The platform tracking oversight route is not among those 22 tools.
- `McpServerHolder` creates tools from the registry and forwards the authenticated Authorization header to `McpApiInvoker`; the invoker builds its internal Jersey application with `ApiResourceConfig.create()`. Therefore the underlying REST resource and registered Jersey filters are the effective authorization boundary for each published tool.
- Initial resource inspection found no `@TraklCustomerAccess` or `@TraklPlatformAccess` annotations on the inspected inherited Traccar resource classes for commands, devices, positions, reports, users, and groups. Traccar's existing permission checks and the TRAKL operator overlay are not a complete replacement for the planned customer/role authorization boundary. Full method-by-method review of all 22 tools remains open; do not treat this inventory as a complete bypass finding.
- Command safety nuance: `CommandResource.send` invokes the injected `CommandDispatchPolicy` for each target device, including each device selected by group dispatch. The bound `TraklCommandDispatchPolicy` fails closed for devices represented in `trakl_customer_resources`, including retired registry devices, preventing the inherited Traccar command path from dispatching to TRAKL-managed devices. This is a containment guard, not the finished TRAKL command authorization workflow; the approved engine-stop/restore policy and role/delegation integration remain outstanding. Ordinary non-TRAKL Traccar devices retain the inherited command flow.
- No MCP tool list changes or endpoint authorization changes were made in this review. No production changes.
- Next: complete a method-by-method audit of all 22 published operations, identify data/action leakage and cross-tenant risks, then close each confirmed gap at the shared REST authorization layer before considering any additional MCP exposure. Keep the existing TRAKL-device command dispatch block until the dedicated command policy is fully implemented and tested.


## MCP report-tool authorization findings — first method trace (2026-12-22)

- Traced all six report operations published through MCP: combined, events, geofences, summary, trips, and stops.
- `ReportResource` applies the Traccar `disableReports` user restriction and logs report activity, then delegates to report providers. The providers select devices through `DeviceUtil.getAccessibleDevices`.
- `DeviceUtil.getAccessibleDevices` scopes devices/groups through Traccar `Condition.Permission(User, userId, Device/Group)`; it does not itself join `trakl_customer_resources` or evaluate TRAKL membership, entitlement, family guardian, fleet operator, or platform-staff capability.
- This confirms that report access currently depends on the Traccar permission graph plus existing storage-level overlays. It does not establish a complete TRAKL customer/role boundary. The shared customer SQL authorization boundary must be applied to report device selection before these tools can be considered TRAKL-safe.
- The report providers use this helper across the six MCP report operations, so a shared, bounded fix is preferable to duplicating role checks in each provider. Preserve existing Traccar permission checks and the operator overlay until replacement tests prove equivalent or stronger behavior.
- No route behavior changed; this is a source trace only. Production remains untouched.


## Shared TRAKL report-device authorization — source investigation (2026-12-22)

### Confirmed source behavior
- `ReportResource` accepts client-supplied `deviceId` and `groupId` lists and passes them to report providers. Its per-method `disableReports` check is a Traccar user restriction, not TRAKL membership/entitlement authorization.
- The report providers for combined, route, events, geofence, summary, trips, and stops resolve device selections through `DeviceUtil.getAccessibleDevices(storage, userId, deviceIds, groupIds)`.
- `DeviceUtil.getAccessibleDevices` first loads devices through Traccar `Condition.Permission(User.class, userId, Device.class)`, then expands client-selected groups through Traccar-permitted groups. This is the correct inherited permission layer to preserve, but it does not check TRAKL customer registry assignments, membership roles, active entitlements, or family grants.
- Report providers then query positions/events by the selected device IDs. Therefore the smallest common enforcement point is a TRAKL-aware device-selection service that intersects Traccar-permitted devices with TRAKL-authorized device assignments before any report data query.
- The existing `CustomerAuthorizationService` authorizes one TRAKL resource at a time through `CustomerAuthorizationRepository.findSnapshot`. Calling it once per device would create N+1 database work and is not acceptable for report selection.
- Existing role rules in `CustomerAuthorizationService`: retail/fleet owners must match customer type; fleet managers/operators are fleet-only; family guardians are family-only and require active per-resource grants; fleet operators require the active fleet-operator service entitlement to cover the fleet and can view only DEVICE resources. All roles require active membership, active customer/resource, and active entitlement.
- `DevicesReportProvider` is a separate path: it queries Traccar-permitted devices directly and obtains latest positions through `PositionUtil.getLatestPositions`. It must be included in the eventual device/report boundary review rather than assumed covered by the seven provider call sites.

### Approved implementation direction; not yet implemented
1. Apply the existing customer identity boundary to report routes so requests must resolve to one unambiguous active TRAKL customer identity. Platform staff, admin-flagged customer identities, unassigned users, and identity conflicts must not fall through to ordinary customer reports.
2. Add a bounded, set-based TRAKL repository query that resolves the caller's authorized active DEVICE resource IDs in one database round trip, applying the same role/customer-type, active membership, entitlement, operator-service capacity, and family grant rules as the existing single-resource authorization service.
3. Preserve Traccar `Condition.Permission` by first obtaining the existing Traccar-accessible device/group set, then intersecting it with the TRAKL-authorized IDs. Never replace or weaken the Traccar permission condition.
4. Apply the resulting selected-device set to every report provider path, including XLSX/mail exports and device/latest-position reports. A client-supplied ID outside either permission set must never enter a downstream position/event query.
5. Keep the query bounded and set-based; do not call the single-resource authorization method per device, add a per-position authorization check, add tables/indexes/jobs, or audit each returned row.
6. Add repository-level tests for each role and denial condition, provider-level tests proving client-selected IDs cannot widen scope, and Jersey/MCP runtime tests proving the same guard applies through the published MCP route.

### Important implementation caveats
- The existing customer context resolver returns a context for one active membership but does not itself enforce the authenticated Traccar administrator flag. The report route boundary must use the identity resolver/customer access filter, not context lookup alone.
- Family guardian access must honor explicit active grants. Fleet operator visibility must remain gated by the active operator-service entitlement and fleet-wide vehicle capacity; do not replace it with arbitrary per-operator device filtering.
- Existing Traccar group hierarchy expansion remains in force. TRAKL resource IDs are not Traccar device IDs; the intersection must use `trakl_customer_resources.device_id` and the registry's active customer assignment.
- No code, schema, production configuration, migration, deployment, or command behavior was changed as part of this source investigation.

### Current checkpoint
Source investigation is complete enough to begin the shared report-device boundary implementation. Verification remains pending until code and tests are added. Development branch remains `trakl-phase1-domain-foundation`.


## Shared TRAKL report-device authorization — first enforcement implementation (2026-12-22)

### Implemented on the development branch
- Added `TraklReportDeviceAuthorizationRepository`: one parameterized set-based SQL query returns active TRAKL DEVICE assignments for the verified customer membership. It rechecks active membership/customer, customer-type/role match, active customer entitlement, explicit family-guardian resource grants, and fleet-operator service uniqueness/capacity.
- Added `TraklReportDeviceAuthorizationService`: preserves Traccar's existing `DeviceUtil.getAccessibleDevices` behavior (direct device permission and permitted group hierarchy expansion), then intersects those device IDs with the TRAKL-authorized registry IDs. No per-device TRAKL query.
- Annotated `ReportResource` with `@TraklCustomerAccess`; it reads the verified identity context from Jersey request properties and scopes report-provider calls to the intersection. This applies to combined, route, events, geofence, summary, trips, stops, their spreadsheet/email variants, and the report metadata resource inherited GET.
- Resolved report scopes before dispatching asynchronous spreadsheet/email work; background tasks receive the already-authorized device ID set rather than depending on request context.
- Updated `DevicesReportProvider` to filter both Traccar-permitted device records and latest positions against the TRAKL-authorized ID set.
- Empty TRAKL results are converted to a nonmatching positive-ID selection sentinel before calling `DeviceUtil`, because its legacy empty-device/empty-group input means “all Traccar-permitted devices.” This prevents a fail-open empty-scope edge case.
- Added H2 repository tests covering retail owner scope, fleet owner scope, operator entitlement and full-fleet capacity, guardian-specific grants, revoked membership, inactive customer, wrong Traccar user, and customer-type mismatch.

### Verification status
- Code and tests are committed to `trakl-phase1-domain-foundation`.
- CI run #488 (`50989085813`) is queued against `daac87a1c078db71eee580bb935a47e506abd36d`; do not mark the implementation verified until the full Gradle build passes.
- Runtime/Jersey tests proving report route filter wiring and an explicit provider-level Traccar/TRAKL intersection test remain follow-up verification. Existing customer filter runtime tests and existing report-provider tests are not a substitute for these new integration checks.
- No production database, schema, deployment, configuration, or command behavior changed.


### CI #490 result and formatting correction (2026-12-22)
- CI #490 (run ID `50989205306`) completed against `784fb00adab1297a73c36d3944a0bcefef54f5cc` and failed only at `checkstyleMain`: seven line-length violations in `ReportResource.java`. The Gradle test task executed; this run is not accepted as a passing full build.
- Corrected the seven overlong report-provider invocation lines without changing behavior in commit `1d076a762f6be72261be7978db3ce2a2339d4b3a`.
- A fresh full CI run is required against the corrected branch head before this implementation is marked verified. Runtime/provider-level authorization integration tests remain outstanding.


## Shared TRAKL report-device authorization — runtime verification and clean-build checkpoint (2026-12-22)

### Verification completed
- Repository authorization tests cover retail/fleet owner scope, fleet-operator entitlement and full-fleet capacity, family guardian resource grants, revoked membership, inactive customer, wrong Traccar user, and customer-type mismatch.
- Service-intersection tests verify that requested IDs are intersected with both Traccar-accessible IDs and TRAKL-authorized IDs; client-supplied IDs outside either set do not reach the provider.
- Added an embedded Jetty/Jersey HTTP runtime test for `GET /reports/summary`. It verifies that an active customer request reaches the provider with only the authorized device intersection, while a platform-staff identity receives HTTP 403 and cannot invoke the authorization service or report provider.
- The runtime test uses a test principal filter and mocked identity, authorization service, and report providers. It verifies Jersey route dispatch, customer filter registration, dependency injection, HTTP status, and provider arguments. It does not test production login/session authentication, live identity resolution, PostgreSQL behavior, actual position data, or production performance.
- CI run #494 (`50989829512`) passed the full Gradle build for the shared report authorization implementation and repository tests.
- CI run #506 (`51106060742`) passed the full Gradle build with the Jersey runtime test and service-intersection tests. Earlier runtime-test failures were fixture setup issues: required report-provider bindings and Checkstyle import ordering. These were corrected; do not interpret those fixture failures as evidence of an authorization bypass.
- Temporary verbose Gradle test diagnostics were removed in commit `e95675b1a753ebb5e805fb3ab6478f3bced2a300`.
- CI run #507 (`51108064246`) passed the full `./gradlew build --no-daemon --stacktrace` after diagnostic cleanup. The clean build is the accepted verification checkpoint.

### Current boundary and remaining work
- Report selection now preserves Traccar's device/group permission expansion and intersects it with the caller's active TRAKL-authorized device assignments before downstream report queries. The device/latest-position report path is included.
- The verified runtime test covers the summary collection endpoint and platform-staff denial. It is not a live MCP protocol invocation and does not independently prove all report export variants or all 22 published MCP operations safe.
- No production database, schema, deployment, staff enrollment, customer data, or command behavior changed.
- Continue the method-by-method authorization audit of the remaining MCP-published operations and inherited REST routes. Close confirmed gaps at the shared REST authorization boundary; do not claim the entire MCP surface is authorized until each exposed operation has evidence-backed coverage.


## MCP inherited-resource authorization audit — second source-trace checkpoint (2026-12-22)

### Scope inspected
Source-traced the published MCP operations and their inherited resource implementations for commands, orders, devices, groups, positions, server, users, notifications, points, geofences, calendars, computed attributes, drivers, and maintenance. The six MCP report operations were separately addressed by the shared report-device authorization work above.

### Confirmed source-level findings
- The inherited `SimpleObjectResource` and `ExtendedObjectResource` collection methods rely on Traccar permission relations. Their `all=true` branch omits the permission condition for a Traccar administrator. Their inherited single-object and mutation methods in `BaseObjectResource` likewise rely on Traccar permission checks and edit restrictions. These are not TRAKL customer-registry or membership/entitlement checks.
- The generic device, group, order, geofence, calendar, driver, maintenance, and notification resources inherit these base behaviors. None of the inspected classes declares `@TraklCustomerAccess` or an equivalent TRAKL resource-scope guard. This is a confirmed missing TRAKL boundary at the inspected route layer, not proof that every route is exploitable by every account; actual exposure depends on the caller's Traccar permissions and the specific operation.
- `PositionResource.getJson` scopes selected devices/positions through Traccar permissions and `PositionUtil`, but does not intersect the result with active TRAKL customer-resource assignments, entitlements, or family grants. Its no-device selection returns Traccar-permitted latest positions. The KML/CSV/GPX export methods similarly rely on Traccar device permission and report restrictions. The MCP-published GET positions operation therefore remains outside the new shared TRAKL report-device boundary.
- `DeviceResource` collection selection uses Traccar permission conditions, with an administrator-specific branch for `all=true`; linked-device and per-ID branches also rely on Traccar checks. No TRAKL registry scope is applied in this resource.
- `UserResource` collection access uses managed-user and device relations, while user creation includes registration/bootstrap behavior and manager user limits. This is an account-management surface, not a substitute for TRAKL membership or invitation workflows; its MCP exposure requires a narrow policy review before enabling customer access.
- `CommandResource.send` retains the existing `CommandDispatchPolicy` check for both direct-device and group dispatch. The current TRAKL dispatch policy blocks dispatch to TRAKL-registry devices as a containment measure. It is not the final TRAKL owner/delegated-manager command authorization workflow. Command listing and type discovery remain Traccar-permission/protocol based.
- `ServerResource.get` is explicitly `@PermitAll` and returns the Traccar server metadata object with selected runtime capability flags; its storage-space field is added only for an administrator. The MCP-published GET server operation needs a separate response-field review, but this source trace alone does not establish a sensitive-data disclosure.
- `PointResource` and the generic resources for geofences, calendars, computed attributes, drivers, maintenance, and notifications have no TRAKL customer guard in the inspected resource classes. Some operations are metadata/configuration reads and others are writes or exports; each needs method-specific role and resource-scope treatment rather than a blanket assumption that all are equivalent.

### Next implementation priority
1. Apply the shared TRAKL authorized-device intersection to `PositionResource` read paths, including explicit position IDs, selected device history, latest-position collection, and the export paths where applicable. Preserve Traccar permission checks and use one bounded set-based TRAKL authorization lookup per request, not one authorization query per position.
2. Add runtime tests for direct-device, latest-position, and position-ID requests, including a device that is Traccar-permitted but absent from the active TRAKL assignment set.
3. Continue route-by-route policy mapping for device/group/user/command and remaining generic resources. Do not simply annotate every inherited resource with customer access: platform metadata, invitations, staff, and customer-specific resource operations have different intended audiences.
4. Keep the current MCP inventory at 22 operations. No additional MCP tools are exposed by this checkpoint.

This is a source-trace checkpoint, not a claim that the remaining MCP surface is safe or fully fixed. No code, schema, production configuration, deployment, staff enrollment, customer data, or command behavior changed in this audit step.

## PositionResource TRAKL device-scope enforcement — verified checkpoint (2026-12-22)

### Implementation
- Added class-level `@TraklCustomerAccess` to `PositionResource`; route handlers obtain the already-verified `TraklCustomerContext` from the request property and use the shared `TraklReportDeviceAuthorizationService`.
- Explicit position-ID reads now collect the distinct referenced device IDs and perform one TRAKL authorized-device lookup before returning positions. Existing Traccar permission checks remain in place.
- Selected-device position history requires that exact device to be in the active TRAKL authorized set before querying.
- Latest-position collection obtains the authorized device set once and filters Traccar's latest-position result against it.
- Position business-flag update, position deletion by ID, position-range deletion, and KML/KMZ, CSV, and GPX export paths require TRAKL authorization for the selected device. Existing Traccar permissions and report restrictions are preserved.
- Denied direct-device requests use an explicit JAX-RS `ForbiddenException` so the expected HTTP response is 403 rather than relying on generic `SecurityException` mapping.
- Empty TRAKL authorization results remain fail-closed. The shared service's existing nonmatching sentinel protects against Traccar's legacy interpretation of empty device and group selections as “all permitted devices.”

### Runtime verification
- Extended `TraklReportAccessRuntimeTest` with an embedded Jetty/Jersey test for a Traccar-permitted but TRAKL-unassigned device requested through `GET /positions?deviceId=22`. The expected response is HTTP 403, and the test verifies the shared authorization service receives the authenticated customer context and exact requested device ID.
- The position test uses a separate embedded Jersey server from the report runtime test. This avoids shared test-server/resource-registration interference; it does not change production resource registration.
- CI run #51151105272 completed successfully against commit `5f18fb839d8bc895b92ae6bd9cb5103ed587605e`. The full workflow job, including `./gradlew build --no-daemon --stacktrace`, passed.
- The earlier failed runs were not accepted as verification. The final passing run is the checkpoint for this position-scope change.

### Limits and remaining work
- The runtime test directly exercises the denied selected-device path. Explicit position-ID and latest-position paths are protected in code, but do not yet have separate Jersey HTTP regression cases in this checkpoint.
- This is not a live MCP protocol test and does not prove all inherited REST or MCP operations are authorized. Continue the method-by-method device/group/user/command and generic-resource audit.
- No production database, schema, deployment, configuration, staff enrollment, customer data, or command behavior changed.

## Device, group, user, and command route audit — focused source-trace checkpoint (2026-12-22)

### Device routes
- `DeviceResource.get` has several distinct selection paths: explicit `id` / `uniqueId`, default customer-visible devices, administrator-sensitive `all=true`, selected managed `userId`, and linked-device selection. Every branch currently relies on Traccar permission relations and does not intersect results with the active TRAKL customer resource registry, entitlement, or role grants.
- `DeviceResource` also exposes accumulator mutation and device image upload. Both validate Traccar permissions/edit rights but do not validate active TRAKL assignment or role-specific capability.
- Inherited `BaseObjectResource` methods expose single-device read, create, update, and delete. They likewise rely on Traccar permission/edit checks and have no TRAKL assignment guard. A class-level identity guard alone would not close the object-scope gap.
- Implementation must cover list and exact-object reads, and explicitly distinguish device lifecycle operations from device metadata edits. New device provisioning/assignment must use the TRAKL provisioning and entitlement path; it must not be opened by simply adding a customer annotation to the inherited POST method. Device deletion/unassignment must preserve TRAKL ownership, history, and provisioning invariants.

### Group routes
- `GroupResource` inherits `SimpleObjectResource` and `BaseObjectResource`: list, single-object, create, update, and delete operations currently use Traccar group permissions and group hierarchy checks, not TRAKL customer-root/assigned-group scope.
- Group hierarchy is security-sensitive because the TRAKL root group and category parents must not become customer-visible or editable. A safe implementation must distinguish TRAKL-owned root/assigned groups from shared category parents and reject customer-supplied parent changes that cross tenant boundaries.

### User routes
- `UserResource.get` lists users through managed-user/device permission relationships; it is not the TRAKL membership/invitation authority.
- `UserResource.add` is marked `@PermitAll` and contains Traccar registration/first-user bootstrap behavior as well as manager-created-user behavior. Blanket customer filtering would break public registration and risks conflating Traccar users with TRAKL customer membership. TRAKL invitation acceptance/account-linking must remain the controlled customer onboarding path; public registration must not automatically create TRAKL membership or platform staff.
- User deletion and inherited update methods can affect login identity and managed-user relationships. They require a separate route policy, especially for platform administration and account recovery; do not make them available to ordinary customer roles merely because the caller has a valid customer context.

### Command routes
- `CommandResource.send` checks Traccar write/device/group permissions and invokes `CommandDispatchPolicy` for direct-device and group dispatch. The existing TRAKL containment policy blocks dispatch to TRAKL-registry devices. This prevents inherited Traccar command dispatch from becoming a shortcut around TRAKL command policy, but it is not the final owner/delegated-manager command workflow.
- Command list and command-type discovery are currently Traccar-permission/protocol based and do not enforce TRAKL customer device assignment. They expose capability metadata rather than executing commands, but still need exact device-scope treatment.
- Do not remove the dispatch containment or replace it with a broad customer annotation. Final command execution remains gated by the separately approved engine-stop/engine-resume safety policy, owner/delegated-manager authority, device compatibility, confirmation, durable audit, and acknowledgement lifecycle.

### Next implementation priority
- Device collection and single-object reads are the next concrete shared-boundary candidate, with one set-based TRAKL authorization lookup per request and preservation of Traccar permission expansion. Exact-ID and unique-ID selectors must not bypass the intersection.
- Keep device creation/assignment, device mutation, group hierarchy, user registration/invitation, and command dispatch as separate policy paths. Do not blanket-annotate inherited resources or broaden the current customer guard without route-specific tests.
- This is a source-trace checkpoint. No code, schema, production configuration, deployment, staff enrollment, customer data, or command behavior changed in this audit step.
## DeviceResource customer read-scope implementation — verified checkpoint (2026-12-24)

### Implementation
- `DeviceResource.get(...)` and `getSingle(...)` now carry `@TraklCustomerAccess` and apply the shared TRAKL authorized-device service after inherited Traccar selection.
- Collection reads preserve Traccar's permission expansion and intersect the resulting devices with the TRAKL-authorized device-ID set. Exact single-device reads request authorization for the exact ID and return HTTP 403 when the device is not assigned to the active customer.
- Existing `getAll()` and `getByUniqueId()` delegate through the guarded selection path, so those selectors do not bypass the intersection.
- Device creation, update, deletion, accumulator mutation, image upload, command execution, and provisioning were not opened or changed as part of this read-scope work.

### Runtime and CI verification
- `TraklReportAccessRuntimeTest` exercises the embedded Jetty/Jersey runtime for device collection filtering to the intersection of Traccar-permitted and TRAKL-authorized devices; denial of a Traccar-permitted but TRAKL-unassigned exact device; rejection of platform identity from the customer-only route boundary; report JSON selection and authorized-device intersection; and the previously added direct-position-device denial case.
- Runtime test requests explicitly send `Accept: application/json` where JSON behavior is under test, avoiding ambiguity with the Excel report representation.
- CI run #534 (`51484296499`) passed the full Gradle build after correcting one test import-order violation.
- Temporary runtime diagnostic print statements and temporary verbose Gradle test logging were then removed. The clean source checkpoint is commit `ff36a8744b441fc4bbcce53b0f23459b4de179ee`.
- CI run #536 (`51485176976`) passed on that clean commit. The single build job completed successfully with no failed steps; this is the accepted full-build verification for the current device/report/position runtime-test checkpoint.

### Scope limits
- The collection and exact-object device paths described above are covered by runtime tests. This does not certify device mutation/lifecycle routes, all inherited Traccar REST resources, or every MCP operation.
- Position direct-device denial is covered; separate Jersey cases for every explicit-position-ID and latest-position branch remain unimplemented.
- This work uses the existing shared authorization service and current schema; no new table, index, job, or persisted authorization cache was added.
- No production database migration, deployment, configuration change, platform-staff enrollment, customer data change, or command activation occurred.
- Continue with the next narrowly scoped inherited-resource audit item; do not broaden device write/lifecycle access as a side effect of this read boundary.


## GroupResource ownership-scope refinement — source-trace checkpoint (2026-12-23)

### Confirmed implementation facts
- `GroupResource` is a thin `SimpleObjectResource<Group>` subclass. Its list route inherits `SimpleObjectResource.get`; exact-object reads and create/update/delete inherit `BaseObjectResource`.
- The inherited list route uses Traccar permission relations, including the administrator-sensitive `all=true` branch. Exact-object reads use Traccar `checkPermission`; mutations use Traccar edit/permission checks and generic group-hierarchy validation. None of these operations consults TRAKL customer ownership.
- `CustomerRootGroupService` provisions exactly one customer root group. It marks the root with `traklCustomerId`, verifies that it has no parent (`groupId == 0`), and rejects duplicate/conflicting ownership markers.
- `trakl_customers.root_group_id` records that root group. The current device-assignment repository inserts active device resources without setting `trakl_customer_resources.group_id`; therefore this inspected assignment path does not yet establish an authoritative customer-to-child-group mapping.
- A root-only filter is therefore the only group read boundary currently supported by confirmed provisioning data. Treating every Traccar descendant or every group visible through inherited permissions as customer-owned would be an unsafe inference. Shared category parents must remain excluded.

### Implementation decision
- Do not add a superficial group filter based on Traccar permissions or group ancestry.
- Before implementing customer group reads, define and test the authoritative mapping for any child/assigned groups. The existing root marker and root-group registry can safely identify the root, but they do not prove ownership of arbitrary child groups.
- Generic group create/update/delete must remain closed to ordinary customer roles. A customer annotation alone is not sufficient: inherited mutation methods can alter parent relationships, so any future customer-facing group workflow must validate the target group, parent, ownership, and role in one controlled path.
- Group routes remain an open authorization item; this checkpoint records a confirmed data-model gap and prevents an unsafe implementation assumption.

### Scope
- Source inspection only. No application code, schema, tests, production configuration, deployment, staff enrollment, customer data, or command behavior changed.
- Next work remains a narrow method-by-method audit of inherited resources; do not introduce a new group-assignment table or broaden generic CRUD without a demonstrated product requirement.


## Inherited generic-resource routes — focused source-trace checkpoint (2026-12-23)

### Confirmed resource inheritance
- `DriverResource`, `GeofenceResource`, and `MaintenanceResource` are thin `ExtendedObjectResource` subclasses. Their collection endpoints inherit Traccar user/group/device permission filters; exact-object reads and create/update/delete inherit `BaseObjectResource`.
- `CalendarResource` and `OrderResource` are thin `SimpleObjectResource` subclasses. Their list, exact-object, and CRUD behavior is inherited from `SimpleObjectResource` / `BaseObjectResource`.
- These classes have no TRAKL customer-context annotation or registry/entitlement/grant check in the inspected route implementations. Traccar permission filtering is not a TRAKL tenant or role boundary.
- `PointResource` also inherits simple CRUD. Its custom `GET /points/kml` route calls `KmlExportProvider.generatePoints(userId)` directly and relies on the Traccar user ID; it does not resolve a TRAKL customer context or TRAKL capability.
- `AttributeResource` is a separate exception: its custom test/create/update/delete methods call Traccar `checkAdmin`, but that is not the TRAKL platform-staff capability authority. The admin flag must not be treated as a TRAKL staff identity.

### Policy application
- Preserve the existing deny-by-default decision for customer CRUD on drivers, geofences, maintenance, calendars, orders, points, and computed attributes until a role/entitlement capability is explicitly approved.
- Do not add `@TraklCustomerAccess` alone to these classes: that guard proves customer identity, not permission to manage the resource type.
- Do not use Traccar `administrator=true` as a substitute for `PLATFORM_ADMIN` or a specific platform capability.
- Point KML export must be included in the eventual point-resource boundary; protecting only the inherited list/single-object methods would leave this custom export path separate.
- Implement shared SQL collection scoping only where the product policy authorizes a customer to see the resource type. Keep writes and custom exports on their own explicit capability checks.

### Scope
- Source inspection only. No application code, schema, tests, production configuration, deployment, staff enrollment, customer data, or command behavior changed.
- Next audit remains method-specific, with custom routes and inherited methods traced separately. No broad annotations or generic CRUD enablement.


## Event, notification, and command route follow-up — source-trace checkpoint (2026-12-23)

### Event lookup
- `EventResource.get(id)` loads an event by ID, then checks only Traccar permission to the event's device. It does not verify active TRAKL customer assignment, entitlement, or family resource grant.
- This is an exact-object device-scoped read and should use the same shared TRAKL authorized-device service already applied to `PositionResource` and `DeviceResource`. Keep the existing Traccar permission check and 404 behavior.

### Notification routes
- `NotificationResource` inherits `ExtendedObjectResource` list and CRUD methods; those methods use Traccar permissions, not TRAKL customer role/capability.
- Custom `types` and `notificators` routes disclose event/notificator capability metadata and have no TRAKL capability check.
- Custom `test` routes send messages to the current Traccar user after a Traccar write check.
- Custom `send/{notificator}` requires Traccar write/manager checks, but recipient selection is based on Traccar managed-user relationships (or all users for an administrator). It is not based on TRAKL customer membership, invitations, or an approved customer notification entitlement. This route must not be treated as a safe TRAKL customer messaging workflow.
- Preserve the operator recipient suppression behavior, but do not infer TRAKL permission from the Traccar manager relation. Customer notifications need an explicit recipient derivation and role/capability policy before they are enabled.

### Command read/dispatch boundary
- `CommandResource.get(send)` and `get(types)` use Traccar device permission and protocol capability only; they do not intersect with TRAKL device authorization before returning device-specific command metadata.
- `CommandResource.send` retains the existing `CommandDispatchPolicy` check for each selected device, including devices expanded from a group. The TRAKL containment policy remains fail-closed for registered TRAKL devices. This is containment, not the final approved owner/delegated-manager command workflow.
- Do not weaken or remove dispatch containment while adding TRAKL checks to command metadata reads. Final execution remains subject to the separate command safety, delegation, confirmation, audit, compatibility, and acknowledgement requirements.

### Next implementation priority
- Close the exact-event lookup with the shared TRAKL device authorization service and a runtime regression test for a Traccar-permitted but TRAKL-unassigned event device.
- Keep notification CRUD/send and command metadata as separate follow-up items; their role and capability policies are not interchangeable with a customer identity guard.
- Source inspection only. No application code, schema, tests, production configuration, deployment, staff enrollment, customer data, or command behavior changed.


## EventResource customer device-scope implementation — verified checkpoint (2026-12-24)

- Development branch: `trakl-phase1-domain-foundation`.
- Production source commit: `1d2f7ff87304bbc512d745e197e2926419f54dc4` (`Enforce TRAKL device scope on event lookup`).
- Runtime regression-test commit: `329798f8466082e87d6cacbdf82d5ca8dd0d88a5` (`Test TRAKL event device authorization at HTTP boundary`).
- `EventResource` now has class-level `@TraklCustomerAccess`. The event lookup retains the existing Traccar device-permission check and then obtains the trusted customer context from the request property populated by the customer access filter.
- The resource calls the existing shared `TraklReportDeviceAuthorizationService.findAuthorizedDeviceIds(...)` for the event's device and denies access with `403 Forbidden` if the context is absent or the device is not in the authorized set. No duplicate authorization SQL, schema, index, or persisted cache was added.
- Added embedded Jetty/Jersey HTTP regression test `traccarPermittedButUnassignedEventDeviceIsDenied()`: a customer who has Traccar permission for the event's device but whose TRAKL authorization set excludes that device receives HTTP 403. The test verifies the shared authorization service is invoked for the event device.
- CI run #542 (run ID `51496825297`) passed the full `./gradlew build --no-daemon --stacktrace`; all build job steps completed successfully.
- Coverage is specifically the event-by-ID read denial at the HTTP boundary using test fixtures/mocks. It does not certify every event/list/streaming path, production authentication/session wiring, live database behavior, or performance.
- No production DB migration, deployment, configuration change, staff enrollment, customer data change, or command activation occurred.
- Event exact-lookup checkpoint is closed. Continue with notification and command metadata route policy separately; do not treat customer identity guard alone as authorization to manage or send notifications or to execute commands.


## Command metadata read-scope implementation — verified checkpoint (2026-12-24)

- Source commit: `4df8a8fa688f6af64db28c02b457e38bec47e9ed` — `CommandResource` device-specific metadata reads now require the TRAKL customer boundary and shared authorized-device check.
- Runtime-test commit: `a468f3b49adc26fca2eb57acab3b5eec31d72f02` — embedded Jetty/Jersey HTTP tests cover denial for a Traccar-permitted but TRAKL-unassigned device on both `GET /commands/send` and `GET /commands/types`, plus successful metadata read for an authorized device.
- CI #545 failed only on two Checkstyle import-order violations in the runtime test. Corrected in commit `390128e64bed2bcf554e5ba251e5d69d53265e12`.
- CI #546, run ID `51510674383`, passed on the corrected commit. The full `./gradlew build --no-daemon --stacktrace` step completed successfully.
- Existing Traccar device-permission checks remain. POST command dispatch and `CommandDispatchPolicy` were not changed; command execution remains fail-closed for TRAKL-registry devices. This closes metadata read scope only, not the final owner/delegated-manager command workflow.
- Runtime tests use embedded Jetty/Jersey and mocked dependencies; they do not establish production authentication/session behavior, live database transaction behavior, or device protocol/command safety.
- No new schema, index, job, cache, production migration/deployment, staff enrollment, customer data change, or command activation.



## DeviceResource management routes — focused source-trace checkpoint (2026-12-24)

- Reviewed `DeviceResource` on `trakl-phase1-domain-foundation`, together with inherited `BaseObjectResource`, `SimpleObjectResource`, and `ExtendedObjectResource` implementations.
- Existing customer-scoped reads remain as documented in the verified DeviceResource checkpoint: collection and exact-device reads intersect Traccar selection with the shared TRAKL authorized-device set.
- Remaining DeviceResource custom write routes are not annotated with `@TraklCustomerAccess` and use Traccar checks only:
  - `PUT /devices/{id}/accumulators`: Traccar device permission and generic edit check; updates latest position/accumulator state, cache, connection broadcast, and action log.
  - `POST /devices/{id}/image` and `POST /devices/{id}/icon`: generic edit check and Traccar device permission query before writing media.
- Inherited `POST /devices`, `PUT /devices/{id}`, and `DELETE /devices/{id}` likewise use Traccar `checkEdit`/permission checks, object storage, cache invalidation, and action logging. They do not consult TRAKL customer resource ownership, entitlements, or role policy.
- Product policy: customer device provisioning/assignment remains TRAKL-controlled. Do not grant customer create/update/delete or accumulator mutation merely because the Traccar user has edit permission. Image/icon changes also need an explicit customer-facing policy before enabling.
- This is a source-trace finding, not a claim that every customer can currently perform each operation; actual access still depends on Traccar permission/edit configuration and route wiring.
- No application code, schema, tests, production configuration, or live data changed in this audit checkpoint.
- Next decision point: keep device lifecycle operations staff/provisioning-only, and separately determine whether any narrowly scoped customer device presentation update is needed. Then audit user-management routes without broadening permissions.



## UserResource and group route follow-up — focused source-trace checkpoint (2026-12-24)

### UserResource
- Reviewed `src/main/java/org/traccar/api/resource/UserResource.java` and inherited `BaseObjectResource<User>`.
- `GET /users` scopes through Traccar managed-user relationships and/or device associations. This is not TRAKL customer membership, family guardian invitation, or fleet role authorization.
- `GET /users/{id}` and `PUT /users/{id}` are inherited. Exact read uses Traccar permission; update uses Traccar permission, user-update policy, and generic edit checks. No TRAKL customer/staff capability guard was found at this resource layer.
- `POST /users` is explicitly `@PermitAll` for registration/bootstrap semantics, with Traccar write/registration checks, first-user administrator bootstrap, optional TOTP enforcement, and managed-user limits. It must not be casually wrapped in a customer-only guard or repurposed as TRAKL invitations. Public registration and first-user bootstrap remain separate, previously audited security surfaces.
- `DELETE /users/{id}` inherits Traccar permission/edit checks and self-session cleanup; no TRAKL membership/invitation revocation integration is present here.
- `POST /users/totp` is `@PermitAll` and creates a TOTP key only when server TOTP is enabled. Preserve its distinct authentication/bootstrap purpose; do not confuse it with TRAKL platform staff enrollment.
- Policy direction: TRAKL customer invitations and membership lifecycle remain on TRAKL invitation workflows. Customer-facing fleet manager/operator or family guardian lifecycle must not be enabled through generic Traccar managed-user CRUD. Any future staff user administration must use explicit platform-staff capability and audited workflow, not the Traccar administrator flag.
- These are source-trace findings, not proof of exploitability for every account; effective access also depends on authentication, Traccar permissions, registration settings, and route configuration.

### GroupResource
- Reconfirmed `GroupResource` is a thin `SimpleObjectResource<Group>` subclass. Collection, exact read, and inherited create/update/delete behavior remain as recorded in the prior GroupResource checkpoint.
- Customer group creation/edit/deletion is not an approved customer capability. Existing customer root group provisioning remains TRAKL-controlled; do not infer child-group ownership from Traccar hierarchy.

- No application code, schema, tests, production configuration, or live data changed in this checkpoint.
- Next audit target: remaining linked-resource and notification/user-management edges, preserving public registration/bootstrap routes while preventing them from becoming an alternate TRAKL membership or staff-authority path.



## Linked-resource, share-link, and notification routes — focused source-trace checkpoint (2026-12-24)

### PermissionsResource
- Reviewed `src/main/java/org/traccar/api/resource/PermissionsResource.java`.
- `GET /permissions` uses Traccar `checkAdmin` and returns permission relationships for caller-supplied owner/property classes and IDs.
- `POST /permissions` and `POST /permissions/bulk` plus DELETE counterparts use Traccar write/read-only restrictions. For non-admin callers, the helper checks Traccar permission over both owner and property objects; administrator callers bypass those checks.
- The bulk route accepts generic `Permission` relationships, invalidates Traccar permission caches/broadcasts and logs links/unlinks. It has a device-link cycle check for Device-to-LinkedDevice relationships, but no TRAKL customer/resource/role/entitlement boundary.
- These generic relationships can affect device/group/user visibility and linked-device behavior. They are not TRAKL invitations or membership grants. Customer use must remain denied unless a narrowly defined TRAKL workflow is implemented and tested. Do not infer platform authority from Traccar administrator status.

### ShareResource
- Reviewed `src/main/java/org/traccar/api/resource/ShareResource.java`.
- GET/POST device/group share routes create or retrieve signed access links backed by temporary read-only Traccar users; DELETE removes those temporary users.
- Share policy checks Traccar write access, global Traccar share-disable setting, temporary-user status, and Traccar permission to the selected object. It does not check TRAKL resource registry, customer membership, entitlement, or family/fleet grant.
- TRAKL launch policy explicitly excludes customer share links. These routes must not become an alternate route to grant tracking access outside TRAKL invitations/resource grants. Existing Traccar share behavior may remain for non-TRAKL resources only if the eventual route policy safely distinguishes them.
- No share-link route was modified in this checkpoint.

### NotificationResource
- Reviewed `src/main/java/org/traccar/api/resource/NotificationResource.java` and inherited `ExtendedObjectResource`.
- Notification collection and inherited exact-read/create/update/delete use Traccar user/group/device permission relationships; no TRAKL customer-context or entitlement/role guard is present.
- `GET /notifications/types` and `GET /notifications/notificators` expose metadata; they do not themselves grant access to customer resources.
- `POST /notifications/test` and `POST /notifications/test/{notificator}` require Traccar write permission and send a test message to the current Traccar user.
- `POST /notifications/send/{notificator}` requires Traccar write and manager checks, then selects recipients through Traccar managed-user relationships; Traccar admins can select all users when no explicit user IDs are supplied. This is not TRAKL invitation/guardian/employee recipient authorization.
- Policy direction: do not enable generic notification CRUD or bulk recipient messaging for TRAKL customer roles by inheriting Traccar permissions. A customer notification feature should be a separate, narrowly scoped TRAKL capability based on authorized devices/events and TRAKL membership preferences. Metadata routes can be considered separately as low-risk protocol/UI metadata.
- These findings describe source-level controls; effective exposure still depends on authentication, Traccar permissions, server configuration, and route wiring.

### Audit outcome
- Confirmed high-priority inherited-resource gaps: generic permission mutation, share-link creation/revocation, notification CRUD, and notification recipient selection.
- No application code, schema, tests, production configuration, or live data changed in this checkpoint.
- Next: consolidate the remaining source-traced route gaps into a prioritized implementation queue. Keep customer sharing, generic permission mutation, notification recipient messaging, and device lifecycle mutation deny-by-default until there is an explicit TRAKL product capability and corresponding authorization tests.



## Consolidated inherited-resource authorization implementation order (2026-12-24)

This queue consolidates the source-traced findings; it is an implementation order, not a statement that every route is currently exploitable or that every item should receive the same guard.

1. **Close generic permission mutation and share-link bypasses for TRAKL resources.** Define a shared server-side check that identifies TRAKL registry-backed devices and customer root groups. Deny generic relationship creation/removal and share-link creation/revocation when either side targets a TRAKL-owned resource, unless an explicitly approved TRAKL workflow is used. Preserve unrelated Traccar resources only where the distinction is reliable. Test direct and bulk permission routes, device/group share routes, temporary-user cleanup, and Traccar administrator-flagged identities. Do not rely on a customer-only annotation alone because these are generic cross-resource routes and staff/non-TRAKL behavior must be handled deliberately.
2. **Close customer mutation paths on device and generic inherited resources.** Keep device provisioning/assignment TRAKL-controlled. Deny generic customer create/update/delete for devices, groups, drivers, geofences, calendars, orders, maintenance, notifications, and computed attributes unless a specific customer capability is approved. For each resource, distinguish read, metadata, mutation, and association methods; do not grant CRUD simply by adding `@TraklCustomerAccess`.
3. **Finish remaining read scopes.** Position direct-device denial and report/device/event/command metadata read checks have implementation checkpoints, but branch-specific runtime coverage still has stated limits. Add only high-value tests for uncovered latest-position and explicit-position-ID branches, plus linked-resource reads where product functionality requires them. Preserve SQL set-based authorization and avoid per-position/event checks.
4. **Separate notification behavior from Traccar managed-user semantics.** Keep generic notification recipient messaging unavailable to TRAKL customer roles. If customer notifications are required, implement a TRAKL-specific notification capability that resolves active membership, authorized devices/events, and recipient preferences in bounded queries. Keep metadata endpoints separate from delivery and recipient authorization.
5. **Keep user identity lifecycle distinct.** Preserve public registration, first-user bootstrap, password/OIDC/session routes, and TOTP setup under their own narrow policies. Do not turn generic managed-user CRUD into TRAKL family/fleet invitations or platform staff enrollment. Staff management must use explicit platform capability and audited workflows.
6. **Validate route registration and real enforcement.** For each change, add embedded HTTP/Jersey tests proving both allowed and denied cases at the route boundary, then run the full Gradle build. Record what mocks do not cover. Before release, add integration validation for real authentication/session resolution and database behavior. No production migration/deployment or live permission changes without explicit approval.

### Locked implementation constraints
- Reuse existing customer context, shared authorized-device query, platform capability guard, and existing registry; do not create parallel authorization tables or per-request/per-record query loops.
- Keep public/bootstrap exceptions narrow and documented.
- Preserve fail-closed behavior for resolver/DB errors.
- Do not grant authority from Traccar `administrator=true`.
- Do not enable engine commands as part of this route work.
- No schema/index/job/cache additions unless a concrete query-plan or correctness requirement is demonstrated and approved.
- Keep changes on `trakl-phase1-domain-foundation`; production branch and deployment remain untouched.

## PermissionsResource / ShareResource TRAKL ownership boundary — CI-verified checkpoint (2026-12-24)

- Development branch: `trakl-phase1-domain-foundation`.
- Latest implementation commit at checkpoint: `e85b425b45da01d863403f5ecc4891b6e632cb61`.
- CI run #560, ID `51513595101`, completed successfully. The full `./gradlew build --no-daemon --stacktrace` workflow step passed, including compilation, tests, and Checkstyle.
- The preceding CI #558 failure was limited to four Checkstyle findings: two unnecessary fully-qualified `Set` references in `CustomerResourceAssignmentRepository` and two overlong lines in `ShareResource`. These were corrected before #560.
- `CustomerResourceAssignmentRepository.containsTraklOwnedResources` performs one parameterized, bounded ownership lookup across TRAKL device registry IDs and authoritative customer root-group IDs. It recognizes retired/historical device registry entries so generic Traccar links cannot reopen a previously assigned TRAKL device. Empty input sets short-circuit without a database call. No child-group ownership is inferred.
- `PermissionsResource` preflights every permission in bulk POST/DELETE requests before the first storage write. It collects device and group references across both sides of each permission, checks existing Traccar permission/hierarchy rules, and denies generic relationship additions/removals involving TRAKL registry-backed devices or customer root groups. Single-item operations use the same bulk path.
- Bulk validation is preflighted, but the subsequent storage write loop is not one transaction; a storage failure during writes may still leave a partial batch. Do not describe the operation as atomic.
- `ShareResource` blocks generic share-link creation and retrieval for TRAKL devices and customer root groups. The legacy share-removal path is deliberately retained so previously created share links can still be revoked.
- Regression coverage currently includes H2 ownership lookup tests for active/retired devices, root groups, combined device/group IDs, unrelated resources, and empty inputs.
- CI #560 verifies the complete project build, but dedicated embedded HTTP/Jersey tests for the `PermissionsResource` bulk preflight and `ShareResource` create/read/revoke behavior have not yet been added. Those route-level checks remain the next focused verification task before calling this boundary fully closed.
- No schema/table/index/job/cache was added. No production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.

## PermissionsResource / ShareResource HTTP boundary tests — CI-verified checkpoint (2026-12-24)

- Runtime test commit: `9c557413147951ae0bb7a447c0502426d228e95a` on `trakl-phase1-domain-foundation`.
- CI #563, run ID `51514303004`, passed. The complete `./gradlew build --no-daemon --stacktrace` workflow step succeeded, including compilation, automated tests, and Checkstyle.
- Added `TraklPermissionShareAccessRuntimeTest`, using embedded Jetty/Jersey and HTTP requests against the actual resource routes.
- Verified cases:
  - Generic permission addition involving a TRAKL device returns HTTP 403 before storage write.
  - A bulk permission addition containing a TRAKL device is rejected before any storage write.
  - Permission removal involving a TRAKL device is denied.
  - An unrelated non-TRAKL permission addition retains existing Traccar behavior.
  - Generic share-link creation and retrieval for a TRAKL device are denied.
  - Legacy share-link revocation remains available and removes the temporary share user without invoking the TRAKL ownership-block lookup.
- The runtime fixture uses a mocked ownership repository and mocked Traccar services/storage. It verifies route wiring, HTTP status, and whether storage mutation is reached; it does not replace PostgreSQL ownership-query integration tests or prove production authentication/session wiring.
- These tests exercise device-target cases. Group-root share and permission cases are supported by the shared ownership repository implementation and H2 lookup tests, but are not separately exercised by this HTTP test class.
- Bulk permission validation remains preflighted but is not a transactional batch write; partial writes remain possible if storage fails after preflight.
- No new schema/table/index/job/cache, production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.
- The PermissionsResource / ShareResource ownership boundary now has both implementation-level and embedded HTTP regression coverage. Do not extend this checkpoint to unrelated inherited resource routes.



## DeviceResource generic customer mutation denial — implementation checkpoint (2026-12-24)

- Development branch: `trakl-phase1-domain-foundation`.
- Implementation commit: `73193a223c42543ca0f6733b53e4837deb3244aa`; HTTP regression tests: `1e1ba6fd7fbd17c6aa87624462d8419f33a0abb2`; import-order correction: `d67e1d092a547f6c9155a29a3dd52cab7f7ceddd`.
- The change denies generic TRAKL-customer device creation, update, deletion, accumulator update, and image upload before storage/media mutation. Customer identities, admin-flagged customer identities, and customer/staff identity conflicts are denied. Missing authenticated principal is denied; identity-resolution failure is intended to return HTTP 503. Other identity classifications retain existing Traccar behavior in this narrow customer-mutation guard.
- Embedded Jetty/Jersey tests cover customer denial for create, update, delete, and accumulator update, including assertions that the relevant storage mutation is not reached. Image-upload denial is implemented through the same guard but is not separately exercised by an HTTP test.
- Initial CI #567 (run ID `51514930403`) failed during compilation because the JAX-RS `ServiceUnavailableException` constructor was called with an unsupported argument order. The call was corrected in commit `63708a537af6ea44f32d8d24e64ffa1fab6a669a`, using a 503 `Response` plus the original cause.
- **Verification pending:** the corrected commit has not yet produced a CI run. Do not mark this implementation production-ready or CI-verified until the full Gradle build passes.
- No schema/index/job/cache changes, production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.


## DeviceResource generic customer mutation denial — CI-verified checkpoint (2026-12-24)

- Commit: `c6cd20abf5c9b27788ecae3eb7743bc2a1ffb257` — final formatting-only correction after the implementation and test commits.
- Implementation commit: `73193a223c42543ca0f6733b53e4837deb3244aa` — generic device mutations are denied to TRAKL customer identities before Traccar storage writes. The guard covers device create, update, delete, accumulator update, and image upload. Missing principal is denied; identity-resolution failure returns 503; customer, admin-flagged customer, and identity-conflict classifications are denied. Other classifications retain existing Traccar behavior at this checkpoint.
- Runtime test commit: `1e1ba6fd7fbd17c6aa87624462d8419f33a0abb2`. Embedded Jetty/Jersey HTTP tests verify customer device create, update, delete, and accumulator update are denied before storage mutation.
- CI #572, run ID `51549930822`, passed on `c6cd20a`; the full Gradle build job completed successfully.
- Limitation: image-upload route is guarded in code but does not yet have a dedicated HTTP runtime test. These tests use embedded HTTP runtime and mocked dependencies; they do not establish production authentication/session behavior, live database behavior, or deployment status.
- This closes customer generic-device mutation containment only. It does not implement customer-facing device lifecycle management or platform-staff route authorization.
- No production migration/deployment/configuration change, staff enrollment, customer data change, or command activation.


## Point, user, and notification routes — focused source-trace checkpoint (2026-12-24)

### PointResource
- `PointResource` is a thin `SimpleObjectResource<Point>` subclass. Collection, exact-read, create, update, and delete behavior is inherited from Traccar's generic resource base; no TRAKL customer-context or capability guard is present.
- Custom `GET /points/kml` streams all Point records permitted by Traccar's `Condition.Permission(User, userId, Point)`. This is a user-permission-scoped point export, not a device-position export. It still has no TRAKL identity/role boundary.
- Current policy supports denying customer generic resource management, but whether customers should receive point-library/KML read access is a separate product decision. Do not apply a blanket customer guard without confirming whether points are part of a customer-facing map feature.
- No code/schema/tests/production change in this source-trace checkpoint.

### UserResource
- `GET /users` is scoped through Traccar managed-user/device permission relations and manager checks, not TRAKL membership/invitation policy.
- `POST /users` is `@PermitAll` and combines several distinct flows: managed-user creation, initial administrator bootstrap when storage is empty, and public registration when server registration is enabled. This route must not be blanket-blocked or casually wrapped in a customer filter; doing so could break first-user bootstrap and public account registration.
- `PUT /users/{id}` inherits generic user update and Traccar permission checks, including password/notification-token handling. `DELETE /users/{id}` inherits generic removal plus session cleanup. These are not equivalent to TRAKL invitation acceptance, membership activation, or role management.
- `POST /users/totp` is `@PermitAll` and issues a TOTP key when enabled; preserve its account-setup purpose while separately assessing abuse/rate-limiting and authentication lifecycle.
- No code/schema/tests/production change in this source-trace checkpoint.

### NotificationResource
- Collection, exact-read, and CRUD inherit `ExtendedObjectResource` / `BaseObjectResource` Traccar permission behavior; no TRAKL customer authorization boundary.
- `GET /notifications/types` and `GET /notifications/notificators` expose protocol/application metadata and are not customer-resource authorization by themselves.
- `POST /notifications/test` and `POST /notifications/test/{notificator}` send a test notification to the authenticated Traccar user after Traccar write checks.
- `POST /notifications/send/{notificator}` requires Traccar write and manager checks, then sends to managed users or, for a Traccar administrator, potentially all users when no recipient IDs are supplied. Explicit recipient IDs are checked against Traccar managed-user relations. This is not TRAKL's invitation/customer recipient model and must not be treated as an approved customer notification feature.
- Customer access to notification configuration, testing, and arbitrary recipient sending remains unapproved; keep these customer routes deny-by-default until TRAKL notification ownership and recipient policy are defined. Preserve non-customer Traccar behavior pending route-specific implementation.
- No code/schema/tests/production change in this source-trace checkpoint.

### Next implementation boundary
- First close customer access to generic Point CRUD and its KML export only if the current product policy is confirmed to exclude point-library functionality; avoid breaking any intended customer map/reference-point feature.
- For UserResource, preserve anonymous registration/first-user bootstrap and the explicit account lifecycle paths; isolate and deny only customer-inappropriate managed-user operations without blocking authentication or invitation flows.
- For NotificationResource, enforce customer denial on configuration/test/send operations before any write or outbound notification; metadata endpoints can be assessed separately.
- This checkpoint is source tracing only, not evidence that these inherited routes are safe for TRAKL customers. No production migration/deployment/configuration change, staff enrollment, customer data change, or command activation.

## NotificationResource customer deny-by-default boundary — CI-verified checkpoint (2026-12-26)

- Development branch: `trakl-phase1-domain-foundation`.
- Implementation commit: `0a2cb5cb73f39f289aef219703c3d9c9238d55f3`; final runtime test/mock and import-order correction commit: `e8851e4f21649f7cee3bb2de8046cfa3c515936c`.
- CI #584 (run ID `51893682888`) failed on two Checkstyle import-order findings in `TraklNotificationAccessRuntimeTest.java`; those imports were corrected in `e8851e4`.
- CI #585 (run ID `51904013010`) completed successfully on exact commit `e8851e4`. The full Gradle build workflow passed, including Checkstyle, compilation, and automated tests.
- `NotificationResource` now denies TRAKL customer identities before generic notification collection/exact reads, create/update/delete, test-notification actions, and outbound send actions. Missing principal is denied; identity-resolution failure returns 503; `CUSTOMER`, `CUSTOMER_ADMIN_FLAGGED`, and `IDENTITY_CONFLICT` classifications are denied. Existing behavior for other classifications is preserved by this narrow guard; this is not a platform-staff authorization boundary.
- `GET /notifications/types` and `GET /notifications/notificators` remain available as metadata endpoints.
- `TraklNotificationAccessRuntimeTest` exercises the routes through embedded Jetty/Jersey. It verifies customer denial for read/write/test/send operations, confirms denied paths do not reach storage or notification side effects, confirms metadata routes remain available, and confirms identity-resolution failure returns 503.
- Test limitations: embedded HTTP runtime with mocked dependencies; it does not establish production authentication/session wiring, live database transaction behavior, or deployment status.
- No schema/index/job/cache change, production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.
- This closes the notification customer deny-by-default boundary only. It does not approve customer-managed notification settings or recipient sending, and it does not certify non-customer/platform-staff access.


## PointResource customer deny-by-default boundary — CI-verified checkpoint (2026-12-26)

- Development branch: `trakl-phase1-domain-foundation`.
- Implementation commit: `007616eea52ef58b2b8fca0af7be3e9394c2c072`; HTTP regression test commit: `b1563a9fb9b4967533779711fd236cba44c30d72`; test compilation correction: `e91abe0c207ac25ecb8cb6a575f25213a058e40c`; KML media-type test correction: `3e193f9cdf5024e83b6c28996ba0d4a4f318c810`.
- CI #591, run ID `51905519014`, passed on exact commit `3e193f9`. The complete `./gradlew build --no-daemon --stacktrace` workflow step succeeded, including Checkstyle, compilation, and automated tests.
- `PointResource` now denies TRAKL customer identities before generic Point collection reads, exact reads, create/update/delete, and the custom `GET /points/kml` export. Missing principal is denied; identity-resolution failure returns HTTP 503; `CUSTOMER`, `CUSTOMER_ADMIN_FLAGGED`, and `IDENTITY_CONFLICT` are denied. Other identity classifications retain existing Traccar behavior in this narrow customer-denial guard.
- The collection override preserves Traccar's existing filtering, sorting, and pagination behavior for noncustomer identities. The KML guard runs before the export provider.
- `TraklPointAccessRuntimeTest` uses embedded Jetty/Jersey HTTP requests. It verifies customer denial for collection, exact read, KML, create, update, and delete; verifies denied operations do not reach storage/KML side effects; and verifies identity-resolution failure returns 503.
- CI #590 failed because the KML test requested JSON for an XML/KML-producing route, causing media-type negotiation to fail before the resource method ran. The test now requests `application/vnd.google-earth.kml+xml`; CI #591 passed. This was a test negotiation defect, not an application authorization failure.
- Limitations: embedded HTTP runtime with mocked dependencies; not production authentication/session wiring, live database behavior, or deployment status. This guard denies customer roles but does not certify platform-staff authorization or every noncustomer classification.
- No schema/index/job/cache change, production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.
- This closes generic Point library and Point KML access for TRAKL customer identities only. It does not alter device-position exports or approve customer-managed Point features.

### Next focused target: UserResource
- Preserve `POST /users` anonymous registration/first-user bootstrap behavior and `POST /users/totp` account setup. Do not blanket-block the resource or disrupt password/session/account lifecycle paths.
- Trace each method and inherited behavior; isolate managed-user list/create/update/delete paths that could bypass TRAKL membership, invitations, or platform-staff authority. Implement only the narrowest justified boundary and test at the HTTP route layer.


## UserResource customer account-boundary implementation — CI-verified checkpoint (2026-12-26)

- Development branch: `trakl-phase1-domain-foundation`.
- Implementation work was completed across commits `06d55124b3db2f80b1a28dc56a93592805e6e3c4` and subsequent Checkstyle corrections; final import-order correction: `e7f77e11faa748add757fab9b5ad250b78c5a4c2`.
- CI #603, run ID `51911833162`, passed on exact commit `e7f77e11faa748add757fab9b5ad250b78c5a4c2`. The complete `./gradlew build --no-daemon --stacktrace` workflow step succeeded, including Checkstyle, compilation, and automated tests.
- `UserResource` now denies TRAKL customer identities access to managed-user collection listing, generic managed-user creation, and deletion before those operations reach Traccar storage/session side effects. Missing principal is classified as anonymous only for the existing public registration/bootstrap route; authenticated customer identities are denied there. Identity-resolution/storage failure returns HTTP 503. Customer/staff identity conflict is denied.
- Exact user reads are limited to the customer's own Traccar user record; attempts to read another user are denied. Self-service updates are allowed only for the authenticated customer's own record and only when protected account-administration fields remain unchanged. Protected fields include administrator, temporary, device/user limits, login, read-only flags, disabled, command/report restrictions, fixed-email, and expiration settings. Ordinary profile/password/account update behavior continues through Traccar's inherited update path.
- Anonymous `POST /users` registration and first-user bootstrap behavior remain intact; `POST /users/totp` remains untouched for account setup. TRAKL invitations remain separate from generic Traccar managed-user creation.
- `TraklUserAccessRuntimeTest` exercises the HTTP boundary with embedded Jetty/Jersey and mocked dependencies. Covered cases include customer collection/create/delete/other-user-read denial, own-record read success, protected self-update denial, ordinary own-profile update success, and identity-resolution failure returning 503.
- CI #600 and #601 failed only at Checkstyle import/format rules; CI #602 repeated the unresolved `PUT`/ `Path` import ordering. The exact ordering was corrected in `e7f77e1`; CI #603 then passed the full build. No application test failure was reported by the successful run.
- Limitations: runtime tests use mocked identity/storage/Traccar dependencies; they do not establish production authentication/session wiring, live database behavior, or deployment status. This is a narrow customer-boundary implementation, not a platform-staff authorization boundary: other noncustomer classifications retain legacy Traccar behavior unless separately guarded.
- No schema/index/job/cache change, production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.
- This closes the generic UserResource customer account-boundary work at the tested route level. It does not replace TRAKL invitations, approve generic managed-user features for customers, or certify every identity classification.

## AttributeResource platform-capability boundary — CI-verified checkpoint (2026-12-27)

- Development branch: `trakl-phase1-domain-foundation`.
- AttributeResource computed-attribute collection/exact reads, test, create, update, and delete routes are protected by `@TraklPlatformAccess(PLATFORM_CONFIGURATION_WRITE)`. Customer identities and legacy Traccar administrators who have not been explicitly enrolled as TRAKL platform staff are denied by the platform identity/capability filter.
- Removed the inherited `permissionsService.checkAdmin(getUserId())` checks from computed-attribute update/delete. TRAKL platform-staff capability is the authority; the legacy Traccar administrator flag must not independently grant platform configuration access.
- Embedded Jetty/Jersey HTTP tests verify customer denial for computed-attribute test/create/update/delete, platform-admin access, platform-operations capability denial, and identity-resolution failure behavior.
- Failure-driven diagnosis: CI #612 exposed the failing test name and assertion. Subsequent diagnostic output on CI #616 showed the actual response was HTTP 503 with body `TRAKL identity could not be verified`, caused by the mocked identity resolver retaining an exception from a different test. This was test-fixture contamination, not an application authorization defect.
- Corrected the test fixture to reset and independently restub the identity resolver before each test. CI #617 then exposed a checked `StorageException` compilation issue in the fixture; corrected the setup method signature.
- CI #618, run ID `52157147870`, passed the full Gradle build on commit `eb82fb6ffe293961d16d86edd7a2e5a71317f642`. A subsequent cleanup removed temporary `System.err` diagnostic output while retaining useful assertion status/body context.
- CI #619, run ID `52160354410`, completed successfully on exact cleanup commit `3d931091af9a1d99d420cc10be421b6060f0b090`. The cleanup commit is therefore also full-build verified.
- Limitations: embedded HTTP tests use mocked identity, storage, and Traccar dependencies; they do not establish production authentication/session wiring, live database behavior, or deployment status. The route guard depends on explicit TRAKL platform-staff enrollment; the existing legacy administrator account has not been enrolled and must not be recreated. Its future enrollment remains a separately controlled step after verifying the existing Traccar user identity.
- No production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred.
- This closes the tested AttributeResource platform-configuration boundary only; it does not certify unrelated inherited routes or authorize customer computed-attribute management.

### Next focused audit target
Continue the remaining inherited API review with uncovered account/session and platform-configuration routes. Trace each method and inherited behavior before changing it; preserve public registration/bootstrap and self-service authentication flows. Do not broaden customer capabilities or treat the Traccar administrator flag as platform authority. Keep work on `trakl-phase1-domain-foundation`, add targeted HTTP tests, and require a full Gradle build before marking each boundary verified.


## Session and password routes — source-trace checkpoint (2026-12-27)

- Reviewed `SessionResource`, `PasswordResource`, `LoginService`, `TokenManager`, `SecurityRequestFilter`, and the TRAKL identity repository/resolver on `trakl-phase1-domain-foundation`.
- Normal login, OpenID auth/callback, password-reset request, and password-update routes are authentication/account-recovery workflows. They must remain available as designed and must not be blanket-blocked by customer route authorization.
- Login validates Traccar account enabled state and access-token revocation. Cookie/session authentication also checks the stored token ID when present. TRAKL membership/staff identity is resolved separately by protected TRAKL route filters; an authenticated Traccar session is not itself TRAKL authorization.
- Password reset/update changes the Traccar password only. It does not create or reactivate TRAKL memberships, customer resources, entitlements, or platform-staff identity. Revoked/suspended TRAKL identity remains denied by protected TRAKL routes after password recovery.
- Session token issuance/revocation retains Traccar's existing authenticated-user/managed-user checks. No new bypass was established by this source trace; however, this checkpoint does not certify every inherited route or all token/session lifecycle edge cases.
- No code, schema, test, migration, deployment, or account change was made for this audit. Preserve the existing login, OpenID, password recovery, and self-service account flows unless a concrete route-level defect is demonstrated.

### Next focused target: ServerResource platform administration
- Source trace found `ServerResource.update`, file listing/upload/delete, garbage collection, cache inspection, and reboot still call Traccar `permissionsService.checkAdmin(getUserId())`. This legacy administrator flag is not TRAKL platform-staff authority.
- Trace each route's operational impact and map it to the narrowest existing TRAKL platform capability before changing code. In particular, do not assume `PLATFORM_OPERATIONS` should receive server configuration writes, filesystem writes, or reboot access. Keep read-only metadata/geocode/timezone routes distinct from privileged operations.
- Add targeted HTTP-boundary tests and require a full Gradle build. Do not enroll the existing legacy administrator account or deploy/activate any privileged route as part of this work.

## ServerResource platform-administration authorization — CI-verified checkpoint (2026-12-27)

- Development branch: `trakl-phase1-domain-foundation`.
- Server configuration update (`PUT /server`) and web-file upload/delete require `PLATFORM_CONFIGURATION_WRITE`; web-file listing requires `PLATFORM_CONFIGURATION_READ`; cache diagnostics require `INFRASTRUCTURE_DIAGNOSTICS_READ`; garbage collection and reboot require the new `PLATFORM_INFRASTRUCTURE_CONTROL` capability.
- `PLATFORM_INFRASTRUCTURE_CONTROL` is granted only to `PLATFORM_ADMIN`. `PLATFORM_OPERATIONS` retains cache diagnostics but cannot change server configuration, list/write web files, trigger garbage collection, or reboot. The legacy Traccar administrator flag is not accepted as platform authority.
- Public `GET /server` metadata and the read-only geocode/timezone routes remain unchanged. No additional identity lookup was added to public metadata.
- Removed reliance on Traccar `permissionsService.checkAdmin(getUserId())` for the guarded administrative methods. The TRAKL platform identity/capability boundary is now the authority.
- Embedded Jetty/Jersey runtime tests cover customer denial for server configuration update, platform-operations denial for file listing/configuration writes/GC/reboot, platform-operations access to cache diagnostics, platform-admin configuration update, and denial of a legacy Traccar administrator who is not enrolled as platform staff.
- CI #634 failed only because two imports in the new runtime test violated Checkstyle ordering. The exact log showed the two `CustomImportOrder` violations; no authorization assertion or application test failure was reported. Corrected only those imports in commit `80319e63411b28bf0ee7d9307ad13eb6233cec17`.
- CI #635, run ID `52218097906`, passed the complete `./gradlew build --no-daemon --stacktrace` workflow step on that exact corrected commit, including Checkstyle, compilation, and automated tests.
- MCP limitation: this checkpoint does not establish whether every ServerResource method is or is not published through the current MCP tool registry. No MCP registry changes were made; keep MCP exposure as a separate explicit verification item rather than assuming the HTTP route tests certify MCP dispatch.
- Limitations: runtime tests use embedded Jetty/Jersey with mocked identity, storage, and Traccar dependencies. They do not establish production authentication/session wiring, live database behavior, deployment status, or operational safety of actually rebooting/collecting garbage on a live server.
- No schema/index/job/cache change, production migration/deployment/configuration change, staff enrollment, customer data change, or command activation occurred. The existing top-level Traccar administrator account remains unchanged and is not enrolled as TRAKL platform staff.
- This closes the tested ServerResource HTTP authorization boundary on the development branch only. It does not certify MCP exposure or unrelated inherited routes.


## ServerResource MCP exposure verification — source-traced checkpoint (2026-12-27)

- Development branch: `trakl-phase1-domain-foundation`.
- Inspected `McpToolRegistry`, `McpApiInvoker`, `ServerResource`, and the branch's `openapi.yaml`.
- `McpToolRegistry` builds the published tool list exclusively from OpenAPI operations marked `x-mcp: true`. `McpApiInvoker` dispatches selected operations through `ApiResourceConfig.create()`, so MCP calls use the same Jersey resource/filter configuration as HTTP routes.
- The only ServerResource operation marked `x-mcp: true` is `GET /server` (`getServer`), which returns public server metadata and is explicitly `@PermitAll`.
- Server configuration update, web-file listing/upload/delete, garbage collection, cache diagnostics, and reboot have no `x-mcp: true` marker and are therefore absent from the current MCP tool registry.
- This closes the outstanding ServerResource MCP exposure question at the OpenAPI registry/source level. It does not certify the authorization of all other MCP-published operations, nor does it test a live MCP client/session.
- No code, schema, test, migration, deployment, staff enrollment, customer data, or command behavior changed for this source-trace checkpoint.


## Order, calendar, driver, and maintenance resource audit — source-trace checkpoint (2026-12-27)

- Development branch: `trakl-phase1-domain-foundation`.
- Reviewed `OrderResource`, `CalendarResource`, `DriverResource`, `MaintenanceResource`, and their inherited `SimpleObjectResource`, `ExtendedObjectResource`, and `BaseObjectResource` implementations.
- Order and Calendar are thin `SimpleObjectResource` subclasses. Driver and Maintenance are thin `ExtendedObjectResource` subclasses. None of these resource classes currently adds a TRAKL customer-context or customer-resource authorization boundary.
- Collection reads rely on Traccar `Condition.Permission` relationships. The `all=true` path omits that permission condition for Traccar administrators. Extended collection reads also accept user/group/device selectors and check those through Traccar permissions/association checks only.
- Exact reads inherit `BaseObjectResource.getSingle`, which checks Traccar object permission before loading the object. Create/update/delete inherit Traccar edit/permission checks and storage mutations. These checks do not independently establish TRAKL customer membership, entitlement, customer resource assignment, family grants, or the approved customer role for these resource types.
- Do not solve this by adding `@TraklCustomerAccess` alone: authentication as a customer does not mean the customer has an approved product capability to manage orders, calendars, drivers, or maintenance records. Keep customer management deny-by-default until each capability and its data ownership semantics are explicitly approved.
- MCP is operation-specific through `openapi.yaml` `x-mcp: true` markers; do not assume every inherited CRUD method is exposed merely because a resource has an MCP-listed collection operation. Each operation must be checked independently when evaluating MCP exposure.
- No code, schema, test, migration, deployment, staff enrollment, customer data, or command behavior changed for this source-trace checkpoint.

### Next focused target
Continue with method-level authorization and MCP exposure review for the remaining inherited generic-resource operations, starting with Order and Calendar. Preserve deny-by-default customer management; add a narrow route guard only after an explicit capability and safe ownership model are established.


## Inherited generic-resource MCP exposure — Order, Calendar, Driver, Maintenance (2026-12-27)

- Follow-up to the generic-resource source-trace checkpoint. Inspected the exact OpenAPI operations and MCP markers in `openapi.yaml` for all four resources.
- `GET /orders` (`getOrders`), `GET /calendars` (`getCalendars`), `GET /drivers` (`getDrivers`), and `GET /maintenance` (`getMaintenance`) each have `x-mcp: true` and are published as MCP collection-read tools.
- The exact-item GET routes and POST/PUT/DELETE CRUD routes for these resources do not have `x-mcp: true`; they are not published by the current MCP tool registry.
- The four MCP collection reads still execute the inherited `SimpleObjectResource` / `ExtendedObjectResource` collection logic. Their selection is based on Traccar permission relations and optional user/group/device selectors, not TRAKL customer memberships, entitlements, registry ownership, or family grants. For `all=true`, inherited code omits the Traccar permission condition when the caller is a Traccar administrator. TRAKL platform staff authority must never be inferred from that Traccar flag.
- This is a confirmed missing TRAKL-specific boundary at the inspected route layer, not proof that every caller can read every record; actual returned rows still depend on Traccar permissions and the query parameters.
- No approved TRAKL product capability or customer ownership model currently authorizes customers to manage these generic records. Do not add customer access annotations or a broad CRUD guard that accidentally grants management. Keep customer management deny-by-default and evaluate a narrow policy for the four exposed collection reads before implementation.
- No code, schema, tests, migration, deployment, staff enrollment, customer data, or command behavior changed during this source-trace step.


## Order, Calendar, Driver, and Maintenance inherited-route boundary — implementation checkpoint (2026-12-28)

- Added `@TraklLegacyResourceAccess` to `OrderResource`, `CalendarResource`, `DriverResource`, and `MaintenanceResource`. The shared filter resolves the authenticated Traccar principal through `TraklIdentityResolver` and permits only `UNASSIGNED_USER` identities to continue into inherited Traccar resource behavior.
- TRAKL customers, admin-flagged customers, platform staff, identity conflicts, unassigned Traccar administrators, anonymous/missing principals, and identity-resolution failures do not inherit these resource routes. Missing principal returns 401, disallowed identity returns 403, and identity-store failure returns 503. This prevents `all=true` from using the Traccar administrator branch to bypass TRAKL identity policy.
- The restriction is deliberately deny-by-default for TRAKL-managed identities. It does not delete Orders, Calendars, Drivers, or Maintenance, alter their data models, or change Traccar's behavior for ordinary unassigned non-admin legacy users. Customer and platform-staff access can be enabled later only through explicit TRAKL capability, role, resource-ownership, and entitlement rules.
- The four collection GET operations remain marked `x-mcp: true` in OpenAPI. MCP dispatch uses the same Jersey resource configuration, so the route filter also applies to those tool calls; the tools remain discoverable but return the same authorization denial for TRAKL-managed identities.
- Added embedded Jetty/Jersey runtime tests covering all four collection paths with `all=true`, customer/admin-flagged customer denial, platform-staff and unenrolled Traccar-admin denial, and fail-closed identity-resolution failure. Tests assert the storage layer is not reached on denied requests.
- Full Gradle build verification is recorded below; this checkpoint is CI-verified on the exact handoff commit.
- No schema/index/job/cache changes, production migration/deployment/configuration changes, staff enrollment, customer data changes, or command activation.


### Verification status update — 2026-12-28

- Implementation commits on this branch: annotation `239277059cad8bf69f19e3bd1566a87bbafc76a2`; filter `b647647ed3a68b6680f8304242daaf8eb62a3ba8` plus null-identity fail-closed correction `4e26f7a60139df29a39834e250aad558b5a3c043`; Jersey registration `c7a506ff129491e526ac6925585ffe6fac1f3a17`; resource annotations `8146f009eaa71cb33939846d72b3f84b8a12d177`, `1176c050ffe820dc79edc225d0bb948243a67767`, `19062c455c09303f9a8e307a46b9aa6c2800a5be`, and `f90ea59398c8e041ff1469f0a3c2e212eae9f5f6` (followed by OrderResource documentation commit `5749d8c1b75a481037be361f66b510bf65c7d7a0`).
- Runtime test added in `9eb36d0e578b018ac1b0f02e3893c429943a8cae` and cleaned in `cdbad3e8416b9227de8efa7cc32c6c5f2a3749c1`.
- The earlier build run #646 (ID `52221996334`) was cancelled before checkout/build began; it was neither a pass nor a test failure. The final handoff commit `8efa54a1e1fed8f0cd486e7533d1d40882faaee7` was then verified by GitHub Actions run **#654** (run ID `52222394314`): job `build` completed successfully, including `./gradlew build --no-daemon --stacktrace` and the Redis lifecycle integration-test setup. This verifies the full Gradle build on the exact commit containing the implementation, runtime tests, and handoff update.
- Source files and the test file were re-fetched from the development branch after the writes to confirm the changes are present. No production branch, deployment, migration, staff enrollment, or customer data was changed.


### Follow-up test coverage and CI trigger limitation — 2026-12-28

- Added `ordinaryUnassignedUserRetainsExistingCollectionAccess` to verify that the boundary does not break the existing non-admin Traccar-only account path. Test commit: `778fa7bc14ba341d53b31525db283f5e7dfa50cb`.
- Reviewed the actual `TraklIdentityResolver.Identity` record, `Storage.getObjectsStream` signature, resource inheritance, and Jersey registration against source. The test fixture uses the actual four-argument `UserPrincipal` constructor and the resolver's actual three-field identity record.
- CI trigger investigation: `.github/workflows/gradle.yml` runs on pushes to `trakl-phase1-domain-foundation` and PRs targeting `master`. The connector-created commits did not yield a workflow run for the current branch head. The only observed run #646 was cancelled before checkout and Gradle execution. An attempt to create a draft validation PR was rejected by GitHub with HTTP 403 (`Resource not accessible by integration`), so no PR was created.
- The earlier CI trigger/cancellation issue is resolved for this checkpoint: run #654 completed successfully on the exact handoff commit. The implementation and compatibility test are **CI-verified**. No merge, deployment, production change, or schema migration has occurred.



## Geofence inherited-route identity boundary — implementation checkpoint (2026-12-28)

- Source trace confirmed `GeofenceResource` is a thin `ExtendedObjectResource<Geofence>` subclass. Its collection GET inherits Traccar `Condition.Permission` filtering and the administrator-sensitive `all=true` branch; exact reads and create/update/delete inherit `BaseObjectResource` Traccar permission/edit checks. None of these inherited checks establishes TRAKL customer membership, entitlement, resource ownership, or approved role.
- OpenAPI marks only `GET /geofences` (`getGeofences`) as `x-mcp: true`; exact-item GET and CRUD are not published MCP operations. MCP dispatch uses the shared Jersey resource configuration, so the route-level identity filter applies to the published collection tool.
- Applied existing `@TraklLegacyResourceAccess` deny-by-default identity boundary to `GeofenceResource`. As with Orders, Calendars, Drivers, and Maintenance, only `UNASSIGNED_USER` identities retain inherited Traccar behavior; TRAKL customers, platform staff, unassigned Traccar administrators, conflicts, and resolution failures are denied/fail closed. This is a containment boundary, not a final customer geofence capability design.
- Extended `TraklLegacyResourceAccessRuntimeTest` to register GeofenceResource and include `GET /geofences?all=true` in customer, admin-flagged customer, platform-staff/unassigned-admin, ordinary-user compatibility, and identity-resolution-failure test coverage.
- Source commit: `f5afdbe2eb2728b6dcfaa46d6992a111ea32a9c3`; runtime test commit: `997acfe87585623dfb72dcbed3dff694b14f2b64`.
- **Verification pending:** no GitHub Actions push run was returned for the exact test commit when checked. Do not mark this implementation CI-verified until the full Gradle build succeeds on the final commit.
- No schema/index/job/cache changes, production migration/deployment/configuration, staff enrollment, customer data changes, or command activation.


## GroupResource TRAKL identity boundary — CI-verified checkpoint (2026-12-28)

- Source review confirmed `GroupResource` is a thin `SimpleObjectResource<Group>` subclass. Collection reads inherit Traccar permission filtering, including the Traccar administrator-sensitive `all=true` path; exact reads and CRUD inherit Traccar permission/edit checks. Customer-root-group provisioning exists, but descendant ownership is not established, so no customer group-management capability is inferred.
- Applied the existing `@TraklLegacyResourceAccess` deny-by-default identity boundary to `GroupResource`. TRAKL customer, admin-flagged customer, platform staff, identity conflicts and unassigned Traccar administrators are denied inherited group routes. Ordinary unassigned non-admin Traccar users retain legacy behavior.
- Added `/groups?all=true` to `TraklLegacyResourceAccessRuntimeTest`, which verifies denied identities do not reach storage. This tests the collection boundary; it does not establish a customer group ownership/descendant model or production authentication/database behavior.
- Implementation commit: `adc873446eeb6adeee108e0f9a7ddb3e41daac6d`.
- Runtime test commit: `d8edfa1ab20c269e2f1d2ffc3d2db5e9bf94065f`.
- CI run #660 ID `52415016030` passed the full `./gradlew build --no-daemon --stacktrace`; Redis lifecycle integration-test setup also passed.
- No schema, index, migration, production deployment, staff enrollment, customer data change, or command activation.
