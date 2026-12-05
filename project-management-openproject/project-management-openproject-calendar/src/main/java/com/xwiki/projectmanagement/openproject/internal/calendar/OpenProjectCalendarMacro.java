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

import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.http.client.utils.URIBuilder;
import org.xwiki.component.annotation.Component;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.observation.ObservationManager;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.rendering.macro.descriptor.DefaultContentDescriptor;
import org.xwiki.rendering.transformation.MacroTransformationContext;
import org.xwiki.skinx.SkinExtension;

import com.xwiki.projectmanagement.calendar.internal.macro.AbstractProjectManagementCalendarMacro;
import com.xwiki.projectmanagement.calendar.internal.macro.CalendarLoadError;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceResult;
import com.xwiki.projectmanagement.openproject.calendar.OpenProjectEventType;
import com.xwiki.projectmanagement.openproject.calendar.macro.OpenProjectCalendarMacroParameters;
import com.xwiki.projectmanagement.openproject.event.BeforeOpenProjectMacroExecutionEvent;
import com.xwiki.projectmanagement.openproject.internal.CurrentUserFilterDetector;
import com.xwiki.projectmanagement.openproject.internal.LicenseChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectClient;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectLinkChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectNameResolver;
import com.xwiki.projectmanagement.openproject.internal.UserTokenChecker;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccess;
import com.xwiki.projectmanagement.openproject.internal.access.OpenProjectAccessStatus;
import com.xwiki.projectmanagement.openproject.internal.displayer.StylingSetupManager;

/**
 * Display data retrieved from OpenProject in calendars.
 *
 * @version $Id$
 * @since 1.2.0
 */
@Singleton
@Component
@Named("openprojectcalendar")
public class OpenProjectCalendarMacro extends AbstractProjectManagementCalendarMacro<OpenProjectCalendarMacroParameters>
{
    private static final String CLASS = "class";

    private static final String CONTENT_DESCRIPTION =
        "The work packages to display, in the format chosen by the source parameter.";

    @Inject
    private OpenProjectNameResolver nameResolver;

    @Inject
    private LicenseChecker licenseChecker;

    @Inject
    private UserTokenChecker userTokenChecker;

    @Inject
    private CurrentUserFilterDetector currentUserFilterDetector;

    @Inject
    private OpenProjectLinkChecker linkChecker;

    @Inject
    private OpenProjectAccess openProjectAccess;

    @Inject
    @Named("jsrx")
    private SkinExtension jsrx;

    @Inject
    @Named("jsx")
    private SkinExtension jsx;

    @Inject
    private StylingSetupManager stylingSetupManager;

    @Inject
    private ObservationManager observationManager;

    /**
     * Default constructor.
     */
    public OpenProjectCalendarMacro()
    {
        super("OpenProject - Calendar", "Display OpenProject events as a calendar",
            new DefaultContentDescriptor(CONTENT_DESCRIPTION, false), OpenProjectCalendarMacroParameters.class);
        setDefaultCategories(Set.of(OpenProjectClient.CLIENT_PRETTY_NAME, DEFAULT_CATEGORY_CONTENT));

    }

    @Override
    public List<Block> execute(OpenProjectCalendarMacroParameters parameters, String content,
        MacroTransformationContext context) throws MacroExecutionException
    {
        List<Block> licenseBlock = this.licenseChecker.getMissingLicenseBlock(context);
        if (!licenseBlock.isEmpty()) {
            return licenseBlock;
        }
        observationManager.notify(new BeforeOpenProjectMacroExecutionEvent(), this, parameters);
        OpenProjectAccessStatus accessStatus = this.openProjectAccess.resolve(parameters.getInstance()).getStatus();
        parameters.setClient("openproject");
        // Filtering on the current user requires the OpenProject account of the user.
        WorkItemSourceResult source = readSource(parameters, content);
        // The work packages are requested from the server of the connection, whatever the server of the link.
        this.linkChecker.check(parameters.getInstance(), source.getIdentifier());
        List<Block> warningBlock = this.userTokenChecker.getWarningBlock(parameters.getInstance(), accessStatus,
            this.currentUserFilterDetector.hasCurrentUserFilter(parameters.getPresetId(), source.getFilters())
                || this.currentUserFilterDetector.hasCurrentUserFilterInIdentifier(source.getIdentifier()),
            context);
        if (!warningBlock.isEmpty()) {
            return warningBlock;
        }
        this.stylingSetupManager.setupInstanceStyles();
        this.stylingSetupManager.useInstanceStyle(parameters.getInstance());
        this.jsrx.use("openproject/js/calendarMacro.js");
        this.jsx.use("OpenProject.Code.ViewAction");
        List<Block> result = super.execute(parameters, content, context);
        // The script of the macro reads the connection of the calendar from the block wrapping it.
        Block calendar = result.get(0);
        calendar.setParameter(CLASS, calendar.getParameter(CLASS) + " openproject-calendar-macro");
        calendar.setParameter("data-instance", parameters.getInstance());
        // Editing a work package requires the user's own OpenProject account.
        calendar.setParameter("data-can-edit", String.valueOf(accessStatus == OpenProjectAccessStatus.AUTHENTICATED));
        return result;
    }

    @Override
    protected void updateUrl(URIBuilder sb, OpenProjectCalendarMacroParameters parameters)
    {
        boolean hasWorkPackage = parameters.getTypes().contains(OpenProjectEventType.WORK_PACKAGE);
        if (!hasWorkPackage) {
            excludeWorkItems(sb);
        }
    }

    @Override
    protected List<Block> getLoadErrorMessage(OpenProjectCalendarMacroParameters parameters, CalendarLoadError error,
        MacroTransformationContext context)
    {
        switch (error) {
            case NOT_AUTHENTICATED:
                // OpenProject rejected the token of the user (e.g. expired or revoked), or the anonymous requests: the
                // same warning as when the user isn't connected, inviting them to connect their OpenProject account
                // when the connection allows it.
                return this.userTokenChecker.getWarningBlock(parameters.getInstance(),
                    OpenProjectAccessStatus.NOT_CONNECTED, false, context);
            case FORBIDDEN:
                // The work packages might be visible to the OpenProject account of a user who didn't connect it.
                return this.userTokenChecker.getWarningBlock(parameters.getInstance(), getLoadErrorHint(error),
                    context.isInline());
            default:
                return super.getLoadErrorMessage(parameters, error, context);
        }
    }

    @Override
    protected Map<String, Object> getClientContext(OpenProjectCalendarMacroParameters parameters)
    {
        List<OpenProjectEventType> types = parameters.getTypes();
        boolean hasSprint = types.contains(OpenProjectEventType.SPRINT);
        boolean hasVersion = types.contains(OpenProjectEventType.VERSION);
        String versionColor = parameters.getVersionColor() == null ? "" : parameters.getVersionColor();
        String sprintColor = parameters.getSprintColor() == null ? "" : parameters.getSprintColor();
        return Map.of("instance", parameters.getInstance(), "sprint", hasSprint, "version", hasVersion, "versionColor",
            versionColor, "sprintColor", sprintColor);
    }

    @Override
    protected List<LiveDataQuery.Filter> resolveNames(OpenProjectCalendarMacroParameters parameters,
        List<LiveDataQuery.Filter> filters) throws MacroExecutionException
    {
        return this.nameResolver.resolve(parameters.getInstance(), filters);
    }
}
