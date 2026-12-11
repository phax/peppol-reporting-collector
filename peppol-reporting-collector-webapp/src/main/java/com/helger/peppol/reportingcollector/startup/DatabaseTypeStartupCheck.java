/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.peppol.reportingcollector.startup;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.IsSPIImplementation;
import com.helger.db.api.EDatabaseSystemType;
import com.helger.diagnostics.error.list.ErrorList;
import com.helger.peppol.reportingcollector.api.startup.CollectorStartupCheckError;
import com.helger.peppol.reportingcollector.api.startup.ICollectorStartupCheckSPI;
import com.helger.peppol.reportingcollector.config.CollectorConfig;
import com.helger.peppol.reportingcollector.db.jdbc.CollectorJdbcConfiguration;
import com.helger.peppol.reportingcollector.db.jdbc.CollectorJdbcDatabase;

/**
 * Built-in startup check: the database type is configured and supported. Registered via
 * <code>META-INF/services</code> like the checks of extensions.
 *
 * @author Philip Helger
 */
@IsSPIImplementation
public final class DatabaseTypeStartupCheck implements ICollectorStartupCheckSPI
{
  private static final String CHECK_NAME = "database-type";

  @NonNull
  @Nonempty
  public String getCheckName ()
  {
    return CHECK_NAME;
  }

  public void performCheck (@NonNull final ErrorList aErrors)
  {
    final CollectorJdbcConfiguration aJdbcConfig = new CollectorJdbcConfiguration (CollectorConfig.getConfig ());
    final EDatabaseSystemType eDBType = aJdbcConfig.getJdbcDatabaseSystemType ();
    if (eDBType == null || !CollectorJdbcDatabase.SUPPORTED_DB_TYPES.contains (eDBType))
      aErrors.add (CollectorStartupCheckError.create (CHECK_NAME,
                                                      CollectorJdbcDatabase.getInvalidDatabaseTypeMessage (aJdbcConfig.getJdbcDatabaseType ())));
  }
}
