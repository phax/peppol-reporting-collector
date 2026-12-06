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

-- Completeness check before building a report (ADR 0011, wiki page "Data Model")

-- Silent sources found before the build, or why the build is blocked
ALTER TABLE rc_run ADD COLUMN completeness_warning text;
-- The operator who let a blocked run be built anyway
ALTER TABLE rc_run ADD COLUMN completeness_override_by varchar(64);
