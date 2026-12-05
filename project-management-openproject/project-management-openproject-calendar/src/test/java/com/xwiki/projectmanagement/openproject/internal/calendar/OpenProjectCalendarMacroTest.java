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
package com.xwiki.projectmanagement.openproject.internal.calendar;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import javax.inject.Named;
import javax.inject.Provider;

import org.apache.http.NameValuePair;
import org.apache.http.client.utils.URIBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.localization.ContextualLocalizationManager;
import org.xwiki.observation.ObservationManager;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.GroupBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.rendering.transformation.MacroTransformationContext;
import org.xwiki.skinx.SkinExtension;
import org.xwiki.test.annotation.BeforeComponent;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.web.XWikiRequest;
import com.xwiki.projectmanagement.ProjectManagementClientExecutionContext;
import com.xwiki.projectmanagement.calendar.internal.macro.CalendarLoadErrorMessages;
import com.xwiki.projectmanagement.internal.DefaultProjectManagementClientExecutionContext;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceReader;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.calendar.OpenProjectEventType;
import com.xwiki.projectmanagement.openproject.calendar.macro.OpenProjectCalendarMacroParameters;
import com.xwiki.projectmanagement.openproject.internal.CurrentUserFilterDetector;
import com.xwiki.projectmanagement.openproject.internal.LicenseChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectLinkChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectNameResolver;
import com.xwiki.projectmanagement.openproject.internal.UserTokenChecker;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccess;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccessResult;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccessStatus;
import com.xwiki.projectmanagement.openproject.internal.displayer.StylingSetupManager;
import com.xwiki.projectmanagement.openproject.internal.source.OpenProjectUrlWorkItemSource;
import com.xwiki.projectmanagement.source.WorkItemName;
import com.xwiki.projectmanagement.source.WorkItemSelection;
import com.xwiki.projectmanagement.source.WorkItemSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link OpenProjectCalendarMacro}.
 *
 * @version $Id$
 */
@ComponentTest
@ComponentList({ WorkItemSourceReader.class, CalendarLoadErrorMessages.class })
class OpenProjectCalendarMacroTest
{
    private static final String OTHER_SERVER_LINK = "https://other.example.com/projects/demo/work_packages";

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    @InjectMockComponents
    private OpenProjectCalendarMacro macro;

    @MockComponent
    @Named("context")
    private ComponentManager contextComponentManager;

    @MockComponent
    private OpenProjectLinkChecker linkChecker;

    @MockComponent
    private LicenseChecker licenseChecker;

    @MockComponent
    private OpenProjectNameResolver nameResolver;

    @MockComponent
    private UserTokenChecker userTokenChecker;

    @MockComponent
    private CurrentUserFilterDetector currentUserFilterDetector;

    @MockComponent
    private OpenProjectAccess openProjectAccess;

    @MockComponent
    private ObservationManager observationManager;

    @MockComponent
    private ContextualLocalizationManager l10n;

    @MockComponent
    private StylingSetupManager stylingSetupManager;

    @MockComponent
    private Provider<XWikiContext> xcontextProvider;

    @MockComponent
    @Named("jsrx")
    private SkinExtension jsrx;

    @MockComponent
    @Named("jsx")
    private SkinExtension jsx;

    @Mock
    private XWikiContext xcontext;

    @Mock
    private XWikiRequest request;

    private final MacroTransformationContext context = new MacroTransformationContext();

    private final DefaultProjectManagementClientExecutionContext executionContext =
        new DefaultProjectManagementClientExecutionContext();

    private final OpenProjectCalendarMacroParameters parameters = new OpenProjectCalendarMacroParameters();

    @BeforeComponent
    void registerExecutionContext() throws Exception
    {
        this.componentManager.registerComponent(ProjectManagementClientExecutionContext.class,
            this.executionContext);
    }

    @BeforeEach
    void setUp()
    {
        this.executionContext.setContext(null);
        when(this.xcontextProvider.get()).thenReturn(this.xcontext);
        when(this.xcontext.getRequest()).thenReturn(this.request);
        when(this.xcontext.getWikiId()).thenReturn("mywiki");
        when(this.request.getContextPath()).thenReturn("/xwiki");
        this.parameters.setInstance("main");
        when(this.licenseChecker.getMissingLicenseBlock(this.context)).thenReturn(List.of());
        when(this.openProjectAccess.resolve("main"))
            .thenReturn(OpenProjectAccessResult.authenticated(mock(OpenProjectApiClient.class)));
    }

    private MacroBlock getCalendarMacro(List<Block> result)
    {
        return getCalendarMacro(result, "true");
    }

    private MacroBlock getCalendarMacro(List<Block> result, String canEdit)
    {
        assertEquals(1, result.size());
        GroupBlock calendar = (GroupBlock) result.get(0);
        // The block wrapping the calendar tells the script of the macro the connection of the calendar.
        assertEquals("projectmanagement-calendar openproject-calendar-macro", calendar.getParameter("class"));
        assertEquals("main", calendar.getParameter("data-instance"));
        assertEquals(canEdit, calendar.getParameter("data-can-edit"));
        List<Block> calendarChildren = calendar.getChildren();
        return (MacroBlock) calendarChildren.get(calendarChildren.size() - 1);
    }

    /**
     * @return the message displayed when the events can't be loaded, the calendar REST resource answering with the
     *     given status
     */
    private static List<Block> getLoadErrorMessage(List<Block> result, String status)
    {
        return result.get(0).getChildren().stream()
            .filter(child -> status.equals(child.getParameter("data-status"))).findFirst().orElseThrow()
            .getChildren();
    }

    private static Map<String, String> getQueryParameters(String url) throws Exception
    {
        URIBuilder uriBuilder = new URIBuilder(url);
        assertEquals("/xwiki/rest/wikis/mywiki/projectmanagement/openproject/calendar", uriBuilder.getPath());
        return uriBuilder.getQueryParams().stream()
            .collect(Collectors.toMap(NameValuePair::getName, NameValuePair::getValue));
    }

    @Test
    void descriptor()
    {
        assertFalse(this.macro.supportsInlineMode());
        assertEquals(Set.of("OpenProject", "Content"), this.macro.getDescriptor().getDefaultCategories());
    }

    @Test
    void returnsTheMissingLicenseMessage() throws Exception
    {
        List<Block> licenseBlock = List.of(new WordBlock("license"));
        when(this.licenseChecker.getMissingLicenseBlock(this.context)).thenReturn(licenseBlock);

        assertSame(licenseBlock, this.macro.execute(this.parameters, "", this.context));

        // The connection is resolved by the listeners of this event.
        verifyNoInteractions(this.observationManager, this.openProjectAccess);
    }

    @Test
    void displaysTheWorkPackagesByDefault() throws Exception
    {
        MacroBlock calendar = getCalendarMacro(this.macro.execute(this.parameters, "", this.context));

        assertEquals("calendar", calendar.getId());
        assertEquals("false", calendar.getParameter("editable"));
        assertEquals(Map.of("instance", "main", "sprint", "false", "version", "false", "versionColor", "",
            "sprintColor", ""), getQueryParameters(calendar.getParameter("json")));
        // The context, passed to the calendar resource through its URL, doesn't outlive the macro.
        assertTrue(this.executionContext.getContext().isEmpty());
        assertEquals("openproject", this.parameters.getClient());
        verify(this.observationManager).notify(any(), same(this.macro), same(this.parameters));
        verify(this.stylingSetupManager).setupInstanceStyles();
        verify(this.stylingSetupManager).useInstanceStyle("main");
        verify(this.jsrx).use("openproject/js/calendarMacro.js");
        verify(this.jsx).use("OpenProject.Code.ViewAction");
    }

    @Test
    void explainsWhyTheEventsCantBeLoaded() throws Exception
    {
        List<Block> connectWarning = List.of(new WordBlock("connect"));
        when(this.userTokenChecker.getWarningBlock("main", OpenProjectAccessStatus.NOT_CONNECTED, false, this.context))
            .thenReturn(connectWarning);
        List<Block> forbiddenWarning = List.of(new WordBlock("forbidden"));
        when(this.userTokenChecker.getWarningBlock(eq("main"), any(Block.class), eq(false)))
            .thenReturn(forbiddenWarning);

        List<Block> result = this.macro.execute(this.parameters, "", this.context);

        // OpenProject rejected the token of the user, or the anonymous requests: same warning as for a user who isn't
        // connected, which invites them to connect their OpenProject account.
        assertEquals(connectWarning, getLoadErrorMessage(result, "401"));
        // The work packages might be visible to the OpenProject account of the user.
        assertEquals(forbiddenWarning, getLoadErrorMessage(result, "403"));
        // The other errors have the default message.
        assertEquals("box errormessage", getLoadErrorMessage(result, "other").get(0).getParameter("class"));
    }

    @Test
    void displaysSprintsAndVersionsOnly() throws Exception
    {
        this.parameters.setTypes(List.of(OpenProjectEventType.SPRINT, OpenProjectEventType.VERSION));
        this.parameters.setSprintColor("#ff0000");
        this.parameters.setVersionColor("#00ff00");
        this.parameters.setFilters("{\"query\":{}}");
        this.parameters.setLimit(10);

        MacroBlock calendar = getCalendarMacro(this.macro.execute(this.parameters, "", this.context));

        // Without the work package type, the work items are excluded from the calendar events.
        assertEquals(Map.of("instance", "main", "sprint", "true", "version", "true", "versionColor", "#00ff00",
            "sprintColor", "#ff0000", "limit", "10", "filters", "{\"query\":{}}", "excludeWorkItems", "true"),
            getQueryParameters(calendar.getParameter("json")));
    }

    @Test
    void returnsTheUserTokenWarning() throws Exception
    {
        List<Block> warningBlock = List.of(new WordBlock("warning"));
        when(this.openProjectAccess.resolve("main")).thenReturn(OpenProjectAccessResult.notConnected());
        when(this.userTokenChecker.getWarningBlock("main", OpenProjectAccessStatus.NOT_CONNECTED, false, this.context))
            .thenReturn(warningBlock);

        assertSame(warningBlock, this.macro.execute(this.parameters, "", this.context));

        verifyNoInteractions(this.stylingSetupManager, this.jsrx, this.jsx);
    }

    @Test
    void anonymousUsersCantEditTheWorkPackages() throws Exception
    {
        when(this.openProjectAccess.resolve("main"))
            .thenReturn(OpenProjectAccessResult.anonymous(mock(OpenProjectApiClient.class)));
        when(this.userTokenChecker.getWarningBlock("main", OpenProjectAccessStatus.ANONYMOUS, false, this.context))
            .thenReturn(List.of());

        MacroBlock calendar = getCalendarMacro(this.macro.execute(this.parameters, "", this.context), "false");

        assertEquals("calendar", calendar.getId());
    }

    @Test
    void requiresAnAccountWhenTheFiltersUseTheCurrentUser() throws Exception
    {
        this.parameters.setFilters("filters");
        when(this.currentUserFilterDetector.hasCurrentUserFilter(null, "filters")).thenReturn(true);
        when(this.openProjectAccess.resolve("main"))
            .thenReturn(OpenProjectAccessResult.anonymous(mock(OpenProjectApiClient.class)));
        List<Block> warningBlock = List.of(new WordBlock("connect"));
        when(this.userTokenChecker.getWarningBlock("main", OpenProjectAccessStatus.ANONYMOUS, true, this.context))
            .thenReturn(warningBlock);

        assertSame(warningBlock, this.macro.execute(this.parameters, "", this.context));
    }

    @Test
    void requiresAnAccountWhenTheLinkInTheContentUsesTheCurrentUser() throws Exception
    {
        when(this.contextComponentManager.hasComponent(WorkItemSource.class, "openproject/url")).thenReturn(true);
        when(this.contextComponentManager.getInstance(WorkItemSource.class, "openproject/url"))
            .thenReturn(new OpenProjectUrlWorkItemSource());
        this.parameters.setSource("url");
        when(this.currentUserFilterDetector.hasCurrentUserFilterInIdentifier("http://op/wp?query_props=me"))
            .thenReturn(true);
        when(this.openProjectAccess.resolve("main"))
            .thenReturn(OpenProjectAccessResult.anonymous(mock(OpenProjectApiClient.class)));
        List<Block> warningBlock = List.of(new WordBlock("connect"));
        when(this.userTokenChecker.getWarningBlock("main", OpenProjectAccessStatus.ANONYMOUS, true, this.context))
            .thenReturn(warningBlock);

        assertSame(warningBlock, this.macro.execute(this.parameters, "http://op/wp?query_props=me", this.context));
    }

    @Test
    void reportsALinkOfAnotherServerThanTheOneOfTheConnection() throws Exception
    {
        when(this.contextComponentManager.hasComponent(WorkItemSource.class, "openproject/url")).thenReturn(true);
        when(this.contextComponentManager.getInstance(WorkItemSource.class, "openproject/url"))
            .thenReturn(new OpenProjectUrlWorkItemSource());
        this.parameters.setSource("url");
        doThrow(new MacroExecutionException("other server")).when(this.linkChecker).check("main", OTHER_SERVER_LINK);

        MacroExecutionException exception = assertThrows(MacroExecutionException.class,
            () -> this.macro.execute(this.parameters, OTHER_SERVER_LINK, this.context));

        assertEquals("other server", exception.getMessage());
        verifyNoInteractions(this.userTokenChecker, this.stylingSetupManager, this.jsrx, this.jsx);
    }

    @Test
    void sendsTheIdsOfTheNamesOfTheQueryInTheContentToTheCalendar() throws Exception
    {
        WorkItemSource source = mock(WorkItemSource.class);
        when(source.read(eq("project = xwiki"), any())).thenReturn(WorkItemSelection.ofFilters(
            List.of(new LiveDataQuery.Filter("project", "=", new WorkItemName("xwiki")))));
        when(this.contextComponentManager.hasComponent(WorkItemSource.class, "query")).thenReturn(true);
        when(this.contextComponentManager.getInstance(WorkItemSource.class, "query")).thenReturn(source);
        when(this.nameResolver.resolve(eq("main"), anyList()))
            .thenReturn(List.of(new LiveDataQuery.Filter("project", "=", "14")));

        MacroBlock calendar = getCalendarMacro(this.macro.execute(this.parameters, "project = xwiki", this.context));

        // The calendar resource reads the id of the filtered project.
        assertEquals("{\"query\":{\"filters\":[{\"property\":\"project\",\"constraints\":[{\"operator\":\"=\","
            + "\"value\":\"14\"}]}]}}", getQueryParameters(calendar.getParameter("json")).get("filters"));
    }
}
