# peppol-reporting-collector

Collects Peppol Reporting items from several Access Point deployments of one service provider, creates the monthly Peppol Reporting documents TSR (Transaction Statistics Report 1.0) and EUSR (End User Statistics Report 1.1) and hands them over for the transmission to OpenPeppol: to the HTTP API of an Access Point (phoss AP or any other, configurable) or into a Redis list.
Items arrive over HTTPS or through Redis lists and are stored in PostgreSQL, MySQL or MongoDB.

Planned stack: Spring Boot, Java 21, ph-oton with ph-oton-bootstrap5, [peppol-reporting](https://github.com/phax/peppol-reporting) and the `peppol-reporting-support` module of [peppol-ap-support](https://github.com/phax/peppol-ap-support).

The idea comes from the discussion [peppol-reporting#19 "Pluggable Reporting Data Collection Model"](https://github.com/phax/peppol-reporting/discussions/19).

Status: design phase, no code yet. Architecture, decisions (ADRs), data model, configuration and the implementation plan are maintained in the [wiki](https://github.com/phax/peppol-reporting-collector/wiki).
