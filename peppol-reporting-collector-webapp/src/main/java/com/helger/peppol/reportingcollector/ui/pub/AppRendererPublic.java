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

import com.helger.html.hc.IHCNode;
import com.helger.html.hc.html.textlevel.HCSpan;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.photon.bootstrap5.layout.BootstrapContainer;
import com.helger.photon.bootstrap5.navbar.BootstrapNavbar;
import com.helger.photon.bootstrap5.navbar.EBootstrapNavbarExpandType;
import com.helger.photon.bootstrap5.uictrls.ext.BootstrapPageRenderer;
import com.helger.photon.core.execcontext.ILayoutExecutionContext;
import com.helger.url.ISimpleURL;

/**
 * The viewport renderer of the public application (header + content area).
 *
 * @author Philip Helger
 */
public final class AppRendererPublic
{
  private AppRendererPublic ()
  {}

  @NonNull
  private static BootstrapNavbar _getNavbar (@NonNull final ILayoutExecutionContext aLEC)
  {
    final ISimpleURL aLinkToStartPage = aLEC.getLinkToMenuItem (aLEC.getMenuTree ().getDefaultMenuItemID ());

    final BootstrapNavbar aNavbar = new BootstrapNavbar ().setExpand (EBootstrapNavbarExpandType.EXPAND_MD);
    aNavbar.addBrand (new HCSpan ().addChild (CApp.getApplicationTitle ()), aLinkToStartPage);
    return aNavbar;
  }

  @NonNull
  public static IHCNode getContent (@NonNull final ILayoutExecutionContext aLEC)
  {
    final HCNodeList ret = new HCNodeList ();

    // Header
    ret.addChild (_getNavbar (aLEC));

    // Content
    final BootstrapContainer aOuterContainer = ret.addAndReturnChild (new BootstrapContainer ().setFluid (true));
    aOuterContainer.addChild (BootstrapPageRenderer.getPageContent (aLEC));
    return ret;
  }
}
