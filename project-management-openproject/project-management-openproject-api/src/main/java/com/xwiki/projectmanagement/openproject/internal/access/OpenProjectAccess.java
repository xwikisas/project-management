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
package com.xwiki.projectmanagement.openproject.internal.access;

import org.xwiki.component.annotation.Role;

import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.openproject.OpenProjectApiClient;
import com.xwiki.projectmanagement.openproject.config.OpenProjectConnection;

/**
 * Decides how the current user reaches a configured OpenProject connection, and provides the client to call it with.
 * This is the single place that looks up the connection and the current user's OAuth token: callers should not
 * read the token themselves.
 *
 * @version $Id$
 * @since 1.4.0
 */
@Role
public interface OpenProjectAccess
{
    /**
     * @param connectionName the name of an OpenProject connection configured in the administration
     * @return how the current user reaches the connection, with the client to use when they can call it
     */
    OpenProjectAccessResult resolve(String connectionName);

    /**
     * To read the data that is the same for every user and that the current user can't read with their own account,
     * whatever the connection shows to the users who aren't connected to it.
     *
     * @param connectionName the name of an OpenProject connection configured in the administration
     * @return a client calling the connection without credentials, with no cache, or {@code null} if no connection
     *     with this name is configured
     */
    OpenProjectApiClient getAnonymousClient(String connectionName);

    /**
     * Disconnects the OpenProject account of the current user from the given connection, by deleting their OAuth
     * token. Does nothing for guests or when the user isn't connected.
     *
     * @param connectionName the name of an OpenProject connection configured in the administration
     * @throws ProjectManagementException if the token can't be deleted
     */
    void disconnect(String connectionName) throws ProjectManagementException;

    /**
     * @param connection an OpenProject connection, or {@code null}
     * @return {@code true} if the users can connect their OpenProject account to the given connection: its access mode
     *     allows it, and the optional feature providing the OpenProject accounts is installed
     * @since 1.6.0
     */
    boolean allowsUserAccounts(OpenProjectConnection connection);

    /**
     * @return {@code true} if the optional feature providing the OpenProject accounts of the users is installed
     * @since 1.6.0
     */
    boolean isUserAccountsAvailable();
}
