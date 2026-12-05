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

import java.time.Clock;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.rendering.transformation.MacroTransformationContext;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.xwiki.projectmanagement.internal.source.WorkItemNameResolver;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceResult;
import com.xwiki.projectmanagement.model.WorkItem;
import com.xwiki.projectmanagement.openproject.internal.LastDaysPeriod;
import com.xwiki.projectmanagement.openproject.internal.MacroParameterChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectClient;
import com.xwiki.projectmanagement.openproject.chart.macro.OpenProjectChartMacroParameters;
import com.xwiki.projectmanagement.openproject.chart.macro.OpenProjectOpenClosedMacroParameters;

/**
 * Defines the open v closed macro that is a wrapper for the chart macro with predefined parameters.
 *
 * @version $Id$
 * @since 1.3.0
 */
@Component
@Named("openprojectopenclosed")
@Singleton
public class OpenProjectOpenClosedMacro extends OpenProjectChartMacro
{
    @Inject
    private Provider<Clock> clockProvider;

    /**
     * Default constructor.
     */
    public OpenProjectOpenClosedMacro()
    {
        super("OpenProject - Open vs. Closed Work Packages",
            "Display a chart comparing the open work packages against the closed work packages.",
            OpenProjectOpenClosedMacroParameters.class);
        setDefaultCategories(Set.of(OpenProjectClient.CLIENT_PRETTY_NAME, DEFAULT_CATEGORY_CONTENT));
    }

    @Override
    public List<Block> execute(OpenProjectChartMacroParameters parameters, String content,
        MacroTransformationContext context) throws MacroExecutionException
    {
        if (parameters instanceof OpenProjectOpenClosedMacroParameters) {
            MacroParameterChecker.checkNumber("days", ((OpenProjectOpenClosedMacroParameters) parameters).getDays(), 0,
                context);
        }
        // The chart always compares the open and the closed work packages by creation date: the parameters defining it
        // are forced, whatever the macro call says.
        OpenProjectOpenClosedMacroParameters defaults = new OpenProjectOpenClosedMacroParameters();
        parameters.setType(defaults.getType());
        parameters.setProperty(defaults.getProperty());
        parameters.setFilters(defaults.getFilters());
        parameters.setPresetId(defaults.getPresetId());
        parameters.setOffset(defaults.getOffset());
        try {
            // The chart macro translates the labels.
            parameters.setDatasetsLabels(objectMapper.writeValueAsString(
                Arrays.asList("openproject.openprojectopenclosed.labels.open",
                    "openproject.openprojectopenclosed.labels.closed")));
        } catch (JsonProcessingException e) {
            throw new MacroExecutionException("Failed to get the chart labels.", e);
        }
        return super.execute(parameters, content, context);
    }

    @Override
    protected WorkItemSourceResult readSource(OpenProjectChartMacroParameters parameters, String content,
        WorkItemNameResolver nameResolver) throws MacroExecutionException
    {
        // The compared work packages are fixed: the macro content is ignored.
        return super.readSource(parameters, "", nameResolver);
    }

    @Override
    protected void updateFilters(List<List<LiveDataQuery.Filter>> filters, OpenProjectChartMacroParameters parameters)
        throws MacroExecutionException
    {
        if (parameters instanceof OpenProjectOpenClosedMacroParameters) {
            int days = ((OpenProjectOpenClosedMacroParameters) parameters).getDays();
            String value = new LastDaysPeriod(days, this.clockProvider.get()).toDateTimeInterval();
            for (List<LiveDataQuery.Filter> filterSet : filters) {
                filterSet.add(new LiveDataQuery.Filter(WorkItem.KEY_CREATION_DATE, "between", value));
            }
        } else {
            throw new MacroExecutionException("Something went wrong");
        }
    }

    @Override
    protected List<LiveDataQuery.SortEntry> getSortEntries(OpenProjectChartMacroParameters parameters)
    {
        // When there are more work packages than the limit, leave out the oldest ones rather than the newest.
        return List.of(new LiveDataQuery.SortEntry(WorkItem.KEY_CREATION_DATE, true));
    }
}
