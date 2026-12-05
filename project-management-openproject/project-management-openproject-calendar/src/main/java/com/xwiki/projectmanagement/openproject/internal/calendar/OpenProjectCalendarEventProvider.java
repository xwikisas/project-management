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
package com.xwiki.projectmanagement.openproject.internal.calendar;

import java.net.HttpURLConnection;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.commons.lang3.math.NumberUtils;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.fullcalendar.model.CalendarEvent;
import org.xwiki.livedata.LiveDataQuery;

import com.xwiki.projectmanagement.ProjectManagementClientExecutionContext;
import com.xwiki.projectmanagement.calendar.CalendarEventProvider;
import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.exception.WorkItemRetrievalException;
import com.xwiki.projectmanagement.model.PaginatedResult;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccess;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccessResult;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccessStatus;
import com.xwiki.projectmanagement.openproject.model.Sprint;
import com.xwiki.projectmanagement.openproject.model.Version;

/**
 * Provides calendar events from OpenProject by fetching sprints and versions and converting them into
 * {@link CalendarEvent} instances.
 *
 * @version $Id$
 * @since 1.2.0
 */
@Singleton
@Component
@Named("openproject")
public class OpenProjectCalendarEventProvider implements CalendarEventProvider
{
    private static final String OP_ID = "op-id";

    private static final String ENTITY_TYPE = "entity-type";

    private static final String SPRINT = "sprint";

    private static final String VERSION = "version";

    /**
     * The number of sprints displayed when the calendar isn't given a limit: the sprints of all the projects, which
     * are few and light, are retrieved at once.
     */
    private static final int DEFAULT_LIMIT = 100;

    @Inject
    private OpenProjectAccess openProjectAccess;

    @Inject
    private ProjectManagementClientExecutionContext executionContext;

    @Inject
    private Logger logger;

    @Override
    public List<CalendarEvent> getMoreEvents(List<LiveDataQuery.Filter> filters) throws ProjectManagementException
    {
        boolean getSprints = Boolean.parseBoolean((String) this.executionContext.get(SPRINT));
        boolean getVersion = Boolean.parseBoolean((String) this.executionContext.get(VERSION));
        OpenProjectApiClient apiClient = getOpenProjectApiClient();
        List<CalendarEvent> calendarEvents = new ArrayList<>();
        int projectId = getProjectVersion(filters);
        if (getSprints) {
            calendarEvents.addAll(getSprintsCalendarEvents(projectId, apiClient));
        }
        if (getVersion) {
            calendarEvents.addAll(getVersionsCalendarEvents(projectId, apiClient));
        }

        return calendarEvents;
    }

    private List<CalendarEvent> getVersionsCalendarEvents(int projectId, OpenProjectApiClient apiClient)
        throws ProjectManagementException
    {
        PaginatedResult<Version> versions;
        if (projectId != -1) {
            versions = apiClient.getProjectVersions(projectId);
        } else {
            versions = apiClient.getVersions();
        }
        return convertVersionsToCalendarEvents(versions);
    }

    private List<CalendarEvent> getSprintsCalendarEvents(int projectId, OpenProjectApiClient apiClient)
        throws ProjectManagementException
    {
        PaginatedResult<Sprint> sprints = new PaginatedResult<>();
        int limit = NumberUtils.toInt((String) this.executionContext.get("limit"), DEFAULT_LIMIT);
        try {
            sprints = projectId != -1 ? apiClient.getProjectSprints(1, limit, "", projectId)
                : apiClient.getSprints(1, limit, "");
        } catch (WorkItemRetrievalException e) {
            // OpenProject answers 403 when the backlogs module is disabled, or when the user (e.g. anonymous) isn't
            // allowed to view the sprints: the calendar then displays the other events.
            if (Integer.valueOf(403).equals(e.getStatusCode())) {
                this.logger.debug("Sprints are not available for the project with ID {}.", projectId);
            } else {
                throw e;
            }
        }
        return convertSprintsToCalendarEvents(sprints);
    }

    private int getProjectVersion(List<LiveDataQuery.Filter> filters) throws WorkItemRetrievalException
    {
        for (LiveDataQuery.Filter filter : filters) {
            if (filter.getProperty().equals("project")) {
                LiveDataQuery.Constraint constraint = filter.getConstraints().get(0);
                try {
                    return Integer.parseInt(String.valueOf(constraint.getValue()));
                } catch (NumberFormatException e) {
                    throw new WorkItemRetrievalException(String.format(
                        "The project [%s] is not a valid OpenProject project id.", constraint.getValue()),
                        HttpURLConnection.HTTP_BAD_REQUEST);
                }
            }
        }
        return -1;
    }

    private OpenProjectApiClient getOpenProjectApiClient() throws WorkItemRetrievalException
    {
        String connectionName = (String) this.executionContext.get("instance");
        OpenProjectAccessResult access = this.openProjectAccess.resolve(connectionName);
        OpenProjectApiClient openProjectApiClient = access.getClient();

        if (access.getStatus() == OpenProjectAccessStatus.NOT_CONNECTED) {
            throw new WorkItemRetrievalException(String.format(
                "The current user isn't connected to the OpenProject instance [%s].", connectionName),
                HttpURLConnection.HTTP_UNAUTHORIZED);
        } else if (openProjectApiClient == null) {
            throw new WorkItemRetrievalException(
                String.format("No configuration for instance [%s] was found.", connectionName));
        }
        return openProjectApiClient;
    }

    private List<CalendarEvent> convertSprintsToCalendarEvents(PaginatedResult<Sprint> sprints)
    {
        List<CalendarEvent> events = new ArrayList<>();
        for (Sprint sprint : sprints.getItems()) {
            Date startDate = parseDate(sprint.getStartDate());
            Date endDate = parseDate(sprint.getFinishDate());
            if (startDate != null) {
                CalendarEvent event = new CalendarEvent();
                event.setStart(startDate);
                // Default to one day after start date.
                event.setEnd(
                    Objects.requireNonNullElseGet(endDate, () -> new Date(startDate.getTime() + 24 * 60 * 60 * 1000)));
                event.setId("sprint-" + sprint.getId());
                event.setTitle(sprint.getName());
                event.setAllDay(true);
                event.setColor((String) this.executionContext.get("sprintColor"));
                event.setMeta(Map.of(OP_ID, sprint.getId(), ENTITY_TYPE, SPRINT));
                events.add(event);
            }
        }
        return events;
    }

    private List<CalendarEvent> convertVersionsToCalendarEvents(PaginatedResult<Version> versions)
    {
        List<CalendarEvent> events = new ArrayList<>();
        for (Version version : versions.getItems()) {
            Date startDate = parseDate(version.getStartDate());
            Date endDate = parseDate(version.getEndDate());
            if (startDate != null) {
                CalendarEvent event = new CalendarEvent();
                event.setStart(startDate);
                // Default to one day after start date.
                event.setEnd(
                    Objects.requireNonNullElseGet(endDate, () -> new Date(startDate.getTime() + 24 * 60 * 60 * 1000)));
                event.setId("version-" + version.getId());
                event.setTitle(version.getName());
                event.setColor((String) this.executionContext.get("versionColor"));
                event.setDescription(version.getDescription());
                event.setStatus(version.getStatus());
                event.setAllDay(true);
                event.setMeta(Map.of(OP_ID, version.getId(), ENTITY_TYPE, VERSION));
                events.add(event);
            }
        }
        return events;
    }

    private Date parseDate(String dateStr)
    {
        if (dateStr == null || dateStr.isBlank()) {
            return null;
        }
        try {
            return java.sql.Date.valueOf(LocalDate.parse(dateStr));
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
