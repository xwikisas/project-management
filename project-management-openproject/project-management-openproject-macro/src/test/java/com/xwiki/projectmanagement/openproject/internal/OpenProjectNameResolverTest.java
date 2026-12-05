package com.xwiki.projectmanagement.openproject.internal;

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

import java.util.List;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xwiki.projectmanagement.exception.WorkItemRetrievalException;
import com.xwiki.projectmanagement.model.PaginatedResult;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccess;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccessResult;
import com.xwiki.projectmanagement.openproject.internal.processing.OpenProjectWorkItemFields;
import com.xwiki.projectmanagement.openproject.internal.processing.WorkPackageFieldsCache;
import com.xwiki.projectmanagement.openproject.model.Status;
import com.xwiki.projectmanagement.openproject.model.WorkPackageField;
import com.xwiki.projectmanagement.source.WorkItemName;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link OpenProjectNameResolver}.
 *
 * @version $Id$
 */
@ComponentTest
class OpenProjectNameResolverTest
{
    private static final String INSTANCE = "main";

    @InjectMockComponents
    private OpenProjectNameResolver resolver;

    @MockComponent
    private OpenProjectAccess openProjectAccess;

    @MockComponent
    private WorkPackageFieldsCache workPackageFieldsCache;

    @Mock
    private OpenProjectApiClient apiClient;

    private OpenProjectAccessResult access;

    @BeforeEach
    void setUp() throws Exception
    {
        this.access = OpenProjectAccessResult.authenticated(this.apiClient);
        when(this.openProjectAccess.resolve(INSTANCE)).thenReturn(this.access);
        when(this.workPackageFieldsCache.getFields(INSTANCE, this.access))
            .thenReturn(OpenProjectWorkItemFields.empty());
        Status closed = new Status();
        closed.setId(12);
        closed.setName("Closed");
        when(this.apiClient.getStatuses()).thenReturn(new PaginatedResult<>(List.of(closed), 0, 1, 1));
    }

    @Test
    void resolveReplacesTheNamesByIds() throws Exception
    {
        // Without the fields of the instance, the names of the generic properties are still resolved.
        when(this.workPackageFieldsCache.getFields(INSTANCE, this.access))
            .thenThrow(new WorkItemRetrievalException("Failed", 500));

        List<LiveDataQuery.Filter> resolved =
            this.resolver.resolve(INSTANCE, List.of(statusFilter(new WorkItemName("closed"))));

        assertEquals("12", resolved.get(0).getConstraints().get(0).getValue());
    }

    @Test
    void resolveFailsOnAnUnknownName()
    {
        List<LiveDataQuery.Filter> filters = List.of(statusFilter(new WorkItemName("Done")));

        assertEquals("The OpenProject status [Done] of the filter on [status] doesn't exist or you are not allowed to "
            + "view it.", assertThrows(MacroExecutionException.class, () -> this.resolver.resolve(INSTANCE, filters))
            .getMessage());
    }

    @Test
    void resolveFailsOnAnUnknownProperty() throws Exception
    {
        when(this.workPackageFieldsCache.getFields(INSTANCE, this.access))
            .thenReturn(new OpenProjectWorkItemFields(List.of(), List.of("status")));
        // The property is checked even without names.
        List<LiveDataQuery.Filter> filters = List.of(new LiveDataQuery.Filter("colour", "=", "red"));

        MacroExecutionException exception =
            assertThrows(MacroExecutionException.class, () -> this.resolver.resolve(INSTANCE, filters));

        assertEquals("Unknown property [colour]: use the id of a work package property, for example status, "
            + "assignees or targetVersion, or the name of a custom field.", exception.getMessage());
        // The macro error box displays the message of the root cause.
        assertNull(exception.getCause().getCause());
    }

    @Test
    void checkSortFailsOnAPropertyThatOpenProjectCantSort() throws Exception
    {
        WorkPackageField labels = new WorkPackageField();
        labels.setKey("customField1");
        labels.setName("Labels");
        labels.setSortable(false);
        when(this.workPackageFieldsCache.getFields(INSTANCE, this.access))
            .thenReturn(new OpenProjectWorkItemFields(List.of(labels)));

        this.resolver.checkSort(INSTANCE, List.of(new LiveDataQuery.SortEntry("dueDate", true),
            new LiveDataQuery.SortEntry("status", false)));
        for (String property : List.of("Labels", "colour")) {
            List<LiveDataQuery.SortEntry> sort = List.of(new LiveDataQuery.SortEntry(property));
            assertEquals(String.format("The work packages can't be sorted on the property [%s]: use the id of a "
                + "sortable work package property, for example status, priority or dueDate, or the name of a custom "
                + "field.", property), assertThrows(MacroExecutionException.class,
                    () -> this.resolver.checkSort(INSTANCE, sort)).getMessage());
        }

        // Without the fields of the instance, the properties aren't checked.
        when(this.workPackageFieldsCache.getFields(INSTANCE, this.access))
            .thenThrow(new WorkItemRetrievalException("Failed", 500));
        this.resolver.checkSort(INSTANCE, List.of(new LiveDataQuery.SortEntry("colour")));

        // Nor when the instance can't be used: the macro reports it.
        when(this.openProjectAccess.resolve(INSTANCE)).thenReturn(OpenProjectAccessResult.notConfigured());
        this.resolver.checkSort(INSTANCE, List.of(new LiveDataQuery.SortEntry("colour")));
    }

    @Test
    void resolveFailsOnConditionsThatOpenProjectCantApply() throws Exception
    {
        WorkPackageField labels = new WorkPackageField();
        labels.setKey("customField1");
        labels.setName("Labels");
        labels.setFilterKey("customField1");
        labels.setFilterValueType("[]CustomOption");
        labels.setFilterOperators(List.of("=", "&=", "!"));
        OpenProjectWorkItemFields fields = new OpenProjectWorkItemFields(List.of(labels));
        when(this.workPackageFieldsCache.getFields(INSTANCE, this.access)).thenReturn(fields);
        when(this.workPackageFieldsCache.getMultiValueFields(INSTANCE, this.apiClient, fields))
            .thenReturn(Set.of("customField1"));
        List<LiveDataQuery.Filter> filters =
            List.of(new LiveDataQuery.Filter("Labels", "=", "1"), new LiveDataQuery.Filter("Labels", "!", "2"));

        assertEquals("The conditions on [Labels] can't be combined: OpenProject keeps a single condition on a field "
            + "having several values, for example write Labels ALL IN (a, b) instead of Labels = a AND Labels = b.",
            assertThrows(MacroExecutionException.class, () -> this.resolver.resolve(INSTANCE, filters)).getMessage());

        // When the fields having several values are unknown, the conditions are combined as on the other fields.
        when(this.workPackageFieldsCache.getMultiValueFields(INSTANCE, this.apiClient, fields))
            .thenThrow(new WorkItemRetrievalException("Failed", 500));
        assertEquals(filters, this.resolver.resolve(INSTANCE, filters));
    }

    @Test
    void resolveKeepsTheFiltersWhenOpenProjectCantBeReached() throws Exception
    {
        when(this.apiClient.getStatuses()).thenThrow(new WorkItemRetrievalException("Unreachable", 503));
        List<LiveDataQuery.Filter> filters = List.of(statusFilter(new WorkItemName("Closed")));

        assertSame(filters, this.resolver.resolve(INSTANCE, filters));
    }

    @Test
    void resolveKeepsTheFiltersWithoutOpenProjectClient() throws Exception
    {
        when(this.openProjectAccess.resolve(any())).thenReturn(OpenProjectAccessResult.notConfigured());
        List<LiveDataQuery.Filter> filters = List.of(statusFilter(new WorkItemName("Closed")));

        assertSame(filters, this.resolver.resolve("unknown", filters));
    }

    private static LiveDataQuery.Filter statusFilter(Object value)
    {
        return new LiveDataQuery.Filter("status", "=", value);
    }
}
