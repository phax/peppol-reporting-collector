# peppol-reporting-collector

Collects Peppol Reporting items from several Access Point deployments of one service provider, creates the monthly Peppol Reporting documents TSR (Transaction Statistics Report 1.0) and EUSR (End User Statistics Report 1.1) and hands them over for the transmission to OpenPeppol through a sending profile: to a phoss AP, into a Redis list, or through a runtime extension for another Access Point.
Items arrive over HTTPS or through Redis lists and are stored in PostgreSQL, MySQL or MongoDB.

Stack: Spring Boot, Java 21, ph-oton with ph-oton-bootstrap5, [peppol-reporting](https://github.com/phax/peppol-reporting) and the `peppol-reporting-support` module of [peppol-ap-support](https://github.com/phax/peppol-ap-support).

The idea comes from the discussion [peppol-reporting#19 "Pluggable Reporting Data Collection Model"](https://github.com/phax/peppol-reporting/discussions/19).

Status: in development, not yet released. Architecture, decisions (ADRs), data model, configuration and the implementation plan are maintained in the [wiki](https://github.com/phax/peppol-reporting-collector/wiki).

# Modules

* `peppol-reporting-collector-api` - the SPI interfaces for runtime extensions (no Spring dependency)
* `peppol-reporting-collector-webapp` - the Spring Boot application
* `peppol-reporting-collector-extension-demo` - an example runtime extension; not part of a deployment

# Building and running

Building requires Java 21, Maven and Docker (the tests run against PostgreSQL):

```
docker compose -f unittest-db-docker-compose.yml up -d
mvn clean install
java -Dpeppol.collector.seatid=POP000123 -Dpeppol.collector.countrycode=AT \
     -Dpeppol.collector.sending.phoss-ap.url=https://ap.example.org -Dpeppol.collector.sending.phoss-ap.token=<API token of the phoss AP> \
     -jar peppol-reporting-collector-webapp/target/peppol-reporting-collector-webapp-<version>.jar
```

The tests use the database `peppol-collector` (user and password `peppol`) at `localhost:5432`. If a PostgreSQL server already runs on that port, create the empty database there instead of starting the Docker Compose file.

The Seat ID (`peppol.collector.seatid`), the C1 country code (`peppol.collector.countrycode`) and the phoss AP that sends the reports (sending profile `phoss-ap`, the default) are mandatory; the reports go to the test network unless `peppol.collector.network=production` is set. The UI is at `http://localhost:8080`, the liveness check at `/ping`, the readiness check at `/ready`, the ingest API at `POST /api/reporting/items` and its OpenAPI description at `/openapi/v3/api-docs`.
Jars in the directories given by the environment variable `LOADER_PATH` (Docker image: `/ext`) are added to the classpath at start; this is how runtime extensions and additional JDBC drivers are added.
