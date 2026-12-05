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
package com.xwiki.projectmanagement.openproject.internal.listener;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.Stack;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.slf4j.Logger;
import org.xwiki.bridge.event.DocumentCreatedEvent;
import org.xwiki.component.annotation.Component;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.observation.AbstractEventListener;
import org.xwiki.observation.event.Event;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.macro.MacroExecutionException;
import org.xwiki.rendering.syntax.Syntax;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.objects.BaseObject;
import com.xwiki.commons.document.MacroBlockFinder;
import com.xwiki.commons.document.MacroUtils;
import com.xwiki.projectmanagement.relations.RelationsManager;
import com.xwiki.projectmanagement.relations.store.ProjectManagementRelation;

/**
 * Listener responsible with detecting when a OP space is being created. It will find the closest Relation object and
 * update the OpenProject macros of the created page: they use the OpenProject instance of the relation, and they show
 * the work packages of its project (see {@link ProjectMacroRestrictor}), unless they already select the work packages
 * of some projects or list work packages.
 * <p>
 * The macros of the optional features that aren't installed (charts, calendar) are removed from the created page
 * (see {@link MissingFeatureMacroRemover}).
 *
 * @version $Id$
 * @since 1.2.0
 */
@Named("com.xwiki.projectmanagement.openproject.internal.listener.OpenProjectSpaceCreatingListener")
@Component
@Singleton
public class OpenProjectSpaceCreatingListener extends AbstractEventListener
{
    private static final LocalDocumentReference SPACE_MARKER_OBJECT =
        new LocalDocumentReference(Arrays.asList("OpenProject", "Code"), "SpacePageMarkerClass");

    private static final String INSTANCE = "instance";

    private static final String OPENPROJECT = "openproject";

    private static final String CALENDAR_MACRO = "openprojectcalendar";

    private static final Set<String> UPDATABLE_MACROS =
        Set.of(OPENPROJECT, ProjectMacroRestrictor.CHART_MACRO, CALENDAR_MACRO);

    @Inject
    @Named("iterative")
    private MacroBlockFinder macroBlockFinder;

    @Inject
    private MacroUtils macroUtils;

    @Inject
    private RelationsManager relationsManager;

    @Inject
    private ProjectMacroRestrictor projectMacroRestrictor;

    @Inject
    private MissingFeatureMacroRemover missingFeatureMacroRemover;

    @Inject
    private Logger logger;

    /**
     * Default constructor.
     */
    public OpenProjectSpaceCreatingListener()
    {
        super(OpenProjectSpaceCreatingListener.class.getName(), List.of(new DocumentCreatedEvent()));
    }

    @Override
    public void onEvent(Event event, Object source, Object data)
    {
        XWikiContext context = (XWikiContext) data;
        XWikiDocument document = (XWikiDocument) source;

        BaseObject spaceMarker = document.getXObject(SPACE_MARKER_OBJECT);
        if (spaceMarker == null) {
            return;
        }
        try {
            ProjectManagementRelation relation =
                relationsManager.getClientRelation(document.getDocumentReference(), OPENPROJECT, true);
            String instance = relation != null ? relation.getClientParamsMap().get(INSTANCE) : null;
            String project = relation != null ? StringUtils.trimToNull(relation.getProject()) : null;
            boolean updated = findAndUpdateOPMacros(document, instance, project);
            if (instance != null || project != null) {
                document.removeXObject(spaceMarker);
                updated = true;
            }
            if (!updated) {
                return;
            }
            document.setMetaDataDirty(false);
            document.setContentDirty(false);
            context.getWiki().saveDocument(document, context);
        } catch (XWikiException | JsonProcessingException | MacroExecutionException
                 | ComponentLookupException e) {
            logger.error("Failed to set the OpenProject instance and project of the OpenProject macros in [{}].",
                document.getDocumentReference(), e);
        }
    }

    /**
     * @return {@code true} if the content of the document was modified
     */
    private boolean findAndUpdateOPMacros(XWikiDocument document, String instance, String project)
        throws MacroExecutionException, ComponentLookupException, XWikiException
    {
        MacroUpdate update = new MacroUpdate(instance, project);
        XDOM documentXDOM = document.getXDOM();
        macroBlockFinder.find(documentXDOM, document.getSyntax(), update::collect);
        // The content is set once the macros are found, since it replaces the macro blocks.
        boolean updated = update.instanceSet;
        for (MacroBlock macroBlock : update.macrosToRestrict) {
            updated |= this.projectMacroRestrictor.restrict(macroBlock, project);
        }
        for (MacroBlock macroBlock : update.missingMacros) {
            this.missingFeatureMacroRemover.remove(macroBlock);
            updated = true;
        }
        if (!updated) {
            return false;
        }
        while (!update.visitedMacros.isEmpty()) {
            MacroBlock macroBlock = update.visitedMacros.pop();
            if (macroBlock.getChildren() != null && !macroBlock.getChildren().isEmpty()) {
                macroUtils.updateMacroContent(macroBlock,
                    macroUtils.renderMacroContent(macroBlock.getChildren(), Syntax.XWIKI_2_1));
            }
        }
        document.setContent(documentXDOM);
        return true;
    }

    /**
     * The changes to make to the macros of the created page, collected while its macros are visited.
     */
    private final class MacroUpdate
    {
        private final String instance;

        private final String project;

        private final Stack<MacroBlock> visitedMacros = new Stack<>();

        private final List<MacroBlock> macrosToRestrict = new ArrayList<>();

        private final List<MacroBlock> missingMacros = new ArrayList<>();

        private boolean instanceSet;

        MacroUpdate(String instance, String project)
        {
            this.instance = instance;
            this.project = project;
        }

        MacroBlockFinder.Lookup collect(MacroBlock macroBlock)
        {
            this.visitedMacros.push(macroBlock);
            if (missingFeatureMacroRemover.isMissing(macroBlock)) {
                this.missingMacros.add(macroBlock);
            } else if (UPDATABLE_MACROS.contains(macroBlock.getId())) {
                if (this.instance != null) {
                    macroBlock.setParameter(INSTANCE, this.instance);
                    this.instanceSet = true;
                }
                if (this.project != null) {
                    this.macrosToRestrict.add(macroBlock);
                }
            }
            return MacroBlockFinder.Lookup.CONTINUE;
        }
    }
}
