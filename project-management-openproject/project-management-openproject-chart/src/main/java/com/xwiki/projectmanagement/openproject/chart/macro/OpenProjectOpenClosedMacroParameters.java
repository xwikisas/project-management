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

import org.xwiki.properties.annotation.PropertyDisplayType;
import org.xwiki.properties.annotation.PropertyHidden;
import org.xwiki.properties.annotation.PropertyOrder;

import com.xwiki.projectmanagement.internal.chart.displayer.LineChartDisplayer;
import com.xwiki.projectmanagement.model.WorkItem;
import com.xwiki.projectmanagement.openproject.OpenProjectInstance;
import com.xwiki.projectmanagement.openproject.chart.OpenProjectChartTypeParams;

/**
 * The parameters for the Open v Closed macro.
 *
 * @version $Id$
 * @since 1.3.0
 */
public class OpenProjectOpenClosedMacroParameters extends OpenProjectChartMacroParameters
{
    private int days = 30;

    /**
     * Default constructor filling in the parameters.
     */
    public OpenProjectOpenClosedMacroParameters()
    {
        setType(LineChartDisplayer.TYPE);
        // TODO: Replace with preset ID.
        setFilters(
            "[{\"query\":{\"filters\":[{\"property\":\"status\",\"constraints\":[{\"operator\":\"o\",\"value\":\"\""
                + "}]}]}},{\"query\":{\"filters\":[{\"property\":\"status\",\"constraints\":[{\"operator\":\"c\",\"valu"
                + "e\":\"\"}]}]}}]");
        setTypeParams("{\"period\":\"DAILY\",\"metric\":\"accumulate\"}");
        setProperty(WorkItem.KEY_CREATION_DATE);
    }

    @PropertyHidden
    @Override
    public void setFilters(String filters)
    {
        super.setFilters(filters);
    }

    @PropertyHidden
    @Override
    public void setSource(String source)
    {
        super.setSource(source);
    }

    @PropertyHidden
    @Override
    public void setProperty(String property)
    {
        super.setProperty(property);
    }

    @PropertyHidden
    @Override
    public void setType(String type)
    {
        super.setType(type);
    }

    @PropertyHidden
    @Override
    public void setPresetId(String preset)
    {
        super.setPresetId(preset);
    }

    // The type params, the limit and the instance are overridden only to remove them from their parameter groups, so
    // that the few parameters of this macro are displayed together in the macro editor.
    @PropertyDisplayType(OpenProjectChartTypeParams.class)
    @PropertyOrder(20)
    @Override
    public void setTypeParams(String typeParams)
    {
        super.setTypeParams(typeParams);
    }

    @PropertyOrder(30)
    @Override
    public void setLimit(Integer limit)
    {
        super.setLimit(limit);
    }

    @PropertyDisplayType(OpenProjectInstance.class)
    @PropertyOrder(100)
    @Override
    public void setInstance(String instance)
    {
        super.setInstance(instance);
    }

    @PropertyHidden
    @Override
    public void setOffset(Long offset)
    {
        super.setOffset(offset);
    }

    /**
     * @return the number of days before today to include, in addition to today: the chart displays the work packages
     *     created from the start of the day {@code today - n} to the end of today, where {@code n} is this parameter
     *     (e.g. 1 for yesterday and today, 0 for today only)
     */
    public int getDays()
    {
        return days;
    }

    /**
     * @param days see {@link #getDays()}.
     */
    @PropertyDisplayType(Integer.class)
    @PropertyOrder(10)
    public void setDays(int days)
    {
        this.days = days;
    }

    @Override
    @PropertyHidden
    public void setDatasetsLabels(String datasetsLabels)
    {
        super.setDatasetsLabels(datasetsLabels);
    }
}
