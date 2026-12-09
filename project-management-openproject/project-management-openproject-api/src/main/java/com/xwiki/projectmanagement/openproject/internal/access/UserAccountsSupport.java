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

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.component.manager.ComponentManager;

import com.xwiki.projectmanagement.openproject.auth.OpenProjectOAuth;
import com.xwiki.projectmanagement.openproject.config.OpenProjectConnection;

/**
 * Tells if the users can connect their OpenProject account to a connection: its access mode must allow it, and the
 * optional "OpenProject Integration - OAuth Accounts" feature, which provides {@link OpenProjectOAuth}, must be
 * installed. Without it, a connection whose access mode allows user accounts only shows its public data, if its access
 * mode shows them, and its stored access mode is kept, for when the feature is installed again.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Component(roles = UserAccountsSupport.class)
@Singleton
public class UserAccountsSupport
{
    @Inject
    @Named("context")
    private Provider<ComponentManager> componentManagerProvider;

    /**
     * @return {@code true} if the feature letting the users connect their OpenProject account is installed
     */
    public boolean isInstalled()
    {
        return this.componentManagerProvider.get().hasComponent(OpenProjectOAuth.class);
    }

    /**
     * @param connection an OpenProject connection, or {@code null}
     * @return {@code true} if the users can connect their OpenProject account to the given connection
     */
    public boolean allowsUserAccounts(OpenProjectConnection connection)
    {
        return connection != null && connection.getAccessMode().allowsUserAccounts() && isInstalled();
    }

    /**
     * @return the OpenProject accounts of the users, or {@code null} when the feature providing them isn't installed
     */
    public OpenProjectOAuth getOAuth()
    {
        ComponentManager componentManager = this.componentManagerProvider.get();
        if (componentManager.hasComponent(OpenProjectOAuth.class)) {
            try {
                return componentManager.getInstance(OpenProjectOAuth.class);
            } catch (ComponentLookupException e) {
                // Uninstalled in the meantime.
            }
        }
        return null;
    }
}
