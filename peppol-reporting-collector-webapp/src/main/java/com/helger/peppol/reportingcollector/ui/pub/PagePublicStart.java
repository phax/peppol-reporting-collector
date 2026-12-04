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
package com.helger.peppol.reportingcollector.ui.pub;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.Nonempty;
import com.helger.html.hc.html.textlevel.HCA;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.peppol.reportingcollector.ui.AbstractAppWebPage;
import com.helger.photon.app.url.LinkHelper;
import com.helger.photon.uicore.page.WebPageExecutionContext;
import com.helger.url.SimpleURL;

/**
 * The only public page: it points to the secure application.
 *
 * @author Philip Helger
 */
public final class PagePublicStart extends AbstractAppWebPage
{
  public PagePublicStart (@NonNull @Nonempty final String sID)
  {
    super (sID, "Start");
  }

  @Override
  protected void fillContent (@NonNull final WebPageExecutionContext aWPEC)
  {
    final HCNodeList aNodeList = aWPEC.getNodeList ();
    aNodeList.addChild (p ("Collects the Peppol Reporting items of the Access Points of one service provider and creates the monthly TSR and EUSR."));
    aNodeList.addChild (p ().addChild (new HCA (new SimpleURL (LinkHelper.getURLWithContext (aWPEC.getRequestScope (),
                                                                                             "/secure"))).addChild ("Log in")));
  }
}
