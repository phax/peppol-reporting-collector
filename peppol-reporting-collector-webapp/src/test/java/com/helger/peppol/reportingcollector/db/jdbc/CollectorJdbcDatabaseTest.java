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
package com.helger.peppol.reportingcollector.db.jdbc;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.Clock;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;

import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.ICommonsMap;
import com.helger.config.Config;
import com.helger.config.source.MultiConfigurationValueProvider;
import com.helger.config.source.appl.ConfigurationSourceFunction;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppol.reportingsupport.domain.PeppolReportInfo;

/**
 * Test class for class {@link CollectorJdbcDatabase}: the schema is set up by Flyway, for the
 * collector tables and for the report storage.
 *
 * @author Philip Helger
 */
public final class CollectorJdbcDatabaseTest
{
  @Test
  public void testSchemaSetUpAndRepeatable () throws Exception
  {
    try (final TestDatabase aTestDB = new TestDatabase (Clock.systemUTC ()))
    {
      final CollectorJdbcDatabase aDB = aTestDB.getDatabase ();
      // The collector tables exist and are empty
      assertEquals (0, aDB.getItemMgr ().getItemCount ());
      assertEquals (0, aDB.getSourceMgr ().getAllSources ().size ());
      assertEquals (0, aDB.getRunMgr ().getAllRunsOfPeriod (YearMonth.of (2026, 11)).size ());

      // The report storage is set up in its own schema
      final List <PeppolReportInfo> aReports = new ArrayList <> ();
      assertTrue (aDB.getReportStorage ().forEachPeppolReportInfo (YearMonth.of (2026, 11),
                                                                    EPeppolReportType.TSR_V10,
                                                                    aReports::add).isSuccess ());
      assertEquals (0, aReports.size ());

      // The own history table name
      aTestDB.executeRaw ("SELECT COUNT(*) FROM " +
                          aTestDB.getCollectorSchema () +
                          "." +
                          CollectorFlywayConfigurationBuilder.DEFAULT_HISTORY_TABLE);

      // A second instance on the same schema finds everything migrated
      try (final CollectorJdbcDatabase aSecond = new CollectorJdbcDatabase (aTestDB.getConfig (), Clock.systemUTC ()))
      {
        assertNotNull (aSecond.getSourceMgr ());
        assertEquals (0, aSecond.getItemMgr ().getItemCount ());
      }
    }
  }

  @Test
  public void testUnsupportedDatabaseType ()
  {
    for (final String sType : new String [] { null, "", "mongodb", "h2", "mysql" })
    {
      final ICommonsMap <String, String> aMap = new CommonsHashMap <> ();
      if (sType != null)
        aMap.put (CollectorJdbcConfiguration.CONFIG_KEY_DATABASE_TYPE, sType);
      final MultiConfigurationValueProvider aVP = new MultiConfigurationValueProvider ();
      aVP.addConfigurationSource (new ConfigurationSourceFunction (aMap::get));
      final IllegalStateException ex = assertThrows (IllegalStateException.class,
                                                     () -> new CollectorJdbcDatabase (Config.create (aVP),
                                                                                      Clock.systemUTC ()));
      assertTrue (ex.getMessage ().contains (CollectorJdbcConfiguration.CONFIG_KEY_DATABASE_TYPE), ex.getMessage ());
    }
  }
}
