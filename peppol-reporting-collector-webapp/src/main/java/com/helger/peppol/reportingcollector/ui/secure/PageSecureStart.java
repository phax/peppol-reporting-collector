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
package com.helger.peppol.reportingcollector.ui.secure;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.html.hc.html.textlevel.HCA;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.peppol.reportingcollector.api.CCollectorVersion;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.peppol.reportingcollector.ui.AbstractAppWebPage;
import com.helger.photon.security.mgr.PhotonSecurityManager;
import com.helger.photon.security.user.IUser;
import com.helger.photon.uicore.page.WebPageExecutionContext;

/**
 * The start page of the secure application. It becomes the dashboard in phase 7.
 *
 * @author Philip Helger
 */
public final class PageSecureStart extends AbstractAppWebPage
{
  public PageSecureStart (@NonNull @Nonempty final String sID)
  {
    super (sID, "Start");
  }

  @Override
  protected void fillContent (@NonNull final WebPageExecutionContext aWPEC)
  {
    final HCNodeList aNodeList = aWPEC.getNodeList ();

    // Warn as long as the predefined administrator still uses the default password
    final IUser aUser = aWPEC.getLoggedInUser ();
    if (aUser != null &&
        CApp.USER_ADMINISTRATOR_ID.equals (aUser.getID ()) &&
        PhotonSecurityManager.getUserMgr ()
                             .areUserIDAndPasswordValid (aUser.getID (), CApp.USER_ADMINISTRATOR_PASSWORD))
    {
      aNodeList.addChild (warn ("The administrator still uses the default password. ").addChild (new HCA (aWPEC.getLinkToMenuItem (CMenuSecure.MENU_ACCOUNT_CHANGE_PASSWORD)).addChild ("Change it now"))
                                                                                      .addChild ("."));
    }
    aNodeList.addChild (p ("Welcome to the Peppol Reporting Collector."));
    aNodeList.addChild (p ("Version " +
                           CCollectorVersion.BUILD_VERSION +
                           ", built " +
                           CCollectorVersion.BUILD_TIMESTAMP));
  }
}
