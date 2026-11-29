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
package com.xwiki.projectmanagement.openproject.internal.rest.document;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicBoolean;

import javax.inject.Named;
import javax.ws.rs.WebApplicationException;
import javax.ws.rs.core.Response;
import javax.ws.rs.core.UriInfo;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.component.util.ReflectionUtils;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.observation.ObservationManager;
import org.xwiki.query.Query;
import org.xwiki.rest.internal.ModelFactory;
import org.xwiki.rest.model.jaxb.Page;
import org.xwiki.security.authorization.Right;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;
import org.xwiki.user.CurrentUserReference;
import org.xwiki.user.UserReferenceResolver;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.api.Document;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.internal.store.StoreConfiguration;
import com.xpn.xwiki.objects.BaseObject;
import com.xpn.xwiki.store.XWikiStoreInterface;
import com.xpn.xwiki.test.MockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.InjectMockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.OldcoreTest;
import com.xpn.xwiki.test.reference.ReferenceComponentList;
import com.xwiki.projectmanagement.openproject.internal.DocumentModificationLock;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectURLShortenerManager;
import com.xwiki.urlshortener.URLShortenerManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link DefaultOpenProjectDocumentResource}.
 *
 * @version $Id$
 */
@OldcoreTest
@ReferenceComponentList
@ComponentList(DocumentModificationLock.class)
class DefaultOpenProjectDocumentResourceTest
{
    private static final DocumentReference SPACE_HOME = new DocumentReference("xwiki", "Space", "WebHome");

    private static final DocumentReference TERMINAL_PAGE = new DocumentReference("xwiki", "Space", "Page");

    private static final String TERMINAL_PAGE_REFERENCE = "Space.Page";

    private static final String PAGE_ID = "abc";

    private static final LocalDocumentReference URL_SHORTENER_CLASS =
        new LocalDocumentReference(List.of("URLShortener", "Code"), "URLShortenerClass");

    @InjectMockitoOldcore
    private MockitoOldcore oldcore;

    @InjectMockComponents
    private DefaultOpenProjectDocumentResource resource;

    @MockComponent
    @Named(OpenProjectURLShortenerManager.HINT)
    private URLShortenerManager urlShortenerManager;

    // The conversion between the REST page and the wiki page is not part of the contract of this resource.
    @MockComponent
    private ModelFactory modelFactory;

    // Needed to save the page through its API (missing from MockitoOldcore in XWiki 15.10).
    @MockComponent
    private UserReferenceResolver<CurrentUserReference> currentUserReferenceResolver;

    @MockComponent
    private ObservationManager observationManager;

    // Needed to save an existing page (missing from MockitoOldcore in XWiki 15.10).
    @MockComponent
    private StoreConfiguration storeConfiguration;

    private Query query;

    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    @BeforeEach
    void setUp() throws Exception
    {
        this.query = mock(Query.class);
        when(this.oldcore.getQueryManager().createQuery(anyString(), eq(Query.XWQL))).thenReturn(this.query);
        when(this.query.bindValue(anyString(), any())).thenReturn(this.query);
        when(this.query.setWiki(anyString())).thenReturn(this.query);

        // Injected by JAX-RS in production.
        ReflectionUtils.setFieldValue(this.resource, "uriInfo", mock(UriInfo.class));
        when(this.modelFactory.toRestPage(any(), any(), any(), anyBoolean(), any(), any(), any(), any()))
            .thenAnswer(invocation -> new Page());

        when(this.urlShortenerManager.createShortenedURL(TERMINAL_PAGE)).thenReturn(PAGE_ID);

        // Everything is allowed, except what a test denies.
        when(this.oldcore.getMockRightService().hasAccessLevel(anyString(), anyString(), anyString(), any()))
            .thenReturn(true);
        when(this.oldcore.getMockAuthorizationManager().hasAccess(eq(Right.EDIT), any(), any())).thenReturn(true);
        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(Right.VIEW, TERMINAL_PAGE))
            .thenReturn(true);
    }

    @Test
    void findAncestorsOfTerminalPageWhenSpaceHomeIsMissing() throws Exception
    {
        when(this.query.execute()).thenReturn(List.of());

        assertEquals(List.of(TERMINAL_PAGE), this.resource.findAncestors(TERMINAL_PAGE));
    }

    @Test
    void findAncestorsOfTerminalPage() throws Exception
    {
        when(this.query.execute()).thenReturn(List.of("Space.WebHome"));

        assertEquals(List.of(SPACE_HOME, TERMINAL_PAGE), this.resource.findAncestors(TERMINAL_PAGE));
    }

    @Test
    void findAncestorsOfSpaceHome() throws Exception
    {
        when(this.query.execute()).thenReturn(List.of("Space.WebHome"));

        assertEquals(List.of(SPACE_HOME), this.resource.findAncestors(SPACE_HOME));
    }

    @Test
    void updateDocumentCreatesThePageWithItsId() throws Exception
    {
        Response response = this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, true, new Page());

        assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
        assertEquals(PAGE_ID, ((Page) response.getEntity()).getId());
        assertFalse(getPage().isNew());
    }

    @Test
    void updateDocumentWhenThePageExistsAndCreationIsRequested() throws Exception
    {
        savePage();
        String version = getPage().getVersion();

        WebApplicationException exception = assertThrows(WebApplicationException.class,
            () -> this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, true, new Page()));

        assertEquals(Response.Status.CONFLICT.getStatusCode(), exception.getResponse().getStatus());
        assertEquals(version, getPage().getVersion());
    }

    @Test
    void updateDocumentWhenThePageIsUnchanged() throws Exception
    {
        savePage();
        String version = getPage().getVersion();

        Response response = this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, false, new Page());

        // The page is sent back with its id, even if nothing was saved.
        assertEquals(Response.Status.ACCEPTED.getStatusCode(), response.getStatus());
        assertEquals(PAGE_ID, ((Page) response.getEntity()).getId());
        assertEquals(version, getPage().getVersion());
    }

    @Test
    void updateDocumentWhenThePageIsNotViewable() throws Exception
    {
        // Only the view right checked before attaching the id is missing.
        when(this.oldcore.getMockContextualAuthorizationManager().hasAccess(Right.VIEW, TERMINAL_PAGE))
            .thenReturn(false);

        Response response = this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, true, new Page());

        assertEquals(Response.Status.UNAUTHORIZED.getStatusCode(), response.getStatus());
        assertEquals("Access denied in view mode. Can't attach unique identifier.", response.getEntity());
        // No id is created for a page the user can't view.
        verify(this.urlShortenerManager, never()).createShortenedURL(any());
    }

    @Test
    void updateDocumentWhenThePageIsNotEditable() throws Exception
    {
        when(this.oldcore.getMockRightService().hasAccessLevel(eq("edit"), anyString(), anyString(), any()))
            .thenReturn(false);

        Response response = this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, true, new Page());

        assertEquals(Response.Status.UNAUTHORIZED.getStatusCode(), response.getStatus());
        assertTrue(getPage().isNew());
    }

    @AfterEach
    void tearDown()
    {
        this.executor.shutdownNow();
    }

    @Test
    void updateDocumentHoldsTheLockOfThePageUntilItsIdIsAttached() throws Exception
    {
        AtomicBoolean lockedWhenSaving = new AtomicBoolean();
        doAnswer(invocation -> {
            lockedWhenSaving.set(isPageLocked());
            return invocation.callRealMethod();
        }).when(this.oldcore.getSpyXWiki()).saveDocument(any(XWikiDocument.class), any(), anyBoolean(),
            any(XWikiContext.class));
        AtomicBoolean lockedWhenAttachingId = new AtomicBoolean();
        when(this.urlShortenerManager.createShortenedURL(TERMINAL_PAGE)).thenAnswer(invocation -> {
            lockedWhenAttachingId.set(isPageLocked());
            return PAGE_ID;
        });

        Response response = this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, true, new Page());

        assertEquals(Response.Status.CREATED.getStatusCode(), response.getStatus());
        assertTrue(lockedWhenSaving.get());
        assertTrue(lockedWhenAttachingId.get());
        assertFalse(isPageLocked());
    }

    @Test
    void updateDocumentKeepsTheIdAddedByAConcurrentRequest() throws Exception
    {
        savePage();
        // The document cache still holds a version saved before another request added the id of the page.
        XWikiDocument latestVersion = getPage().clone();
        latestVersion.newXObject(URL_SHORTENER_CLASS, this.oldcore.getXWikiContext()).setStringValue("pageID",
            PAGE_ID);
        XWikiStoreInterface databaseStore = mock(XWikiStoreInterface.class);
        when(databaseStore.loadXWikiDoc(any(XWikiDocument.class), any(XWikiContext.class))).thenReturn(latestVersion);
        doReturn(databaseStore).when(this.oldcore.getSpyXWiki()).getNotCacheStore();
        // The page is modified.
        when(this.modelFactory.toDocument(any(Document.class), any(Page.class))).thenReturn(true);

        Response response = this.resource.updateDocument(TERMINAL_PAGE_REFERENCE, false, false, new Page());

        assertEquals(Response.Status.ACCEPTED.getStatusCode(), response.getStatus());
        BaseObject idObject = getPage().getXObject(URL_SHORTENER_CLASS);
        assertNotNull(idObject);
        assertEquals(PAGE_ID, idObject.getStringValue("pageID"));
    }

    /**
     * @return whether a thread holds the lock of the page, other than the one checking it
     */
    private boolean isPageLocked() throws Exception
    {
        DocumentModificationLock lock = this.oldcore.getMocker().getInstance(DocumentModificationLock.class);
        Future<?> locking = this.executor.submit(() -> {
            lock.lock(TERMINAL_PAGE);
            lock.unlock(TERMINAL_PAGE);
        });
        try {
            locking.get(200, TimeUnit.MILLISECONDS);
            return false;
        } catch (TimeoutException e) {
            // The lock is taken once released.
            return true;
        }
    }

    @Test
    void updateDocumentWithoutReference() throws Exception
    {
        Response response = this.resource.updateDocument("", false, true, new Page());

        assertEquals(Response.Status.BAD_REQUEST.getStatusCode(), response.getStatus());
        assertEquals("Missing `docRef` query parameter pointing to the document that needs creation/updating.",
            response.getEntity());
    }

    private void savePage() throws Exception
    {
        XWikiContext context = this.oldcore.getXWikiContext();
        this.oldcore.getSpyXWiki().saveDocument(new XWikiDocument(TERMINAL_PAGE), context);
    }

    private XWikiDocument getPage() throws Exception
    {
        return this.oldcore.getSpyXWiki().getDocument(TERMINAL_PAGE, this.oldcore.getXWikiContext());
    }
}
