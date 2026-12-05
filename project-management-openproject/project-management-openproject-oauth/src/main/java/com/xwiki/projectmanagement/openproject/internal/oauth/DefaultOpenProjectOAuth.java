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
package com.xwiki.projectmanagement.openproject.internal.oauth;

import javax.inject.Inject;
import javax.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.contrib.oidc.OAuth2ClientScriptService;
import org.xwiki.contrib.oidc.OAuth2Exception;
import org.xwiki.contrib.oidc.OAuth2TokenStore;
import org.xwiki.contrib.oidc.auth.store.OIDCClientConfiguration;
import org.xwiki.contrib.oidc.auth.store.OIDCClientConfigurationStore;
import org.xwiki.script.service.ScriptService;

import com.xwiki.projectmanagement.exception.ProjectManagementException;
import com.xwiki.projectmanagement.openproject.auth.OpenProjectOAuth;

/**
 * The OpenProject accounts of the users, as OAuth2 tokens stored by the OAuth2 client of the OpenID Connect extension,
 * whose client configuration is saved with each connection that lets the users connect their account.
 *
 * @version $Id$
 * @since 1.6.0
 */
@Component
@Singleton
public class DefaultOpenProjectOAuth implements OpenProjectOAuth
{
    @Inject
    private ComponentManager componentManager;

    @Inject
    private OIDCClientConfigurationStore oidcClientConfigurationStore;

    @Inject
    private OAuth2TokenStore tokenStore;

    @Override
    public String getAccessToken(String connectionName) throws ProjectManagementException
    {
        try {
            OAuth2ClientScriptService oauth2Client =
                this.componentManager.getInstance(ScriptService.class, "oauth2client");
            return oauth2Client.getAccessToken(connectionName);
        } catch (ComponentLookupException | OAuth2Exception e) {
            throw new ProjectManagementException(
                String.format("Failed to retrieve the access token for the OpenProject connection [%s].",
                    connectionName), e);
        }
    }

    @Override
    public void disconnect(String connectionName) throws ProjectManagementException
    {
        try {
            OIDCClientConfiguration configuration =
                this.oidcClientConfigurationStore.getOIDCClientConfiguration(connectionName);
            // The connections that only show public data have no OAuth client configuration, hence no token.
            if (configuration != null) {
                this.tokenStore.deleteToken(configuration);
            }
        } catch (Exception e) {
            throw new ProjectManagementException(
                String.format("Failed to disconnect from the OpenProject connection [%s].", connectionName), e);
        }
    }
}
