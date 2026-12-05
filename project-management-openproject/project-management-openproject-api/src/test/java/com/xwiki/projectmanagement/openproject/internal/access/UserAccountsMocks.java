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

import com.xwiki.projectmanagement.openproject.config.OpenProjectConnection;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;

/**
 * Stubs the mocks of {@link UserAccountsSupport} and {@link OpenProjectAccess} as when the feature providing the
 * OpenProject accounts of the users is installed: the users can connect their account to the connections whose access
 * mode allows it.
 *
 * @version $Id$
 */
public final class UserAccountsMocks
{
    private UserAccountsMocks()
    {
    }

    /**
     * @param mock the mock to stub
     * @return the given mock
     */
    public static UserAccountsSupport installed(UserAccountsSupport mock)
    {
        doReturn(true).when(mock).isInstalled();
        doAnswer(invocation -> {
            OpenProjectConnection connection = invocation.getArgument(0);
            return connection != null && connection.getAccessMode().allowsUserAccounts();
        }).when(mock).allowsUserAccounts(any());
        return mock;
    }

    /**
     * @param mock the mock to stub
     * @return the given mock
     */
    public static OpenProjectAccess installed(OpenProjectAccess mock)
    {
        doReturn(true).when(mock).isUserAccountsAvailable();
        doAnswer(invocation -> {
            OpenProjectConnection connection = invocation.getArgument(0);
            return connection != null && connection.getAccessMode().allowsUserAccounts();
        }).when(mock).allowsUserAccounts(any());
        return mock;
    }
}
