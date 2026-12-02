package com.xwiki.projectmanagement.internal.utility;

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

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.LinkBlock;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.listener.reference.ResourceReference;
import org.xwiki.rendering.listener.reference.ResourceType;

/**
 * Creates the links to the project management tool (work items, projects, users...), which all open in a new tab
 * so that the wiki page stays open.
 *
 * @version $Id$
 * @since 1.5.2
 */
public final class ExternalLinks
{
    private ExternalLinks()
    {
    }

    /**
     * Creates a link to the project management tool, opening in a new tab.
     *
     * @param label the label of the link
     * @param url the URL to link to, in the project management tool
     * @param freeStanding see {@link LinkBlock#isFreeStandingURI()}
     * @param parameters the other parameters of the link (e.g. its {@code class})
     * @return a link opening the given URL in a new tab
     */
    public static LinkBlock newLink(List<Block> label, String url, boolean freeStanding,
        Map<String, String> parameters)
    {
        Map<String, String> linkParameters = new LinkedHashMap<>(parameters);
        linkParameters.put("target", "_blank");
        return new LinkBlock(label, new ResourceReference(url, ResourceType.URL), freeStanding, linkParameters);
    }

    /**
     * Creates a free standing link to the project management tool with a plain text label, opening in a new tab.
     *
     * @param label the label of the link, as plain text
     * @param url the URL to link to, in the project management tool
     * @return a free standing link opening the given URL in a new tab
     */
    public static LinkBlock newLink(String label, String url)
    {
        return newLink(List.of(new WordBlock(label)), url, true, Map.of());
    }
}
