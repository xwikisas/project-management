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
package com.xwiki.projectmanagement.openproject.chart.macro;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.properties.BeanDescriptor;
import org.xwiki.properties.BeanManager;
import org.xwiki.properties.PropertyDescriptor;
import org.xwiki.properties.annotation.PropertyOrder;
import org.xwiki.properties.internal.DefaultBeanManager;
import org.xwiki.properties.internal.DefaultConverterManager;
import org.xwiki.properties.internal.converter.ConvertUtilsConverter;
import org.xwiki.properties.internal.converter.EnumConverter;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.mockito.MockitoComponentManager;

import com.xwiki.projectmanagement.model.WorkItem;
import com.xwiki.projectmanagement.openproject.OpenProjectInstanceHolder;
import com.xwiki.projectmanagement.openproject.OpenProjectWorkItemSource;
import com.xwiki.projectmanagement.openproject.chart.OpenProjectChartTypeParams;
import com.xwiki.projectmanagement.openproject.chart.OpenProjectFilters;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validate how the macro editor displays the parameters of the OpenProject chart macros.
 *
 * @version $Id$
 */
@ComponentTest
@ComponentList({
    DefaultBeanManager.class,
    DefaultConverterManager.class,
    EnumConverter.class,
    ConvertUtilsConverter.class
})
class OpenProjectChartMacroParametersTest
{
    private static final String SOURCE = "source";

    private static final String FILTERS = "filters";

    private static final String PRESET_ID = "presetId";

    private static final String TYPE = "type";

    private static final String PROPERTY = "property";

    private static final String OFFSET = "offset";

    private static final String TYPE_PARAMS = "typeParams";

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    private BeanManager beanManager;

    @BeforeEach
    void setUp() throws Exception
    {
        // Used by the converter manager to look up the converters.
        this.componentManager.registerComponent(ComponentManager.class, "context", this.componentManager);
        this.beanManager = this.componentManager.getInstance(BeanManager.class);
    }

    @ParameterizedTest
    @ValueSource(classes = { OpenProjectChartMacroParameters.class, OpenProjectOpenClosedMacroParameters.class })
    void parametersHaveDistinctOrders(Class<?> parametersClass)
    {
        Map<Integer, String> parameterByOrder = new HashMap<>();
        for (PropertyDescriptor property : this.beanManager.getBeanDescriptor(parametersClass).getProperties()) {
            Integer order = getOrder(property);
            if (order != null) {
                // XWiki 17.5+ keeps only one of the parameters having the same order in the macro descriptor: the
                // other ones are neither displayed by the macro editor nor set when the macro is executed.
                String other = parameterByOrder.put(order, property.getId());
                assertNull(other,
                    String.format("[%s] and [%s] have the same order [%s]", other, property.getId(), order));
            }
        }
    }

    @ParameterizedTest
    @ValueSource(classes = { OpenProjectChartMacroParameters.class, OpenProjectOpenClosedMacroParameters.class })
    void instanceIsOptional(Class<? extends OpenProjectInstanceHolder> parametersClass) throws Exception
    {
        OpenProjectInstanceHolder parameters = parametersClass.getDeclaredConstructor().newInstance();

        this.beanManager.populate(parameters, Map.of());

        assertNull(parameters.getInstance());
        assertFalse(this.beanManager.getBeanDescriptor(parametersClass).getProperty("instance").isMandatory());
    }

    @Test
    void chartParameters() throws Exception
    {
        BeanDescriptor descriptor = this.beanManager.getBeanDescriptor(OpenProjectChartMacroParameters.class);

        assertNull(descriptor.getProperty("client"));
        // The macro editor script looks for the Work Packages, Display and Connection tabs by these group ids.
        assertEquals(List.of("connection"), descriptor.getProperty("instance").getGroupDescriptor().getGroup());
        // The macro combines the source, the series and the preset, so the macro editor must not offer them as
        // exclusive choices (a feature), only display them together in the Filters tab.
        for (String parameter : List.of(SOURCE, FILTERS, PRESET_ID)) {
            PropertyDescriptor property = descriptor.getProperty(parameter);
            assertNull(property.getGroupDescriptor().getFeature(), parameter);
            assertEquals(List.of(FILTERS), property.getGroupDescriptor().getGroup(), parameter);
        }
        // The source parameter is displayed as the widget choosing how the macro selects its work packages, first in
        // the Work Packages tab. It's not hidden: the macro editor only writes the parameters it displays.
        PropertyDescriptor source = descriptor.getProperty(SOURCE);
        assertEquals(OpenProjectWorkItemSource.class, source.getDisplayType());
        assertFalse(source.isDisplayHidden());
        assertEquals(1, getOrder(source));
        // The widget displays the preset under the filters.
        assertEquals(15, getOrder(descriptor.getProperty(PRESET_ID)));
        // The filters of a chart are its series, displayed for every way of selecting the charted work packages.
        PropertyDescriptor series = descriptor.getProperty(FILTERS);
        assertEquals(OpenProjectFilters.class, series.getDisplayType());
        assertFalse(series.isDisplayHidden());
        assertEquals(16, getOrder(series));
        // Skipping work packages makes little sense for a chart: the parameter only stays for the existing macros.
        assertTrue(descriptor.getProperty(OFFSET).isDisplayHidden());
        // The widget of the options of the chart type displays the OpenProject texts, e.g. "work packages", at the
        // same place as the generic one.
        assertChartOptions(descriptor, List.of("display"), 50);
    }

    @Test
    void sourceCanBeSet() throws Exception
    {
        OpenProjectChartMacroParameters parameters = new OpenProjectChartMacroParameters();

        this.beanManager.populate(parameters, Map.of(SOURCE, "url"));

        assertEquals("url", parameters.getSource());
    }

    @Test
    void openClosedParameters()
    {
        BeanDescriptor descriptor = this.beanManager.getBeanDescriptor(OpenProjectOpenClosedMacroParameters.class);

        // The Open vs. Closed chart sets its work packages, its type and its series itself.
        for (String parameter : List.of(FILTERS, SOURCE, TYPE, PROPERTY, PRESET_ID, OFFSET, "datasetsLabels")) {
            assertNull(descriptor.getProperty(parameter), parameter);
        }
        assertChartOptions(descriptor, List.of(), 20);
    }

    @Test
    void openClosedMacroKeepsItsChartWhateverTheCallSays() throws Exception
    {
        OpenProjectOpenClosedMacroParameters parameters = new OpenProjectOpenClosedMacroParameters();
        String filters = parameters.getFilters();

        this.beanManager.populate(parameters,
            Map.of(FILTERS, "[]", TYPE, "pie", PROPERTY, "status", PRESET_ID, "1", OFFSET, "5"));

        assertEquals(filters, parameters.getFilters());
        assertEquals("line", parameters.getType());
        assertEquals(WorkItem.KEY_CREATION_DATE, parameters.getProperty());
        assertNull(parameters.getPresetId());
        assertEquals(0L, parameters.getOffset());
    }

    private static void assertChartOptions(BeanDescriptor descriptor, List<String> group, int order)
    {
        PropertyDescriptor chartOptions = descriptor.getProperty(TYPE_PARAMS);
        assertEquals(OpenProjectChartTypeParams.class, chartOptions.getDisplayType());
        assertFalse(chartOptions.isDisplayHidden());
        assertEquals(order, getOrder(chartOptions));
        List<String> actualGroup = chartOptions.getGroupDescriptor() != null
            && chartOptions.getGroupDescriptor().getGroup() != null ? chartOptions.getGroupDescriptor().getGroup()
            : List.of();
        assertEquals(group, actualGroup);
    }

    private static Integer getOrder(PropertyDescriptor property)
    {
        for (Method method : new Method[] { property.getWriteMethod(), property.getReadMethod() }) {
            if (method != null && method.isAnnotationPresent(PropertyOrder.class)) {
                return method.getAnnotation(PropertyOrder.class).value();
            }
        }
        return null;
    }
}
