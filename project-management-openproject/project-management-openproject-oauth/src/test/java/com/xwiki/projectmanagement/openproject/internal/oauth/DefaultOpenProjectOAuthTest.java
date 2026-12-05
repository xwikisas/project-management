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

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.contrib.oidc.OAuth2ClientScriptService;
import org.xwiki.contrib.oidc.OAuth2Exception;
import org.xwiki.contrib.oidc.OAuth2TokenStore;
import org.xwiki.contrib.oidc.auth.store.OIDCClientConfiguration;
import org.xwiki.contrib.oidc.auth.store.OIDCClientConfigurationStore;
import org.xwiki.script.service.ScriptService;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xwiki.projectmanagement.exception.ProjectManagementException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link DefaultOpenProjectOAuth}.
 *
 * @version $Id$
 */
@ComponentTest
class DefaultOpenProjectOAuthTest
{
    private static final String CONNECTION_NAME = "main";

    private static final String OAUTH2_CLIENT = "oauth2client";

    @InjectMockComponents
    private DefaultOpenProjectOAuth oauth;

    @MockComponent
    private ComponentManager componentManager;

    @MockComponent
    private OIDCClientConfigurationStore oidcClientConfigurationStore;

    @MockComponent
    private OAuth2TokenStore tokenStore;

    @Mock
    private OAuth2ClientScriptService oauth2Client;

    @BeforeEach
    void setUp() throws Exception
    {
        when(this.componentManager.getInstance(ScriptService.class, OAUTH2_CLIENT)).thenReturn(this.oauth2Client);
    }

    @Test
    void getAccessToken() throws Exception
    {
        when(this.oauth2Client.getAccessToken(CONNECTION_NAME)).thenReturn("token");

        assertEquals("token", this.oauth.getAccessToken(CONNECTION_NAME));
    }

    @Test
    void getAccessTokenWhenTheTokenLookupFails() throws Exception
    {
        OAuth2Exception cause = new OAuth2Exception("Token error");
        when(this.oauth2Client.getAccessToken(CONNECTION_NAME)).thenThrow(cause);

        ProjectManagementException exception =
            assertThrows(ProjectManagementException.class, () -> this.oauth.getAccessToken(CONNECTION_NAME));

        assertEquals("Failed to retrieve the access token for the OpenProject connection [main].",
            exception.getMessage());
        assertEquals(cause, exception.getCause());
    }

    @Test
    void getAccessTokenWhenTheOAuth2ClientIsMissing() throws Exception
    {
        when(this.componentManager.getInstance(ScriptService.class, OAUTH2_CLIENT))
            .thenThrow(new ComponentLookupException("Missing"));

        ProjectManagementException exception =
            assertThrows(ProjectManagementException.class, () -> this.oauth.getAccessToken(CONNECTION_NAME));

        assertEquals("Missing", exception.getCause().getMessage());
    }

    @Test
    void disconnectDeletesTheToken() throws Exception
    {
        OIDCClientConfiguration configuration = mock(OIDCClientConfiguration.class);
        when(this.oidcClientConfigurationStore.getOIDCClientConfiguration(CONNECTION_NAME)).thenReturn(configuration);

        this.oauth.disconnect(CONNECTION_NAME);

        verify(this.tokenStore).deleteToken(configuration);
    }

    @Test
    void disconnectWithoutOAuthClient() throws Exception
    {
        this.oauth.disconnect(CONNECTION_NAME);

        verifyNoInteractions(this.tokenStore);
    }

    @Test
    void disconnectWhenTheTokenCantBeDeleted() throws Exception
    {
        OIDCClientConfiguration configuration = mock(OIDCClientConfiguration.class);
        when(this.oidcClientConfigurationStore.getOIDCClientConfiguration(CONNECTION_NAME)).thenReturn(configuration);
        doThrow(new OAuth2Exception("Store error")).when(this.tokenStore).deleteToken(configuration);

        ProjectManagementException exception =
            assertThrows(ProjectManagementException.class, () -> this.oauth.disconnect(CONNECTION_NAME));

        assertEquals("Failed to disconnect from the OpenProject connection [main].", exception.getMessage());
    }
}
