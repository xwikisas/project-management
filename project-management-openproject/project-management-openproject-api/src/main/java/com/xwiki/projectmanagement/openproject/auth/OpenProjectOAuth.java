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
package com.xwiki.projectmanagement.openproject.auth;

import org.xwiki.component.annotation.Role;
import org.xwiki.stability.Unstable;

import com.xwiki.projectmanagement.exception.ProjectManagementException;

/**
 * The OpenProject accounts that the users connect to the OpenProject connections, through OAuth. It's provided by the
 * optional "OpenProject Integration - OAuth Accounts" feature: when it's not installed, the users can't connect their
 * OpenProject account, and the connections only show the public data of OpenProject, if their access mode allows it.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Role
@Unstable
public interface OpenProjectOAuth
{
    /**
     * @param connectionName the name of an OpenProject connection that lets the users connect their account
     * @return the OAuth access token of the current user for the given connection, refreshed if needed, or {@code null}
     *     if the user didn't connect their OpenProject account
     * @throws ProjectManagementException if the access token can't be retrieved or refreshed
     */
    String getAccessToken(String connectionName) throws ProjectManagementException;

    /**
     * Disconnects the OpenProject account of the current user from the given connection, by deleting their OAuth
     * token.
     *
     * @param connectionName the name of an OpenProject connection
     * @throws ProjectManagementException if the token can't be deleted
     */
    void disconnect(String connectionName) throws ProjectManagementException;
}
