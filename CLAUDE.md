# CLAUDE.md

## Project

peppol-reporting-collector: a Spring Boot (Java 21) application with a ph-oton UI that collects Peppol Reporting items from several Access Points of one service provider, creates TSR / EUSR once a month and hands them over for sending.

Status: implementation of slice 1; phases 0 to 4, 6 and 7 are done, phase 5 is implemented; its acceptance test against a phoss AP in the test network is in the backlog until phoss AP 0.15.0 is released (owner decision; see the implementation plan in the wiki). Phase 8 is next.

## Build

* `j21 && mvn clean install` - Java 21; includes the tests and the license header check (`src/etc/license-template.txt`, used by all modules).
* The tests need the database `peppol-collector` (user and password `peppol`) on a PostgreSQL at `localhost:5432`. Locally it is an empty database in the PostgreSQL container of peppol-ap-support (owner decision); without one, `docker compose -f unittest-db-docker-compose.yml up -d` starts it. CI starts the same as a service. `TestDatabase` gives each test class its own schemas and drops them; the web app tests use the schema `collector` of that database.
* Modules: `peppol-reporting-collector-api` (SPIs, no Spring; tests with JUnit 4 + `SPITestHelper`), `peppol-reporting-collector-webapp` (Spring Boot, ZIP layout / `PropertiesLauncher`; tests with JUnit 5 via `spring-boot-starter-test`), `peppol-reporting-collector-extension-demo` (thin jar, API as `provided`).
* Packages below `com.helger.peppol.reportingcollector`: `config` (`CApp`, `CollectorConfig` = typed ph-config access, `SchedulerConfig` = the monthly trigger and the worker loop via Spring scheduling as in phoss AP, plus the daemon executor of the lease heartbeats), `servlet` (ph-oton wiring copied from phorm-uploader: `PhotonServletConfiguration`, `AppWebAppListener`, `/ping` as `PingPongServlet`), `startup` (startup check runner, built-in checks `database-type`, `seat-id`, `sending`), `domain` (source, item, run, `SourceTokenHelper`), `ingest` (`POST /api/reporting/items`: `IngestController`, `IngestService` with all checks, `ApiExceptionHandler`; `OpenApiConfig` is in `config`), `run` (`RunWorker` = one pass: claim with lease, heartbeat (`LeaseHeartbeat`, every lease / 3), step, back-off, then the delivery status queries; settings in `RunWorkerSettings`; `MonthlyRunTrigger` = creates the runs of the previous month from the configured day on, idempotent, every instance; `CompletenessHelper` = silent sources and the optional build block before `PLANNED` is built; `ReportHandOver` = callback adapter between `PeppolReportingSupport.sendPeppolReport` and the sending profile; `RunPlanningHelper.getHandOverWaitReason` = the replacement gate, also used by the UI; `ReportCreator` = TSR / EUSR with the accumulators of peppol-reporting exactly as phoss AP's `APPeppolReportHelper`, validated and stored by `PeppolReportingSupport`; `CollectorItemReader` = `IPeppolReportingItemReader` on `rc_item` with the cut-off), `sending` (`CollectorSendingManager` = global singleton with the selected profile and the `ReportSendingParties` sender / receiver / C1, `SendingProfileProviders` = ServiceLoader lookup; `sending.phossap` = built-in profile `phoss-ap`, HTTP via ph-httpclient), `db` (store interfaces, `CollectorDBManager`) and `db.jdbc` (ph-db + Flyway, scripts in `db/collector-<dbtype>/`, report storage set-up), `ui.pub` / `ui.secure` (`PageSecureStart` = dashboard, read only: attention list, current and last periods, sources; `RunUIHelper` = run texts and links shared with the runs page; `PageSecureSources`: everybody sees the sources, only `admin` changes them; a token is shown once and never stored, only its SHA-256 hash; `PageSecureRuns`: everybody sees the runs with report XML, sending report and delivery status; the role `operator` (ADR 0005; administrators have it too) creates runs and replacements until the deadline, holds and releases runs, releases a waiting replacement ("hand over anyway") and a build blocked by the completeness check ("build anyway") - the page only inserts and updates rows, the worker does the work).
* Sending profiles are SPIs in the API module (`IReportSendingProfileProviderSPI`, `IReportSendingProfile`, `ReportToSend`, `ReportSendingResult`, `ReportDeliveryStatus`); the built-in `phoss-ap` is registered via `META-INF/services` like an extension. The extension demo has the profile `demo-logging`. The web app tests set `peppol.collector.countrycode` and a dummy `phoss-ap` URL and token; `FakePhossAP` (JDK `HttpServer`) stands in for the outbound API of phoss AP.
* A run has `getRunID ()` (the `long` key) and `getID ()` (the same as a string, `IHasID` for the ph-oton form page). The web app tests set `peppol.collector.worker.enabled=false` and `peppol.collector.schedule.enabled=false` and drive `RunWorker` themselves; `RunWorker` needs a `ScheduledExecutorService` for the heartbeats and a `Clock` (tests: `MutableClock`).
* The build version is `CCollectorVersion.BUILD_VERSION` / `BUILD_TIMESTAMP` (API module, Maven-filtered `peppol-reporting-collector-version.properties`, as `CPhossAPVersion`); use it wherever the application names its version (log, UI, OpenAPI, telemetry, User-Agent).
* The UI is English only: plain strings, no text enums.
* ph-oton servlets are registered by class, never as Spring beans; `/ping` and `/ready` are ph-oton servlets as in phorm-uploader and must behave identically to them; the ingest API is a Spring MVC controller. `/api/*` belongs to it: the stub servlet `PhotonAPIServlet` is switched off via `ph-oton.stub.disabled-servlets` (ph-oton-bootstrap5 1.0.4). Errors Spring raises before a controller runs must be answered by `ApiExceptionHandler`, otherwise `sendError` sends the client to the HTML error page of the UI (302).
* Dependencies whose needed implementation is not released yet are used as `-SNAPSHOT` (owner decision; e.g. peppol-reporting 5.0.1-SNAPSHOT, peppol-ap-support 3.0.0-SNAPSHOT); they are added when a phase first uses them.

## Wiki

* The design lives in the wiki checkout `../peppol-reporting-collector.wiki` (separate git repository, branch `master`).
* ADRs are `ADR-NNNN-<Title>.md`; every new ADR is added to `Architecture-Decision-Records.md` and `_Sidebar.md`; `Home.md` is kept in sync.
* Owner decisions are recorded in `Open-Questions.md` (table "Decided") and in the status line of the affected ADR, quoting the owner.
* Changes needed in other projects go to `Upstream-Tasks.md` (U1, U2, ...).
* Diagrams are in `images/` as SVG plus a PNG rendered at 2x with headless Chrome; the pages embed the PNG. Text labels use the white halo style `text{paint-order:stroke;stroke:#fff;stroke-width:4px;stroke-linejoin:round}`.

## Key decisions (see the wiki for details)

* One Seat ID per deployment; sources push items (HTTP `POST /api/reporting/items` with `X-Token`, or Redis lists read with `BLPOP`).
* Own table / collection layout `rc_source`, `rc_item`, `rc_run` on PostgreSQL, MySQL (ph-db + Flyway) or MongoDB (sync driver, replica set).
* Reports are validated and stored with `peppol-reporting-support` (3.0.0: result types with storage IDs); handed over by exactly one sending profile (`peppol.collector.sending.profile`): built-in `phoss-ap` (outbound submit + status API) and `redis` (`LPUSH`, no status), others as extensions. A run ends at `HANDED_OVER`; a profile's status query only feeds the displayed delivery status and the replacement gate. There is no generic configurable HTTP sending any more.
* Runtime extensions as in phoss AP: ServiceLoader SPIs in the module `peppol-reporting-collector-api`, Spring Boot ZIP layout, `LOADER_PATH=/ext`, a demo module (`-extension-demo`).
* Schedule default day 3 of the month; the Peppol deadline is the end of day 15 (UTC); replacements only until then.
* A replacement is handed over only when the previous generation is final at the AP (status query of the profile) or the operator confirmed it (profiles without status query).
* Every source must have its own report creation switched off (checklist confirmed per source).
* Delivery in slices: slice 1 = PostgreSQL + HTTP ingest + sending profile `phoss-ap`; then MySQL, MongoDB, Redis ingest, Redis hand-off, telemetry (ph-telemetry).

## Commits

* Commit messages carry no assistant attribution.
