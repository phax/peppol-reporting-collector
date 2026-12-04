--
-- Copyright (C) 2026 Philip Helger (www.helger.com)
-- philip[at]helger[dot]com
--
-- Licensed under the Apache License, Version 2.0 (the "License");
-- you may not use this file except in compliance with the License.
-- You may obtain a copy of the License at
--
--         http://www.apache.org/licenses/LICENSE-2.0
--
-- Unless required by applicable law or agreed to in writing, software
-- distributed under the License is distributed on an "AS IS" BASIS,
-- WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
-- See the License for the specific language governing permissions and
-- limitations under the License.
--

-- Initial schema of the collector (wiki page "Data Model")
-- All time stamps are UTC, stored without time zone as peppol-reporting-backend-sql does

-- The Access Point deployments that submit items
CREATE TABLE rc_source (
  source_id            varchar(64)  NOT NULL,
  display_name         varchar(255) NOT NULL,
  token_hash           varchar(64)  NOT NULL,
  enabled              boolean      NOT NULL,
  created_dt           timestamp(3) NOT NULL,
  last_submission_dt   timestamp(3),
  last_exchange_dt     timestamp(3),
  own_reporting_off_dt timestamp(3),
  own_reporting_off_by varchar(64),
  CONSTRAINT pk_rc_source PRIMARY KEY (source_id),
  CONSTRAINT uq_rc_source_token_hash UNIQUE (token_hash)
);

-- The reporting items; the item columns mirror peppol_reporting_item of peppol-reporting-backend-sql
CREATE TABLE rc_item (
  id           bigint       GENERATED ALWAYS AS IDENTITY,
  source_id    varchar(64)  NOT NULL,
  item_id      varchar(128) NOT NULL,
  received_dt  timestamp(3) NOT NULL,
  exchangedt   timestamp(3) NOT NULL,
  sending      boolean      NOT NULL,
  c2id         varchar(64)  NOT NULL,
  c3id         varchar(64)  NOT NULL,
  dtscheme     varchar(64)  NOT NULL,
  dtvalue      varchar(500) NOT NULL,
  procscheme   varchar(64)  NOT NULL,
  procvalue    varchar(200) NOT NULL,
  tp           varchar(64)  NOT NULL,
  c1cc         varchar(2)   NOT NULL,
  c4cc         varchar(2),
  enduserid    varchar(256) NOT NULL,
  item_version smallint     NOT NULL,
  CONSTRAINT pk_rc_item PRIMARY KEY (id),
  CONSTRAINT fk_rc_item_source FOREIGN KEY (source_id) REFERENCES rc_source (source_id),
  -- Deduplication across all instances (ADR 0006)
  CONSTRAINT uq_rc_item_source_item UNIQUE (source_id, item_id)
);

CREATE INDEX idx_rc_item_exchangedt ON rc_item (exchangedt);
CREATE INDEX idx_rc_item_received_dt ON rc_item (received_dt);

-- One row per report (ADR 0010)
CREATE TABLE rc_run (
  id                   bigint       GENERATED ALWAYS AS IDENTITY,
  period_year          smallint     NOT NULL,
  period_month         smallint     NOT NULL,
  report_type          varchar(12)  NOT NULL,
  generation           smallint     NOT NULL,
  state                varchar(16)  NOT NULL,
  sending_profile      varchar(64),
  hold                 boolean      NOT NULL,
  item_count           integer,
  items_until_dt       timestamp(3),
  report_id            varchar(255),
  sending_report_id    varchar(255),
  delivery_status      varchar(16),
  delivery_status_raw  varchar(64),
  delivery_status_dt   timestamp(3),
  release_confirmed_by varchar(64),
  sbdh_instance_id     varchar(64),
  lease_owner          varchar(64),
  lease_until          timestamp(3),
  attempt_count        integer      NOT NULL,
  next_attempt_dt      timestamp(3),
  last_error           text,
  created_dt           timestamp(3) NOT NULL,
  submitted_dt         timestamp(3),
  completed_dt         timestamp(3),
  created_by           varchar(64)  NOT NULL,
  CONSTRAINT pk_rc_run PRIMARY KEY (id),
  -- Creating the runs of a month is idempotent
  CONSTRAINT uq_rc_run_period_type_generation UNIQUE (period_year, period_month, report_type, generation)
);

CREATE INDEX idx_rc_run_state_next_attempt ON rc_run (state, next_attempt_dt);
