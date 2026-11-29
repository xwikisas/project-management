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
package com.xwiki.projectmanagement.openproject.internal;

import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;
import org.xwiki.test.annotation.ComponentList;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.store.XWikiStoreInterface;
import com.xpn.xwiki.test.MockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.InjectMockitoOldcore;
import com.xpn.xwiki.test.junit5.mockito.OldcoreTest;
import com.xpn.xwiki.test.reference.ReferenceComponentList;
import com.xwiki.urlshortener.URLShortenerManager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link OpenProjectURLShortenerManager}.
 *
 * @version $Id$
 */
@OldcoreTest
@ReferenceComponentList
@ComponentList(DocumentModificationLock.class)
class OpenProjectURLShortenerManagerTest
{
    private static final DocumentReference PAGE = new DocumentReference("xwiki", "Space", "Page");

    private static final LocalDocumentReference URL_SHORTENER_CLASS =
        new LocalDocumentReference(Arrays.asList("URLShortener", "Code"), "URLShortenerClass");

    private static final String PAGE_ID = "pageID";

    private static final long TIMEOUT_SECONDS = 10;

    @InjectMockitoOldcore
    private MockitoOldcore oldcore;

    @InjectMockComponents
    private OpenProjectURLShortenerManager manager;

    /**
     * The manager of the URL Shortener application.
     */
    @MockComponent
    private URLShortenerManager defaultManager;

    private final ExecutorService executor = Executors.newFixedThreadPool(2);

    @BeforeEach
    void setUp() throws Exception
    {
        // The database store returns a new instance of the document, not the one held by the document cache.
        doAnswer(invocation -> {
            XWikiDocument document = invocation.getArgument(0);
            XWikiDocument savedDocument = this.oldcore.getDocuments().get(document.getDocumentReferenceWithLocale());
            return savedDocument != null ? savedDocument.clone() : document;
        }).when(this.oldcore.getMockStore()).loadXWikiDoc(any(XWikiDocument.class), any(XWikiContext.class));
    }

    @AfterEach
    void tearDown()
    {
        this.executor.shutdownNow();
    }

    private void savePage() throws Exception
    {
        this.oldcore.getSpyXWiki().saveDocument(new XWikiDocument(PAGE), this.oldcore.getXWikiContext());
    }

    /**
     * Adds an id to the page, like the URL Shortener application, which adds a new one each time it doesn't see one
     * in the page.
     */
    private String addId(String id) throws Exception
    {
        XWikiContext context = this.oldcore.getXWikiContext();
        XWikiDocument page = this.oldcore.getSpyXWiki().getDocument(PAGE, context).clone();
        page.newXObject(URL_SHORTENER_CLASS, context).setStringValue(PAGE_ID, id);
        this.oldcore.getSpyXWiki().saveDocument(page, context);
        return id;
    }

    @Test
    void createShortenedURLForConcurrentRequestsReturnsTheIdOfTheFirstOne() throws Exception
    {
        savePage();
        CountDownLatch firstCallStarted = new CountDownLatch(1);
        CountDownLatch secondCallStarted = new CountDownLatch(1);
        CountDownLatch firstCallCanFinish = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        when(this.defaultManager.createShortenedURL(PAGE)).thenAnswer(invocation -> {
            int call = calls.incrementAndGet();
            if (call == 1) {
                firstCallStarted.countDown();
                firstCallCanFinish.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } else {
                secondCallStarted.countDown();
            }
            return addId("id" + call);
        });

        Future<String> first = this.executor.submit(() -> this.manager.createShortenedURL(PAGE));
        assertTrue(firstCallStarted.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        Future<String> second = this.executor.submit(() -> this.manager.createShortenedURL(PAGE));
        // The second request waits until the first one has saved the id of the page.
        assertFalse(secondCallStarted.await(500, TimeUnit.MILLISECONDS));
        firstCallCanFinish.countDown();

        assertEquals("id1", first.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        assertEquals("id1", second.get(TIMEOUT_SECONDS, TimeUnit.SECONDS));
        XWikiDocument page = this.oldcore.getSpyXWiki().getDocument(PAGE, this.oldcore.getXWikiContext());
        assertEquals(List.of("id1"), page.getXObjects(URL_SHORTENER_CLASS).stream()
            .map(object -> object.getStringValue(PAGE_ID)).collect(Collectors.toList()));
    }

    @Test
    void createShortenedURLReturnsTheIdOfTheLatestSavedVersion() throws Exception
    {
        savePage();
        // The document cache still holds a version saved before the id was added.
        XWikiDocument latestVersion = new XWikiDocument(PAGE);
        latestVersion.newXObject(URL_SHORTENER_CLASS, this.oldcore.getXWikiContext()).setStringValue(PAGE_ID, "saved");
        XWikiStoreInterface databaseStore = mock(XWikiStoreInterface.class);
        when(databaseStore.loadXWikiDoc(any(XWikiDocument.class), any(XWikiContext.class))).thenReturn(latestVersion);
        doReturn(databaseStore).when(this.oldcore.getSpyXWiki()).getNotCacheStore();

        assertEquals("saved", this.manager.createShortenedURL(PAGE));
        verify(this.defaultManager, never()).createShortenedURL(any());
    }

    @Test
    void createShortenedURLReturnsTheIdOfTheCachedDocumentWithoutWaitingForTheLock() throws Exception
    {
        savePage();
        addId("cached");
        clearInvocations(this.oldcore.getSpyXWiki());
        // Another request modifies the page meanwhile.
        DocumentModificationLock lock = this.oldcore.getMocker().getInstance(DocumentModificationLock.class);
        CountDownLatch locked = new CountDownLatch(1);
        CountDownLatch canUnlock = new CountDownLatch(1);
        this.executor.submit(() -> {
            lock.lock(PAGE);
            try {
                locked.countDown();
                canUnlock.await(TIMEOUT_SECONDS, TimeUnit.SECONDS);
            } finally {
                lock.unlock(PAGE);
            }
            return null;
        });
        assertTrue(locked.await(TIMEOUT_SECONDS, TimeUnit.SECONDS));

        try {
            Future<String> id = this.executor.submit(() -> this.manager.createShortenedURL(PAGE));
            assertEquals("cached", id.get(500, TimeUnit.MILLISECONDS));
        } finally {
            canUnlock.countDown();
        }
        // The latest version of the page isn't loaded from the database.
        verify(this.oldcore.getSpyXWiki(), never()).getNotCacheStore();
        verify(this.defaultManager, never()).createShortenedURL(any());
    }
}
