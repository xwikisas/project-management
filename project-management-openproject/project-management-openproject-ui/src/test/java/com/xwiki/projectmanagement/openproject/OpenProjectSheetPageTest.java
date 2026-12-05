/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package com.xwiki.projectmanagement.openproject;

import java.util.List;
import java.util.stream.Collectors;

import javax.inject.Named;

import org.jsoup.Jsoup;
import org.jsoup.nodes.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.rendering.internal.macro.html.HTMLMacro;
import org.xwiki.script.service.ScriptService;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.page.HTML50ComponentList;
import org.xwiki.test.page.PageTest;
import org.xwiki.test.page.XWikiSyntax21ComponentList;

import com.xwiki.licensing.script.LicensingScriptService;
import com.xwiki.licensing.script.LicensorScriptService;
import com.xwiki.projectmanagement.openproject.script.OpenProjectScriptService;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Page test for {@code OpenProject.Code.OpenProjectSheet}, the administration of the OpenProject connections.
 *
 * @version $Id$
 */
@HTML50ComponentList
@XWikiSyntax21ComponentList
@ComponentList(HTMLMacro.class)
class OpenProjectSheetPageTest extends PageTest
{
    @MockComponent(classToMock = LicensingScriptService.class)
    @Named("licensing")
    private ScriptService licensingScriptService;

    @MockComponent(classToMock = OpenProjectScriptService.class)
    @Named("openproject")
    private ScriptService openProjectScriptService;

    @BeforeEach
    void setUp()
    {
        LicensorScriptService licensor = mock(LicensorScriptService.class);
        when(licensor.hasLicensureForEntity(any())).thenReturn(true);
        doReturn(licensor).when((LicensingScriptService) this.licensingScriptService).get("licensor");
    }

    private Document renderSheet() throws Exception
    {
        // The connections are managed by the administrators.
        registerVelocityTool("hasAdmin", true);
        return Jsoup.parse(renderPage(new DocumentReference("xwiki", List.of("OpenProject", "Code"),
            "OpenProjectSheet")));
    }

    private static List<String> getAccessModes(Document sheet, String selector)
    {
        return sheet.select("input[name=access-mode]" + selector).stream().map(input -> input.attr("value"))
            .collect(Collectors.toList());
    }

    @Test
    void accessModesWithTheOpenProjectAccountsFeature() throws Exception
    {
        when(((OpenProjectScriptService) this.openProjectScriptService).isUserAccountsAvailable()).thenReturn(true);

        Document sheet = renderSheet();

        assertEquals(List.of("USER_ACCOUNTS", "PUBLIC_DATA_AND_USER_ACCOUNTS", "PUBLIC_DATA"),
            getAccessModes(sheet, ":not([disabled])"));
        assertEquals(List.of("USER_ACCOUNTS"), getAccessModes(sheet, "[checked]"));
        assertTrue(sheet.select("#access-mode-unavailable-hint").isEmpty());
    }

    @Test
    void accessModesWithoutTheOpenProjectAccountsFeature() throws Exception
    {
        Document sheet = renderSheet();

        // The users can't connect their OpenProject account: the connections can only show the public data. The other
        // access modes are kept for the connections that have them.
        assertEquals(List.of("USER_ACCOUNTS", "PUBLIC_DATA_AND_USER_ACCOUNTS"), getAccessModes(sheet, "[disabled]"));
        assertEquals(List.of("PUBLIC_DATA"), getAccessModes(sheet, "[checked]"));
        assertEquals("openproject.config.userAccountsUnavailable", sheet.selectFirst("#access-mode-unavailable-hint")
            .text());
    }
}
