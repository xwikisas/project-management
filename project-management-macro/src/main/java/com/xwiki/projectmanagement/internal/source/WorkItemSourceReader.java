package com.xwiki.projectmanagement.internal.source;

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

import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.component.annotation.Component;
import org.xwiki.component.descriptor.ComponentDescriptor;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.rendering.macro.MacroExecutionException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xwiki.projectmanagement.exception.WorkItemSourceException;
import com.xwiki.projectmanagement.source.WorkItemName;
import com.xwiki.projectmanagement.source.WorkItemSelection;
import com.xwiki.projectmanagement.source.WorkItemSource;
import com.xwiki.projectmanagement.source.WorkItemSourceContext;

/**
 * Reads the content of a work item macro with the source chosen by its {@code source} parameter, and expresses the
 * selected work items with the existing macro parameters (see {@link WorkItemSourceResult}). Reading the content has
 * no side effect, so a macro can read it before its execution, e.g. to know whether the work items are filtered on the
 * current user.
 *
 * @version $Id$
 * @since 1.5.0
 */
@Component(roles = WorkItemSourceReader.class)
@Singleton
public class WorkItemSourceReader
{
    /**
     * The source used when the {@code source} parameter isn't set.
     */
    public static final String DEFAULT_SOURCE = "query";

    /**
     * The key of the identifier of the work items in the execution context of the client.
     */
    public static final String IDENTIFIER = "identifier";

    // The property of the Live Data configuration holding its query (the same word as the default source).
    private static final String QUERY = DEFAULT_SOURCE;

    private static final String FILTERS = "filters";

    private static final String SORT_SEPARATOR = ":";

    private static final String COMMA = ",";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Inject
    @Named("context")
    private Provider<ComponentManager> componentManagerProvider;

    /**
     * @param request the macro reading its content
     * @return the work items selected by the macro: when the content is empty, its filters and identifier, unchanged;
     *     otherwise, its filters combined with the filters read from the content (whose names are resolved by the
     *     name resolver of the request, if any, the names left being written as text, and whose filters on the same
     *     property are combined into one), the identifier read from the content, and the order of the content, if
     *     any, merged with the sort parameter of the request (see {@link #mergeSort(String, List)})
     * @throws MacroExecutionException if the source doesn't exist, if the content isn't valid for the source, if
     *     the content is used with a parameter it replaces, if the name resolver of the request rejects a property of a
     *     query or of its order or fails to resolve a name, or if the filters on the same property can't be combined
     */
    public WorkItemSourceResult read(WorkItemSourceRequest request) throws MacroExecutionException
    {
        if (StringUtils.isBlank(request.getContent())) {
            return new WorkItemSourceResult(request.getFilters(), request.getIdentifier(), Collections.emptyMap());
        }
        checkReplacedParameters(request);
        String source = StringUtils.defaultIfBlank(request.getSource(), DEFAULT_SOURCE).trim();
        WorkItemSelection selection;
        try {
            selection = getSource(request.getClient(), source)
                .read(request.getContent(), new WorkItemSourceContext(request.getClient()));
        } catch (WorkItemSourceException e) {
            throw new MacroExecutionException(e.getMessage(), e);
        }
        Map<String, String> clientScope = new LinkedHashMap<>(selection.getClientScope());
        String identifier = clientScope.remove(IDENTIFIER);
        // The identifier holds either the listed work items or a link: the listed work items win.
        if (!selection.getIds().isEmpty()) {
            identifier = String.join(COMMA, selection.getIds());
        }
        String filters = request.isFiltersReplaced() ? null : request.getFilters();
        return new WorkItemSourceResult(mergeFilters(filters, getFilters(request, source, selection)), identifier,
            clientScope, getSort(request, selection));
    }

    /**
     * @return the {@code sort} parameter of the request followed by the order of the selection on the properties that
     *     it doesn't sort, or {@code null} to keep the {@code sort} parameter when the selection has no order
     */
    private static String getSort(WorkItemSourceRequest request, WorkItemSelection selection)
        throws MacroExecutionException
    {
        if (selection.getSort().isEmpty()) {
            return null;
        }
        if (request.getNameResolver() != null) {
            request.getNameResolver().checkSort(selection.getSort());
        }
        return mergeSort(request.getSort(), selection.getSort());
    }

    /**
     * Merges the {@code sort} parameter of a macro with the order given by its content, the {@code sort} parameter
     * overriding the order of the content property by property.
     *
     * @param sort the {@code sort} parameter of the macro, e.g. {@code status:asc}, or {@code null}
     * @param sortEntries the order given by the content (e.g. the {@code ORDER BY} of a query, or the sort of a link)
     * @return the sort parameter followed by the given sort entries on the properties that it doesn't sort, in the
     *     format of the sort parameter
     * @since 1.6.0
     */
    public static String mergeSort(String sort, List<LiveDataQuery.SortEntry> sortEntries)
    {
        Map<String, String> entries = new LinkedHashMap<>();
        for (String entry : StringUtils.split(StringUtils.defaultString(sort), COMMA)) {
            String property = StringUtils.trim(StringUtils.substringBefore(entry, SORT_SEPARATOR));
            if (!property.isEmpty()) {
                entries.putIfAbsent(property, StringUtils.trim(entry));
            }
        }
        for (LiveDataQuery.SortEntry sortEntry : sortEntries) {
            entries.putIfAbsent(sortEntry.getProperty(),
                sortEntry.getProperty() + SORT_SEPARATOR + (sortEntry.isDescending() ? "desc" : "asc"));
        }
        return String.join(COMMA, entries.values());
    }

    /**
     * @return the filters of the selection, whose names are resolved by the name resolver of the request, if any, the
     *     names left being written as text, and whose filters on the same property are combined into one
     */
    private static List<LiveDataQuery.Filter> getFilters(WorkItemSourceRequest request, String source,
        WorkItemSelection selection) throws MacroExecutionException
    {
        List<LiveDataQuery.Filter> filters = selection.getFilters();
        // The properties of a query are checked by the name resolver, even without names.
        if (request.getNameResolver() != null && !filters.isEmpty()
            && (DEFAULT_SOURCE.equals(source) || hasNames(filters)))
        {
            filters = request.getNameResolver().resolve(filters);
        }
        try {
            return WorkItemFilterCombiner.combine(toText(filters));
        } catch (WorkItemSourceException e) {
            throw new MacroExecutionException(e.getMessage(), e);
        }
    }

    private static boolean hasNames(List<LiveDataQuery.Filter> filters)
    {
        return filters.stream().flatMap(filter -> filter.getConstraints().stream())
            .anyMatch(constraint -> constraint.getValue() instanceof WorkItemName);
    }

    /**
     * @return the filters with the names left written as text, as in the filters parameter
     */
    private static List<LiveDataQuery.Filter> toText(List<LiveDataQuery.Filter> filters)
    {
        if (!hasNames(filters)) {
            return filters;
        }
        List<LiveDataQuery.Filter> result = new ArrayList<>();
        for (LiveDataQuery.Filter filter : filters) {
            LiveDataQuery.Filter textFilter = new LiveDataQuery.Filter();
            textFilter.setProperty(filter.getProperty());
            textFilter.setMatchAll(filter.isMatchAll());
            for (LiveDataQuery.Constraint constraint : filter.getConstraints()) {
                Object value = constraint.getValue();
                textFilter.getConstraints().add(new LiveDataQuery.Constraint(
                    value instanceof WorkItemName ? ((WorkItemName) value).getName() : value,
                    constraint.getOperator()));
            }
            result.add(textFilter);
        }
        return result;
    }

    private static void checkReplacedParameters(WorkItemSourceRequest request) throws MacroExecutionException
    {
        if (StringUtils.isNotBlank(request.getIdentifier())) {
            throw new MacroExecutionException("The [identifier] parameter can't be used together with the macro "
                + "content: list the work items, or put their link, in the content instead.");
        }
        if (request.isFiltersReplaced() && StringUtils.isNotBlank(request.getFilters())) {
            throw new MacroExecutionException("The [filters] parameter can't be used together with the macro "
                + "content: write the filters in the content instead.");
        }
    }

    private WorkItemSource getSource(String client, String source) throws MacroExecutionException
    {
        ComponentManager componentManager = this.componentManagerProvider.get();
        List<String> hints = StringUtils.isEmpty(client) ? List.of(source) : List.of(client + '/' + source, source);
        try {
            for (String hint : hints) {
                String roleHint = findRoleHint(componentManager, hint);
                if (roleHint != null) {
                    return componentManager.getInstance(WorkItemSource.class, roleHint);
                }
            }
        } catch (ComponentLookupException e) {
            throw new MacroExecutionException(String.format("Failed to load the source [%s].", source), e);
        }
        throw new MacroExecutionException(String.format("Unknown source [%s].", source));
    }

    /**
     * @return the hint of the source component matching the given hint, ignoring the case (e.g. {@code LIST} for the
     *     {@code list} source), or {@code null} if there is none
     */
    private static String findRoleHint(ComponentManager componentManager, String hint)
    {
        if (componentManager.hasComponent(WorkItemSource.class, hint)) {
            return hint;
        }
        List<ComponentDescriptor<WorkItemSource>> descriptors =
            componentManager.getComponentDescriptorList((Type) WorkItemSource.class);
        return descriptors.stream().map(ComponentDescriptor::getRoleHint).filter(hint::equalsIgnoreCase).findFirst()
            .orElse(null);
    }

    /**
     * @param filters the filters, as a serialized Live Data configuration (or a list of configurations, one per chart
     *     dataset), or {@code null}
     * @param addedFilters the filters to add
     * @return the filters with the given filters added to their configuration, or to the configuration of each chart
     *     dataset
     * @throws MacroExecutionException if the filters can't be parsed
     */
    public String mergeFilters(String filters, List<LiveDataQuery.Filter> addedFilters)
        throws MacroExecutionException
    {
        if (addedFilters.isEmpty()) {
            return filters;
        }
        ArrayNode added = this.objectMapper.valueToTree(addedFilters);
        try {
            JsonNode root = StringUtils.isBlank(filters) ? null : this.objectMapper.readTree(filters);
            if (root == null || !root.isContainerNode() || root.isEmpty()) {
                // No filter: a single configuration (a single chart dataset).
                root = this.objectMapper.createObjectNode();
            }
            for (JsonNode configuration : root.isArray() ? root : List.of(root)) {
                if (configuration instanceof ObjectNode) {
                    addFilters((ObjectNode) configuration, added);
                }
            }
            return this.objectMapper.writeValueAsString(root);
        } catch (JsonProcessingException e) {
            throw new MacroExecutionException("Failed to parse the filters.", e);
        }
    }

    private static void addFilters(ObjectNode configuration, ArrayNode added)
    {
        JsonNode query = configuration.get(QUERY);
        ObjectNode queryNode = query instanceof ObjectNode ? (ObjectNode) query : configuration.putObject(QUERY);
        JsonNode filters = queryNode.get(FILTERS);
        ArrayNode filtersNode = filters instanceof ArrayNode ? (ArrayNode) filters : queryNode.putArray(FILTERS);
        filtersNode.addAll(added.deepCopy());
    }
}
