package com.xwiki.projectmanagement.openproject.internal.listener;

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

import java.util.Arrays;
import java.util.List;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.observation.AbstractEventListener;
import org.xwiki.observation.event.Event;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.model.PaginatedResult;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.OpenProjectInstanceHolder;
import com.xwiki.projectmanagement.openproject.OpenProjectProjectHolder;
import com.xwiki.projectmanagement.openproject.config.OpenProjectConfiguration;
import com.xwiki.projectmanagement.openproject.config.OpenProjectConnection;
import com.xwiki.projectmanagement.openproject.event.BeforeOpenProjectMacroExecutionEvent;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccess;
import com.xwiki.projectmanagement.openproject.model.Project;

import static com.xwiki.projectmanagement.openproject.script.OpenProjectScriptService.USE_SELECTED_DASHBOARD_CONNECTION_VALUE;
import static com.xwiki.projectmanagement.openproject.script.OpenProjectScriptService.USE_SELECTED_DASHBOARD_PROJECT_VALUE;

/**
 * Listener for OpenProject macro before execution event. Handles{@link BeforeOpenProjectMacroExecutionEvent} When the
 * macro is rendered on {@code OpenProject.WebHome}, the instance parameter is overridden with the selectedConnection
 * value from the OpenProject.Code.DashboardConnectionConfigClass object on {@code OpenProject.DashboardSelection} (or,
 * for a selection made before 1.4.0, on the dashboard page itself), allowing the dashboard connection picker to drive
 * all macros on the page.
 * <p>
 * It belongs to the API module, which is installed once for all the wikis: the observation manager keeps only one
 * listener per name, so a listener of the macros, which are installed per wiki, would only work for one of the wikis
 * and would be removed for all of them when the macros are uninstalled from that wiki.
 *
 * @version $Id$
 */
@Component
@Named("com.xwiki.projectmanagement.openproject.internal.listener.OpenProjectMacroDisplayListeners")
@Singleton
public class OpenProjectMacroDisplayListeners extends AbstractEventListener
{
    private static final String INSTANCE_KEY = "instance";

    private static final String EFFECTIVE_INSTANCE_KEY = "effectiveInstance";

    private static final String PROJECT_KEY = "project";

    private static final String EFFECTIVE_PROJECT_KEY = "effectiveProject";

    private static final String OPEN_PROJECT = "OpenProject";

    private static final String DASHBOARD_PAGE_NAME = "WebHome";

    private static final String SELECTION_PAGE_NAME = "DashboardSelection";

    private static final List<String> DASHBOARD_CONFIG_CLASS_SPACE = Arrays.asList(OPEN_PROJECT, "Code");

    private static final String DASHBOARD_CONFIG_CLASS_NAME = "DashboardConnectionConfigClass";

    private static final LocalDocumentReference DASHBOARD_CLASS_REF =
        new LocalDocumentReference(DASHBOARD_CONFIG_CLASS_SPACE, DASHBOARD_CONFIG_CLASS_NAME);

    private static final String SELECTED_CONNECTION_PROPERTY = "selectedConnection";

    private static final String SELECTED_PROJECT_PROPERTY = "selectedProject";

    @Inject
    private Logger logger;

    @Inject
    private Provider<XWikiContext> xContextProvider;

    @Inject
    private OpenProjectConfiguration openProjectConfiguration;

    @Inject
    private OpenProjectAccess openProjectAccess;

    /**
     * Default constructor.
     */
    public OpenProjectMacroDisplayListeners()
    {
        super(OpenProjectMacroDisplayListeners.class.getName(), List.of(new BeforeOpenProjectMacroExecutionEvent()));
    }

    @Override
    public void onEvent(Event event, Object source, Object data)
    {
        if (event instanceof BeforeOpenProjectMacroExecutionEvent) {
            handleBeforeOpenProjectMacroExecution(data);
        }
    }

    private void handleBeforeOpenProjectMacroExecution(Object parameters)
    {
        handleDashboardMacroExecution(parameters);

        // The macros that don't specify their connection use the default one (e.g. the only one configured).
        if (parameters instanceof OpenProjectInstanceHolder) {
            OpenProjectInstanceHolder instanceHolder = (OpenProjectInstanceHolder) parameters;
            if (StringUtils.isBlank(instanceHolder.getInstance())) {
                OpenProjectConnection defaultConnection = openProjectConfiguration.getDefaultConnection();
                if (defaultConnection != null) {
                    instanceHolder.setInstance(defaultConnection.getConnectionName());
                }
            }
        }
    }

    private void handleDashboardMacroExecution(Object parameters)
    {
        XWikiContext xContext = xContextProvider.get();
        XWikiDocument currentDoc = xContext.getDoc();

        if (!isDashboardPage(currentDoc)) {
            return;
        }

        BaseObject configObject = getDashboardSelection(currentDoc, xContext);

        if (configObject == null) {
            logger.debug("No DashboardConnectionConfigClass object found on [{}]", currentDoc.getDocumentReference());
            return;
        }

        if (parameters instanceof OpenProjectInstanceHolder) {
            resolveInstance((OpenProjectInstanceHolder) parameters, configObject);
        }

        if (parameters instanceof OpenProjectProjectHolder) {
            resolveProject((OpenProjectProjectHolder) parameters, configObject);
        }
    }

    private BaseObject getDashboardSelection(XWikiDocument dashboard, XWikiContext xContext)
    {
        // The dashboard stores its selection on a data-only page next to it, so that selecting a connection or a
        // project never saves the dashboard, which holds scripts and extensions.
        DocumentReference selectionReference =
            new DocumentReference(SELECTION_PAGE_NAME, dashboard.getDocumentReference().getLastSpaceReference());
        try {
            BaseObject selection =
                xContext.getWiki().getDocument(selectionReference, xContext).getXObject(DASHBOARD_CLASS_REF);
            if (selection != null) {
                return selection;
            }
        } catch (XWikiException e) {
            logger.warn("Failed to read the dashboard selection from [{}]. Root cause: [{}]", selectionReference,
                ExceptionUtils.getRootCauseMessage(e));
        }
        // Fall back on the selection that versions before 1.4.0 stored on the dashboard page itself.
        return dashboard.getXObject(DASHBOARD_CLASS_REF);
    }

    private void resolveInstance(OpenProjectInstanceHolder parameters, BaseObject configObject)
    {
        String instance = parameters.getInstance();
        if (!(USE_SELECTED_DASHBOARD_CONNECTION_VALUE.equals(instance) || StringUtils.isBlank(instance))) {
            return;
        }

        String effectiveConnection = getEffectiveConnection(configObject);
        if (StringUtils.isNotBlank(effectiveConnection)) {
            parameters.setInstance(effectiveConnection);
        }
    }

    private void resolveProject(OpenProjectProjectHolder parameters, BaseObject configObject)
    {
        String project = parameters.getProject();
        if (!(USE_SELECTED_DASHBOARD_PROJECT_VALUE.equals(project) || StringUtils.isBlank(project))) {
            return;
        }

        String effectiveConnection = getEffectiveConnection(configObject);
        // The selected project belongs to the selected connection, so it's ignored when that connection was deleted.
        String selectedProject = configObject.getStringValue(SELECTED_PROJECT_PROPERTY);
        if (StringUtils.isNotBlank(selectedProject)
            && effectiveConnection.equals(configObject.getStringValue(SELECTED_CONNECTION_PROPERTY)))
        {
            parameters.setProject(selectedProject);
            return;
        }

        String firstProject = getFirstProjectId(effectiveConnection);
        if (StringUtils.isNotBlank(firstProject)) {
            parameters.setProject(firstProject);
        }
    }

    private String getEffectiveConnection(BaseObject configObject)
    {
        List<OpenProjectConnection> connections = openProjectConfiguration.getOpenProjectConnections();
        if (connections == null || connections.isEmpty()) {
            return "";
        }
        // Fall back on the first connection when none is selected or when the selected one was deleted, like the
        // dashboard page does, so that the macros use the connection displayed in the picker.
        String selectedConnection = configObject.getStringValue(SELECTED_CONNECTION_PROPERTY);
        if (StringUtils.isNotBlank(selectedConnection)
            && connections.stream().anyMatch(connection -> selectedConnection.equals(connection.getConnectionName())))
        {
            return selectedConnection;
        }
        return connections.get(0).getConnectionName();
    }

    private String getFirstProjectId(String connection)
    {
        if (StringUtils.isBlank(connection)) {
            return "";
        }
        OpenProjectApiClient apiClient = openProjectAccess.resolve(connection).getClient();
        if (apiClient == null) {
            return "";
        }
        try {
            PaginatedResult<Project> projects = apiClient.getProjects(1, 1, "");
            if (!projects.getItems().isEmpty()) {
                return String.valueOf(projects.getItems().get(0).getId());
            }
        } catch (ProjectManagementException e) {
            logger.debug("Could not resolve the default project for connection [{}]: [{}]", connection,
                e.getMessage());
        }
        return "";
    }

    private boolean isDashboardPage(XWikiDocument document)
    {
        if (document == null) {
            return false;
        }

        String currentSpace = document.getDocumentReference().getLastSpaceReference().getName();
        String currentPage = document.getDocumentReference().getName();

        return OPEN_PROJECT.equals(currentSpace) && DASHBOARD_PAGE_NAME.equals(currentPage);
    }
}
