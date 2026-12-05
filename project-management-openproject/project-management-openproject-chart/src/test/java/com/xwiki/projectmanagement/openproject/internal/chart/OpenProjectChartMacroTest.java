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
package com.xwiki.projectmanagement.openproject.internal.chart;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import javax.inject.Named;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.observation.ObservationManager;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.rendering.transformation.MacroTransformationContext;
import org.xwiki.test.annotation.BeforeComponent;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.xwiki.projectmanagement.ProjectManagementClientExecutionContext;
import com.xwiki.projectmanagement.ProjectManagementManager;
import com.xwiki.projectmanagement.chart.displayer.ChartTypeDisplayer;
import com.xwiki.projectmanagement.internal.DefaultProjectManagementClientExecutionContext;
import com.xwiki.projectmanagement.internal.macro.ProjectManagementAsyncExecutor;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceReader;
import com.xwiki.projectmanagement.model.PaginatedResult;
import com.xwiki.projectmanagement.model.WorkItem;
import com.xwiki.projectmanagement.openproject.internal.CurrentUserFilterDetector;
import com.xwiki.projectmanagement.openproject.internal.LicenseChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectLinkChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectMacroTestUtils;
import com.xwiki.projectmanagement.openproject.internal.UserTokenChecker;
import com.xwiki.projectmanagement.openproject.internal.source.OpenProjectUrlWorkItemSource;
import com.xwiki.projectmanagement.openproject.chart.macro.OpenProjectChartMacroParameters;
import com.xwiki.projectmanagement.source.WorkItemSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link OpenProjectChartMacro}.
 *
 * @version $Id$
 */
@ComponentTest
@ComponentList(WorkItemSourceReader.class)
class OpenProjectChartMacroTest
{
    private static final String OPENPROJECT = "openproject";

    private static final String OTHER_SERVER_LINK = "https://other.example.com/projects/demo/work_packages";

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    @InjectMockComponents
    private OpenProjectChartMacro macro;

    @MockComponent
    @Named("context")
    private ComponentManager contextComponentManager;

    @MockComponent
    private OpenProjectLinkChecker linkChecker;

    @MockComponent
    private LicenseChecker licenseChecker;

    @MockComponent
    private UserTokenChecker userTokenChecker;

    @MockComponent
    private CurrentUserFilterDetector currentUserFilterDetector;

    @MockComponent
    private ObservationManager observationManager;

    @MockComponent
    private ProjectManagementManager projectManagementManager;

    @MockComponent
    private ProjectManagementAsyncExecutor asyncExecutor;


    @MockComponent
    @Named("bar")
    private ChartTypeDisplayer barDisplayer;

    private final MacroTransformationContext context = new MacroTransformationContext();

    private final DefaultProjectManagementClientExecutionContext executionContext =
        new DefaultProjectManagementClientExecutionContext();

    private final OpenProjectChartMacroParameters parameters = new OpenProjectChartMacroParameters();

    private final PaginatedResult<WorkItem> workItems = new PaginatedResult<>(List.of(new WorkItem()), 0, 100, 1);

    private final Map<String, Long> counts = Map.of("New", 3L);

    private final List<Block> chart = List.of(new WordBlock("chart"));

    @BeforeComponent
    void registerExecutionContext() throws Exception
    {
        this.componentManager.registerComponent(ProjectManagementClientExecutionContext.class,
            this.executionContext);
    }

    @BeforeEach
    void setUp() throws Exception
    {
        this.executionContext.setContext(null);
        this.parameters.setInstance("main");
        when(this.licenseChecker.getMissingLicenseBlock(this.context)).thenReturn(List.of());
        OpenProjectMacroTestUtils.executeSynchronously(this.asyncExecutor);
        when(this.barDisplayer.getParameterTypeTemplate()).thenReturn(new HashMap<>());
        when(this.projectManagementManager.countWorkItems(OPENPROJECT, List.of(), WorkItem.KEY_STATUS))
            .thenReturn(Optional.of(this.counts));
        when(this.barDisplayer.executeCounts(List.of(this.counts), WorkItem.KEY_STATUS, List.of(), this.context,
            new HashMap<>())).thenReturn(this.chart);
        when(this.barDisplayer.execute(List.of(this.workItems), WorkItem.KEY_STATUS, List.of(), this.context,
            new HashMap<>())).thenReturn(this.chart);
    }

    @Test
    void descriptor()
    {
        assertFalse(this.macro.supportsInlineMode());
        assertEquals(Set.of("OpenProject", "Content"), this.macro.getDescriptor().getDefaultCategories());
    }

    @Test
    void displaysTheWorkItemsOfTheInstance() throws Exception
    {
        Map<String, Object> clientCallContext = new HashMap<>();
        when(this.projectManagementManager.countWorkItems(OPENPROJECT, List.of(), WorkItem.KEY_STATUS))
            .thenAnswer(invocation -> {
                clientCallContext.putAll(this.executionContext.getContext());
                return Optional.of(this.counts);
            });

        assertChart(this.chart, this.macro.execute(this.parameters, "", this.context));

        assertEquals("openproject", this.parameters.getClient());
        // The instance is made available to the OpenProject client through the execution context.
        assertEquals("main", clientCallContext.get("instance"));
        // The context doesn't outlive the macro.
        assertTrue(this.executionContext.getContext().isEmpty());
    }

    @Test
    void chartsTheNumberOfWorkItemsCountedByTheClient() throws Exception
    {
        assertChart(this.chart, this.macro.execute(this.parameters, "", this.context));

        // The work items aren't retrieved: OpenProject counts them by status.
        verify(this.projectManagementManager, never()).getAllWorkItems(any(), any(), any(), anyInt());
        verify(this.projectManagementManager, never()).getWorkItems(any(), anyInt(), anyInt(), any(), any());
    }

    @Test
    void returnsTheUserTokenWarning() throws Exception
    {
        List<Block> warningBlock = List.of(new WordBlock("warning"));
        when(this.userTokenChecker.getWarningBlock("main", false, this.context)).thenReturn(warningBlock);

        assertSame(warningBlock, this.macro.execute(this.parameters, "", this.context));

        verifyNoInteractions(this.asyncExecutor, this.projectManagementManager);
        assertNull(this.executionContext.get("instance"));
    }

    @Test
    void requiresAnAccountWhenTheFiltersUseTheCurrentUser() throws Exception
    {
        this.parameters.setFilters("filters");
        when(this.currentUserFilterDetector.hasCurrentUserFilter(null, "filters")).thenReturn(true);
        List<Block> warningBlock = List.of(new WordBlock("connect"));
        when(this.userTokenChecker.getWarningBlock("main", true, this.context)).thenReturn(warningBlock);

        assertSame(warningBlock, this.macro.execute(this.parameters, "", this.context));

        verifyNoInteractions(this.asyncExecutor, this.projectManagementManager);
    }

    private static void assertChart(List<Block> chart, List<Block> result)
    {
        // The asynchronous executor wraps the result, so that it can be initialized after an asynchronous rendering.
        assertEquals(chart, result);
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
        List<Block> warningBlock = List.of(new WordBlock("connect"));
        when(this.userTokenChecker.getWarningBlock("main", true, this.context)).thenReturn(warningBlock);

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
        verifyNoInteractions(this.asyncExecutor, this.projectManagementManager);
    }
}
