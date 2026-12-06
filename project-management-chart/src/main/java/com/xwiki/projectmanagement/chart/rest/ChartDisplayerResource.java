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
package com.xwiki.projectmanagement.chart.rest;

import java.util.List;

import javax.ws.rs.GET;
import javax.ws.rs.Path;
import javax.ws.rs.PathParam;
import javax.ws.rs.QueryParam;

import org.xwiki.rest.XWikiRestException;
import org.xwiki.stability.Unstable;

import com.xwiki.projectmanagement.chart.model.ChartDisplayerParameterInfo;

/**
 * Resource for retrieving information about the chart displayers.
 *
 * @version $Id$
 * @since 1.2.0-rc-1
 */
@Path("/wikis/{wikiName}/projectmanagement/chart/displayers/{type}")
public interface ChartDisplayerResource
{
    /**
     * Returns the parameters of a chart type (the Chart Options of the chart macro editor), with their labels.
     *
     * @param type the chart type, that is the hint of its {@code ChartTypeDisplayer}, for example {@code pie}
     * @param client the client whose macro editor displays the parameters, for example {@code openproject}, or
     *     {@code null}: each label, description and value label is the one of the client (the translation key
     *     starting with {@code <client>.chart.}, for example {@code openproject.chart.}) if it has one, otherwise the
     *     generic one (the same key starting with {@code projectmanagement.chart.})
     * @param macro the id of the macro whose editor displays the parameters, for example
     *     {@code openprojectopenclosed}, or {@code null}: a macro that sets some of the parameters its own way (e.g.
     *     another default value) words them with the translation keys starting with {@code <client>.<macro>.chart.}
     *     (or {@code projectmanagement.<macro>.chart.} for a generic text), each one falling back to the text of the
     *     client, then to the generic one
     * @return the parameters of the chart type, with their labels, descriptions and allowed values
     * @throws XWikiRestException if the parameters can't be retrieved; an unknown chart type gives a {@code 404}
     *     response instead
     * @since 1.5.1
     */
    @Unstable
    @GET
    List<ChartDisplayerParameterInfo> getChartDisplayerInfo(@PathParam("type") String type,
        @QueryParam("client") String client, @QueryParam("macro") String macro) throws XWikiRestException;
}
