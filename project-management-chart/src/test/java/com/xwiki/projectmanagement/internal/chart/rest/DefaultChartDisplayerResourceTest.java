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
package com.xwiki.projectmanagement.internal.chart.rest;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.xwiki.localization.ContextualLocalizationManager;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.xwiki.projectmanagement.chart.displayer.ChartTypeDisplayer;
import com.xwiki.projectmanagement.chart.model.ChartDisplayerParameterInfo;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link DefaultChartDisplayerResource}.
 *
 * @version $Id$
 */
@ComponentTest
class DefaultChartDisplayerResourceTest
{
    private static final String PERIOD = "period";

    private static final String LABEL = "label";

    private static final String METRIC = "metric";

    @InjectMockComponents
    private DefaultChartDisplayerResource resource;

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    @MockComponent
    private ContextualLocalizationManager l10n;

    @Test
    void getChartDisplayerInfoTranslatesTheValues() throws Exception
    {
        ChartTypeDisplayer displayer = this.componentManager.registerMockComponent(ChartTypeDisplayer.class, "line");
        when(displayer.getParameterTypeTemplate()).thenReturn(Map.of(PERIOD, "DAILY", LABEL, ""));
        when(displayer.getParameterTypeValues()).thenReturn(Map.of(PERIOD, List.of("HOURLY", "DAILY")));
        when(this.l10n.getTranslationPlain("projectmanagement.chart.line.parameter.period"))
            .thenReturn("Date Grouping");
        when(this.l10n.getTranslationPlain("projectmanagement.chart.parameter.period.value.HOURLY"))
            .thenReturn("Hourly");

        Map<String, ChartDisplayerParameterInfo> parameters = new LinkedHashMap<>();
        this.resource.getChartDisplayerInfo("line", null, null).forEach(info -> parameters.put(info.getId(), info));

        ChartDisplayerParameterInfo period = parameters.get(PERIOD);
        assertEquals("Date Grouping", period.getLabel());
        assertEquals(List.of("HOURLY", "DAILY"), period.getValues());
        // The values without translation are displayed as is, in the order of the values.
        Map<String, String> expectedLabels = new LinkedHashMap<>();
        expectedLabels.put("HOURLY", "Hourly");
        expectedLabels.put("DAILY", "DAILY");
        assertEquals(expectedLabels, period.getValueLabels());
        assertEquals(List.of("HOURLY", "DAILY"), List.copyOf(period.getValueLabels().keySet()));
        // A parameter that takes any value has no value labels.
        assertNull(parameters.get(LABEL).getValueLabels());
    }

    @Test
    void getChartDisplayerInfoUsesTheTextsOfTheClient() throws Exception
    {
        ChartTypeDisplayer displayer = this.componentManager.registerMockComponent(ChartTypeDisplayer.class, "pie");
        when(displayer.getParameterTypeTemplate()).thenReturn(Map.of(METRIC, "count"));
        when(displayer.getParameterTypeValues()).thenReturn(Map.of(METRIC, List.of("count")));
        when(this.l10n.getTranslationPlain("projectmanagement.chart.pie.parameter.metric")).thenReturn("Measure");
        when(this.l10n.getTranslationPlain("projectmanagement.chart.pie.parameter.metric.description"))
            .thenReturn("Default: the number of work items.");
        when(this.l10n.getTranslationPlain("openproject.chart.pie.parameter.metric.description"))
            .thenReturn("Default: the number of work packages.");
        when(this.l10n.getTranslationPlain("projectmanagement.chart.parameter.metric.value.count")).thenReturn("Count");

        ChartDisplayerParameterInfo metric = this.resource.getChartDisplayerInfo("pie", "openproject", null).get(0);

        // The client words the texts it has its own way, the other texts are the generic ones.
        assertEquals("Default: the number of work packages.", metric.getDescription());
        assertEquals("Measure", metric.getLabel());
        assertEquals(Map.of("count", "Count"), metric.getValueLabels());
        // Without client, the texts are the generic ones.
        assertEquals("Default: the number of work items.",
            this.resource.getChartDisplayerInfo("pie", "", null).get(0).getDescription());
    }

    @Test
    void getChartDisplayerInfoUsesTheTextsOfTheMacro() throws Exception
    {
        ChartTypeDisplayer displayer = this.componentManager.registerMockComponent(ChartTypeDisplayer.class, "line");
        Map<String, Object> template = new LinkedHashMap<>();
        template.put(METRIC, "count");
        template.put(PERIOD, "DAILY");
        when(displayer.getParameterTypeTemplate()).thenReturn(template);
        when(displayer.getParameterTypeValues()).thenReturn(Map.of());
        when(this.l10n.getTranslationPlain("projectmanagement.chart.line.parameter.metric")).thenReturn("Measure");
        when(this.l10n.getTranslationPlain("openproject.chart.line.parameter.metric.description"))
            .thenReturn("Default: the number of work packages.");
        when(this.l10n.getTranslationPlain("openproject.openprojectopenclosed.chart.line.parameter.metric.description"))
            .thenReturn("Default: the cumulative number of work packages.");
        when(this.l10n.getTranslationPlain("projectmanagement.chart.line.parameter.period.description"))
            .thenReturn("Only used when grouping by a date.");
        when(this.l10n.getTranslationPlain("projectmanagement.mymacro.chart.line.parameter.period.description"))
            .thenReturn("How the dates are grouped.");

        List<ChartDisplayerParameterInfo> openClosed =
            this.resource.getChartDisplayerInfo("line", "openproject", "openprojectopenclosed");

        // The macro words the texts it has its own way, the other texts are the ones of the client, then the generic
        // ones.
        assertEquals("Default: the cumulative number of work packages.", openClosed.get(0).getDescription());
        assertEquals("Measure", openClosed.get(0).getLabel());
        assertEquals("Only used when grouping by a date.", openClosed.get(1).getDescription());
        // Without its own text, the macro has the one of the client, then its generic one.
        List<ChartDisplayerParameterInfo> chart =
            this.resource.getChartDisplayerInfo("line", "openproject", "mymacro");
        assertEquals("Default: the number of work packages.", chart.get(0).getDescription());
        assertEquals("How the dates are grouped.", chart.get(1).getDescription());
    }
}
