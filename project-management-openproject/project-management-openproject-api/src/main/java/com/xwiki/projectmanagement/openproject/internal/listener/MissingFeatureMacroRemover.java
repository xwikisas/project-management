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
import org.xwiki.rendering.block.GroupBlock;
import org.xwiki.rendering.block.HeaderBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.MetaDataBlock;
import org.xwiki.rendering.block.SectionBlock;
import org.xwiki.rendering.block.XDOM;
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

    private static final String CONTAINER_MACRO = "container";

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
     * Removes the given macro, and the layout blocks that held only the macro: the columns of the container holding the
     * charts of a page created from the space template, the container once all its charts are removed, and their
     * section ("Project Health Charts") once it only has its heading. Any other block (a table cell, a box with a
     * title, ...) is kept, even when it's left empty, since the users may have customized the template.
     *
     * @param macroBlock a macro of a feature that isn't installed
     */
    public void remove(MacroBlock macroBlock)
    {
        Block removed = macroBlock;
        Block parent = removed.getParent();
        while (parent != null) {
            parent.removeBlock(removed);
            if (parent instanceof SectionBlock) {
                if (parent.getChildren().size() == 1 && parent.getChildren().get(0) instanceof HeaderBlock) {
                    parent.getParent().removeBlock(parent);
                }
                break;
            } else if (!isLayout(parent) || !parent.getChildren().isEmpty()) {
                break;
            }
            removed = parent;
            parent = removed.getParent();
        }
    }

    private boolean isLayout(Block block)
    {
        if (block instanceof XDOM) {
            // The content of a macro, not the content of the page, which has no parent.
            return block.getParent() != null;
        } else if (block instanceof MacroBlock) {
            return CONTAINER_MACRO.equals(((MacroBlock) block).getId());
        }
        // The columns of a container, or the content of a macro.
        return block instanceof GroupBlock || block instanceof MetaDataBlock;
    }
}
