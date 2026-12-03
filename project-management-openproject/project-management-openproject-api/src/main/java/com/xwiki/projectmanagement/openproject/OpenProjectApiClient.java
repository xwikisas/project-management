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

package com.xwiki.projectmanagement.openproject;

import java.util.Map;
import java.util.Set;

import org.xwiki.component.annotation.Role;
import org.xwiki.stability.Unstable;

import com.fasterxml.jackson.databind.JsonNode;
import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.model.PaginatedResult;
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
 * Defines the methods that a OpenProject api client should implement.
 *
 * @version $Id$
 */
@Role
public interface OpenProjectApiClient
{
    /**
     * The {@code select} parameter of the OpenProject API returning the total number of work packages and the main
     * properties of each one: id, key (display id), subject, type, status, project, author, assignee, responsible,
     * start and due dates. The other properties (e.g. the description, the priority, the version or the custom fields)
     * are missing, but a work package then weighs about 10 times less and is returned about 10 times faster.
     *
     * @since 1.4.0
     */
    String SELECT_MAIN_PROPERTIES = "total,count,elements/*";

    /**
     * Retrieves a list of available work packages from the current OpenProject configuration.
     *
     * @param offset the offset index from which to start retrieving work packages.
     * @param pageSize the maximum number of work packages to return.
     * @param filters optional filters to apply (e.g. query parameters encoded as a string).
     * @param sortBy optional sorting criteria to apply (e.g. field name and sort direction).
     * @return a {@link PaginatedResult} containing the list of {@link WorkPackage} and pagination metadata.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the work packages.
     */
    PaginatedResult<WorkPackage> getWorkPackages(Integer offset, Integer pageSize, String filters, String sortBy)
        throws ProjectManagementException;

    /**
     * Retrieves a list of available work packages from the current OpenProject configuration and specified project.
     *
     * @param project the project (project name or id) from which we want to retrieve the work packages
     * @param offset the offset index from which to start retrieving work packages.
     * @param pageSize the maximum number of work packages to return.
     * @param filters optional filters to apply (e.g. query parameters encoded as a string).
     * @param sortBy optional sorting criteria to apply (e.g. field name and sort direction).
     * @return a {@link PaginatedResult} containing the list of {@link WorkPackage} and pagination metadata.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the work packages.
     */
    PaginatedResult<WorkPackage> getProjectWorkPackages(String project, Integer offset, Integer pageSize,
        String filters, String sortBy)
        throws ProjectManagementException;

    /**
     * Retrieves a list of available work packages, with only some of their properties, which is much faster when there
     * are many work packages.
     *
     * @param project the project (identifier or id) whose work packages are retrieved, {@code null} to retrieve the
     *     work packages of all the projects
     * @param offset the number, starting at 1, of the page of work packages to retrieve
     * @param pageSize the maximum number of work packages to return
     * @param filters optional filters to apply (e.g. query parameters encoded as a string)
     * @param sortBy optional sorting criteria to apply (e.g. field name and sort direction)
     * @param select the properties of the response to return, as the {@code select} parameter of the OpenProject API
     *     (e.g. {@link #SELECT_MAIN_PROPERTIES}), empty to return all of them
     * @return a {@link PaginatedResult} containing the list of {@link WorkPackage} and pagination metadata
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the work packages
     * @since 1.4.0
     */
    default PaginatedResult<WorkPackage> getWorkPackages(String project, Integer offset, Integer pageSize,
        String filters, String sortBy, String select) throws ProjectManagementException
    {
        return project == null ? getWorkPackages(offset, pageSize, filters, sortBy)
            : getProjectWorkPackages(project, offset, pageSize, filters, sortBy);
    }

    /**
     * Counts the work packages matching the filters by value of a property, using the grouping of the OpenProject API,
     * without retrieving them.
     *
     * @param project the project (identifier or id) whose work packages are counted, {@code null} to count the work
     *     packages of all the projects
     * @param filters optional filters to apply (e.g. query parameters encoded as a string)
     * @param groupBy the OpenProject name of the property grouping the work packages (e.g. {@code assignee})
     * @return the number of work packages by value of the property, the {@code null} key counting the work packages
     *     without a value
     * @throws ProjectManagementException if the work packages can't be counted, e.g. when OpenProject can't group them
     *     by the property
     * @since 1.4.0
     */
    default Map<String, Long> countWorkPackages(String project, String filters, String groupBy)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException("Counting the work packages is not supported by this client.");
    }

    /**
     * @param project the project (identifier or id) whose work packages are listed, {@code null} to list the work
     *     packages of all the projects
     * @param filters optional filters to apply, in the format of the OpenProject API
     * @param sortBy optional sorting criteria to apply, in the format of the OpenProject API
     * @return the URL of the page of the OpenProject instance listing the work packages matching the filters,
     *     {@code null} when the client can't tell
     * @since 1.4.0
     */
    default String getWorkPackagesLocation(String project, String filters, String sortBy)
    {
        return null;
    }

    /**
     * Retrieves the work packages matching a saved query.
     *
     * @param queryId the id of the saved query.
     * @param offset the point where the result set begins relative to the whole set.
     * @param pageSize the max number of entries returned.
     * @param sortBy the sorting applied on top of the one defined by the query. When empty, the sorting of the query
     *     is kept.
     * @return the work packages matching the query.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the query.
     * @since 1.2.1
     */
    default PaginatedResult<WorkPackage> getQueryWorkPackages(String queryId, Integer offset, Integer pageSize,
        String sortBy) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving the work packages of a saved query is not supported by this client implementation.");
    }

    /**
     * Retrieves a single work package by its id or, on instances using project-based semantic identifiers, by its key
     * (e.g. {@code XWIKI-123}).
     *
     * @param idOrKey the id or the key of the work package.
     * @return the work package, or {@code null} if it doesn't exist or isn't visible to the user of the client.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the work package.
     * @since 1.4.0
     */
    default WorkPackage getWorkPackage(String idOrKey) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving a single work package is not supported by this client implementation.");
    }

    /**
     * Retrieves the url returning the work packages that match a saved query. The url is generated by OpenProject and
     * already contains the columns, filters, sorting and pagination defined by the query. It is needed only when the
     * filters of the query have to be combined with other filters, otherwise
     * {@link #getQueryWorkPackages(String, Integer, Integer, String)} returns the results in a single request.
     *
     * @param queryId the id of the saved query.
     * @return the results url of the query, as found in its {@code _links.results.href}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the query.
     * @since 1.2.1
     */
    default String getQueryResultsUrl(String queryId) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving the results url of a saved query is not supported by this client implementation.");
    }

    /**
     * Retrieves a saved query, e.g. to name it and to tell whether a work package list can express it.
     *
     * @param queryId the id of the saved query
     * @return the saved query
     * @throws ProjectManagementException if the query couldn't be retrieved, e.g. with the 404 status code when it
     *     doesn't exist or the user of the client isn't allowed to see it
     * @since 1.5.0
     */
    @Unstable
    default SavedQuery getQuery(String queryId) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving a saved query is not supported by this client implementation.");
    }

    /**
     * @param offset the point where the result set begins relative to the whole set.
     * @param pageSize the max number of entries returned.
     * @param filters the OpenProject filters used to match against the existing page links.
     * @return a list of page links that represent the wiki pages that are linked to work packages.
     * @throws ProjectManagementException if something went wrong.
     */
    PaginatedResult<WikiPageLink> getPageLinks(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException;

    /**
     * Retrieves a list of available users based on the specified page size and filter criteria  from the current
     * OpenProject configuration.
     *
     * @param offset the offset from which to start retrieving users.
     * @param pageSize the number of users to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria to apply to the request
     * @return a list of {@link User}
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the users.
     */
    PaginatedResult<User> getUsers(Integer offset, Integer pageSize, String filters) throws ProjectManagementException;

    /**
     * Retrieves a list of available users for creating a work package based on the specified page size and filter
     * criteria from the current OpenProject configuration.
     *
     * @param url the link ({@code href}) of the available users, as returned by the OpenProject API, i.e. an
     *     absolute path including the path the instance is served under (e.g.
     *     {@code /openproject/api/v3/projects/1/available_assignees}).
     * @param offset the offset from which to start retrieving users.
     * @param pageSize the number of users to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria to apply to the request
     * @return a list of {@link User}
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the users.
     * @since 1.1
     */
    default PaginatedResult<User> getAvailableUsers(String url, Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving available users is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of available projects based on the specified page size and filter criteria from the
     * current OpenProject configuration.
     *
     * @param offset the offset from which to start retrieving projects.
     * @param pageSize the number of projects to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria to apply to the request.
     * @return a list of {@link Project}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the projects.
     */
    PaginatedResult<Project> getProjects(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException;

    /**
     * Retrieves a paginated list of available projects for creating work packages based on the specified page size and
     * filter criteria from the current OpenProject configuration.
     *
     * @param url the link ({@code href}) of the available projects, as returned by the OpenProject API, i.e. an
     *     absolute path including the path the instance is served under.
     * @param offset the offset from which to start retrieving projects.
     * @param pageSize the number of projects to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria to apply to the request.
     * @return a list of {@link Project}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the projects.
     * @since 1.1
     */
    default PaginatedResult<Project> getAvailableProjects(String url, Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving available projects is not supported by this client implementation.");
    }

    /**
     * Retrieves all available types from the current OpenProject configuration.
     *
     * @return a List of {@link Type}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the types.
     */
    PaginatedResult<Type> getTypes() throws ProjectManagementException;

    /**
     * Retrieves all available statuses from the current OpenProject configuration.
     *
     * @return a List of {@link Status}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the statuses.
     */
    PaginatedResult<Status> getStatuses() throws ProjectManagementException;

    /**
     * Retrieves all available priorities from the current OpenProject configuration.
     *
     * @return a List of {@link Priority}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the priorities.
     */
    PaginatedResult<Priority> getPriorities() throws ProjectManagementException;

    /**
     * Retrieves all available versions from the current OpenProject configuration.
     *
     * @return a {@link PaginatedResult} containing the list of {@link Version}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the versions.
     * @since 1.2
     */
    default PaginatedResult<Version> getVersions() throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving versions is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of versions available within the configured OpenProject project.
     *
     * @param projectId the id of the project for which we want to retrieve the versions.
     * @return a {@link PaginatedResult} containing the list of {@link Version}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the versions.
     * @since 1.2
     */
    default PaginatedResult<Version> getProjectVersions(int projectId) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving versions from project is not supported by this client implementation.");
    }

    /**
     * Retrieves the labels of the work packages, which are shared by all the projects of the instance. Only
     * OpenProject 18.0 and later have labels.
     *
     * @param offset the 1-based index of the page of labels to retrieve, for example {@code 1}
     * @param pageSize the number of labels per page, for example {@code 25}
     * @param filters the OpenProject filters of the labels, as a JSON array, for example
     *     {@code [{"name":{"operator":"~","values":["test"]}}]} for the labels whose name contains {@code test}
     *     (case-insensitively); empty for all the labels
     * @return the labels matching the filters
     * @throws ProjectManagementException if the labels couldn't be retrieved, for example because the instance is
     *     older than OpenProject 18.0
     * @since 1.6.0
     */
    @Unstable
    default PaginatedResult<Label> getLabels(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving the labels is not supported by this client implementation.");
    }

    /**
     * Retrieves a single label of the work packages. Only OpenProject 18.0 and later have labels.
     *
     * @param id the id of the label, for example {@code 6}
     * @return the label
     * @throws ProjectManagementException if the label couldn't be retrieved, for example a
     *     {@link com.xwiki.projectmanagement.exception.WorkItemRetrievalException} with the status code {@code 404}
     *     when the label doesn't exist or the instance is older than OpenProject 18.0
     * @since 1.6.0
     */
    @Unstable
    default Label getLabel(Integer id) throws ProjectManagementException
    {
        throw new UnsupportedOperationException("Retrieving a label is not supported by this client implementation.");
    }

    /**
     * Retrieves the fields of the work packages that can be displayed in a work package query, with their name and
     * the filter matching them. They include the custom fields, whose keys (e.g. {@code customField3}) differ between
     * instances.
     *
     * @return a {@link PaginatedResult} containing the list of {@link WorkPackageField}
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the fields
     * @since 1.4.0
     */
    default PaginatedResult<WorkPackageField> getWorkPackageFields() throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving the work package fields is not supported by this client implementation.");
    }

    /**
     * Finds out which of the given fields hold several values in a work package (e.g. a multi-select custom field),
     * from the work package schemas. It requires several requests, so it's meant to be called only to configure the
     * filters on the fields, and its result to be cached.
     *
     * @param fieldKeys the keys of the fields to look for, as returned by {@link #getWorkPackageFields()}
     * @return whether each of the given fields is multi-value, keyed by field, for the fields found in the schemas of
     *     the first projects of the instance (the fields not found can be considered single-value)
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the schemas
     * @since 1.4.0
     */
    default Map<String, Boolean> getMultiValueWorkPackageFields(Set<String> fieldKeys)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Finding out the multi-value work package fields is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of available sprints from the current OpenProject configuration.
     *
     * @param offset the offset from which to start retrieving sprints.
     * @param pageSize the number of sprints to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria to apply to the request.
     * @return a {@link PaginatedResult} containing the list of {@link Sprint}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the sprints.
     * @since 1.2
     */
    default PaginatedResult<Sprint> getSprints(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving sprints is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of sprints available within the configured OpenProject project.
     *
     * @param offset the offset from which to start retrieving sprints.
     * @param pageSize the number of sprints to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria to apply to the request.
     * @param projectId the id of the project for which we want to retrieve the sprints.
     * @return a {@link PaginatedResult} containing the list of {@link Sprint}.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the sprints.
     * @since 1.2
     */
    default PaginatedResult<Sprint> getProjectSprints(Integer offset, Integer pageSize, String filters, int projectId)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving sprints from project is not supported by this client implementation.");
    }

    /**
     * Retrieve the user avatar.
     *
     * @param userId the id of the user for which we want to retrieve the avatar.
     * @return the model containing the image stream and its content type.
     * @since 1.0-rc-5
     */
    UserAvatar getUserAvatar(String userId) throws ProjectManagementException;

    /**
     * Retrieves work packages form response.
     *
     * @param jsonBody the json body.
     * @return the json node.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the work packages
     *     form
     * @since 1.1
     */
    default JsonNode getWorkPackagesFormResponse(String jsonBody) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving work packages form response is not supported by this client implementation.");
    }

    /**
     * Creates a work package in OpenProject.
     *
     * @param url the link ({@code href}) to create the work package (the commit link of the form response), as
     *     returned by the OpenProject API, i.e. an absolute path including the path the instance is served under.
     * @param jsonBody the JSON body representing the work package to be created.
     * @return the created work package.
     * @throws ProjectManagementException if there was an issue during the creation process.
     * @since 1.1
     */
    default JsonNode createWorkPackage(String url, String jsonBody) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Creating work packages is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of news items from the current OpenProject configuration.
     *
     * @param offset the offset from which to start retrieving news items.
     * @param pageSize the number of news items to retrieve per page.
     * @param filters a JSON-formatted string representing filter criteria (e.g. filtering by project id).
     * @return a {@link PaginatedResult} containing the list of {@link News} and pagination metadata.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the news.
     * @since 1.2
     */
    PaginatedResult<News> getNews(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException;

    /**
     * Retrieves the full details of a single project by its identifier from the current OpenProject configuration.
     *
     * @param projectId the id of the project to retrieve.
     * @return the {@link Project} with all detail fields populated.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the project.
     * @since 1.2
     * @deprecated since 1.4.0, use {@link #getProject(String)}, which accepts the identifier of the project too
     */
    @Deprecated(since = "1.4.0")
    default Project getProject(Integer projectId) throws ProjectManagementException
    {
        return getProject(String.valueOf(projectId));
    }

    /**
     * Retrieves the full details of a single project from the current OpenProject configuration.
     *
     * @param project the id (e.g. {@code 1}) or the identifier (e.g. {@code demo-project}) of the project to retrieve
     * @return the {@link Project} with all detail fields populated
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the project, e.g. when
     *     the project doesn't exist or isn't visible to the current user
     * @since 1.4.0
     */
    default Project getProject(String project) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving a single project is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of memberships from the current OpenProject configuration.
     * Each returned {@link User} has its roles populated from the membership data.
     *
     * @param offset the offset from which to start retrieving memberships.
     * @param pageSize the maximum number of memberships to retrieve.
     * @param filters a JSON-formatted string representing filter criteria (e.g. filtering by project).
     * @return a {@link PaginatedResult} of {@link User} objects, each with their roles populated.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the memberships.
     * @since 1.2
     */
    default PaginatedResult<User> getMemberships(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving memberships is not supported by this client implementation.");
    }

    /**
     * Retrieves a paginated list of time entries from the current OpenProject configuration.
     *
     * @param offset the offset from which to start retrieving time entries.
     * @param pageSize the maximum number of time entries to retrieve.
     * @param filters a JSON-formatted string representing filter criteria (e.g. filtering by project and date range).
     * @return a {@link PaginatedResult} containing the list of {@link TimeEntry} and pagination metadata.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the time entries.
     * @since 1.2
     */
    default PaginatedResult<TimeEntry> getTimeEntries(Integer offset, Integer pageSize, String filters)
        throws ProjectManagementException
    {
        return getTimeEntries(offset, pageSize, filters, "");
    }

    /**
     * Retrieves a sorted, paginated list of time entries from the current OpenProject configuration.
     *
     * @param offset the offset from which to start retrieving time entries.
     * @param pageSize the maximum number of time entries to retrieve.
     * @param filters a JSON-formatted string representing filter criteria (e.g. filtering by project and date range).
     * @param sortBy a JSON-formatted string representing the sort criteria, in the format of the {@code sortBy}
     *     parameter of OpenProject (e.g. {@code [["spent_on","desc"],["id","desc"]]}), or an empty string to keep
     *     the default order of OpenProject (the most recently created time entries first)
     * @return a {@link PaginatedResult} containing the list of {@link TimeEntry} and pagination metadata, with the
     *     total number of time entries matching the filters
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the time entries.
     * @since 1.4.1
     */
    default PaginatedResult<TimeEntry> getTimeEntries(Integer offset, Integer pageSize, String filters, String sortBy)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving time entries is not supported by this client implementation.");
    }

    /**
     * Retrieves the form response for an existing work package. The response contains the schema (allowed values) as
     * well as a payload pre-filled with the work package's current values.
     *
     * @param workPackageId the id of the work package for which to retrieve the form.
     * @param jsonBody the json body containing the changes to validate against the work package.
     * @return the json node representing the form response.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the form.
     * @since 1.2
     */
    default JsonNode getWorkPackageFormResponse(String workPackageId, String jsonBody)
        throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving a work package form response is not supported by this client implementation.");
    }

    /**
     * Updates an existing work package in OpenProject.
     *
     * @param url the link ({@code href}) to update the work package (the commit link of the form response), as
     *     returned by the OpenProject API, i.e. an absolute path including the path the instance is served under.
     * @param jsonBody the JSON body representing the work package changes to be committed.
     * @return the updated work package.
     * @throws ProjectManagementException if there was an issue during the update process.
     * @since 1.2
     */
    default JsonNode updateWorkPackage(String url, String jsonBody) throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Updating work packages is not supported by this client implementation.");
    }

    /**
     * Retrieves the identifier of the OpenProject instance. This is the {@code installation_uuid} exposed by the
     * instance through its public {@code /.well-known/openproject-metadata} endpoint, so it can be retrieved with a
     * client that uses no authentication.
     *
     * @return the identifier of the OpenProject instance.
     * @throws ProjectManagementException if some error was encountered while trying to retrieve the instance id.
     * @since 1.2
     */
    default String getInstanceId() throws ProjectManagementException
    {
        throw new UnsupportedOperationException(
            "Retrieving the instance id is not supported by this client implementation.");
    }
}
