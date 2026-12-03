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
package com.xwiki.projectmanagement.openproject.internal.rest.suggest;

import java.net.HttpURLConnection;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.exception.WorkItemRetrievalException;
import com.xwiki.projectmanagement.openproject.FilterBuilder;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.model.Label;

/**
 * Suggests the OpenProject labels for the {@link Suggest} endpoint. The labels are searched by OpenProject, so that
 * all of them can be suggested, however many the instance has.
 *
 * @version $Id$
 * @since 1.6.0
 */
final class LabelSuggestions
{
    private static final Logger LOGGER = LoggerFactory.getLogger(LabelSuggestions.class);

    private LabelSuggestions()
    {
    }

    /**
     * @param searchString the text, in lower case, that the names of the suggested labels contain; empty for all the
     *     labels
     * @param selectedId the id of the selected label, suggested first whatever the search so that the client always
     *     gets its name, or {@code null}
     * @return the suggestions of the labels
     */
    static List<Map<String, String>> get(OpenProjectApiClient openProjectApiClient, String searchString,
        int pageSize, Integer selectedId) throws ProjectManagementException
    {
        Map<Integer, Label> suggestedLabels = new LinkedHashMap<>();
        Label selectedLabel = getLabel(openProjectApiClient, selectedId);
        if (selectedLabel != null && pageSize > 0) {
            suggestedLabels.put(selectedLabel.getId(), selectedLabel);
        }
        // OpenProject searches the names ignoring the case.
        String filter = StringUtils.isEmpty(searchString) ? ""
            : new FilterBuilder().addFilter("name", FilterBuilder.Operator.CONTAINS, searchString).build();
        List<Label> foundLabels = openProjectApiClient.getLabels(1, pageSize, filter).getItems();
        for (Label label : foundLabels) {
            if (suggestedLabels.size() < pageSize) {
                suggestedLabels.putIfAbsent(label.getId(), label);
            }
        }
        List<Label> labels = new ArrayList<>(suggestedLabels.values());
        // A label is written by name only when no other label has the same name: the other labels having it are among
        // the found ones (their name contains the searched text too), unless the search returned a full page.
        Set<String> uniqueNames =
            foundLabels.size() < pageSize ? NamedSuggestions.getUniqueNames(labels) : Collections.emptySet();
        return NamedSuggestions.getNamedSuggestions(labels, uniqueNames);
    }

    private static Label getLabel(OpenProjectApiClient openProjectApiClient, Integer id)
        throws ProjectManagementException
    {
        if (id == null) {
            return null;
        }
        try {
            return openProjectApiClient.getLabel(id);
        } catch (WorkItemRetrievalException e) {
            // A label that doesn't exist anymore isn't suggested: the client keeps showing the value it has.
            if (Integer.valueOf(HttpURLConnection.HTTP_NOT_FOUND).equals(e.getStatusCode())) {
                LOGGER.debug("Failed to retrieve the label [{}]. Root cause: [{}]", id,
                    ExceptionUtils.getRootCauseMessage(e));
                return null;
            }
            throw e;
        }
    }
}
