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
import java.text.SimpleDateFormat;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;

import javax.naming.OperationNotSupportedException;

import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.Keys;
import org.xwiki.edit.test.po.InplaceEditablePage;
import org.xwiki.livedata.test.po.TableLayoutElement;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.rest.model.jaxb.Page;
import org.xwiki.test.docker.junit5.TestReference;
import org.xwiki.test.docker.junit5.UITest;
import org.xwiki.test.ui.TestUtils;
import org.xwiki.test.ui.po.editor.WYSIWYGEditPage;

import com.fasterxml.jackson.databind.JsonNode;
import com.xwiki.projectmanagement.test.openproject.WorkItemSourceEditor.Way;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Test the OpenProject macro.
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
public class OpenProjectMacroIT extends AbstractOpenProjectIT
{
    // The demo data changes between OpenProject versions, so the expected results are computed from the OpenProject
    // API, except for these ids, which are the same in all the versions we test.

    private static final String DEMO_PROJECT_ID = "1";

    private static final String TASK_TYPE_ID = "1";

    private static final String NEW_STATUS_ID = "1";

    private static final String IN_PROGRESS_STATUS_ID = "7";

    private static final String ADMIN_USER_ID = "4";

    private static final String NORMAL_PRIORITY_ID = "8";

    private static final String DEMO_PROJECT_PATH = "/projects/demo-project";

    /**
     * The API filters matching the tasks in progress.
     */
    private static final String TASKS_IN_PROGRESS_FILTERS = "[{\"type\":{\"operator\":\"=\",\"values\":[\""
        + TASK_TYPE_ID + "\"]}},{\"status\":{\"operator\":\"=\",\"values\":[\"" + IN_PROGRESS_STATUS_ID + "\"]}}]";

    private static final String ELEMENTS = "elements";

    private static final String EMBEDDED = "_embedded";

    /**
     * The {@code query_props} of an OpenProject work package list URL showing the tasks in progress, sorted by id in
     * the given order ({@code asc} or {@code desc}), with the given columns.
     */
    private static final String TASKS_IN_PROGRESS_QUERY_PROPS = "{\"c\":[%s],\"hi\":false,\"g\":\"\",\"is\":true,"
        + "\"tv\":false,\"hl\":\"none\",\"t\":\"id:%s\",\"f\":[{\"n\":\"type\",\"o\":\"=\",\"v\":[\"" + TASK_TYPE_ID
        + "\"]},{\"n\":\"status\",\"o\":\"=\",\"v\":[\"" + IN_PROGRESS_STATUS_ID
        + "\"]}],\"ts\":\"PT0S\",\"pp\":20,\"pa\":1}";

    private static final String SUBJECT_COLUMN = "Subject";

    private static final String LABELS_COLUMN = "Labels";

    private static final String PROPERTIES_PARAMETER = "properties";

    private static final String LIMIT_PARAMETER = "limit";

    private static final String INPLACE_EDITOR = "InplaceWorkPackagesEditor";

    private static final String INPLACE_EDITOR_PASSWORD = "pass";

    @Test
    @Order(1)
    void defaultOpenprojectMacro(TestUtils setup, TestReference testReference) throws Exception
    {
        setup.deletePage(testReference);
        OpenProjectMacroEditModal macroModal = new OpenProjectMacroEditModal(setup, testReference);
        selectInstanceFromModal(macroModal, CONNECTION_ID);
        WYSIWYGEditPage wysiwygEditPage = macroModal.getEditPage();

        macroModal.clickSubmit();

        saveAndGetFirstOPMacro(wysiwygEditPage);
        // Without filters, the macro editor doesn't add an empty filters parameter.
        assertThat(getContent(setup, testReference), not(containsString("filters=")));
        OpenProjectMacroElement macro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);
        assertTrue(macro.hasLinkInCell("ID", 1));
        assertTrue(macro.hasLinkInCell(SUBJECT_COLUMN, 1));
        assertTrue(macro.hasLinkInCell("Assignee", 1));

        // The View action displays the work package of the row it was clicked on.
        TableLayoutElement ld = macro.waitForTableLayout();
        for (int row : List.of(2, 1)) {
            String subject = ld.getCell(SUBJECT_COLUMN, row).getText();
            String header = macro.viewWorkPackage(row).getHeaderText();
            assertTrue(header.contains(subject), String.format("[%s] doesn't contain [%s]", header, subject));
            macro.closeWorkPackageView();
        }
    }

    @Test
    @Order(2)
    void singleWorkPackageDisplayer(TestUtils setup, TestReference testReference)
    {
        setup.deletePage(testReference);
        OpenProjectMacroEditModal macroModal = new OpenProjectMacroEditModal(setup, testReference);
        selectInstanceFromModal(macroModal, CONNECTION_ID);
        WYSIWYGEditPage wysiwygEditPage = macroModal.getEditPage();

        macroModal.clickMore();
        assertTrue(macroModal.isMacroParameterDisplayed(PROPERTIES_PARAMETER));
        assertTrue(macroModal.isMacroParameterDisplayed(LIMIT_PARAMETER));
        // The single and inline displayers display the first work package only, with properties of their own: the
        // sort and the offset still choose which work package comes first.
        for (String displayer : List.of("Single inline item", "Single item")) {
            macroModal.selectDisplayer(displayer);
            assertFalse(macroModal.isMacroParameterDisplayed(PROPERTIES_PARAMETER), displayer);
            assertFalse(macroModal.isMacroParameterDisplayed(LIMIT_PARAMETER), displayer);
            assertTrue(macroModal.isMacroParameterDisplayed("sort"), displayer);
            assertTrue(macroModal.isMacroParameterDisplayed("offset"), displayer);
        }
        macroModal.clickSubmit();

        wysiwygEditPage.clickSaveAndView();

        ViewPageWithOpenProjectMacro vp = new ViewPageWithOpenProjectMacro();
        List<OpenProjectMacroElement> macros = vp.getOpenProjectMacros();
        assertEquals(1, macros.size());

        OpenProjectSingleDisplayer singleDisplayer = macros.get(0).getSingleWorkItem().waitUntilReady();

        assertTrue(singleDisplayer.hasWorkPackageLink());
        assertEquals("Work package from project: Demo project", singleDisplayer.getProjectText());
        assertTrue(singleDisplayer.hasProjectLink());

        assertEquals("MILESTONE", singleDisplayer.getPropertyValue("Type:"));
        assertEquals("OpenProject Admin", singleDisplayer.getPropertyValue("Author:"));

        // The date is displayed with the default date format of the wiki, e.g. 14/08/2025 15:00:00.
        SimpleDateFormat expectedDateFormat = new SimpleDateFormat("dd/MM/yyyy HH:mm:ss");
        expectedDateFormat.setLenient(false);
        String updatedAt = singleDisplayer.getPropertyValue("Updated At:");
        assertDoesNotThrow(() -> expectedDateFormat.parse(updatedAt), updatedAt);
        assertThat(updatedAt, matchesPattern("\\d{2}/\\d{2}/\\d{4} \\d{2}:\\d{2}:\\d{2}"));
    }

    @Test
    @Order(3)
    void checkLivedataSuggesters(TestUtils setup, TestReference testReference) throws OperationNotSupportedException
    {
        // Start from a macro that uses the single item displayer, with the deprecated parameter: the editor shows it
        // as the displayer parameter, and choosing the default displayer replaces it.
        setup.createPage(testReference, String.format(
            "{{openproject instance=\"%s\" id=\"checkLivedataSuggesters\" workItemsDisplayer=\"workItemsSingle\"/}}",
            CONNECTION_ID));
        OpenProjectMacroEditModal modal = new OpenProjectMacroEditModal(setup, testReference);
        WYSIWYGEditPage editPage = modal.getEditPage();
        modal.clickMore();
        // Assert that the "limit" and "properties" params are still hidden.
        assertFalse(modal.isMacroParameterDisplayed(PROPERTIES_PARAMETER));
        modal.selectDisplayer("Live Data table");
        modal = new OpenProjectMacroEditModal();
        // Assert that all props are visible.
        modal.scrollToFooter();
        modal.getSuggestInput(PROPERTIES_PARAMETER)
            .clearSelectedSuggestions()
            .selectByValue("identifier")
            .selectByValue("type")
            .selectByValue("assignees")
            .selectByValue("priority")
            .selectByValue("project")
            .selectByValue("status")
            .selectByValue("startDate")
            .sendKeys(Keys.ESCAPE);
        modal.clickSubmit();

        saveAndGetFirstOPMacro(editPage);
        OpenProjectMacroElement macro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);

        useSuggestFilter(macro, "ID", "1", false); // First work package
        useSuggestFilter(macro, "Type", TASK_TYPE_ID);
        useSuggestFilter(macro, "Assignee", ADMIN_USER_ID);
        useSuggestFilter(macro, "Priority", NORMAL_PRIORITY_ID);
        useSuggestFilter(macro, "Project", DEMO_PROJECT_ID);
        useSuggestFilter(macro, "Status", NEW_STATUS_ID);
    }

    @Test
    @Order(4)
    void macroParameterFilterTest(TestUtils setup, TestReference testReference) throws Exception
    {
        setup.createPage(testReference,
            String.format("{{openproject instance=\"%s\" id=\"macroParameterFilterTest\"/}}", CONNECTION_ID));
        OpenProjectMacroEditModal modal = new OpenProjectMacroEditModal(setup, testReference);
        WYSIWYGEditPage editPage = modal.getEditPage();
        // The macro selects the work packages matching filters by default: without filter, all of them.
        modal.clickMore();
        WorkItemSourceEditor source = modal.getWorkItemSource();
        assertEquals(Way.MATCHING_FILTERS, source.getWay());
        assertEquals(List.of(Way.MATCHING_FILTERS, Way.SPECIFIC, Way.LINK), source.getWays());
        // The field is described by the hint of the parameter, for assistive technologies.
        assertEquals("Choose how the macro selects the work packages; only the selected way is saved.",
            source.getWayDescription());
        assertEquals("No filter: all the work packages you can see.", source.getNoFilterHint());
        // Create a filter.
        FilterBuilderParameter filterBuilderParameter = modal.getFilterBuilder();
        // Enter on the lists of the filters doesn't submit the macro editor.
        filterBuilderParameter.pressEnterOnAddFilter();
        assertTrue(modal.isOpen());
        filterBuilderParameter.addFilter("assignees").setSuggestValue("OpenProject Admin");
        filterBuilderParameter.addFilter("summary").setValue("sp");
        // The values of a filter are combined with OR.
        filterBuilderParameter.addFilter("status").setSuggestValue("In progress").setSuggestValue("New");
        assertEquals("Selects the work packages where Assignee is one of OpenProject Admin, and Subject contains "
            + "\"sp\", and Status is one of In progress or New.", filterBuilderParameter.getSummary());
        // The fields of a filter are named after its property, for assistive technologies.
        List<FilterBuilderFilter> addedFilters = filterBuilderParameter.getFilters();
        assertEquals("Operator for Assignee", addedFilters.get(0).getOperatorAccessibleName());
        assertEquals("Value for Assignee", addedFilters.get(0).getValueAccessibleName());
        assertEquals("Operator for Subject", addedFilters.get(1).getOperatorAccessibleName());
        assertEquals("Value for Subject", addedFilters.get(1).getValueAccessibleName());
        addedFilters.get(1).pressEnterOnOperator();
        assertTrue(modal.isOpen());
        // Switching to the specific work packages keeps the filters, which Submit would drop, and the other way round.
        // Until a work package is picked, the user is also warned that all the work packages would be shown.
        String pickedSubject = this.openProject.getApiResource("/work_packages/1").get("subject").asText();
        source.selectWay(Way.SPECIFIC);
        assertThat(source.getFooterWarning(), startsWith("No work package is picked: all the work packages will be "
            + "shown. Submit drops the filters (assignees = \"OpenProject Admin\""));
        source.pickWorkPackages(pickedSubject);
        assertEquals(List.of("#1 " + pickedSubject), source.getPickedWorkPackages());
        assertEquals("1", modal.getContent());
        // Enter picks the typed id, not the first work package found by the search for it.
        String secondSubject = this.openProject.getApiResource("/work_packages/2").get("subject").asText();
        source.typeAndEnterWorkPackage("2");
        assertEquals(List.of("#1 " + pickedSubject, "#2 " + secondSubject), source.getPickedWorkPackages());
        assertEquals("1, 2", modal.getContent());
        // Edited as text, the list shows the picked work packages, and the ids typed in it are picked.
        assertEquals("1, 2", source.getIdsAsText());
        source.pasteIds("2, 1");
        assertEquals(List.of("#2 " + secondSubject, "#1 " + pickedSubject), source.getPickedWorkPackages());
        assertEquals("2, 1", modal.getContent());
        source.pasteIds("1, 2");
        source.selectWay(Way.MATCHING_FILTERS);
        assertEquals("Submit drops the 2 picked work packages.", source.getFooterWarning());
        assertEquals(3, modal.getFilterBuilder().getFilters().size());
        assertThat(modal.getContent(), startsWith("assignees = \"OpenProject Admin\""));
        // Submit modal and view page.
        modal.clickSubmit();
        editPage.clickSaveAndView();
        // Expect the livedata to show 3 elements.
        ViewPageWithOpenProjectMacro page = new ViewPageWithOpenProjectMacro();
        List<OpenProjectMacroElement> macros = page.getOpenProjectMacros();
        assertEquals(1, macros.size());
        assertEquals("Entries 1 - 3 out of 3", getPaginationEntriesText(macros.get(0)));
        // The builder writes the filters as a query in the macro content, instead of the deprecated filters parameter,
        // with the names of the picked values rather than their ids.
        String content = getContent(setup, testReference);
        assertThat(content,
            containsString("assignees = \"OpenProject Admin\" AND summary ~ sp AND status IN (\"In progress\", New)"));
        assertThat(content, not(containsString("filters=")));
        // Open modal and expect the builder to contain the added filters, read from the query.
        modal = new OpenProjectMacroEditModal(setup, testReference);
        editPage = modal.getEditPage();
        filterBuilderParameter = modal.getFilterBuilder();
        List<FilterBuilderFilter> filters = filterBuilderParameter.getFilters();
        assertEquals(3, filters.size());
        // The values of a filter are reloaded in the same row.
        assertEquals(List.of("In progress", "New"), filters.get(2).getSuggestValues());
        // The summary displays the labels of the reloaded values, not their ids.
        assertEquals("Selects the work packages where Assignee is one of OpenProject Admin, and Subject contains "
            + "\"sp\", and Status is one of In progress or New.", filterBuilderParameter.getSummary());
        // Editing the query in the content updates the filters, which don't rewrite it.
        String query = "status = " + NEW_STATUS_ID;
        modal.setContent(query);
        filterBuilderParameter = modal.getFilterBuilder();
        filters = filterBuilderParameter.getFilters();
        assertEquals(1, filters.size());
        assertEquals(List.of("New"), filters.get(0).getSuggestValues());
        assertEquals(query, modal.getContent());
        // Editing the filters rewrites the query, even when the browser doesn't report the edit as a user action, with
        // the names of the values read as ids.
        filters.get(0).selectOperatorWithoutUserAction("is not one of");
        assertEquals("status != New", modal.getContent());
        // A content that the filters can't show is reported, and kept until the filters select something: new filters
        // without value, with the default operator of a date ("is today"), removing a filter or changing the operator
        // of a filter without value don't replace it.
        String unreadableQuery = String.format("status = %s OR status = %s", NEW_STATUS_ID, IN_PROGRESS_STATUS_ID);
        modal.setContent(unreadableQuery);
        filterBuilderParameter = modal.getFilterBuilder();
        assertThat(filterBuilderParameter.getContentWarning(), containsString("is not supported yet"));
        assertEquals(0, filterBuilderParameter.getFilters().size());
        filterBuilderParameter.addFilter("dueDate");
        FilterBuilderFilter statusFilter = filterBuilderParameter.addFilter("status");
        filterBuilderParameter.addFilter("assignees").remove();
        statusFilter.selectOperator("is not one of");
        assertEquals(unreadableQuery, modal.getContent());
        assertThat(filterBuilderParameter.getContentWarning(), containsString("is not supported yet"));
        statusFilter.setSuggestValue("New");
        content = modal.getContent();
        assertThat(content, containsString("dueDate = today()"));
        assertThat(content, containsString("status != New"));
        assertEquals("", filterBuilderParameter.getContentWarning());
        // Clear the filters and expect the macro to display all the entries.
        filterBuilderParameter.clearFilters();
        modal.clickSubmit();
        editPage.clickSaveAndView();
        assertThat(getContent(setup, testReference), not(containsString("filters=")));
        page = new ViewPageWithOpenProjectMacro();
        macros = page.getOpenProjectMacros();
        assertEquals(1, macros.size());
        // Without filters, OpenProject lists the closed work packages too.
        int total = this.openProject.getApiResource("/work_packages?pageSize=1&filters=" + encode("[]"))
            .get("total").asInt();
        assertEquals(String.format("Entries 1 - %d out of %d", Math.min(25, total), total),
            getPaginationEntriesText(macros.get(0)));
    }

    @Test
    @Order(5)
    void useOpenProjUrl(TestUtils setup, TestReference testReference) throws Exception
    {
        setup.deletePage(testReference);
        OpenProjectMacroEditModal macroModal = new OpenProjectMacroEditModal(setup, testReference);
        selectInstanceFromModal(macroModal, CONNECTION_ID);
        WYSIWYGEditPage editPage = macroModal.getEditPage();
        // The link of an OpenProject list of work packages, read by the url source.
        macroModal.clickMore();
        // The deprecated identifier parameter is only displayed when it's set.
        assertFalse(macroModal.isMacroParameterDisplayed("identifier"));
        WorkItemSourceEditor source = macroModal.getWorkItemSource().selectWay(Way.LINK);
        source.setLink(getTasksInProgressUrl(DEMO_PROJECT_PATH + "/work_packages", "asc",
            "\"id\",\"subject\",\"type\",\"status\",\"assignee\",\"priority\""));
        // The link is described under its field.
        String description = source.getLinkDescription();
        assertThat(description, startsWith("Work package list of the project "));
        assertThat(description, containsString(", with 2 filters."));
        assertFalse(source.isLinkDescriptionWarning());
        macroModal.clickSubmit();
        TableLayoutElement ld = saveAndGetFirstOPMacro(editPage);
        assertEquals(getTasksInProgressIds(DEMO_PROJECT_PATH).size(), ld.countRows());
        // The Live Data shows the filters and the sorting of the link.
        OpenProjectMacroElement macro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);
        // The filter of the column shows the label of the type of the link.
        assertEquals(List.of("Task"), ld.getFilterValues("Type"));
        assertEquals("ID", macro.getSortedColumn());
        // Removing a filter of the link from the Live Data shows the work packages that it filtered out.
        macro.clearColumnFilter("Type");
        int inProgress = countWorkPackages(DEMO_PROJECT_PATH,
            "[{\"status\":{\"operator\":\"=\",\"values\":[\"" + IN_PROGRESS_STATUS_ID + "\"]}}]");
        assertEquals(String.format("Entries 1 - %d out of %d", Math.min(inProgress, 25), inProgress),
            getPaginationEntriesText(macro));

        // The tasks in progress of all the projects, the most recent first.
        macroModal = new OpenProjectMacroEditModal(setup, testReference);
        editPage = macroModal.getEditPage();
        // The link of another OpenProject server is reported in the macro editor.
        source = macroModal.getWorkItemSource();
        assertEquals(Way.LINK, source.getWay());
        source.setLink("https://other.example.com" + DEMO_PROJECT_PATH + "/work_packages");
        assertThat(source.getLinkDescription(), startsWith("The link is from the OpenProject server "
            + "other.example.com, not "));
        assertTrue(source.isLinkDescriptionWarning());
        macroModal.setContent(getTasksInProgressUrl("/work_packages", "desc",
            "\"id\",\"subject\",\"type\",\"status\",\"assignee\",\"priority\",\"project\""));
        assertEquals("Work package list of all the projects, with 2 filters.", source.getLinkDescription());
        macroModal.clickSubmit();
        ld = saveAndGetFirstOPMacro(editPage);
        List<String> taskIds = getTasksInProgressIds("");
        assertEquals(taskIds.size(), ld.countRows());
        assertEquals(taskIds.get(0), ld.getCell("ID", 1).getText());

        // The link of another OpenProject server is reported, instead of listing the work packages of the project
        // with the same identifier on the server of the connection.
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" source=\"url\"}}%n"
            + "https://other.example.com%s/work_packages%n{{/openproject}}", CONNECTION_ID, DEMO_PROJECT_PATH));
        setup.gotoPage(testReference);
        List<String> errors = new ViewPageWithOpenProjectMacro().waitForMacroErrors(1);
        assertEquals(1, errors.size());
        assertThat(errors.get(0), containsString("The link is from the OpenProject server other.example.com, not "));
        assertThat(errors.get(0), containsString(" of the connection " + CONNECTION_ID + ". Use a link of "));

        // A filter of the link taking no value, on the open statuses, is listed by the filter panel (the filter of the
        // column only shows values), which can remove it.
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" source=\"url\" id=\"open\"}}%n"
            + "%s%s/work_packages?query_props=%s%n{{/openproject}}", CONNECTION_ID, this.openProject.getBaseUrl(),
            DEMO_PROJECT_PATH, encode("{\"f\":[{\"n\":\"status\",\"o\":\"o\",\"v\":[]}]}")));
        setup.gotoPage(testReference);
        OpenProjectMacroElement openMacro = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0);
        int open = countWorkPackages(DEMO_PROJECT_PATH, "[{\"status\":{\"operator\":\"o\",\"values\":[]}}]");
        assertEquals(String.format("Entries 1 - %d out of %d", Math.min(open, 25), open),
            getPaginationEntriesText(openMacro));
        Map<String, List<String>> filters = openMacro.getFilterPanelFilters();
        assertEquals(List.of("Status"), List.copyOf(filters.keySet()));
        assertEquals(List.of("open"), filters.get("Status"));
        openMacro.removeFilterPanelFilters("Status");
        int all = countWorkPackages(DEMO_PROJECT_PATH, "[]");
        assertEquals(String.format("Entries 1 - %d out of %d", Math.min(all, 25), all),
            getPaginationEntriesText(openMacro));
    }

    @Test
    @Order(6)
    void useSavedQueryUrl(TestUtils setup, TestReference testReference) throws Exception
    {
        // The saved "Milestones" query of the demo project, which only filters on the milestone type.
        JsonNode queries = this.openProject.getApiResource("/queries?filters="
            + encode("[{\"project\":{\"operator\":\"=\",\"values\":[\"" + DEMO_PROJECT_ID + "\"]}}]"));
        int queryId = StreamSupport.stream(queries.get(EMBEDDED).get(ELEMENTS).spliterator(), false)
            .filter(query -> "Milestones".equals(query.get("name").asText())).findFirst().orElseThrow()
            .get("id").asInt();
        List<String> milestones = getSubjects(
            this.openProject.getApiResource("/queries/" + queryId).get(EMBEDDED).get("results"));
        String savedQueryUrl =
            this.openProject.getBaseUrl() + DEMO_PROJECT_PATH + "/work_packages?query_id=" + queryId;

        setup.deletePage(testReference);
        OpenProjectMacroEditModal macroModal = new OpenProjectMacroEditModal(setup, testReference);
        selectInstanceFromModal(macroModal, CONNECTION_ID);
        WYSIWYGEditPage editPage = macroModal.getEditPage();
        macroModal.clickMore();
        // The macro filters can't be combined with a link, so the filters are set from the livedata.
        WorkItemSourceEditor source = macroModal.getWorkItemSource().selectWay(Way.LINK).setLink(savedQueryUrl);
        // The saved query is named under the link.
        assertThat(source.getLinkDescription(), startsWith("Saved query \"Milestones\" (project "));
        macroModal.clickSubmit();
        TableLayoutElement ld = saveAndGetFirstOPMacro(editPage);
        assertEquals(milestones.size(), ld.countRows());
        milestones.forEach(milestone -> ld.assertRow(SUBJECT_COLUMN, milestone));

        String lastMilestone = milestones.get(milestones.size() - 1);
        ld.filterColumn(SUBJECT_COLUMN, lastMilestone);
        assertEquals(1, ld.countRows());
        ld.assertRow(SUBJECT_COLUMN, lastMilestone);
    }

    @Test
    @Order(7)
    void showPublicDataToGuests(TestUtils setup, TestReference testReference) throws Exception
    {
        // The demo project is public and OpenProject doesn't require users to log in, so anonymous users can see its
        // work packages.
        setup.createPage(testReference,
            String.format("{{openproject instance=\"%s\" id=\"showPublicData\" identifier=\"%s\"/}}", CONNECTION_ID,
                getTasksInProgressUrl(DEMO_PROJECT_PATH + "/work_packages", "asc",
                    "\"id\",\"subject\",\"type\",\"status\"")));
        // Without the option, guests are asked to connect to OpenProject.
        setup.forceGuestUser();
        setup.gotoPage(testReference);
        assertTrue(new ViewPageWithOpenProjectMacro().isConnectWarningDisplayed());

        setup.loginAsSuperAdmin();
        enablePublicData(setup);
        setup.forceGuestUser();
        setup.gotoPage(testReference);
        TableLayoutElement ld = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0).waitForTableLayout();
        assertEquals(getTasksInProgressIds(DEMO_PROJECT_PATH).size(), ld.countRows());
        // The type is displayed in upper case.
        assertEquals("task", ld.getCell("Type", 1).getText().toLowerCase());

        // The work packages are displayed again when the page is saved with the in-place editor, which renders the
        // content again without reloading the page. The "Edit" button opens the in-place editor for the users
        // preferring the WYSIWYG editor, who see the public work packages without an OpenProject account.
        setup.loginAsSuperAdmin();
        setup.createUser(INPLACE_EDITOR, INPLACE_EDITOR_PASSWORD, null, "editor", "Wysiwyg");
        // Also when the page displayed no work item macro when it was loaded (#796): the macro is displayed only when
        // the in-place editor renders the content again after saving it.
        DocumentReference firstMacroPage = new DocumentReference("FirstMacro", testReference.getLastSpaceReference());
        setup.createPage(firstMacroPage, String.format("{{velocity}}#if ($request.xpage == 'get')"
            + "{{openproject instance=\"%s\" id=\"firstMacro\" identifier=\"%s\"/}}#end{{/velocity}}", CONNECTION_ID,
            getTasksInProgressUrl(DEMO_PROJECT_PATH + "/work_packages", "asc", "\"id\",\"subject\"")));
        // Saving the page makes the user its content author (on XWiki 15.10, even without any change), whose rights
        // run its script.
        setup.setRights(firstMacroPage, "", "XWiki." + INPLACE_EDITOR, "script", true);
        switchUser(setup, INPLACE_EDITOR, INPLACE_EDITOR_PASSWORD, setup.getURL(testReference));
        new InplaceEditablePage().editInplace().saveAndView();
        ld = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0).waitForTableLayout();
        assertEquals(getTasksInProgressIds(DEMO_PROJECT_PATH).size(), ld.countRows());

        setup.gotoPage(firstMacroPage);
        assertTrue(new ViewPageWithOpenProjectMacro().getOpenProjectMacros().isEmpty());
        new InplaceEditablePage().editInplace().saveAndView();
        ld = new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0).waitForTableLayout();
        assertEquals(getTasksInProgressIds(DEMO_PROJECT_PATH).size(), ld.countRows());
    }

    @Test
    @Order(8)
    void filterAndDisplayTargetVersion(TestUtils setup, TestReference testReference) throws Exception
    {
        // The target version is called "version" or "targetVersions", depending on the OpenProject version.
        String versionColumn = getFirstExistingId("/queries/columns/", "targetVersions", "version");
        String versionFilter = getFirstExistingId("/queries/filters/", "targetVersion", "version");
        String versionColumnName = this.openProject.getApiResource("/queries/columns/" + versionColumn)
            .get("name").asText();

        // The demo version with the most work packages. The macro references it by name, which matches all the
        // versions with this name.
        String versionName = null;
        List<String> expectedSubjects = List.of();
        JsonNode versions = this.openProject.getApiResource("/versions").get(EMBEDDED).get(ELEMENTS);
        for (JsonNode version : versions) {
            String name = version.get("name").asText();
            List<String> versionIds = StreamSupport.stream(versions.spliterator(), false)
                .filter(other -> name.equals(other.get("name").asText()))
                .map(other -> '"' + other.get("id").asText() + '"').collect(Collectors.toList());
            List<String> subjects = getSubjects(this.openProject.getApiResource("/work_packages?pageSize=100&sortBy="
                + encode("[[\"id\",\"asc\"]]") + "&filters=" + encode(String.format(
                    "[{\"%s\":{\"operator\":\"=\",\"values\":[%s]}}]", versionFilter,
                    String.join(",", versionIds)))));
            if (subjects.size() > expectedSubjects.size()) {
                versionName = name;
                expectedSubjects = subjects;
            }
        }
        assertTrue(versionName != null, "The demo data has no work package with a target version.");

        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" id=\"targetVersion\" "
            + "properties=\"identifier,summary,targetVersion\" sort=\"identifier:asc\" limit=\"100\" "
            + "filters=\"{~\"query~\":{~\"filters~\":[{~\"property~\":~\"targetVersion~\",~\"constraints~\":"
            + "[{~\"operator~\":~\"=~\",~\"value~\":~\"%s~\"}]}]}}\"/}}", CONNECTION_ID, versionName));
        setup.gotoPage(testReference);

        TableLayoutElement ld =
            new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0).waitForTableLayout();
        assertEquals(expectedSubjects.size(), ld.countRows());
        expectedSubjects.forEach(subject -> ld.assertRow(SUBJECT_COLUMN, subject));
        // The target version column is named after the OpenProject field.
        ld.assertRow(versionColumnName, versionName);
    }

    @Test
    @Order(9)
    void displayWorkPackageAsynchronously(TestUtils setup, TestReference testReference) throws Exception
    {
        // The work package is displayed the way the View action of the Live Data displays it in its modal.
        String workPackageId = "1";
        String subject = this.openProject.getApiResource("/work_packages/" + workPackageId).get("subject").asText();
        setup.createPage(testReference, "");
        setup.gotoPage(testReference);
        ViewPageWithOpenProjectMacro page = new ViewPageWithOpenProjectMacro();

        List<String> rows = page.displayWorkPackage("liveData", CONNECTION_ID, workPackageId).waitForLiveDataRows();
        assertEquals(1, rows.size(), rows.toString());
        assertThat(rows.get(0), containsString(subject));

        setup.gotoPage(testReference);
        page = new ViewPageWithOpenProjectMacro();
        List<String> cards =
            page.displayWorkPackage("liveDataCards", CONNECTION_ID, workPackageId).waitForLiveDataCards();
        assertEquals(1, cards.size(), cards.toString());
        assertThat(cards.get(0), containsString(subject));

        setup.gotoPage(testReference);
        page = new ViewPageWithOpenProjectMacro();
        OpenProjectSingleDisplayer single = page.displayWorkPackage("workItemsSingle", CONNECTION_ID, workPackageId)
            .getSingleWorkItem().waitUntilReady();
        assertThat(single.getHeaderText(), containsString(subject));

        // Guests aren't connected to OpenProject, so the rendering fails: the error is displayed with its cause, and
        // its details are displayed when clicking on it.
        setup.forceGuestUser();
        try {
            setup.gotoPage(testReference);
            OpenProjectMacroElement failure = new ViewPageWithOpenProjectMacro().displayWorkPackage("workItemsSingle",
                CONNECTION_ID, workPackageId);
            String message = failure.waitForErrorMessage();
            assertThat(message, containsString("Failed to display the work items."));
            assertThat(message, containsString(
                String.format("The current user isn't connected to the OpenProject instance [%s].", CONNECTION_ID)));
            assertFalse(failure.isErrorDetailsDisplayed());

            failure.toggleErrorDetails();
            String details = failure.getErrorDetails();
            assertThat(details, containsString("MacroExecutionException"));
            assertThat(details, containsString("at com.xwiki.projectmanagement."));
        } finally {
            setup.loginAsSuperAdmin();
        }
    }

    @Test
    @Order(10)
    void displayFormattedDescription(TestUtils setup, TestReference testReference) throws Exception
    {
        JsonNode workPackages = this.openProject.getApiResource(String.format(
            "/projects/%s/work_packages?pageSize=3&sortBy=%s", DEMO_PROJECT_ID, encode("[[\"id\",\"asc\"]]")));
        String referencedId = workPackages.get(EMBEDDED).get(ELEMENTS).get(0).get("id").asText();
        String describedId = workPackages.get(EMBEDDED).get(ELEMENTS).get(1).get("id").asText();
        String quickInfoId = workPackages.get(EMBEDDED).get(ELEMENTS).get(2).get("id").asText();
        String reference = "#" + referencedId;

        // A description with a heading (to which OpenProject adds a permalink), a reference to another work package
        // (which OpenProject renders as a relative link), a "quick info" reference to a work package (which
        // OpenProject renders as an empty element filled by its JavaScript), a task list and some formatting.
        String previousDescription = this.openProject.setWorkPackageDescription(setup.getDriver(), describedId,
            String.format("# Release notes%n%nThe **new** feature is tracked by %s and depends on ##%s.%n%n"
                + "* first%n* second%n%n- [x] done item%n- [ ] open item%n", reference, quickInfoId));
        try {
            setup.createPage(testReference, String.format("{{openproject instance=\"%1$s\" identifier=\"%2$s\" "
                + "displayer=\"single\"/}}%n%n{{openproject instance=\"%1$s\" id=\"description\" "
                + "identifier=\"%2$s\" properties=\"identifier,description\"/}}", CONNECTION_ID, describedId));

            List<OpenProjectMacroElement> macros = new ViewPageWithOpenProjectMacro().getOpenProjectMacros();
            // The quick info reference is displayed as a link to the work package.
            Map<String, String> expectedLinks =
                Map.of(reference, this.openProject.getBaseUrl() + "/work_packages/" + referencedId,
                    "#" + quickInfoId, this.openProject.getBaseUrl() + "/work_packages/" + quickInfoId);
            // The task list items show whether they're done.
            List<String> expectedListItems = List.of("first", "second", "\u2611 done item", "\u2610 open item");

            FormattedTextElement description =
                macros.get(0).getSingleWorkItem().waitUntilReady().getFormattedDescription();
            assertEquals(List.of("Release notes"), description.getHeadings());
            assertEquals(List.of("new"), description.getBoldTexts());
            assertEquals(expectedListItems, description.getListItems());
            // The heading permalink is not displayed and the reference links to OpenProject.
            assertEquals(expectedLinks, description.getLinks());

            FormattedTextElement cell = macros.get(1).getFormattedCell("Description", 1);
            assertEquals(List.of("Release notes"), cell.getHeadings());
            assertEquals(List.of("new"), cell.getBoldTexts());
            assertEquals(expectedListItems, cell.getListItems());
            assertEquals(expectedLinks, cell.getLinks());
        } finally {
            this.openProject.setWorkPackageDescription(setup.getDriver(), describedId, previousDescription);
        }
    }

    @Test
    @Order(11)
    void displayNoWorkPackageMessage(TestUtils setup, TestReference testReference) throws Exception
    {
        // The macros displayed when viewing the page are rendered asynchronously.
        String macro = "{{openproject instance=\"%s\" workItemsDisplayer=\"%s\" filters=\"{~\"query~\":"
            + "{~\"filters~\":[{~\"property~\":~\"summary~\",~\"constraints~\":[{~\"operator~\":"
            + "~\"contains~\",~\"value~\":~\"zzqqxx~\"}]}]}}\"/}}";
        setup.createPage(testReference, String.format(macro + "%n%n" + macro + "%n%n" + macro, CONNECTION_ID,
            "workItemsList", CONNECTION_ID, "workItemsSingle", CONNECTION_ID, "workItemInline"));
        setup.gotoPage(testReference);

        List<OpenProjectMacroElement> macros = new ViewPageWithOpenProjectMacro().getOpenProjectMacros();
        assertEquals(3, macros.size());
        for (OpenProjectMacroElement element : macros) {
            assertEquals("There are no work items matching this filter.", element.waitForWarningMessage());
        }
    }

    /**
     * @return the first of the given ids that identifies an existing resource under the given path
     */
    private String getFirstExistingId(String path, String... ids) throws Exception
    {
        for (String id : ids) {
            try {
                this.openProject.getApiResource(path + id);
                return id;
            } catch (IllegalStateException e) {
                // Try the next id.
            }
        }
        throw new IllegalStateException(String.format("None of %s exists under [%s].", List.of(ids), path));
    }

    @Test
    @Order(12)
    void editDateFilters(TestUtils setup, TestReference testReference) throws Exception
    {
        // Ranges of due dates and of creation dates, saved in time zones that may not be the one of the browser.
        String filters = "{~\"query~\":{~\"filters~\":[{~\"property~\":~\"dueDate~\",~\"constraints~\":"
            + "[{~\"operator~\":~\"between~\",~\"value~\":~\"2024-03-01T00:00:00+01:00/2024-03-31T23:59:59+02:00~\"}]},"
            + "{~\"property~\":~\"creationDate~\",~\"constraints~\":[{~\"operator~\":~\"between~\","
            + "~\"value~\":~\"2024-01-15T10:30:00+01:00/2024-01-20T18:00:59+01:00~\"}]}]}}";
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" id=\"editDateFilters\" "
            + "filters=\"%s\"/}}", CONNECTION_ID, filters));
        OpenProjectMacroEditModal modal = new OpenProjectMacroEditModal(setup, testReference);
        WYSIWYGEditPage editPage = modal.getEditPage();
        modal.clickMore();

        // The date pickers display the saved dates, as they were saved, not the current day. The OpenProject date
        // properties have no date format, so the pickers use their default one.
        String summary = modal.getFilterBuilder().waitForFilters(2).getSummary();
        assertThat(summary, containsString("2024/03/01 00:00 - 2024/03/31 23:59"));
        assertThat(summary, containsString("2024/01/15 10:30 - 2024/01/20 18:00"));
        // The date picker is named after the property of its filter, for assistive technologies.
        FilterBuilderFilter dueDateFilter = modal.getFilterBuilder().getFilters().get(0);
        assertEquals("Operator for Due Date", dueDateFilter.getOperatorAccessibleName());
        assertEquals("Value for Due Date", dueDateFilter.getValueAccessibleName());

        // Displaying the saved dates doesn't change them.
        modal.clickSubmit();
        editPage.clickSaveAndView();
        // The editor may escape more characters of the value (e.g. the closing braces): compare the unescaped values.
        assertEquals(unescape(filters), getMacroParameter(getContent(setup, testReference), "filters"));

        // The date picker opens above the macro editor: the days it displays can be clicked.
        modal = new OpenProjectMacroEditModal(setup, testReference);
        editPage = modal.getEditPage();
        modal.clickMore();
        FilterBuilderParameter filterBuilder = modal.getFilterBuilder().waitForFilters(2);
        // Enter on a date closes its date picker, without submitting the macro editor.
        filterBuilder.getFilters().get(1).pressEnterOnDate();
        assertTrue(modal.isOpen());
        filterBuilder.getFilters().get(1).pickDays(10, 12);
        // The picked days keep the times of the saved range.
        assertThat(filterBuilder.getSummary(), containsString("2024/01/10 10:30 - 2024/01/12 18:00"));
        modal.clickSubmit();
        editPage.clickSaveAndView();
        assertThat(getContent(setup, testReference),
            containsString("creationDate >= 2024-01-10 AND creationDate <= 2024-01-12"));
    }

    @Test
    @Order(13)
    void editMacroWithDisplayerAndDeprecatedDisplayer(TestUtils setup, TestReference testReference) throws Exception
    {
        // The displayer parameter takes precedence over the deprecated workItemsDisplayer one: the editor shows it and
        // keeps it, and drops the deprecated parameter.
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" "
            + "id=\"editMacroWithDisplayerAndDeprecatedDisplayer\" workItemsDisplayer=\"workItemsList\" "
            + "displayer=\"cards\" limit=\"3\"/}}", CONNECTION_ID));
        OpenProjectMacroEditModal modal = new OpenProjectMacroEditModal(setup, testReference);
        WYSIWYGEditPage editPage = modal.getEditPage();
        assertEquals("Cards", modal.getSelectedDisplayer());
        // The field of the migrated deprecated parameter, which would be empty, isn't displayed.
        assertFalse(modal.isMacroParameterDisplayed("workItemsDisplayer"));

        modal.clickSubmit();
        editPage.clickSaveAndView();
        String content = getContent(setup, testReference);
        assertEquals("cards", getMacroParameter(content, "displayer"));
        assertNull(getMacroParameter(content, "workItemsDisplayer"));

        // The cards don't display the label of the properties without value (e.g. a work package without start date).
        List<Map<String, String>> cards =
            new ViewPageWithOpenProjectMacro().getOpenProjectMacros().get(0).waitForLiveDataCardProperties();
        assertEquals(3, cards.size(), cards.toString());
        cards.forEach(card -> {
            assertFalse(card.isEmpty(), cards.toString());
            card.values().forEach(value -> assertFalse(value.isEmpty(), cards.toString()));
        });
    }

    @Test
    @Order(14)
    void editMacroWithDeprecatedDisplayer(TestUtils setup, TestReference testReference) throws Exception
    {
        // Without the displayer parameter, the editor shows the deprecated workItemsDisplayer one as the displayer, and
        // replaces it on save.
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" "
            + "id=\"editMacroWithDeprecatedDisplayer\" workItemsDisplayer=\"workItemsList\" limit=\"3\"/}}",
            CONNECTION_ID));
        OpenProjectMacroEditModal modal = new OpenProjectMacroEditModal(setup, testReference);
        WYSIWYGEditPage editPage = modal.getEditPage();
        assertEquals("List", modal.getSelectedDisplayer());

        modal.clickSubmit();
        editPage.clickSaveAndView();
        String content = getContent(setup, testReference);
        assertEquals("list", getMacroParameter(content, "displayer"));
        assertNull(getMacroParameter(content, "workItemsDisplayer"));

        // A content starting with a curly bracket, without source, is an advanced Live Data configuration: the macro
        // editor keeps it as it is.
        String configuration = "{\"query\":{\"filters\":[]}}";
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" "
            + "id=\"editMacroWithDeprecatedDisplayer\" limit=\"3\"}}%n%s%n{{/openproject}}", CONNECTION_ID,
            configuration));
        modal = new OpenProjectMacroEditModal(setup, testReference);
        editPage = modal.getEditPage();
        WorkItemSourceEditor source = modal.getWorkItemSource();
        assertTrue(source.isLocked());
        assertThat(source.getAdvancedNotice(), startsWith("Advanced Live Data configuration: "));
        assertEquals(Way.ADVANCED, source.getWay());
        assertFalse(source.isAdvancedContentEditable());
        assertEquals("", source.getFooterWarning());
        modal.clickSubmit();
        editPage.clickSaveAndView();
        content = getContent(setup, testReference);
        assertThat(content, containsString(configuration));
        assertNull(getMacroParameter(content, "source"));
    }

    // The unescaped value of a parameter of the first macro of the given wiki syntax, null when missing.
    private static String getMacroParameter(String content, String parameter)
    {
        Matcher matcher = Pattern.compile("\\b" + parameter + "=\"((?:~.|[^\"~])*)\"").matcher(content);
        return matcher.find() ? unescape(matcher.group(1)) : null;
    }

    // The given macro parameter value, without the escaping of the XWiki 2.1 syntax.
    private static String unescape(String value)
    {
        return value.replaceAll("~(.)", "$1");
    }

    @Test
    @Order(15)
    void filterWithAQueryNamingTheValues(TestUtils setup, TestReference testReference) throws Exception
    {
        String filters = "[{\"project\":{\"operator\":\"=\",\"values\":[\"" + DEMO_PROJECT_ID + "\"]}},"
            + TASKS_IN_PROGRESS_FILTERS.substring(1);
        int total = this.openProject.getApiResource("/work_packages?pageSize=1&filters=" + encode(filters))
            .get("total").asInt();
        assertTrue(total > 0, "The demo project has no task in progress.");
        // The names of the query are resolved into OpenProject ids; an unknown name is reported.
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" id=\"query\"}}%n"
            + "project = demo-project AND type = task AND status = \"In progress\"%n{{/openproject}}%n%n"
            + "{{openproject instance=\"%s\" displayer=\"list\"}}%nstatus = \"No such status\"%n{{/openproject}}",
            CONNECTION_ID, CONNECTION_ID));
        setup.gotoPage(testReference);

        ViewPageWithOpenProjectMacro page = new ViewPageWithOpenProjectMacro();
        assertEquals(String.format("Entries 1 - %d out of %d", Math.min(25, total), total),
            getPaginationEntriesText(page.getOpenProjectMacros().get(0)));
        List<String> errors = page.waitForMacroErrors(1);
        assertEquals(1, errors.size());
        assertThat(errors.get(0), containsString("The OpenProject status [No such status] of the filter on [status] "
            + "doesn't exist or you are not allowed to view it."));
    }

    @Test
    @Order(16)
    void filterAndDisplayLabels(TestUtils setup, TestReference testReference) throws Exception
    {
        // The demo label with the most work packages (the demo data puts several labels on some work packages).
        String labelId = null;
        String labelName = null;
        List<String> expectedSubjects = List.of();
        for (JsonNode label : this.openProject.getApiResource("/labels").get(EMBEDDED).get(ELEMENTS)) {
            List<String> subjects = getSubjects(this.openProject.getApiResource("/work_packages?pageSize=100&sortBy="
                + encode("[[\"id\",\"asc\"]]") + "&filters=" + encode(String.format(
                    "[{\"label\":{\"operator\":\"=\",\"values\":[\"%s\"]}}]", label.get("id").asText()))));
            if (subjects.size() > expectedSubjects.size()) {
                labelId = label.get("id").asText();
                labelName = label.get("name").asText();
                expectedSubjects = subjects;
            }
        }
        assertTrue(labelName != null, "The demo data has no work package with a label.");

        // The query names the label in lower case: label names are resolved ignoring the case. The second macro
        // filters the work packages on the label through the filter of its Labels column.
        setup.createPage(testReference, String.format("{{openproject instance=\"%s\" id=\"labelQuery\" "
            + "properties=\"identifier,summary,labels\" sort=\"identifier:asc\" limit=\"100\"}}%n"
            + "labels = \"%s\"%n{{/openproject}}%n%n"
            + "{{openproject instance=\"%s\" id=\"labelFilter\" properties=\"identifier,summary,labels\" "
            + "sort=\"identifier:asc\" limit=\"100\"/}}", CONNECTION_ID, labelName.toLowerCase(), CONNECTION_ID));
        setup.gotoPage(testReference);

        List<OpenProjectMacroElement> macros = new ViewPageWithOpenProjectMacro().getOpenProjectMacros();
        TableLayoutElement ld = macros.get(0).waitForTableLayout();
        assertEquals(expectedSubjects.size(), ld.countRows());
        expectedSubjects.forEach(subject -> ld.assertRow(SUBJECT_COLUMN, subject));
        assertLabelsColumnContains(macros.get(0), labelName, expectedSubjects.size());

        assertEquals(labelName, macros.get(1).filterColumnBySuggestion(LABELS_COLUMN, labelId));
        assertLabelsColumnContains(macros.get(1), labelName, expectedSubjects.size());
    }

    /**
     * Check that the Labels column of each displayed work package lists the given label, among its other labels.
     */
    private static void assertLabelsColumnContains(OpenProjectMacroElement macro, String labelName, int count)
        throws OperationNotSupportedException
    {
        List<String> displayed = macro.getColumnValues(LABELS_COLUMN);
        assertEquals(count, displayed.size(), displayed.toString());
        displayed.forEach(labels -> assertThat(labels, containsString(labelName)));
    }

    private static String getContent(TestUtils setup, TestReference testReference) throws Exception
    {
        return setup.rest().<Page>get(testReference).getContent();
    }

    private static void useSuggestFilter(OpenProjectMacroElement macro, String filteredColumn, String selectedValue)
        throws OperationNotSupportedException
    {
        useSuggestFilter(macro, filteredColumn, selectedValue, true);
    }

    /**
     * Filter a column with one of the values its filter suggests, and check that all the displayed work packages
     * have this value.
     *
     * @param labelDisplayed {@code true} if the column displays the label of the suggested value, {@code false} if it
     *     displays the value itself
     */
    private static void useSuggestFilter(OpenProjectMacroElement macro, String filteredColumn, String selectedValue,
        boolean labelDisplayed) throws OperationNotSupportedException
    {
        String selectedLabel = macro.filterColumnBySuggestion(filteredColumn, selectedValue);
        String expected = (labelDisplayed ? selectedLabel : selectedValue).toLowerCase();
        List<String> displayed = macro.getColumnValues(filteredColumn);
        assertFalse(displayed.isEmpty(), "No work package matches the filter on " + filteredColumn);
        displayed.forEach(value -> assertEquals(expected, value.toLowerCase(), displayed.toString()));
        macro.clearColumnFilter(filteredColumn);
    }

    private String getTasksInProgressUrl(String path, String sortOrder, String columns)
    {
        String queryProps = String.format(TASKS_IN_PROGRESS_QUERY_PROPS, columns, sortOrder);
        return this.openProject.getBaseUrl() + path + "?query_props=" + encode(queryProps);
    }

    /**
     * @param projectPath the path of the project ({@code /projects/<identifier>}), or an empty string for all the
     *     projects
     * @return the ids of the tasks in progress, the most recent first
     */
    private List<String> getTasksInProgressIds(String projectPath) throws Exception
    {
        JsonNode workPackages = this.openProject.getApiResource(projectPath + "/work_packages?pageSize=100&sortBy="
            + encode("[[\"id\",\"desc\"]]") + "&filters=" + encode(TASKS_IN_PROGRESS_FILTERS));
        return StreamSupport.stream(workPackages.get(EMBEDDED).get(ELEMENTS).spliterator(), false)
            .map(workPackage -> workPackage.get("id").asText()).collect(Collectors.toList());
    }

    private int countWorkPackages(String projectPath, String filters) throws Exception
    {
        return this.openProject.getApiResource(projectPath + "/work_packages?pageSize=1&filters=" + encode(filters))
            .get("total").asInt();
    }

    private static List<String> getSubjects(JsonNode workPackages)
    {
        return StreamSupport.stream(workPackages.get(EMBEDDED).get(ELEMENTS).spliterator(), false)
            .map(workPackage -> workPackage.get("subject").asText()).collect(Collectors.toList());
    }

    private static String encode(String value)
    {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
