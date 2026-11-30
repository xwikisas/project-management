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
package com.xwiki.projectmanagement.test.openproject;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.xwiki.livedata.test.po.TableLayoutElement;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.rest.model.jaxb.Page;
import org.xwiki.test.docker.junit5.TestReference;
import org.xwiki.test.docker.junit5.UITest;
import org.xwiki.test.ui.TestUtils;
import org.xwiki.test.ui.po.editor.WYSIWYGEditPage;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test the filter presets that can be used by the OpenProject macros.
 *
 * @version $Id$
 */
@UITest(
    properties = {
        AbstractOpenProjectIT.XWIKI_PROPERTIES_PROPERTY,
        AbstractOpenProjectIT.PLUGINS_PROPERTY
    },
    extraJARs = {
        AbstractOpenProjectIT.JYTHON_JAR,
        AbstractOpenProjectIT.SCHEDULER_API_JAR,
        AbstractOpenProjectIT.EXTENSION_INDEX_JAR,
        AbstractOpenProjectIT.FLAVOR_API_JAR,
        AbstractOpenProjectIT.CVSS_CALCULATOR_JAR
    }
)
public class OpenProjectPresetIT extends AbstractOpenProjectIT
{
    private static final String PRESET_CLASS = "ProjectManagement.Code.Presets.PresetClass";

    // Filters that are displayed using a suggest input are not expected to work in the preset editor.
    private static final String SUMMARY = "summary";

    private static final String SUBJECT_COLUMN = "Subject";

    @Test
    @Order(1)
    void listPresetLifecycle(TestUtils setup, TestReference testReference) throws Exception
    {
        String presetName = "Speakers list preset";

        // The presets aren't part of the form that saves the settings of the administration section, so that pressing
        // Enter in their Live Data filters doesn't act on that form.
        OpenProjectAdminPage adminPage = OpenProjectAdminPage.gotoPage();
        assertFalse(adminPage.arePresetsInsideForm());

        // Create the preset from the administration section. The name is mandatory.
        PresetCreateModal createModal = adminPage.clickCreatePreset();
        // The name is checked when the button is clicked, so the modal is still displayed afterwards.
        assertTrue(createModal.clickCreateWithoutName().isDisplayed());
        PresetEditPage editPage = createModal.setName(presetName).setChartPreset(false).create();
        assertEquals(presetName, editPage.getName());
        String presetId = editPage.getPresetId();
        editPage.getFilterBuilders().get(0).addFilter(SUMMARY).typeValue("speakers");
        PresetViewPage viewPage = editPage.clickSaveAndViewPreset();

        // The saved filters are displayed, but they can't be changed.
        assertFalse(viewPage.isChartPreset());
        List<FilterBuilderParameter> builders = viewPage.getFilterBuilders();
        assertEquals(1, builders.size());
        assertTrue(builders.get(0).isReadOnly());
        assertEquals(1, builders.get(0).getFilters().size());
        DocumentReference presetReference =
            new DocumentReference(setup.resolveDocumentReference(viewPage.getPresetReference()));

        // The preset is listed in the administration section.
        assertEquals("No", OpenProjectAdminPage.gotoPage().getListedPresetChartFlag(presetName));

        // The preset page is hidden, so that it doesn't show up in the navigation tree, but it's still listed for the
        // administrators who don't display the hidden pages (superadmin always displays them).
        assertTrue(setup.rest().<Page>get(presetReference).isHidden());
        setup.createAdminUser();
        setup.loginAsAdmin();
        assertEquals("No", OpenProjectAdminPage.gotoPageIgnoringLock().getListedPresetChartFlag(presetName));
        OpenProjectAdminPage.releaseLocks();
        setup.loginAsSuperAdmin();

        // Use the preset in a macro.
        setup.deletePage(testReference);
        OpenProjectMacroEditModal macroModal = new OpenProjectMacroEditModal(setup, testReference);
        selectInstanceFromModal(macroModal, CONNECTION_ID);
        WYSIWYGEditPage wysiwygEditPage = macroModal.getEditPage();
        macroModal.clickMore();
        List<String> presetOptions = macroModal.getPresetOptions();
        assertThat(presetOptions, hasItem(presetName));
        macroModal.selectPreset(presetName);
        macroModal.clickSubmit();
        TableLayoutElement ld = saveAndGetFirstOPMacro(wysiwygEditPage);
        assertSubjectsContain(ld, "speakers");
        assertEquals("Entries 1 - 1 out of 1",
            getPaginationEntriesText(new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0)));

        // The preset is still selected when editing the macro.
        macroModal = new OpenProjectMacroEditModal(setup, testReference);
        macroModal.clickMore();
        assertEquals(presetName, macroModal.getSelectedPreset());
        macroModal.clickSubmit();
        macroModal.getEditPage().clickSaveAndView();

        // The macro uses the updated preset filters.
        setup.gotoPage(presetReference, "edit");
        editPage = new PresetEditPage();
        editPage.getFilterBuilders().get(0).getFilters().get(0).typeValue("sp");
        editPage.clickSaveAndViewPreset();
        setup.gotoPage(testReference);
        OpenProjectMacroElement macro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);
        assertEquals("Entries 1 - 3 out of 3", getPaginationEntriesText(macro));
        assertSubjectsContain(macro.getLivedata().getTableLayout(), "sp");

        // The filters and the preset are alternatives in the macro editor, so a macro having both can only be written
        // in wiki syntax. The macro filters narrow down the preset: of the two work packages they keep, only one
        // matches the preset.
        String speakersId = getWorkPackageId("~", "speakers");
        String otherId = getWorkPackageId("!~", "sp");
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" id=\"presetCombination\" "
            + "presetId=\"%s\" filters=\"{~\"query~\":{~\"filters~\":[{~\"property~\":~\"identifier~\","
            + "~\"constraints~\":[{~\"operator~\":~\"equals~\",~\"value~\":~\"%s~\"},"
            + "{~\"operator~\":~\"equals~\",~\"value~\":~\"%s~\"}]}]}}\"/}}", CONNECTION_ID, presetId, speakersId,
            otherId));
        macro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);
        assertEquals("Entries 1 - 1 out of 1", getPaginationEntriesText(macro));
        assertSubjectsContain(macro.getLivedata().getTableLayout(), "speakers");

        // The macro displays an error once the preset is deleted.
        setup.deletePage(presetReference);
        setup.gotoPage(testReference);
        List<String> errors = new ViewPageWithOpenProjectMacro().waitForMacroErrors(1);
        assertThat(errors.get(0), containsString(String.format("There is no preset with id [%s].", presetId)));
    }

    @Test
    @Order(2)
    void chartPresetWithMultipleDatasets(TestUtils setup, TestReference testReference)
    {
        // A list preset, which should not be proposed by the chart macro.
        String listPresetName = "List preset hidden from charts";
        DocumentReference listPresetReference =
            new DocumentReference("ListPreset", testReference.getLastSpaceReference());
        setup.deletePage(listPresetReference);
        setup.createPage(listPresetReference, "");
        setup.addObject(listPresetReference, PRESET_CLASS, "id", "900001", "name", listPresetName, "client",
            "openproject", "isMultiple", "0", "filter", "{\"query\":{\"filters\":[]}}");

        // Create a chart preset with one dataset per filter.
        String chartPresetName = "Two datasets chart preset";
        PresetEditPage editPage = OpenProjectAdminPage.gotoPage().clickCreatePreset().setName(chartPresetName)
            .setChartPreset(true).create();
        List<FilterBuilderParameter> builders = editPage.getFilterBuilders();
        assertEquals(1, builders.size());
        // The last series can't be removed, since a new series is a copy of an existing one.
        assertFalse(builders.get(0).isRemovable());
        builders.get(0).addFilter(SUMMARY).typeValue("speakers");
        // Pressing Enter in a filter doesn't add a series.
        editPage.pressEnter(editPage.addDataset().addFilter(SUMMARY).typeValue("sp"));
        assertEquals(2, editPage.getFilterBuilders().size());
        assertTrue(editPage.getFilterBuilders().stream().allMatch(FilterBuilderParameter::isRemovable));
        PresetViewPage viewPage = editPage.clickSaveAndViewPreset();

        assertTrue(viewPage.isChartPreset());
        builders = viewPage.getFilterBuilders();
        assertEquals(2, builders.size());
        assertEquals("Series 1", builders.get(0).getTitle());
        assertEquals("Series 2", builders.get(1).getTitle());
        assertTrue(builders.stream().allMatch(FilterBuilderParameter::isReadOnly));

        // The chart macro proposes only the chart presets and displays one dataset per preset filter.
        setup.deletePage(testReference);
        OpenProjectChartMacroEditModal modal = new OpenProjectChartMacroEditModal(setup, testReference);
        modal.selectInstance(CONNECTION_ID);
        modal.clickMore();
        List<String> presetOptions = modal.getPresetOptions();
        assertThat(presetOptions, hasItem(chartPresetName));
        assertThat(presetOptions, not(hasItem(listPresetName)));
        modal.selectPreset(chartPresetName);
        modal.clickSubmit();
        modal.getEditPage().clickSaveAndView();

        assertEquals(2, new ChartJSCanvas().getDatasetCount());
    }

    @Test
    @Order(3)
    void invalidPresetIds(TestUtils setup, TestReference testReference)
    {
        setup.createPage(testReference, String.format("{{openproject instance=\"%1$s\" presetId=\"abc\"/}}%n%n"
            + "{{openproject instance=\"%1$s\" presetId=\"999999\"/}}%n%n"
            + "{{openprojectchart instance=\"%1$s\" presetId=\"abc\"/}}%n%n"
            + "{{openprojectchart instance=\"%1$s\" presetId=\"999999\"/}}", CONNECTION_ID));
        setup.gotoPage(testReference);

        List<String> errors = new ViewPageWithOpenProjectMacro().waitForMacroErrors(4);
        assertEquals(4, errors.size(), errors.toString());
        // The failures of the macros rendered asynchronously are displayed like those of the other macros.
        assertThat(errors.get(0), startsWith("Failed to execute the [openproject] macro."));
        assertThat(errors.get(0), containsString("The preset id should be a number."));
        assertThat(errors.get(1), containsString("There is no preset with id [999999]."));
        assertThat(errors.get(2), startsWith("Failed to execute the [openprojectchart] macro."));
        assertThat(errors.get(2), containsString("The preset id should be a number."));
        assertThat(errors.get(3), containsString("There is no preset with id [999999]."));
    }

    @Test
    @Order(4)
    void presetUsedOnlyIfTheContentAuthorCanViewIt(TestUtils setup, TestReference testReference) throws Exception
    {
        // Far from the ids given to the presets created by the other tests, so that no other preset has it.
        String presetId = "990001";
        String userName = "PresetRightsEditor";
        DocumentReference presetReference =
            new DocumentReference("RestrictedPreset", testReference.getLastSpaceReference());
        DocumentReference adminPage = new DocumentReference("AdminPage", testReference.getLastSpaceReference());
        DocumentReference editorPage = new DocumentReference("EditorPage", testReference.getLastSpaceReference());
        String macro = String.format("{{openproject instance=\"%s\" id=\"restrictedPreset\" presetId=\"%s\" "
            + "properties=\"identifier,summary,status\"/}}", CONNECTION_ID, presetId);
        // The preset filters the new work packages. Guests see the public ones, like anonymous OpenProject users.
        String newStatus = this.openProject.getApiResource("/statuses/1").get("name").asText().toLowerCase();
        int newCount = this.openProject.getApiResource("/work_packages?pageSize=1&filters=" + URLEncoder.encode(
            "[{\"status\":{\"operator\":\"=\",\"values\":[\"1\"]}}]", StandardCharsets.UTF_8)).get("total").asInt();

        // A preset saved by an administrator, that guests and the editor can't view.
        setup.createUser(userName, "pass", null);
        setup.deletePage(presetReference);
        setup.createPage(presetReference, "");
        setup.addObject(presetReference, PRESET_CLASS, "id", presetId, "name", "Restricted preset", "client",
            "openproject", "isMultiple", "0", "filter", "{\"query\":{\"filters\":[{\"property\":\"status\","
                + "\"constraints\":[{\"operator\":\"equals\",\"value\":\"1\"}]}]}}");
        setup.setRights(presetReference, "", "XWiki.XWikiGuest,XWiki." + userName, "view", false);
        setup.createPage(adminPage, macro);

        enablePublicData(setup);
        // Guests see the result of the preset used on a page saved by someone who can view it.
        setup.forceGuestUser();
        setup.gotoPage(adminPage);
        OpenProjectMacroElement guestMacro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);
        assertEquals(String.format("Entries 1 - %d out of %d", Math.min(25, newCount), newCount),
            getPaginationEntriesText(guestMacro));
        List<String> statuses = guestMacro.getColumnValues("Status");
        statuses.forEach(status -> assertEquals(newStatus, status.toLowerCase(), statuses.toString()));

        // The preset is not used on a page saved by someone who can't view it, whoever views the page.
        setup.login(userName, "pass");
        setup.createPage(editorPage, macro);
        List<String> errors = new ViewPageWithOpenProjectMacro().waitForMacroErrors(1);
        assertThat(errors.get(0), containsString(String.format("There is no preset with id [%s].", presetId)));

        switchToSuperAdmin(setup);
        setup.gotoPage(editorPage);
        errors = new ViewPageWithOpenProjectMacro().waitForMacroErrors(1);
        assertThat(errors.get(0), containsString(String.format("There is no preset with id [%s].", presetId)));
    }

    private static void assertSubjectsContain(TableLayoutElement ld, String text)
    {
        for (int i = 1; i <= ld.countRows(); i++) {
            String subject = ld.getCell(SUBJECT_COLUMN, i).getText();
            assertThat(subject.toLowerCase(), containsString(text));
        }
    }

    /**
     * @return the id of a work package whose subject matches the given OpenProject operator and value
     */
    private String getWorkPackageId(String operator, String subject) throws Exception
    {
        String filters =
            String.format("[{\"subject\":{\"operator\":\"%s\",\"values\":[\"%s\"]}}]", operator, subject);
        return this.openProject.getApiResource("/work_packages?pageSize=1&filters="
            + URLEncoder.encode(filters, StandardCharsets.UTF_8)).get("_embedded").get("elements").get(0).get("id")
            .asText();
    }
}
