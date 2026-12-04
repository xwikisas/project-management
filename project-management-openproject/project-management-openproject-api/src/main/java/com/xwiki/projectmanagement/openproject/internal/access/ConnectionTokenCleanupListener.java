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

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.DocumentReferenceResolver;
import org.xwiki.model.reference.EntityReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.model.reference.WikiReference;
import org.xwiki.observation.AbstractEventListener;
import org.xwiki.observation.event.Event;
import org.xwiki.observation.remote.RemoteObservationManagerContext;
import org.xwiki.query.Query;
import org.xwiki.query.QueryException;
import org.xwiki.query.QueryManager;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.internal.event.XObjectDeletedEvent;
import com.xpn.xwiki.internal.event.XObjectEvent;
import com.xpn.xwiki.internal.event.XObjectUpdatedEvent;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.objects.BaseObjectReference;
import com.xwiki.projectmanagement.openproject.internal.AdminAuthorChecker;

/**
 * Deletes the OAuth tokens that the users got for an OpenProject connection when they can't be used with it anymore:
 * when its server URL or its client id changes (the tokens were issued by another OpenProject instance or for another
 * OAuth application), when it's renamed or when it's deleted. The tokens are stored on the profile of each user under
 * the name of the connection, so without this a connection pointing to another instance, or created later with the
 * same name, would send the tokens of the previous instance, which rejects them, while the users are shown as
 * connected. Once their token is deleted, the users are invited to connect their OpenProject account again.
 * Changing only the client secret or the access mode of a connection keeps the tokens, which are still valid, and so
 * does moving its page, or deleting one of several pages holding the same connection. Only the changes made by a user
 * with administration right on the wiki of the connection delete the tokens.
 * <p>
 * The tokens of the global users are stored on the main wiki, under the connection name only: a connection of a
 * subwiki and a connection of the main wiki with the same name share them, so the change of one deletes them for
 * both (the users only have to connect again).
 *
 * @version $Id$
 * @since 1.6.0
 */
@Component
@Singleton
@Named(ConnectionTokenCleanupListener.NAME)
public class ConnectionTokenCleanupListener extends AbstractEventListener
{
    /**
     * The name of the listener.
     */
    public static final String NAME =
        "com.xwiki.projectmanagement.openproject.internal.access.ConnectionTokenCleanupListener";

    private static final String CONNECTION_CLASS_NAME = "OpenProject.Code.OpenProjectConnectionClass";

    private static final LocalDocumentReference CONNECTION_CLASS =
        new LocalDocumentReference(List.of("OpenProject", "Code"), "OpenProjectConnectionClass");

    private static final EntityReference ANY_CONNECTION_OBJECT = BaseObjectReference.any(CONNECTION_CLASS_NAME);

    /**
     * The class of the OAuth tokens stored by the OAuth2 client of the OpenID Connect extension, on the user profiles.
     */
    private static final LocalDocumentReference TOKEN_CLASS =
        new LocalDocumentReference(List.of("XWiki", "OAuth2"), "TokenClass");

    private static final String TOKEN_CONFIGURATION_NAME = "clientConfigurationName";

    private static final String CONNECTION_NAME = "connectionName";

    private static final String SERVER_URL = "serverURL";

    private static final String CLIENT_ID = "clientId";

    private static final String NAME_PARAMETER = "name";

    private static final String CONNECTIONS_QUERY = "select doc.fullName from Document doc, doc.object("
        + CONNECTION_CLASS_NAME + ") as connection where connection.connectionName = :" + NAME_PARAMETER;

    private static final String TOKENS_QUERY = "select distinct doc.fullName from Document doc, "
        + "doc.object(XWiki.OAuth2.TokenClass) as token where token.clientConfigurationName = :" + NAME_PARAMETER;

    @Inject
    private Logger logger;

    @Inject
    private QueryManager queryManager;

    @Inject
    @Named("current")
    private DocumentReferenceResolver<String> resolver;

    @Inject
    private AdminAuthorChecker adminAuthorChecker;

    @Inject
    private RemoteObservationManagerContext remoteObservationManagerContext;

    /**
     * Default constructor.
     */
    public ConnectionTokenCleanupListener()
    {
        super(NAME, List.of(new XObjectUpdatedEvent(ANY_CONNECTION_OBJECT),
            new XObjectDeletedEvent(ANY_CONNECTION_OBJECT)));
    }

    @Override
    public void onEvent(Event event, Object source, Object data)
    {
        // In a cluster, the member where the connection was saved deletes the tokens, which are stored in the database.
        if (this.remoteObservationManagerContext.isRemoteState()) {
            return;
        }
        XWikiDocument document = (XWikiDocument) source;
        XWikiContext context = (XWikiContext) data;
        WikiReference wiki = document.getDocumentReference().getWikiReference();
        // Only the administrators of the wiki, who manage its connections, can make its users connect again.
        if (context.getUserReference() == null || !this.adminAuthorChecker.isAdmin(context.getUserReference(), wiki)) {
            return;
        }
        BaseObject previous = getInvalidatedConnection(event, document);
        if (previous == null) {
            return;
        }
        String previousName = previous.getStringValue(CONNECTION_NAME);
        try {
            // A connection page that is moved is deleted once copied, and a connection can be stored on several pages:
            // the tokens are still valid if another connection has the same name, server and OAuth application.
            if (!isStillConfigured(previous, document.getDocumentReference(), context)) {
                deleteTokens(previousName, wiki, context);
            }
        } catch (QueryException e) {
            this.logger.warn("Failed to look for the OpenProject connections named [{}] on the wiki [{}]. Cause: [{}].",
                previousName, wiki.getName(), ExceptionUtils.getRootCauseMessage(e));
        }
    }

    /**
     * @param event the event about the change of a connection object
     * @param document the document holding the connection object, after the change
     * @return the connection object before the change, if the tokens obtained for it can't be used anymore, or
     *     {@code null}
     */
    private BaseObject getInvalidatedConnection(Event event, XWikiDocument document)
    {
        XWikiDocument previousDocument = document.getOriginalDocument();
        EntityReference objectReference = ((XObjectEvent) event).getReference();
        BaseObject previous = previousDocument != null ? previousDocument.getXObject(objectReference) : null;
        if (previous == null || StringUtils.isBlank(previous.getStringValue(CONNECTION_NAME))) {
            return null;
        }
        BaseObject current = event instanceof XObjectDeletedEvent ? null : document.getXObject(objectReference);
        return areTokensStillValid(previous, current) ? null : previous;
    }

    /**
     * @param previous the connection object before the change
     * @param current the connection object after the change, {@code null} if it was deleted
     * @return {@code true} if the tokens obtained for the previous connection can still be used with the current one
     */
    private boolean areTokensStillValid(BaseObject previous, BaseObject current)
    {
        return current != null
            && Objects.equals(previous.getStringValue(CONNECTION_NAME), current.getStringValue(CONNECTION_NAME))
            && Objects.equals(normalizeURL(previous.getStringValue(SERVER_URL)),
                normalizeURL(current.getStringValue(SERVER_URL)))
            && Objects.equals(previous.getStringValue(CLIENT_ID), current.getStringValue(CLIENT_ID));
    }

    /**
     * @return {@code true} if a connection stored on another page than the changed one, saved by an administrator (the
     *     other ones aren't used), has the same name, server and OAuth application as the previous connection
     */
    private boolean isStillConfigured(BaseObject previous, DocumentReference changedPage, XWikiContext context)
        throws QueryException
    {
        WikiReference wiki = changedPage.getWikiReference();
        List<String> pages = this.queryManager.createQuery(CONNECTIONS_QUERY, Query.XWQL)
            .bindValue(NAME_PARAMETER, previous.getStringValue(CONNECTION_NAME)).setWiki(wiki.getName()).execute();
        for (String page : pages) {
            DocumentReference reference = this.resolver.resolve(page, wiki);
            if (!reference.equals(changedPage)) {
                try {
                    XWikiDocument document = context.getWiki().getDocument(reference, context);
                    if (isSavedByAdmin(document)
                        && areTokensStillValid(previous, document.getXObject(CONNECTION_CLASS)))
                    {
                        return true;
                    }
                } catch (XWikiException e) {
                    this.logger.warn("Failed to read the OpenProject connection stored on [{}]. Cause: [{}].",
                        reference, ExceptionUtils.getRootCauseMessage(e));
                }
            }
        }
        return false;
    }

    private boolean isSavedByAdmin(XWikiDocument document)
    {
        return this.adminAuthorChecker.isAdmin(this.adminAuthorChecker.getMetadataAuthor(document),
            document.getDocumentReference().getWikiReference());
    }

    private String normalizeURL(String serverURL)
    {
        // The API client builds the same URLs with or without a trailing slash.
        return StringUtils.stripEnd(StringUtils.defaultString(serverURL), "/");
    }

    private void deleteTokens(String connectionName, WikiReference wiki, XWikiContext context)
    {
        // The tokens are stored on the user profiles: the global users are on the main wiki, the local users on the
        // wiki of the connection.
        Set<String> wikis = new LinkedHashSet<>(List.of(wiki.getName(), context.getMainXWiki()));
        for (String wikiId : wikis) {
            try {
                List<String> pages = this.queryManager.createQuery(TOKENS_QUERY, Query.XWQL)
                    .bindValue(NAME_PARAMETER, connectionName).setWiki(wikiId).execute();
                for (String page : pages) {
                    deleteTokens(connectionName, this.resolver.resolve(page, new WikiReference(wikiId)), context);
                }
            } catch (QueryException e) {
                this.logger.warn("Failed to look for the OAuth tokens of the OpenProject connection [{}] on the wiki "
                    + "[{}]. Cause: [{}].", connectionName, wikiId, ExceptionUtils.getRootCauseMessage(e));
            }
        }
    }

    private void deleteTokens(String connectionName, DocumentReference page, XWikiContext context)
    {
        try {
            XWikiDocument document = context.getWiki().getDocument(page, context).clone();
            for (BaseObject token : document.getXObjects(TOKEN_CLASS)) {
                // The removed objects leave a null entry in the list.
                if (token != null && connectionName.equals(token.getStringValue(TOKEN_CONFIGURATION_NAME))) {
                    document.removeXObject(token);
                }
            }
            // Like the OAuth2 client when it deletes a token: the user profile doesn't get a new version.
            document.setContentDirty(false);
            document.setMetaDataDirty(false);
            context.getWiki().saveDocument(document, String.format("Removed the OAuth2 token of the OpenProject "
                + "connection [%s], which changed or was deleted.", connectionName), context);
        } catch (XWikiException e) {
            this.logger.warn("Failed to delete the OAuth tokens of the OpenProject connection [{}] stored on [{}]. "
                + "Cause: [{}].", connectionName, page, ExceptionUtils.getRootCauseMessage(e));
        }
    }
}
