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

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.stream.Collectors;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.RegisterExtension;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.model.reference.WikiReference;
import org.xwiki.observation.event.Event;
import org.xwiki.observation.remote.RemoteObservationManagerContext;
import org.xwiki.query.Query;
import org.xwiki.query.QueryException;
import org.xwiki.query.QueryManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.test.LogLevel;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.LogCaptureExtension;
import org.xwiki.test.junit5.mockito.InjectComponentManager;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.test.mockito.MockitoComponentManager;
import org.xwiki.user.UserReferenceResolver;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.internal.event.XObjectDeletedEvent;
import com.xpn.xwiki.internal.event.XObjectUpdatedEvent;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.test.MockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.InjectMockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.OldcoreTest;
import com.xpn.xwiki.test.reference.ReferenceComponentList;
import com.xwiki.projectmanagement.openproject.internal.AdminAuthorChecker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link ConnectionTokenCleanupListener}.
 *
 * @version $Id$
 */
@OldcoreTest
@ReferenceComponentList
@ComponentList(AdminAuthorChecker.class)
class ConnectionTokenCleanupListenerTest
{
    private static final LocalDocumentReference CONNECTION_CLASS =
        new LocalDocumentReference(List.of("OpenProject", "Code"), "OpenProjectConnectionClass");

    private static final LocalDocumentReference TOKEN_CLASS =
        new LocalDocumentReference(List.of("XWiki", "OAuth2"), "TokenClass");

    private static final WikiReference MAIN_WIKI = new WikiReference("xwiki");

    private static final WikiReference SUBWIKI = new WikiReference("subwiki");

    private static final DocumentReference ADMIN = new DocumentReference("xwiki", "XWiki", "Admin");

    private static final DocumentReference USER = new DocumentReference("xwiki", "XWiki", "User");

    private static final DocumentReference ALICE = new DocumentReference("xwiki", "XWiki", "Alice");

    private static final DocumentReference BOB = new DocumentReference("xwiki", "XWiki", "Bob");

    private static final DocumentReference CAROL = new DocumentReference("subwiki", "XWiki", "Carol");

    private static final String CONNECTION_NAME = "connectionName";

    private static final String SERVER_URL = "serverURL";

    private static final String CLIENT_ID = "clientId";

    private static final String OP = "op";

    private static final String OTHER = "other";

    private static final String NEW_URL = "https://other.example.com";

    private static final String CONNECTIONS_QUERY = "select doc.fullName from Document doc, "
        + "doc.object(OpenProject.Code.OpenProjectConnectionClass) as connection "
        + "where connection.connectionName = :name";

    private static final String TOKENS_QUERY = "select distinct doc.fullName from Document doc, "
        + "doc.object(XWiki.OAuth2.TokenClass) as token where token.clientConfigurationName = :name";

    @InjectMockitoOldcore
    private MockitoOldcore oldcore;

    @InjectComponentManager
    private MockitoComponentManager componentManager;

    @MockComponent
    private RemoteObservationManagerContext remoteObservationManagerContext;

    @MockComponent
    private QueryManager queryManager;

    @InjectMockComponents
    private ConnectionTokenCleanupListener listener;

    @RegisterExtension
    private LogCaptureExtension logCapture = new LogCaptureExtension(LogLevel.WARN);

    /**
     * The pages holding OAuth tokens, per wiki, as found by the query.
     */
    private final Map<String, List<String>> tokenPages =
        Map.of(MAIN_WIKI.getName(), new ArrayList<>(), SUBWIKI.getName(), new ArrayList<>());

    /**
     * The pages holding a connection named {@link #OP}, as found by the query.
     */
    private final List<String> connectionPages = new ArrayList<>();

    private Query tokensQuery;

    private Query connectionsQuery;

    @BeforeEach
    void setUp() throws Exception
    {
        when(this.oldcore.getMockAuthorizationManager().hasAccess(Right.ADMIN, ADMIN, MAIN_WIKI)).thenReturn(true);
        when(this.oldcore.getMockAuthorizationManager().hasAccess(Right.ADMIN, ADMIN, SUBWIKI)).thenReturn(true);
        this.oldcore.getXWikiContext().setUserReference(ADMIN);

        this.tokensQuery = mock(Query.class);
        when(this.queryManager.createQuery(TOKENS_QUERY, Query.XWQL)).thenReturn(this.tokensQuery);
        when(this.tokensQuery.bindValue("name", OP)).thenReturn(this.tokensQuery);
        for (Map.Entry<String, List<String>> entry : this.tokenPages.entrySet()) {
            Query wikiQuery = mock(Query.class);
            when(this.tokensQuery.setWiki(entry.getKey())).thenReturn(wikiQuery);
            when(wikiQuery.<String>execute()).thenReturn(entry.getValue());
        }

        this.connectionsQuery = mock(Query.class);
        when(this.queryManager.createQuery(CONNECTIONS_QUERY, Query.XWQL)).thenReturn(this.connectionsQuery);
        when(this.connectionsQuery.bindValue("name", OP)).thenReturn(this.connectionsQuery);
        when(this.connectionsQuery.setWiki(anyString())).thenReturn(this.connectionsQuery);
        when(this.connectionsQuery.<String>execute()).thenReturn(this.connectionPages);

        saveTokens(ALICE, OP, OTHER);
        saveTokens(BOB, OP);
    }

    private XWikiDocument saveConnection(WikiReference wiki, String page, DocumentReference author) throws Exception
    {
        XWikiContext context = this.oldcore.getXWikiContext();
        XWikiDocument connection = new XWikiDocument(new DocumentReference(wiki.getName(),
            List.of("OpenProject", "Code", "OpenProjectConfigurations"), page));
        BaseObject object = connection.newXObject(CONNECTION_CLASS, context);
        object.setStringValue(CONNECTION_NAME, OP);
        object.setStringValue(SERVER_URL, "https://openproject.example.com");
        object.setStringValue(CLIENT_ID, "client");
        object.setStringValue("clientSecret", "secret");
        object.setStringValue("accessMode", "USER_ACCOUNTS");
        UserReferenceResolver<DocumentReference> userResolver =
            this.componentManager.getInstance(UserReferenceResolver.TYPE_DOCUMENT_REFERENCE, "document");
        connection.getAuthors().setEffectiveMetadataAuthor(userResolver.resolve(author));
        this.oldcore.getSpyXWiki().saveDocument(connection, context);
        this.connectionPages.add("OpenProject.Code.OpenProjectConfigurations." + page);
        return this.oldcore.getSpyXWiki().getDocument(connection.getDocumentReference(), context);
    }

    private XWikiDocument saveConnection() throws Exception
    {
        return saveConnection(MAIN_WIKI, "Connection", ADMIN);
    }

    private void delete(XWikiDocument connection)
    {
        XWikiDocument deleted = new XWikiDocument(connection.getDocumentReference());
        deleted.setOriginalDocument(connection);
        onEvent(new XObjectDeletedEvent(connection.getXObject(CONNECTION_CLASS).getReference()), deleted);
    }

    private void saveTokens(DocumentReference user, String... connectionNames) throws XWikiException
    {
        XWikiContext context = this.oldcore.getXWikiContext();
        XWikiDocument profile = new XWikiDocument(user);
        for (String connectionName : connectionNames) {
            profile.newXObject(TOKEN_CLASS, context).setStringValue("clientConfigurationName", connectionName);
        }
        this.oldcore.getSpyXWiki().saveDocument(profile, context);
        this.tokenPages.get(user.getWikiReference().getName()).add("XWiki." + user.getName());
    }

    private List<String> getTokens(DocumentReference user) throws XWikiException
    {
        XWikiDocument profile = this.oldcore.getSpyXWiki().getDocument(user, this.oldcore.getXWikiContext());
        return profile.getXObjects(TOKEN_CLASS).stream().filter(object -> object != null)
            .map(object -> object.getStringValue("clientConfigurationName")).collect(Collectors.toList());
    }

    /**
     * Changes the connection object of the given page, like when it's saved, and sends the update event.
     */
    private void update(XWikiDocument connection, Consumer<BaseObject> change)
    {
        XWikiDocument updated = connection.clone();
        updated.setOriginalDocument(connection);
        BaseObject object = updated.getXObject(CONNECTION_CLASS);
        change.accept(object);
        onEvent(new XObjectUpdatedEvent(object.getReference()), updated);
    }

    private void onEvent(Event event, XWikiDocument connection)
    {
        this.listener.onEvent(event, connection, this.oldcore.getXWikiContext());
    }

    @Test
    void changingTheServerURLDeletesTheTokensOfTheConnection() throws Exception
    {
        update(saveConnection(), object -> object.setStringValue(SERVER_URL, NEW_URL));

        assertEquals(List.of(OTHER), getTokens(ALICE));
        assertEquals(List.of(), getTokens(BOB));
        XWikiDocument profile = this.oldcore.getSpyXWiki().getDocument(BOB, this.oldcore.getXWikiContext());
        assertEquals("Removed the OAuth2 token of the OpenProject connection [op], which changed or was deleted.",
            profile.getComment());
    }

    @Test
    void changingTheClientIdDeletesTheTokensOfTheConnection() throws Exception
    {
        update(saveConnection(), object -> object.setStringValue(CLIENT_ID, "otherClient"));

        assertEquals(List.of(OTHER), getTokens(ALICE));
        assertEquals(List.of(), getTokens(BOB));
    }

    @Test
    void renamingTheConnectionDeletesTheTokensOfItsPreviousName() throws Exception
    {
        update(saveConnection(), object -> object.setStringValue(CONNECTION_NAME, "renamed"));

        assertEquals(List.of(OTHER), getTokens(ALICE));
        assertEquals(List.of(), getTokens(BOB));
    }

    @Test
    void deletingTheConnectionDeletesItsTokens() throws Exception
    {
        delete(saveConnection());

        assertEquals(List.of(OTHER), getTokens(ALICE));
        assertEquals(List.of(), getTokens(BOB));
    }

    @Test
    void changesThatKeepTheTokensValid() throws Exception
    {
        update(saveConnection(), object -> {
            object.setStringValue("clientSecret", "newSecret");
            object.setStringValue("accessMode", "PUBLIC_DATA");
            object.setStringValue(SERVER_URL, "https://openproject.example.com/");
        });

        assertEquals(List.of(OP, OTHER), getTokens(ALICE));
        assertEquals(List.of(OP), getTokens(BOB));
    }

    @Test
    void changeByANonAdministratorKeepsTheTokens() throws Exception
    {
        XWikiDocument connection = saveConnection();
        this.oldcore.getXWikiContext().setUserReference(USER);

        update(connection, object -> object.setStringValue(SERVER_URL, NEW_URL));
        delete(connection);

        assertEquals(List.of(OP, OTHER), getTokens(ALICE));
        assertEquals(List.of(OP), getTokens(BOB));
    }

    @Test
    void deletionByAnAdministratorOfAConnectionLastSavedByANonAdministratorDeletesTheTokens() throws Exception
    {
        // The tokens were obtained while the connection was used, before it was saved by a user without administration
        // right: the administrators are asked to delete it and create it again.
        delete(saveConnection(MAIN_WIKI, "Connection", USER));

        assertEquals(List.of(), getTokens(BOB));
    }

    @Test
    void movingTheConnectionKeepsTheTokens() throws Exception
    {
        XWikiDocument connection = saveConnection();
        saveConnection(MAIN_WIKI, "MovedConnection", ADMIN);

        delete(connection);

        assertEquals(List.of(OP), getTokens(BOB));
    }

    @Test
    void otherConnectionsWithTheSameNameButNotUsedDontKeepTheTokens() throws Exception
    {
        XWikiDocument connection = saveConnection();
        // Not used: saved by a user without administration right.
        saveConnection(MAIN_WIKI, "NotUsed", USER);
        // Not the same server.
        XWikiDocument otherServer = saveConnection(MAIN_WIKI, "OtherServer", ADMIN);
        otherServer.getXObject(CONNECTION_CLASS).setStringValue(SERVER_URL, NEW_URL);
        this.oldcore.getSpyXWiki().saveDocument(otherServer, this.oldcore.getXWikiContext());

        delete(connection);

        assertEquals(List.of(), getTokens(BOB));
    }

    @Test
    void failingConnectionQueryKeepsTheTokens() throws Exception
    {
        when(this.connectionsQuery.execute()).thenThrow(new QueryException("Query failed", this.connectionsQuery, null));

        delete(saveConnection());

        assertEquals(List.of(OP), getTokens(BOB));
        assertTrue(this.logCapture.getMessage(0).startsWith(
            "Failed to look for the OpenProject connections named [op] on the wiki [xwiki]."));
    }

    @Test
    void remoteEventsAreIgnored() throws Exception
    {
        when(this.remoteObservationManagerContext.isRemoteState()).thenReturn(true);

        update(saveConnection(), object -> object.setStringValue(SERVER_URL, NEW_URL));

        assertEquals(List.of(OP), getTokens(BOB));
    }

    @Test
    void connectionOfASubwikiDeletesTheTokensOfItsLocalAndGlobalUsers() throws Exception
    {
        saveTokens(CAROL, OP);

        update(saveConnection(SUBWIKI, "Connection", ADMIN), object -> object.setStringValue(SERVER_URL, NEW_URL));

        assertEquals(List.of(), getTokens(CAROL));
        assertEquals(List.of(OTHER), getTokens(ALICE));
        assertEquals(List.of(), getTokens(BOB));
    }

    @Test
    void failingTokenQueryIsLogged() throws Exception
    {
        Query failingQuery = mock(Query.class);
        when(this.tokensQuery.setWiki(MAIN_WIKI.getName())).thenReturn(failingQuery);
        when(failingQuery.execute()).thenThrow(new QueryException("Query failed", failingQuery, null));

        update(saveConnection(), object -> object.setStringValue(SERVER_URL, NEW_URL));

        assertEquals(List.of(OP), getTokens(BOB));
        assertTrue(this.logCapture.getMessage(0).startsWith(
            "Failed to look for the OAuth tokens of the OpenProject connection [op] on the wiki [xwiki]."));
    }
}
