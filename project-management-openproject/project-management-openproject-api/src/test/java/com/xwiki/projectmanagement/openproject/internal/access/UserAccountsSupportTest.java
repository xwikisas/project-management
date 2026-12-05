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

import javax.inject.Named;
import javax.inject.Provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.component.manager.ComponentManager;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xwiki.projectmanagement.openproject.auth.OpenProjectOAuth;
import com.xwiki.projectmanagement.openproject.config.OpenProjectAccessMode;
import com.xwiki.projectmanagement.openproject.config.OpenProjectConnection;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link UserAccountsSupport}.
 *
 * @version $Id$
 */
@ComponentTest
class UserAccountsSupportTest
{
    @InjectMockComponents
    private UserAccountsSupport support;

    @MockComponent
    @Named("context")
    private Provider<ComponentManager> componentManagerProvider;

    private final ComponentManager componentManager = mock(ComponentManager.class);

    private final OpenProjectConnection connection =
        new OpenProjectConnection("main", "https://openproject.example.org", "clientId", "secret", "instanceId");

    @BeforeEach
    void setUp()
    {
        when(this.componentManagerProvider.get()).thenReturn(this.componentManager);
    }

    @Test
    void withTheOpenProjectAccountsFeature() throws Exception
    {
        OpenProjectOAuth oauth = mock(OpenProjectOAuth.class);
        when(this.componentManager.hasComponent(OpenProjectOAuth.class)).thenReturn(true);
        when(this.componentManager.getInstance(OpenProjectOAuth.class)).thenReturn(oauth);

        assertTrue(this.support.isInstalled());
        assertSame(oauth, this.support.getOAuth());
        assertTrue(this.support.allowsUserAccounts(this.connection));
        this.connection.setAccessMode(OpenProjectAccessMode.PUBLIC_DATA);
        assertFalse(this.support.allowsUserAccounts(this.connection));
        assertFalse(this.support.allowsUserAccounts(null));
    }

    @Test
    void withoutTheOpenProjectAccountsFeature()
    {
        // The access mode of the connection is kept, but the users can't connect their account.
        assertFalse(this.support.isInstalled());
        assertNull(this.support.getOAuth());
        assertFalse(this.support.allowsUserAccounts(this.connection));
    }
}
