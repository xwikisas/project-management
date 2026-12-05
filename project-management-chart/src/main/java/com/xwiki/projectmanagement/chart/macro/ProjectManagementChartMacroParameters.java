package com.xwiki.projectmanagement.chart.macro;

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

import org.xwiki.properties.annotation.PropertyDisplayHidden;
import org.xwiki.properties.annotation.PropertyDisplayType;
import org.xwiki.properties.annotation.PropertyGroup;
import org.xwiki.properties.annotation.PropertyOrder;
import org.xwiki.stability.Unstable;

import com.xwiki.projectmanagement.ProjectManagementProperty;
import com.xwiki.projectmanagement.chart.ProjectManagementChartType;
import com.xwiki.projectmanagement.chart.ProjectManagementChartTypeParams;
import com.xwiki.projectmanagement.chart.ProjectManagementFilters;
import com.xwiki.projectmanagement.chart.ProjectManagementLabels;
import com.xwiki.projectmanagement.chart.displayer.ChartTypeDisplayer;
import com.xwiki.projectmanagement.internal.chart.displayer.PieChartDisplayer;
import com.xwiki.projectmanagement.macro.ProjectManagementAsyncMacroParams;

/**
 * Bean that represents the parameters used by the
 * {@link com.xwiki.projectmanagement.internal.chart.macro.AbstractProjectManagementChartMacro} implementers.
 *
 * @version $Id$
 * @since 1.2.0-rc-1
 */
public class ProjectManagementChartMacroParameters implements ProjectManagementAsyncMacroParams
{
    private String client;

    private String type = PieChartDisplayer.TYPE;

    private String property;

    private String filters;

    private String source;

    private String datasetsLabels;

    private Integer limit;

    private Long offset = 0L;

    private String typeParams;

    private String presetId;

    /**
     * @return the client id. The client being the project management implementor. i.e. openproject.
     */
    public String getClient()
    {
        return client;
    }

    /**
     * @param client see {@link #getClient()}.
     */
    public void setClient(String client)
    {
        this.client = client;
    }

    /**
     * @return the type of the chart. This value is associated to a chart type implementation that handles the
     *         displaying for the given filter.
     */
    public String getType()
    {
        return type;
    }

    /**
     * @param type see {@link #getType()}.
     */
    @PropertyDisplayType(ProjectManagementChartType.class)
    @PropertyOrder(20)
    @PropertyGroup("display")
    public void setType(String type)
    {
        this.type = type;
    }

    /**
     * @return the work item property that will be used in displaying the chart.
     */
    public String getProperty()
    {
        return property;
    }

    /**
     * @param property see {@link #getProperty()}.
     */
    @PropertyDisplayType(ProjectManagementProperty.class)
    @PropertyGroup("display")
    public void setProperty(String property)
    {
        this.property = property;
    }

    /**
     * @return a JSON representing the filters applied on the work items dataset. The JSON is the serialized version of
     *         the {@link org.xwiki.livedata.LiveDataConfiguration}.
     */
    public String getFilters()
    {
        return filters;
    }

    /**
     * @param filters see {@link #getFilters()}.
     */
    @PropertyDisplayType(ProjectManagementFilters.class)
    @PropertyGroup("filters")
    public void setFilters(String filters)
    {
        this.filters = filters;
    }

    /**
     * @return how the macro content selects the work items charted by all the datasets, i.e. the hint of a
     *     {@link com.xwiki.projectmanagement.source.WorkItemSource} (e.g. {@code query}, {@code list}), or {@code null}
     *     for the default source
     * @since 1.5.0
     */
    @Unstable
    public String getSource()
    {
        return this.source;
    }

    /**
     * @param source see {@link #getSource()}
     * @since 1.5.0
     */
    @Unstable
    @PropertyGroup("filters")
    public void setSource(String source)
    {
        this.source = source;
    }

    /**
     * @return the maximum number of work items charted, {@code null} (the default) to chart all the matching work
     *     items
     */
    public Integer getLimit()
    {
        return limit;
    }

    /**
     * @param limit see {@link #getLimit()}.
     */
    @PropertyGroup("display")
    @PropertyOrder(60)
    public void setLimit(Integer limit)
    {
        this.limit = limit;
    }

    /**
     * @return the offset of the work items resulting list.
     */
    public Long getOffset()
    {
        return offset;
    }

    /**
     * @param offset see {@link #getOffset()}.
     */
    @PropertyGroup("display")
    @PropertyDisplayHidden
    public void setOffset(Long offset)
    {
        this.offset = offset;
    }

    /**
     * @return a JSON representation of the chart type implementor configuration object. A {@link ChartTypeDisplayer}
     *         will return the configuration type by calling {@link ChartTypeDisplayer#getParameterTypeTemplate()} ()}.
     */
    public String getTypeParams()
    {
        return typeParams;
    }

    /**
     * @param typeParams see {@link #getTypeParams()}.
     */
    @PropertyDisplayType(ProjectManagementChartTypeParams.class)
    @PropertyGroup("display")
    @PropertyOrder(50)
    public void setTypeParams(String typeParams)
    {
        this.typeParams = typeParams;
    }

    /**
     * @return a JSON array of labels used to describe each dataset displayed.
     */
    public String getDatasetsLabels()
    {
        return datasetsLabels;
    }

    /**
     * @param datasetsLabels see {@link #getDatasetsLabels()}.
     */
    @PropertyDisplayType(ProjectManagementLabels.class)
    @PropertyGroup("display")
    @PropertyOrder(30)
    public void setDatasetsLabels(String datasetsLabels)
    {
        this.datasetsLabels = datasetsLabels;
    }

    /**
     * @return the id of the preset from which to retrieve the filters.
     * @since 1.3.0
     */
    public String getPresetId()
    {
        return presetId;
    }

    /**
     * @param preset see {@link #getPresetId()}.
     * @since 1.3.0
     */
    @PropertyGroup("filters")
    public void setPresetId(String preset)
    {
        this.presetId = preset;
    }
}
