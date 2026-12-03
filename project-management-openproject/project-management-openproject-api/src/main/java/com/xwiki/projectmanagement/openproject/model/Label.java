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
package com.xwiki.projectmanagement.openproject.model;

import org.xwiki.stability.Unstable;

import com.fasterxml.jackson.databind.JsonNode;

/**
 * A label of the work packages, available from OpenProject 18.0: a free tag, shared by all the projects of the
 * instance.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Unstable
public class Label extends BaseOpenProjectObject
{
    /**
     * Default constructor.
     */
    public Label()
    {
    }

    /**
     * Creates a label from its JSON representation.
     *
     * @param labelNode the JSON representation of the label, as returned by {@code GET /api/v3/labels}
     */
    public Label(JsonNode labelNode)
    {
        super(labelNode);
    }
}
