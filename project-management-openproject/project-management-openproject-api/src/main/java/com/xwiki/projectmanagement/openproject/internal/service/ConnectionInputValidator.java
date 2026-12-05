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
package com.xwiki.projectmanagement.openproject.internal.service;

import java.net.URI;
import java.net.URISyntaxException;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.component.annotation.Component;

import com.xwiki.projectmanagement.openproject.config.OpenProjectConnection;
import com.xwiki.projectmanagement.openproject.internal.access.UserAccountsSupport;

/**
 * Checks the server URL and the access mode of an OpenProject connection before it's saved.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Component(roles = ConnectionInputValidator.class)
@Singleton
public class ConnectionInputValidator
{
    @Inject
    private UserAccountsSupport userAccountsSupport;

    /**
     * @param connection the connection to save
     * @throws ConnectionSaveException if the server URL isn't an absolute HTTP or HTTPS URL, or if the access mode lets
     *     the users connect their OpenProject account while the feature providing the accounts isn't installed
     */
    public void check(OpenProjectConnection connection) throws ConnectionSaveException
    {
        checkServerURL(connection.getServerURL());
        if (connection.getAccessMode().allowsUserAccounts() && !this.userAccountsSupport.isInstalled()) {
            throw ConnectionSaveException.invalid("The users can't connect their OpenProject account: install "
                + "OpenProject Integration - OAuth Accounts, or let the connection only show the public data.");
        }
    }

    private void checkServerURL(String serverURL) throws ConnectionSaveException
    {
        boolean valid = false;
        try {
            URI uri = new URI(StringUtils.defaultString(serverURL));
            valid = ("http".equalsIgnoreCase(uri.getScheme()) || "https".equalsIgnoreCase(uri.getScheme()))
                && StringUtils.isNotEmpty(uri.getHost());
        } catch (URISyntaxException e) {
            // Not a valid URL.
        }
        if (!valid) {
            throw ConnectionSaveException.invalid(String.format("The server URL [%s] is not valid: it must be an "
                + "absolute HTTP or HTTPS URL, e.g. [https://openproject.example.com].", serverURL));
        }
    }
}
