# CLAUDE.md

## Project

peppol-reporting-collector: a Spring Boot (Java 21) application with a ph-oton UI that collects Peppol Reporting items from several Access Points of one service provider, creates TSR / EUSR once a month and hands them over for sending.

Status: design phase - no code yet. Until the first code exists, this repository only holds `README.md`, `LICENSE` and this file.

## Wiki

* The design lives in the wiki checkout `../peppol-reporting-collector.wiki` (separate git repository, branch `master`).
* ADRs are `ADR-NNNN-<Title>.md`; every new ADR is added to `Architecture-Decision-Records.md` and `_Sidebar.md`; `Home.md` is kept in sync.
* Owner decisions are recorded in `Open-Questions.md` (table "Decided") and in the status line of the affected ADR, quoting the owner.
* Changes needed in other projects go to `Upstream-Tasks.md` (U1, U2, ...).
* Diagrams are in `images/` as SVG plus a PNG rendered at 2x with headless Chrome; the pages embed the PNG. Text labels use the white halo style `text{paint-order:stroke;stroke:#fff;stroke-width:4px;stroke-linejoin:round}`.

## Key decisions (see the wiki for details)

* One Seat ID per deployment; sources push items (HTTP `POST /api/reporting/items` with `X-Token`, or Redis lists read with `BLPOP`).
* Own table / collection layout `rc_source`, `rc_item`, `rc_run` on PostgreSQL, MySQL (ph-db + Flyway) or MongoDB (sync driver, replica set).
* Reports are validated and stored with `peppol-reporting-support`; handed over to a configurable HTTP sending API (method, URL template, headers, with or without SBDH; phoss AP is one example) or with `LPUSH` to a Redis list. No status polling: a run ends at `HANDED_OVER`, delivery is the job of the AP.
* Schedule default day 3 of the month; the Peppol deadline is the end of day 15 (UTC); replacements only until then.
* A replacement is handed over only when the previous generation is final at the AP (optional status check) or the operator confirmed it.
* Every source must have its own report creation switched off (checklist confirmed per source).
* Delivery in slices: slice 1 = PostgreSQL + HTTP ingest + HTTP sending; then MySQL, MongoDB, Redis ingest, Redis hand-off, telemetry (ph-telemetry).

## Commits

* Commit messages carry no assistant attribution.
