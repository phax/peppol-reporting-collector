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
package com.helger.peppol.reportingcollector.ingest;

import java.time.OffsetDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.Objects;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.helger.annotation.Nonempty;
import com.helger.annotation.style.ReturnsMutableCopy;
import com.helger.annotation.style.VisibleForTesting;
import com.helger.base.enforce.ValueEnforcer;
import com.helger.base.numeric.mutable.MutableInt;
import com.helger.base.string.StringHelper;
import com.helger.base.string.StringImplode;
import com.helger.collection.commons.CommonsArrayList;
import com.helger.collection.commons.CommonsHashMap;
import com.helger.collection.commons.CommonsHashSet;
import com.helger.collection.commons.ICommonsList;
import com.helger.collection.commons.ICommonsMap;
import com.helger.collection.commons.ICommonsSet;
import com.helger.json.IJson;
import com.helger.json.IJsonArray;
import com.helger.json.IJsonObject;
import com.helger.json.serialize.JsonReader;
import com.helger.peppol.reporting.api.PeppolReportingHelper;
import com.helger.peppol.reporting.api.PeppolReportingItem;
import com.helger.peppol.reporting.api.PeppolReportingItemWithID;
import com.helger.peppol.reporting.api.PeppolReportingJsonHelper;
import com.helger.peppol.reporting.api.envelope.PeppolReportingEnvelope;
import com.helger.peppol.reporting.api.envelope.PeppolReportingEnvelopeJsonHelper;
import com.helger.peppol.reporting.api.envelope.PeppolReportingRejectedItem;
import com.helger.peppol.reporting.api.envelope.PeppolReportingSubmissionResponse;
import com.helger.peppol.reportingcollector.db.CollectorDBException;
import com.helger.peppol.reportingcollector.db.IItemManager;
import com.helger.peppol.reportingcollector.db.IRunManager;
import com.helger.peppol.reportingcollector.db.ISourceManager;
import com.helger.peppol.reportingcollector.db.StoreItemsResult;
import com.helger.peppol.reportingcollector.domain.CollectorItem;
import com.helger.peppol.reportingcollector.domain.CollectorRun;
import com.helger.peppol.reportingcollector.domain.CollectorSource;
import com.helger.peppol.reportingcollector.domain.SourceTokenHelper;
import com.helger.peppol.reportingcollector.notification.CollectorNotificationManager;
import com.helger.peppol.reportingcollector.run.RunPlanningHelper;
import com.helger.peppol.reportingsupport.EPeppolReportType;
import com.helger.peppolid.CIdentifier;

/**
 * The server side of the peppol-reporting envelope protocol, independent of the transport (ADR
 * 0004, Ingest API page). All checks run before anything is written; a valid envelope is stored in
 * one transaction. The Redis channel (ADR 0014) is meant to share the checks and the storage.
 *
 * @author Philip Helger
 */
public final class IngestService
{
  private static final Logger LOGGER = LoggerFactory.getLogger (IngestService.class);

  private final ISourceManager m_aSourceMgr;
  private final IItemManager m_aItemMgr;
  private final IRunManager m_aRunMgr;
  private final String m_sSeatID;

  /**
   * @param aSourceMgr
   *        The source manager. May not be <code>null</code>.
   * @param aItemMgr
   *        The item manager. May not be <code>null</code>.
   * @param aRunMgr
   *        The run manager, to find late items. May not be <code>null</code>.
   * @param sSeatID
   *        The configured Seat ID of the deployment. May neither be <code>null</code> nor empty.
   */
  public IngestService (@NonNull final ISourceManager aSourceMgr,
                        @NonNull final IItemManager aItemMgr,
                        @NonNull final IRunManager aRunMgr,
                        @NonNull @Nonempty final String sSeatID)
  {
    ValueEnforcer.notNull (aSourceMgr, "SourceMgr");
    ValueEnforcer.notNull (aItemMgr, "ItemMgr");
    ValueEnforcer.notNull (aRunMgr, "RunMgr");
    ValueEnforcer.notEmpty (sSeatID, "SeatID");
    m_aSourceMgr = aSourceMgr;
    m_aItemMgr = aItemMgr;
    m_aRunMgr = aRunMgr;
    m_sSeatID = sSeatID;
  }

  /**
   * Compare a received item with the stored one. Only the names of the differing fields are
   * returned, never their values, because of the end user ID (Q9).
   *
   * @param aStored
   *        The stored item. May not be <code>null</code>.
   * @param aReceived
   *        The received item. May not be <code>null</code>.
   * @return The names of the differing fields, in the order of the JSON layout. Empty if the
   *         content is identical.
   */
  @VisibleForTesting
  @NonNull
  @ReturnsMutableCopy
  static ICommonsList <String> getDifferingFieldNames (@NonNull final PeppolReportingItem aStored,
                                                       @NonNull final PeppolReportingItem aReceived)
  {
    final ICommonsList <String> ret = new CommonsArrayList <> ();
    // Stored with millisecond precision
    final OffsetDateTime aStoredDT = aStored.getExchangeDTUTC ().truncatedTo (ChronoUnit.MILLIS);
    final OffsetDateTime aReceivedDT = aReceived.getExchangeDTUTC ().truncatedTo (ChronoUnit.MILLIS);
    if (!aStoredDT.toInstant ().equals (aReceivedDT.toInstant ()))
      ret.add (PeppolReportingJsonHelper.JSON_EXCHANGEDT);
    if (aStored.getDirection () != aReceived.getDirection ())
      ret.add (PeppolReportingJsonHelper.JSON_DIRECTION);
    if (!aStored.getC2ID ().equals (aReceived.getC2ID ()))
      ret.add (PeppolReportingJsonHelper.JSON_C2ID);
    if (!aStored.getC3ID ().equals (aReceived.getC3ID ()))
      ret.add (PeppolReportingJsonHelper.JSON_C3ID);
    if (!aStored.getDocTypeIDScheme ().equals (aReceived.getDocTypeIDScheme ()))
      ret.add (PeppolReportingJsonHelper.JSON_DTIDSCHEME);
    if (!aStored.getDocTypeIDValue ().equals (aReceived.getDocTypeIDValue ()))
      ret.add (PeppolReportingJsonHelper.JSON_DTIDVALUE);
    if (!aStored.getProcessIDScheme ().equals (aReceived.getProcessIDScheme ()))
      ret.add (PeppolReportingJsonHelper.JSON_PROCIDSCHEME);
    if (!aStored.getProcessIDValue ().equals (aReceived.getProcessIDValue ()))
      ret.add (PeppolReportingJsonHelper.JSON_PROCIDVALUE);
    if (!aStored.getTransportProtocol ().equals (aReceived.getTransportProtocol ()))
      ret.add (PeppolReportingJsonHelper.JSON_TRANSPORTID);
    if (!aStored.getC1CountryCode ().equals (aReceived.getC1CountryCode ()))
      ret.add (PeppolReportingJsonHelper.JSON_C1CC);
    if (!Objects.equals (aStored.getC4CountryCode (), aReceived.getC4CountryCode ()))
      ret.add (PeppolReportingJsonHelper.JSON_C4CC);
    if (!aStored.getEndUserID ().equals (aReceived.getEndUserID ()))
      ret.add (PeppolReportingJsonHelper.JSON_ENDUSERID);
    return ret;
  }

  /**
   * @param s
   *        A value sent by a client. May be <code>null</code>.
   * @return The value with every control character (e.g. a line break) replaced by '?', so that it
   *         cannot forge log lines. Never <code>null</code>.
   */
  @NonNull
  @VisibleForTesting
  static String getLogSafe (@Nullable final String s)
  {
    if (s == null)
      return "null";
    final StringBuilder aSB = new StringBuilder (s.length ());
    for (final char c : s.toCharArray ())
      aSB.append (Character.isISOControl (c) ? '?' : c);
    return aSB.toString ();
  }

  @NonNull
  private static String _getReason (@NonNull final RuntimeException ex)
  {
    if (ex instanceof IllegalStateException)
    {
      // PeppolReportingItem.Builder.build: the reason is only logged, not part of the exception
      // (Upstream Tasks U16)
      return "The reporting item is incomplete or has an invalid field";
    }
    final String sMsg = ex.getMessage ();
    return StringHelper.isNotEmpty (sMsg) ? sMsg : ex.getClass ().getSimpleName ();
  }

  /**
   * Log every duplicate as a warning, after the commit, saying whether the content is identical (a
   * normal retry of the AP) or different (Q9).
   */
  private void _logDuplicates (@NonNull final String sSourceID,
                               @NonNull final ICommonsList <CollectorItem> aItems,
                               @NonNull final ICommonsList <String> aDuplicateItemIDs)
  {
    ICommonsMap <String, CollectorItem> aStored;
    try
    {
      aStored = m_aItemMgr.getAllItems (sSourceID, aDuplicateItemIDs);
    }
    catch (final CollectorDBException ex)
    {
      // Only the comparison fails - the items are stored
      LOGGER.warn ("Source '" +
                   sSourceID +
                   "' sent " +
                   aDuplicateItemIDs.size () +
                   " items that are already stored; they could not be compared: " +
                   ex.getMessage ());
      return;
    }

    for (final CollectorItem aItem : aItems)
      if (aDuplicateItemIDs.contains (aItem.getItemID ()))
      {
        final CollectorItem aStoredItem = aStored.get (aItem.getItemID ());
        if (aStoredItem == null)
          LOGGER.warn ("Source '" +
                       sSourceID +
                       "' sent the item '" +
                       getLogSafe (aItem.getItemID ()) +
                       "' again - the stored item could not be read");
        else
        {
          final ICommonsList <String> aDiffs = getDifferingFieldNames (aStoredItem.getItem (), aItem.getItem ());
          if (aDiffs.isEmpty ())
            LOGGER.warn ("Source '" +
                         sSourceID +
                         "' sent the item '" +
                         getLogSafe (aItem.getItemID ()) +
                         "' again - identical content");
          else
            LOGGER.warn ("Source '" +
                         sSourceID +
                         "' sent the item '" +
                         getLogSafe (aItem.getItemID ()) +
                         "' again with different content in the fields " +
                         StringImplode.getImploded (", ", aDiffs) +
                         " - the first stored version is kept");
        }
      }
  }


  /**
   * Notify the items just stored that belong to a period whose latest report was already created,
   * while a replacement is still possible (ADR 0011).
   */
  private void _notifyLateItems (@NonNull final String sSourceID,
                                 @NonNull final ICommonsList <CollectorItem> aToStore,
                                 @NonNull final ICommonsList <String> aDuplicateItemIDs)
  {
    final ICommonsSet <String> aDuplicates = new CommonsHashSet <> (aDuplicateItemIDs);
    final ICommonsMap <YearMonth, MutableInt> aCountPerPeriod = new CommonsHashMap <> ();
    for (final CollectorItem aItem : aToStore)
      if (!aDuplicates.contains (aItem.getItemID ()))
        aCountPerPeriod.computeIfAbsent (YearMonth.from (aItem.getItem ().getExchangeDTUTC ()), k -> new MutableInt (0))
                       .inc ();

    final OffsetDateTime aNow = OffsetDateTime.now (ZoneOffset.UTC);
    for (final Map.Entry <YearMonth, MutableInt> aEntry : aCountPerPeriod.entrySet ())
    {
      final YearMonth aPeriod = aEntry.getKey ();
      if (!RunPlanningHelper.isBeforeDeadline (aPeriod, aNow))
        continue;

      // Only the latest generation of each report type counts
      final ICommonsMap <EPeppolReportType, CollectorRun> aLatestRuns = new CommonsHashMap <> ();
      for (final CollectorRun aRun : m_aRunMgr.getAllRunsOfPeriod (aPeriod))
      {
        final CollectorRun aOther = aLatestRuns.get (aRun.getReportType ());
        if (aOther == null || aRun.getGeneration () > aOther.getGeneration ())
          aLatestRuns.put (aRun.getReportType (), aRun);
      }
      for (final CollectorRun aRun : aLatestRuns.values ())
        if (aRun.getReportID () != null)
          CollectorNotificationManager.getNotifier ()
                                      .onLateItems (aRun.getAsRunInfo (),
                                                    sSourceID,
                                                    aEntry.getValue ().intValue (),
                                                    RunPlanningHelper.getDeadlineEnd (aPeriod));
    }
  }

  @NonNull
  private IngestResult _ingest (@Nullable final String sToken, @NonNull final String sBody)
  {
    // Check 1: the token belongs to an enabled source
    if (StringHelper.isEmpty (sToken))
      return IngestResult.createError (401, IngestResult.ERROR_INVALID_TOKEN);
    final String sTokenHash = SourceTokenHelper.getTokenHash (sToken);
    final CollectorSource aSource = m_aSourceMgr.getSourceOfTokenHash (sTokenHash);
    if (aSource == null ||
        !aSource.isEnabled () ||
        !SourceTokenHelper.isTokenHashEqual (aSource.getTokenHash (), sTokenHash))
    {
      if (aSource != null)
        LOGGER.warn ("Refusing a submission with the token of the disabled source '" + aSource.getSourceID () + "'");
      return IngestResult.createError (401, IngestResult.ERROR_INVALID_TOKEN);
    }
    final String sSourceID = aSource.getSourceID ();

    // Check 2: the envelope can be parsed and has version 1
    final IJson aJson = JsonReader.readFromString (sBody);
    if (aJson == null || !aJson.isObject ())
      return IngestResult.createError (400, "The request body is not a JSON object");
    final IJsonObject aEnvelope = aJson.getAsObject ();
    final int nVersion = aEnvelope.getAsInt (PeppolReportingEnvelopeJsonHelper.JSON_VERSION, -1);
    if (nVersion != PeppolReportingEnvelopeJsonHelper.JSON_VERSION_1)
      return IngestResult.createError (400, "The envelope version " + nVersion + " is not supported");
    final String sEnvSeatID = aEnvelope.getAsString (PeppolReportingEnvelopeJsonHelper.JSON_SEATID);
    if (StringHelper.isEmpty (sEnvSeatID))
      return IngestResult.createError (400,
                                       "The envelope is missing the field '" +
                                            PeppolReportingEnvelopeJsonHelper.JSON_SEATID +
                                            "'");
    final String sEnvSourceID = aEnvelope.getAsString (PeppolReportingEnvelopeJsonHelper.JSON_SOURCEID);
    if (StringHelper.isEmpty (sEnvSourceID))
      return IngestResult.createError (400,
                                       "The envelope is missing the field '" +
                                            PeppolReportingEnvelopeJsonHelper.JSON_SOURCEID +
                                            "'");

    // Check 3: the source ID is the one of the token
    if (!sEnvSourceID.equals (sSourceID))
    {
      LOGGER.warn ("Source '" + sSourceID + "' submitted an envelope for the source ID '" + getLogSafe (sEnvSourceID) + "'");
      return IngestResult.createError (403,
                                       "The source ID '" + sEnvSourceID + "' does not belong to the provided token");
    }

    // Check 4: the Seat ID is the one of the deployment, compared as the client does
    if (!sEnvSeatID.equalsIgnoreCase (m_sSeatID))
      return IngestResult.createError (400,
                                       "The Seat ID '" +
                                            sEnvSeatID +
                                            "' is not the Seat ID '" +
                                            m_sSeatID +
                                            "' of this collector");

    final IJsonArray aData = aEnvelope.getAsArray (PeppolReportingEnvelopeJsonHelper.JSON_DATA);
    if (aData == null || aData.isEmpty ())
      return IngestResult.createError (400,
                                       "The envelope is missing the non-empty array field '" +
                                            PeppolReportingEnvelopeJsonHelper.JSON_DATA +
                                            "'");
    if (aData.size () > PeppolReportingEnvelope.MAX_ITEMS)
      return IngestResult.createError (400,
                                       "The envelope contains " +
                                            aData.size () +
                                            " items but at most " +
                                            PeppolReportingEnvelope.MAX_ITEMS +
                                            " are allowed");

    // Check 5: every item can be parsed, is complete and belongs to the Seat ID
    final ICommonsList <PeppolReportingItemWithID> aItems = new CommonsArrayList <> ();
    final ICommonsList <Integer> aItemVersions = new CommonsArrayList <> ();
    final ICommonsList <PeppolReportingRejectedItem> aRejected = new CommonsArrayList <> ();
    for (final IJson aEntry : aData)
    {
      if (!aEntry.isObject ())
        return IngestResult.createError (400,
                                         "The array field '" +
                                              PeppolReportingEnvelopeJsonHelper.JSON_DATA +
                                              "' may only contain objects");
      final IJsonObject aEntryObj = aEntry.getAsObject ();
      final String sItemID = aEntryObj.getAsString (PeppolReportingEnvelopeJsonHelper.JSON_ID);
      if (StringHelper.isEmpty (sItemID))
        return IngestResult.createError (400,
                                         "A reporting item is missing the field '" +
                                              PeppolReportingEnvelopeJsonHelper.JSON_ID +
                                              "'");

      final PeppolReportingItemWithID aItem;
      try
      {
        aItem = PeppolReportingEnvelopeJsonHelper.toDomainItem (aEntryObj);
      }
      catch (final RuntimeException ex)
      {
        aRejected.add (new PeppolReportingRejectedItem (sItemID, _getReason (ex)));
        continue;
      }

      final String sRspID = aItem.getReportingItem ().getReportingServiceProviderID ();
      if (!sRspID.equalsIgnoreCase (m_sSeatID))
      {
        aRejected.add (new PeppolReportingRejectedItem (sItemID,
                                                        "The reporting service provider '" +
                                                                 sRspID +
                                                                 "' (C2 when sending, C3 when receiving) is not the Seat ID '" +
                                                                 m_sSeatID +
                                                                 "' of this collector"));
        continue;
      }
      aItems.add (aItem);
      final IJsonObject aItemObj = aEntryObj.getAsObject (PeppolReportingEnvelopeJsonHelper.JSON_ITEM);
      aItemVersions.add (Integer.valueOf (aItemObj.getAsInt (PeppolReportingJsonHelper.JSON_VERSION, -1)));
    }
    if (aRejected.isNotEmpty ())
    {
      LOGGER.warn ("Rejecting the envelope of source '" +
                   sSourceID +
                   "': " +
                   aRejected.size () +
                   " of " +
                   aData.size () +
                   " items are invalid");
      return IngestResult.createResponse (PeppolReportingSubmissionResponse.createRejected (aRejected));
    }

    // The remaining limits (lengths, unique item IDs) are those of the envelope class
    try
    {
      new PeppolReportingEnvelope (sEnvSeatID, sEnvSourceID, aItems);
    }
    catch (final IllegalArgumentException ex)
    {
      return IngestResult.createError (400, ex.getMessage ());
    }

    // Items with a document type that is not eligible are skipped, not rejected (Q8)
    final ICommonsList <CollectorItem> aToStore = new CommonsArrayList <> ();
    OffsetDateTime aMaxExchangeDT = null;
    for (int i = 0; i < aItems.size (); ++i)
    {
      final PeppolReportingItemWithID aItemWithID = aItems.get (i);
      final PeppolReportingItem aItem = aItemWithID.getReportingItem ();
      if (!PeppolReportingHelper.isDocumentTypeEligableForReporting (aItem.getDocTypeIDScheme (),
                                                                     aItem.getDocTypeIDValue ()))
      {
        LOGGER.warn ("Skipping the item '" +
                     getLogSafe (aItemWithID.getItemID ()) +
                     "' of source '" +
                     sSourceID +
                     "', as the document type is not eligible for reporting (" +
                     CIdentifier.getURIEncoded (aItem.getDocTypeIDScheme (), aItem.getDocTypeIDValue ()) +
                     ")");
        continue;
      }
      aToStore.add (new CollectorItem (aItemWithID.getItemID (), aItem, aItemVersions.get (i).intValue ()));
      if (aMaxExchangeDT == null || aItem.getExchangeDTUTC ().isAfter (aMaxExchangeDT))
        aMaxExchangeDT = aItem.getExchangeDTUTC ();
    }

    int nAccepted = 0;
    ICommonsList <String> aDuplicateItemIDs = new CommonsArrayList <> ();
    if (aToStore.isNotEmpty ())
    {
      final StoreItemsResult aStoreResult = m_aItemMgr.storeItems (sSourceID, aToStore);
      if (aStoreResult == null)
        return IngestResult.createEmpty (503);
      nAccepted = aStoreResult.getInsertedCount ();
      aDuplicateItemIDs = aStoreResult.getAllDuplicateItemIDs ();
    }

    // After the commit
    if (aDuplicateItemIDs.isNotEmpty ())
      _logDuplicates (sSourceID, aToStore, aDuplicateItemIDs);
    if (m_aSourceMgr.updateLastSubmission (sSourceID, nAccepted > 0 ? aMaxExchangeDT : null).isUnchanged ())
      LOGGER.warn ("Failed to remember the last submission of source '" + sSourceID + "'");

    CollectorNotificationManager.getLifecycle ()
                                .onEnvelopeStored (sSourceID,
                                                   nAccepted,
                                                   aDuplicateItemIDs.size (),
                                                   aItems.size () - aToStore.size ());
    if (nAccepted > 0 && CollectorNotificationManager.hasNotificationHandlers ())
      try
      {
        _notifyLateItems (sSourceID, aToStore, aDuplicateItemIDs);
      }
      catch (final CollectorDBException ex)
      {
        // The items are stored - the submission is accepted all the same
        LOGGER.warn ("Failed to find the late items of the envelope of source '" + sSourceID + "': " + ex.getMessage ());
      }

    if (LOGGER.isDebugEnabled ())
      LOGGER.debug ("Source '" +
                    sSourceID +
                    "': " +
                    nAccepted +
                    " items stored, " +
                    aDuplicateItemIDs.size () +
                    " duplicates");
    return IngestResult.createResponse (PeppolReportingSubmissionResponse.createAccepted (nAccepted,
                                                                                          aDuplicateItemIDs.size ()));
  }

  /**
   * Check and store one envelope.
   *
   * @param sToken
   *        The value of the HTTP header <code>X-Token</code>. May be <code>null</code>.
   * @param sBody
   *        The request body. May not be <code>null</code>.
   * @return The result to send back. Never <code>null</code>.
   */
  @NonNull
  public IngestResult ingest (@Nullable final String sToken, @NonNull final String sBody)
  {
    ValueEnforcer.notNull (sBody, "Body");
    try
    {
      return _ingest (sToken, sBody);
    }
    catch (final CollectorDBException ex)
    {
      LOGGER.error ("The database is not available for the ingest API: " + ex.getMessage ());
      return IngestResult.createEmpty (503);
    }
  }
}
