package com.xwiki.projectmanagement.openproject.chart.macro;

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

import org.xwiki.properties.annotation.PropertyDisplayType;
import org.xwiki.properties.annotation.PropertyGroup;
import org.xwiki.properties.annotation.PropertyHidden;
import org.xwiki.properties.annotation.PropertyOrder;

import com.xwiki.projectmanagement.chart.macro.ProjectManagementChartMacroParameters;
import com.xwiki.projectmanagement.internal.chart.displayer.BarChartDisplayer;
import com.xwiki.projectmanagement.model.WorkItem;
import com.xwiki.projectmanagement.openproject.OpenProjectInstance;
import com.xwiki.projectmanagement.openproject.OpenProjectInstanceHolder;
import com.xwiki.projectmanagement.openproject.OpenProjectProperty;
import com.xwiki.projectmanagement.openproject.OpenProjectWorkItemSource;
import com.xwiki.projectmanagement.openproject.chart.OpenProjectChartPreset;
import com.xwiki.projectmanagement.openproject.chart.OpenProjectChartTypeParams;
import com.xwiki.projectmanagement.openproject.chart.OpenProjectFilters;

/**
 * The parameters for the {@link com.xwiki.projectmanagement.openproject.internal.chart.OpenProjectChartMacro}.
 *
 * @version $Id$
 * @since 1.2.0-rc-1
 */
public class OpenProjectChartMacroParameters extends ProjectManagementChartMacroParameters
    implements OpenProjectInstanceHolder
{
    private String instance;

    /**
     * Default constructor. Sets the default values for the parameters.
     */
    public OpenProjectChartMacroParameters()
    {
        setProperty(WorkItem.KEY_STATUS);
        setType(BarChartDisplayer.TYPE);
    }

    /**
     * @return the OpenProject instance that should be used to retrieve work packages.
     */
    public String getInstance()
    {
        return instance;
    }

    /**
     * @param instance see {@link #getInstance()}.
     */
    @PropertyGroup("connection")
    @PropertyOrder(100)
    @PropertyDisplayType(OpenProjectInstance.class)
    public void setInstance(String instance)
    {
        this.instance = instance;
    }

    // The series are displayed after the widget of the source parameter, which selects the charted work packages. Each
    // parameter has its own order: XWiki 17.5+ drops the parameters having the order of another one (e.g. typeParams)
    // from the macro descriptor, so they are neither displayed by the macro editor nor set when the macro is executed.
    @PropertyDisplayType(OpenProjectFilters.class)
    @PropertyGroup("filters")
    @PropertyOrder(16)
    @Override
    public void setFilters(String filters)
    {
        super.setFilters(filters);
    }

    @PropertyDisplayType(OpenProjectWorkItemSource.class)
    @PropertyGroup("filters")
    @PropertyOrder(1)
    @Override
    public void setSource(String source)
    {
        super.setSource(source);
    }

    @PropertyDisplayType(OpenProjectProperty.class)
    @PropertyGroup("display")
    @PropertyOrder(40)
    @Override
    public void setProperty(String property)
    {
        super.setProperty(property);
    }

    // The options of the chart type are worded for OpenProject, e.g. "work packages".
    @PropertyDisplayType(OpenProjectChartTypeParams.class)
    @PropertyGroup("display")
    @PropertyOrder(50)
    @Override
    public void setTypeParams(String typeParams)
    {
        super.setTypeParams(typeParams);
    }

    @PropertyHidden
    @Override
    public void setClient(String client)
    {
        super.setClient(client);
    }

    @PropertyDisplayType(OpenProjectChartPreset.class)
    @PropertyGroup("filters")
    @PropertyOrder(15)
    @Override
    public void setPresetId(String preset)
    {
        super.setPresetId(preset);
    }
}
