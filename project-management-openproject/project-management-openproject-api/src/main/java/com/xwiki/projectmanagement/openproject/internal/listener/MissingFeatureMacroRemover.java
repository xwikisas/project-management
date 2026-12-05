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

import java.util.Set;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.HeaderBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.SectionBlock;
import org.xwiki.rendering.macro.MacroId;
import org.xwiki.rendering.macro.MacroManager;

/**
 * Removes from a page created from the OpenProject space template the macros of the optional features of the
 * OpenProject integration (charts, calendar) that aren't installed.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Component(roles = MissingFeatureMacroRemover.class)
@Singleton
public class MissingFeatureMacroRemover
{
    /**
     * The macros of the optional features of the OpenProject integration, which can be uninstalled.
     */
    private static final Set<String> OPTIONAL_MACROS =
        Set.of(ProjectMacroRestrictor.CHART_MACRO, "openprojectopenclosed", "openprojectcalendar");

    @Inject
    private MacroManager macroManager;

    /**
     * @param macroBlock a macro of the created page
     * @return {@code true} if the macro belongs to an optional feature that isn't installed
     */
    public boolean isMissing(MacroBlock macroBlock)
    {
        return OPTIONAL_MACROS.contains(macroBlock.getId())
            && !this.macroManager.exists(new MacroId(macroBlock.getId()));
    }

    /**
     * Removes the given macro, and its section if it only held the macro, e.g. the "Project Calendar" section of a
     * page created from a template when the calendar is uninstalled.
     *
     * @param macroBlock a macro of a feature that isn't installed
     */
    public void remove(MacroBlock macroBlock)
    {
        Block parent = macroBlock.getParent();
        parent.removeBlock(macroBlock);
        if (parent instanceof SectionBlock && parent.getChildren().size() == 1
            && parent.getChildren().get(0) instanceof HeaderBlock)
        {
            parent.getParent().removeBlock(parent);
        }
    }
}
