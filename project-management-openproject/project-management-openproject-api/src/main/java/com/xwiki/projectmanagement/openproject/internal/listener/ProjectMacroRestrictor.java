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
package com.xwiki.projectmanagement.openproject.internal.listener;

import java.util.List;
import java.util.regex.Pattern;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.component.annotation.Component;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.macro.MacroExecutionException;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.xwiki.commons.document.MacroUtils;
import com.xwiki.projectmanagement.exception.WorkItemSourceException;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceReader;
import com.xwiki.projectmanagement.source.WorkItemSource;
import com.xwiki.projectmanagement.source.WorkItemSourceContext;

/**
 * Restricts the work packages displayed by the OpenProject macros of a page created from the OpenProject space
 * template to the project of the space.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Component(roles = ProjectMacroRestrictor.class)
@Singleton
public class ProjectMacroRestrictor
{
    /**
     * The id of the chart macro, whose filters are its series.
     */
    public static final String CHART_MACRO = "openprojectchart";

    private static final String PROJECT = "project";

    private static final String FILTERS = "filters";

    private static final Pattern ORDER_BY_ONLY = Pattern.compile("ORDER\\s+BY\\b", Pattern.CASE_INSENSITIVE);

    @Inject
    private MacroUtils macroUtils;

    @Inject
    @Named(WorkItemSourceReader.DEFAULT_SOURCE)
    private WorkItemSource querySource;

    @Inject
    private WorkItemSourceReader sourceReader;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /**
     * Restricts the work packages of the given macro to the given project, if it reads its content as a query (the
     * default source), doesn't list work packages (deprecated {@code identifier} parameter) and isn't restricted to a
     * project already. The query of its content gets {@code project = <id> AND} in front of it, or becomes
     * {@code project = <id>} if it's empty; but a work item list or a calendar without content that has a
     * {@code filters} parameter, which can't be used with a content, gets the filter on the project in this parameter
     * instead (the filters of the chart are its series, combined with its content).
     *
     * @param macroBlock an OpenProject macro of a page created from the OpenProject space template
     * @param project the id of the project
     * @return {@code true} if the macro was modified
     */
    public boolean restrict(MacroBlock macroBlock, String project)
    {
        String filters = macroBlock.getParameter(FILTERS);
        String content = StringUtils.trimToEmpty(macroBlock.getContent());
        if (!isQuery(macroBlock) || filtersOnProject(filters) || queriesProject(content)) {
            return false;
        }
        String clause = PROJECT + " = " + project;
        if (!content.isEmpty()) {
            // A query made only of an ORDER BY has no condition to combine with the clause.
            String separator = ORDER_BY_ONLY.matcher(content).lookingAt() ? " " : " AND ";
            this.macroUtils.updateMacroContent(macroBlock, clause + separator + content);
        } else if (StringUtils.isNotBlank(filters) && !CHART_MACRO.equals(macroBlock.getId())) {
            try {
                macroBlock.setParameter(FILTERS,
                    this.sourceReader.mergeFilters(filters, List.of(new LiveDataQuery.Filter(PROJECT, "=", project))));
            } catch (MacroExecutionException e) {
                // Not reached: filters that can't be read are left as they are by filtersOnProject.
                return false;
            }
        } else {
            this.macroUtils.updateMacroContent(macroBlock, clause);
        }
        return true;
    }

    /**
     * @return {@code true} if the content of the given macro is a query (the default source) and it doesn't list work
     *     packages (deprecated {@code identifier} parameter)
     */
    private boolean isQuery(MacroBlock macroBlock)
    {
        String source = StringUtils.trimToNull(macroBlock.getParameter("source"));
        return (source == null || WorkItemSourceReader.DEFAULT_SOURCE.equals(source))
            && StringUtils.isBlank(macroBlock.getParameter("identifier"));
    }

    /**
     * @return {@code true} if the given query has a clause on the project, or can't be read (the macro fails anyway:
     *     it's left as it is)
     */
    private boolean queriesProject(String content)
    {
        if (content.isEmpty()) {
            return false;
        }
        try {
            return this.querySource.read(content, new WorkItemSourceContext("openproject")).getFilters().stream()
                .anyMatch(filter -> PROJECT.equals(filter.getProperty()));
        } catch (WorkItemSourceException e) {
            return true;
        }
    }

    /**
     * @return {@code true} if the given filters (of a work item macro, or one per series of a chart) have a filter on
     *     the project, or can't be read (the macro fails anyway: it's left as it is)
     */
    private boolean filtersOnProject(String filters)
    {
        if (StringUtils.isBlank(filters)) {
            return false;
        }
        try {
            return this.objectMapper.readTree(filters).findValuesAsText("property").contains(PROJECT);
        } catch (JsonProcessingException e) {
            return true;
        }
    }
}
