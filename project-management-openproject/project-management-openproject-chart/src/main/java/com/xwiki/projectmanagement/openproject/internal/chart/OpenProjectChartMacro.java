package com.xwiki.projectmanagement.openproject.internal.chart;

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

import java.util.List;
import java.util.Map;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.livedata.LiveDataQuery;
import org.xwiki.observation.ObservationManager;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.rendering.macro.descriptor.DefaultContentDescriptor;
import org.xwiki.rendering.transformation.MacroTransformationContext;

import com.xwiki.projectmanagement.internal.DefaultProjectManagementClientExecutionContext;
import com.xwiki.projectmanagement.internal.chart.macro.AbstractProjectManagementChartMacro;
import com.xwiki.projectmanagement.internal.source.WorkItemSourceResult;
import com.xwiki.projectmanagement.openproject.event.BeforeOpenProjectMacroExecutionEvent;
import com.xwiki.projectmanagement.openproject.internal.CurrentUserFilterDetector;
import com.xwiki.projectmanagement.openproject.internal.LicenseChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectClient;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectLinkChecker;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectNameResolver;
import com.xwiki.projectmanagement.openproject.internal.UserTokenChecker;
import com.xwiki.projectmanagement.openproject.chart.macro.OpenProjectChartMacroParameters;

/**
 * Display data retrieved from OpenProject in charts.
 *
 * @version $Id$
 * @since 1.2.0-rc-1
 */
@Singleton
@Component
@Named("openprojectchart")
public class OpenProjectChartMacro extends AbstractProjectManagementChartMacro<OpenProjectChartMacroParameters>
{
    private static final String CONTENT_DESCRIPTION =
        "The work packages charted by all the datasets, in the format chosen by the source parameter.";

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
    private ObservationManager observationManager;

    /**
     * Default constructor.
     */
    public OpenProjectChartMacro()
    {
        super("OpenProject - Chart", "desc", new DefaultContentDescriptor(CONTENT_DESCRIPTION, false),
            OpenProjectChartMacroParameters.class);
        setDefaultCategories(Set.of(OpenProjectClient.CLIENT_PRETTY_NAME, DEFAULT_CATEGORY_CONTENT));

    }

    /**
     * Constructor for subclasses that need to customize the macro name, description and parameters class.
     *
     * @param name the macro name
     * @param description the macro description
     * @param parametersClass the parameters class
     */
    public OpenProjectChartMacro(String name, String description,
        Class<? extends OpenProjectChartMacroParameters> parametersClass)
    {
        super(name, description, parametersClass);
        setDefaultCategories(Set.of(OpenProjectClient.CLIENT_PRETTY_NAME, DEFAULT_CATEGORY_CONTENT));
    }

    @Override
    public boolean supportsInlineMode()
    {
        return false;
    }

    @Override
    public List<Block> execute(OpenProjectChartMacroParameters parameters, String content,
        MacroTransformationContext context) throws MacroExecutionException
    {
        List<Block> licenseBlock = this.licenseChecker.getMissingLicenseBlock(context);
        if (!licenseBlock.isEmpty()) {
            return licenseBlock;
        }
        observationManager.notify(new BeforeOpenProjectMacroExecutionEvent(), this, parameters);
        String instanceToUse = parameters.getInstance();

        parameters.setClient("openproject");
        // Filtering on the current user requires the OpenProject account of the user.
        WorkItemSourceResult source = readSource(parameters, content);
        // The work packages are requested from the server of the connection, whatever the server of the link.
        this.linkChecker.check(instanceToUse, source.getIdentifier());
        List<Block> warningBlock = userTokenChecker.getWarningBlock(instanceToUse,
            currentUserFilterDetector.hasCurrentUserFilter(parameters.getPresetId(), source.getFilters())
                || currentUserFilterDetector.hasCurrentUserFilterInIdentifier(source.getIdentifier()),
            context);
        if (!warningBlock.isEmpty()) {
            return warningBlock;
        }
        return super.execute(parameters, content, context);
    }

    @Override
    protected void prepareContext(OpenProjectChartMacroParameters parameters)
    {
        if (macroContext instanceof DefaultProjectManagementClientExecutionContext) {
            Map<String, Object> clientContext = Map.of("instance", parameters.getInstance());
            ((DefaultProjectManagementClientExecutionContext) macroContext).setContext(clientContext);
        }
    }

    @Override
    protected List<LiveDataQuery.Filter> resolveNames(OpenProjectChartMacroParameters parameters,
        List<LiveDataQuery.Filter> filters) throws MacroExecutionException
    {
        return this.nameResolver.resolve(parameters.getInstance(), filters);
    }
}
