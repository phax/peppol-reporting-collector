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

import java.util.Locale;

import org.jspecify.annotations.NonNull;

import com.helger.html.hc.IHCNode;
import com.helger.html.hc.html.IHCElement;
import com.helger.html.hc.html.grouping.HCDiv;
import com.helger.html.hc.html.textlevel.HCSpan;
import com.helger.html.hc.html.textlevel.HCStrong;
import com.helger.html.hc.impl.HCNodeList;
import com.helger.photon.app.url.LinkHelper;
import com.helger.photon.bootstrap5.CBootstrapCSS;
import com.helger.photon.bootstrap5.button.BootstrapLinkButton;
import com.helger.photon.bootstrap5.button.EBootstrapButtonType;
import com.helger.photon.bootstrap5.breadcrumb.BootstrapBreadcrumb;
import com.helger.photon.bootstrap5.breadcrumb.BootstrapBreadcrumbProvider;
import com.helger.peppol.reportingcollector.config.CApp;
import com.helger.photon.bootstrap5.grid.BootstrapCol;
import com.helger.photon.bootstrap5.grid.BootstrapGridSpec;
import com.helger.photon.bootstrap5.grid.BootstrapRow;
import com.helger.photon.bootstrap5.layout.BootstrapContainer;
import com.helger.photon.bootstrap5.navbar.BootstrapNavbar;
import com.helger.photon.bootstrap5.navbar.BootstrapNavbarToggleable;
import com.helger.photon.bootstrap5.uictrls.ext.BootstrapMenuItemRenderer;
import com.helger.photon.bootstrap5.uictrls.ext.BootstrapPageRenderer;
import com.helger.photon.core.EPhotonCoreText;
import com.helger.photon.core.execcontext.ILayoutExecutionContext;
import com.helger.photon.core.execcontext.ISimpleWebExecutionContext;
import com.helger.photon.core.html.CLayout;
import com.helger.photon.core.servlet.LogoutServlet;
import com.helger.photon.security.user.IUser;
import com.helger.photon.security.util.SecurityHelper;
import com.helger.url.ISimpleURL;
import com.helger.web.scope.IRequestWebScopeWithoutResponse;

/**
 * The viewport renderer (menu + content area)
 *
 * @author Philip Helger
 */
public final class AppRendererSecure
{
  private AppRendererSecure ()
  {}

  @NonNull
  private static IHCNode _getNavbar (@NonNull final ISimpleWebExecutionContext aSWEC)
  {
    final Locale aDisplayLocale = aSWEC.getDisplayLocale ();
    final IRequestWebScopeWithoutResponse aRequestScope = aSWEC.getRequestScope ();

    final ISimpleURL aLinkToStartPage = aSWEC.getLinkToMenuItem (aSWEC.getMenuTree ().getDefaultMenuItemID ());

    final BootstrapNavbar aNavbar = new BootstrapNavbar ();
    aNavbar.addBrand (new HCSpan ().addChild (CApp.getApplicationTitle ()), aLinkToStartPage);

    // Everything right of the brand is right aligned and collapses on small screens
    final BootstrapNavbarToggleable aToggleable = aNavbar.addAndReturnToggleable ();
    final IUser aUser = aSWEC.getLoggedInUser ();
    aToggleable.addAndReturnText ()
               .addClasses (CBootstrapCSS.MS_AUTO, CBootstrapCSS.ME_3)
               .addChild ("Logged in as ")
               .addChild (new HCStrong ().addChild (SecurityHelper.getUserDisplayName (aUser, aDisplayLocale)));

    // Logout as the last element on the far right
    aToggleable.addChild (new BootstrapLinkButton (EBootstrapButtonType.OUTLINE_SECONDARY).setHref (LinkHelper.getURLWithContext (aRequestScope,
                                                                                                                                  LogoutServlet.SERVLET_DEFAULT_PATH))
                                                                                          .addChild (EPhotonCoreText.LOGIN_LOGOUT.getDisplayText (aDisplayLocale)));

    return aNavbar;
  }

  @NonNull
  public static IHCElement <?> getMenuContent (@NonNull final ILayoutExecutionContext aLEC)
  {
    return BootstrapMenuItemRenderer.createSideBarMenu (aLEC);
  }

  @NonNull
  public static IHCNode getContent (@NonNull final ILayoutExecutionContext aLEC)
  {
    final HCNodeList ret = new HCNodeList ();

    // Header
    ret.addChild (_getNavbar (aLEC));

    final BootstrapContainer aOuterContainer = ret.addAndReturnChild (new BootstrapContainer ().setFluid (true));

    // Breadcrumbs
    {
      final BootstrapBreadcrumb aBreadcrumbs = BootstrapBreadcrumbProvider.createBreadcrumb (aLEC);
      aBreadcrumbs.addClasses (CBootstrapCSS.D_NONE, CBootstrapCSS.D_SM_BLOCK);
      aOuterContainer.addChild (aBreadcrumbs);
    }

    // Content
    {
      final BootstrapRow aRow = aOuterContainer.addAndReturnChild (new BootstrapRow ());
      final BootstrapCol aCol1 = aRow.createColumn (BootstrapGridSpec.builder ().xs (12).md (4).xl (3).build ());
      final BootstrapCol aCol2 = aRow.createColumn (BootstrapGridSpec.builder ().xs (12).md (8).xl (9).build ());

      // left
      // We need a wrapper span for easy AJAX content replacement
      aCol1.addChild (new HCSpan ().setID (CLayout.LAYOUT_AREAID_MENU).addChild (getMenuContent (aLEC)));
      aCol1.addChild (new HCDiv ().setID (CLayout.LAYOUT_AREAID_SPECIAL));

      // content - determine is exactly same as for view
      aCol2.addChild (BootstrapPageRenderer.getPageContent (aLEC));
    }

    return ret;
  }
}
