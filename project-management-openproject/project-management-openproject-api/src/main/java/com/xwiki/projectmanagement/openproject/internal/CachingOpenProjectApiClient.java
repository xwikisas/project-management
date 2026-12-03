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

package com.xwiki.projectmanagement.openproject.internal;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.xwiki.cache.Cache;

import com.fasterxml.jackson.databind.JsonNode;
import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.model.PaginatedResult;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.model.BaseOpenProjectObject;
import com.xwiki.projectmanagement.openproject.model.Label;
import com.xwiki.projectmanagement.openproject.model.News;
import com.xwiki.projectmanagement.openproject.model.Priority;
import com.xwiki.projectmanagement.openproject.model.Project;
import com.xwiki.projectmanagement.openproject.model.SavedQuery;
import com.xwiki.projectmanagement.openproject.model.Sprint;
import com.xwiki.projectmanagement.openproject.model.Status;
import com.xwiki.projectmanagement.openproject.model.TimeEntry;
import com.xwiki.projectmanagement.openproject.model.Type;
import com.xwiki.projectmanagement.openproject.model.User;
import com.xwiki.projectmanagement.openproject.model.UserAvatar;
import com.xwiki.projectmanagement.openproject.model.Version;
import com.xwiki.projectmanagement.openproject.model.WikiPageLink;
import com.xwiki.projectmanagement.openproject.model.WorkPackage;
import com.xwiki.projectmanagement.openproject.model.WorkPackageField;

/**
 * Implementation of {@link OpenProjectApiClient} that uses a cache for storing and retrieving entries.
 *
 * @version $Id$
 */
public class CachingOpenProjectApiClient implements OpenProjectApiClient
{
    private final Cache<PaginatedResult<? extends BaseOpenProjectObject>> cache;

    private final OpenProjectApiClient client;

    private final String clientId;

    /**
     * Create a OpenProjectApiClient that tries to retrieve the results from a cache.
     *
     * @param client the OpenProjectApi client that needs to be cached
     * @param clientId the identifier of the current client.
     * @param cache the cache that will be used to store and retrieve entries from.
     */
    public CachingOpenProjectApiClient(OpenProjectApiClient client, String clientId,
        Cache<PaginatedResult<? extends BaseOpenProjectObject>> cache)
    {
        this.client = client;
        this.clientId = clientId;
        this.cache = cache;
    }

    @Override
    public PaginatedResult<WorkPackage> getWorkPackages(Integer offset, Integer pageSize, String filters, String sortBy)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("workItems", offset, pageSize, filters, sortBy);
        PaginatedResult<WorkPackage> result = (PaginatedResult<WorkPackage>) cache.get(cacheKey);
        if (result == null) {
            result = client.getWorkPackages(offset, pageSize, filters, sortBy);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<WorkPackage> getProjectWorkPackages(String project, Integer offset, Integer pageSize,
        String filters, String sortBy)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("project%sWorkItems", project), offset, pageSize, filters, sortBy);
        PaginatedResult<WorkPackage> result = (PaginatedResult<WorkPackage>) cache.get(cacheKey);
        if (result == null) {
            result = client.getProjectWorkPackages(project, offset, pageSize, filters, sortBy);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<WorkPackage> getWorkPackages(String project, Integer offset, Integer pageSize,
        String filters, String sortBy, String select) throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("project%sWorkItems/%s", project, select), offset, pageSize,
            filters, sortBy);
        PaginatedResult<WorkPackage> result = (PaginatedResult<WorkPackage>) cache.get(cacheKey);
        if (result == null) {
            result = client.getWorkPackages(project, offset, pageSize, filters, sortBy, select);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public Map<String, Long> countWorkPackages(String project, String filters, String groupBy)
        throws ProjectManagementException
    {
        // The cache holds paginated results: the counts are kept as the entries of their single item.
        String cacheKey = getCacheKey(String.format("project%sWorkItemCounts/%s", project, groupBy), null, null,
            filters, "");
        PaginatedResult<BaseOpenProjectObject> result = (PaginatedResult<BaseOpenProjectObject>) cache.get(cacheKey);
        if (result == null) {
            BaseOpenProjectObject counts = new BaseOpenProjectObject();
            counts.putAll(client.countWorkPackages(project, filters, groupBy));
            result = new PaginatedResult<>(List.of(counts), 1, 1, 1);
            cache.set(cacheKey, result);
        }
        Map<String, Long> counts = new HashMap<>();
        result.getItems().get(0).forEach((value, count) -> counts.put(value, (Long) count));
        return counts;
    }

    @Override
    public String getWorkPackagesLocation(String project, String filters, String sortBy)
    {
        return client.getWorkPackagesLocation(project, filters, sortBy);
    }

    @Override
    public PaginatedResult<WorkPackage> getQueryWorkPackages(String queryId, Integer offset, Integer pageSize,
        String sortBy) throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("query%sWorkItems", queryId), offset, pageSize, "", sortBy);
        PaginatedResult<WorkPackage> result = (PaginatedResult<WorkPackage>) cache.get(cacheKey);
        if (result == null) {
            result = client.getQueryWorkPackages(queryId, offset, pageSize, sortBy);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public WorkPackage getWorkPackage(String idOrKey) throws ProjectManagementException
    {
        // A missing work package is cached as an empty result, so that it isn't requested again for each page view.
        String cacheKey = getCacheKey(String.format("workItem/%s", idOrKey), null, null, "", "");
        PaginatedResult<WorkPackage> result = (PaginatedResult<WorkPackage>) cache.get(cacheKey);
        if (result == null) {
            WorkPackage workPackage = client.getWorkPackage(idOrKey);
            List<WorkPackage> items =
                workPackage == null ? Collections.emptyList() : Collections.singletonList(workPackage);
            result = new PaginatedResult<>(items, 0, 1, items.size());
            cache.set(cacheKey, result);
        }
        return result.getItems().isEmpty() ? null : result.getItems().get(0);
    }

    @Override
    public String getQueryResultsUrl(String queryId) throws ProjectManagementException
    {
        return client.getQueryResultsUrl(queryId);
    }

    @Override
    public SavedQuery getQuery(String queryId) throws ProjectManagementException
    {
        // Not cached, as the results url: a saved query changed in OpenProject is described as it is now.
        return this.client.getQuery(queryId);
    }

    @Override
    public PaginatedResult<WikiPageLink> getPageLinks(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        return this.client.getPageLinks(offset, pageSize, filters);
    }

    @Override
    public PaginatedResult<User> getUsers(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("users", offset, pageSize, filters, "");
        PaginatedResult<User> result = (PaginatedResult<User>) cache.get(cacheKey);
        if (result == null) {
            result = client.getUsers(offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Project> getProjects(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("projects", offset, pageSize, filters, "");
        PaginatedResult<Project> result = (PaginatedResult<Project>) cache.get(cacheKey);
        if (result == null) {
            result = client.getProjects(offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Project> getAvailableProjects(String url, Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("availableProjects/%s", url), offset, pageSize, filters, "");
        PaginatedResult<Project> result = (PaginatedResult<Project>) cache.get(cacheKey);
        if (result == null) {
            result = client.getAvailableProjects(url, offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Type> getTypes() throws ProjectManagementException
    {
        String cacheKey = getCacheKey("types", 1, Integer.MAX_VALUE, "", "");
        PaginatedResult<Type> result = (PaginatedResult<Type>) cache.get(cacheKey);
        if (result == null) {
            result = client.getTypes();
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Status> getStatuses() throws ProjectManagementException
    {
        String cacheKey = getCacheKey("statuses", 1, Integer.MAX_VALUE, "", "");
        PaginatedResult<Status> result = (PaginatedResult<Status>) cache.get(cacheKey);
        if (result == null) {
            result = client.getStatuses();
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Priority> getPriorities() throws ProjectManagementException
    {
        String cacheKey = getCacheKey("priorities", 1, Integer.MAX_VALUE, "", "");
        PaginatedResult<Priority> result = (PaginatedResult<Priority>) cache.get(cacheKey);
        if (result == null) {
            result = client.getPriorities();
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<News> getNews(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("news", offset, pageSize, filters, "");
        PaginatedResult<News> result = (PaginatedResult<News>) cache.get(cacheKey);
        if (result == null) {
            result = client.getNews(offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public Project getProject(String idOrIdentifier) throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("project/%s", idOrIdentifier), null, null, "", "");
        PaginatedResult<Project> result = (PaginatedResult<Project>) cache.get(cacheKey);
        if (result == null) {
            Project project = client.getProject(idOrIdentifier);
            result = new PaginatedResult<>(List.of(project), 0, 1, 1);
            cache.set(cacheKey, result);
        }
        return result.getItems().get(0);
    }

    @Override
    public PaginatedResult<User> getMemberships(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("memberships", offset, pageSize, filters, "");
        PaginatedResult<User> result = (PaginatedResult<User>) cache.get(cacheKey);
        if (result == null) {
            result = client.getMemberships(offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Version> getVersions() throws ProjectManagementException
    {
        String cacheKey = getCacheKey("versions", 1, Integer.MAX_VALUE, "", "");
        PaginatedResult<Version> result = (PaginatedResult<Version>) cache.get(cacheKey);
        if (result == null) {
            result = client.getVersions();
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Version> getProjectVersions(int projectId) throws ProjectManagementException
    {
        String cacheKey = getCacheKey("projectVersions", 1, Integer.MAX_VALUE, String.valueOf(projectId), "");
        PaginatedResult<Version> result = (PaginatedResult<Version>) cache.get(cacheKey);
        if (result == null) {
            result = client.getProjectVersions(projectId);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<WorkPackageField> getWorkPackageFields() throws ProjectManagementException
    {
        String cacheKey = getCacheKey("workPackageFields", 1, Integer.MAX_VALUE, "", "");
        PaginatedResult<WorkPackageField> result = (PaginatedResult<WorkPackageField>) cache.get(cacheKey);
        if (result == null) {
            result = client.getWorkPackageFields();
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public Map<String, Boolean> getMultiValueWorkPackageFields(Set<String> fieldKeys)
        throws ProjectManagementException
    {
        // Cached by WorkPackageFieldsCache, for all the users of the instance.
        return client.getMultiValueWorkPackageFields(fieldKeys);
    }

    @Override
    public PaginatedResult<Label> getLabels(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("labels", offset, pageSize, filters, "");
        PaginatedResult<Label> result = (PaginatedResult<Label>) cache.get(cacheKey);
        if (result == null) {
            result = client.getLabels(offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public Label getLabel(Integer id) throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("label/%d", id), null, null, "", "");
        PaginatedResult<Label> result = (PaginatedResult<Label>) cache.get(cacheKey);
        if (result == null) {
            result = new PaginatedResult<>(List.of(client.getLabel(id)), 0, 1, 1);
            cache.set(cacheKey, result);
        }
        return result.getItems().get(0);
    }

    @Override
    public PaginatedResult<Sprint> getSprints(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey("sprints", offset, pageSize, filters, "");
        PaginatedResult<Sprint> result = (PaginatedResult<Sprint>) cache.get(cacheKey);
        if (result == null) {
            result = client.getSprints(offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<Sprint> getProjectSprints(Integer offset, Integer pageSize, String filters, int projectId)
        throws ProjectManagementException
    {
        String filtersWithProject = filters + String.format("project_id=%d", projectId);
        String cacheKey = getCacheKey("projectSprints", offset, pageSize, filtersWithProject, "");
        PaginatedResult<Sprint> result = (PaginatedResult<Sprint>) cache.get(cacheKey);
        if (result == null) {
            result = client.getProjectSprints(offset, pageSize, filters, projectId);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public UserAvatar getUserAvatar(String userId) throws ProjectManagementException
    {
        // We can't really cache this.
        return client.getUserAvatar(userId);
    }

    @Override
    public JsonNode getWorkPackagesFormResponse(String jsonBody) throws ProjectManagementException
    {
        return client.getWorkPackagesFormResponse(jsonBody);
    }

    @Override
    public PaginatedResult<User> getAvailableUsers(String url, Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        String cacheKey = getCacheKey(String.format("availableUsers/%s", url), offset, pageSize, filters, "");
        PaginatedResult<User> result = (PaginatedResult<User>) cache.get(cacheKey);
        if (result == null) {
            result = client.getAvailableUsers(url, offset, pageSize, filters);
            cache.set(cacheKey, result);
        }
        return result;
    }

    @Override
    public PaginatedResult<TimeEntry> getTimeEntries(Integer offset, Integer pageSize, String filters, String sortBy)
        throws ProjectManagementException
    {
        return client.getTimeEntries(offset, pageSize, filters, sortBy);
    }

    @Override
    public JsonNode createWorkPackage(String url, String jsonBody) throws ProjectManagementException
    {
        return client.createWorkPackage(url, jsonBody);
    }

    @Override
    public JsonNode getWorkPackageFormResponse(String workPackageId, String jsonBody)
        throws ProjectManagementException
    {
        return client.getWorkPackageFormResponse(workPackageId, jsonBody);
    }

    @Override
    public JsonNode updateWorkPackage(String url, String jsonBody) throws ProjectManagementException
    {
        return client.updateWorkPackage(url, jsonBody);
    }

    @Override
    public String getInstanceId() throws ProjectManagementException
    {
        return client.getInstanceId();
    }

    private String getCacheKey(String entity, Integer offset, Integer pageSize, String filters, String sortBy)
    {
        return String.format("%s/%s/%d/%d/%s/%s", clientId, entity,
            offset != null ? offset : 0, pageSize != null ? pageSize : 0, filters, sortBy);
    }
}
