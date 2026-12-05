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
package com.xwiki.projectmanagement.openproject.calendar.macro;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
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

import com.xwiki.projectmanagement.openproject.OpenProjectWorkItemSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Validate how the macro editor displays the parameters of the OpenProject calendar macro.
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
class OpenProjectCalendarMacroParametersTest
{
    private static final String SOURCE = "source";

    private static final String FILTERS = "filters";

    private static final String PRESET_ID = "presetId";

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    private BeanManager beanManager;

    private BeanDescriptor descriptor;

    @BeforeEach
    void setUp() throws Exception
    {
        // Used by the converter manager to look up the converters.
        this.componentManager.registerComponent(ComponentManager.class, "context", this.componentManager);
        this.beanManager = this.componentManager.getInstance(BeanManager.class);
        this.descriptor = this.beanManager.getBeanDescriptor(OpenProjectCalendarMacroParameters.class);
    }

    @Test
    void parametersHaveDistinctOrders()
    {
        Map<Integer, String> parameterByOrder = new HashMap<>();
        for (PropertyDescriptor property : this.descriptor.getProperties()) {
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

    @Test
    void instanceIsOptional() throws Exception
    {
        OpenProjectCalendarMacroParameters parameters = new OpenProjectCalendarMacroParameters();

        this.beanManager.populate(parameters, Map.of());

        assertNull(parameters.getInstance());
        assertFalse(this.descriptor.getProperty("instance").isMandatory());
        // The macro editor script looks for the Work Packages, Display and Connection tabs by these group ids.
        assertEquals(List.of("connection"), this.descriptor.getProperty("instance").getGroupDescriptor().getGroup());
    }

    @Test
    void clientIsHidden()
    {
        assertNull(this.descriptor.getProperty("client"));
    }

    @Test
    void sourceCanBeSet() throws Exception
    {
        OpenProjectCalendarMacroParameters parameters = new OpenProjectCalendarMacroParameters();

        this.beanManager.populate(parameters, Map.of(SOURCE, FILTERS));

        assertEquals(FILTERS, parameters.getSource());
    }

    @Test
    void filterParametersAreNotExclusive()
    {
        for (String parameter : List.of(SOURCE, FILTERS, PRESET_ID)) {
            PropertyDescriptor property = this.descriptor.getProperty(parameter);
            // The macro combines the filters and the preset, so the macro editor must not offer them as exclusive
            // choices (a feature), only display them together in the Filters tab.
            assertNull(property.getGroupDescriptor().getFeature(), parameter);
            assertEquals(List.of(FILTERS), property.getGroupDescriptor().getGroup(), parameter);
        }
    }

    @Test
    void sourceIsTheWorkPackageSelectionWidget()
    {
        // The source parameter is displayed as the widget choosing how the macro selects its work packages, first in
        // the Work Packages tab. It's not hidden: the macro editor only writes the parameters it displays.
        PropertyDescriptor source = this.descriptor.getProperty(SOURCE);
        assertEquals(OpenProjectWorkItemSource.class, source.getDisplayType());
        assertFalse(source.isDisplayHidden());
        assertEquals(1, getOrder(source));
        // The widget displays the preset under the filters.
        assertEquals(15, getOrder(this.descriptor.getProperty(PRESET_ID)));
        // The widget edits the filters, written as a query in the content: the macro editor only holds the value of
        // the deprecated filters parameter.
        assertTrue(this.descriptor.getProperty(FILTERS).isDisplayHidden());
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
