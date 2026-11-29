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

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;

import org.xwiki.component.annotation.Component;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.LocalDocumentReference;

import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.objects.BaseObject;
import com.xwiki.urlshortener.URLShortenerException;
import com.xwiki.urlshortener.URLShortenerManager;

/**
 * The {@link URLShortenerManager} used by the REST resources to attach unique ids to the pages and find the pages from
 * their ids. It relies on the default one, from the URL Shortener application, but creates the ids while holding the
 * {@link DocumentModificationLock} of the page, from its latest saved version: two concurrent requests for a page
 * without id would otherwise both add an id to it, the second save replacing the id returned by the first one, which
 * then identifies no page.
 *
 * @version $Id$
 * @since 1.5.1
 */
@Component
@Named(OpenProjectURLShortenerManager.HINT)
@Singleton
public class OpenProjectURLShortenerManager implements URLShortenerManager
{
    /**
     * The hint of this component.
     */
    public static final String HINT = "openproject";

    private static final LocalDocumentReference URL_SHORTENER_CLASS =
        new LocalDocumentReference(Arrays.asList("URLShortener", "Code"), "URLShortenerClass");

    private static final String PAGE_ID = "pageID";

    @Inject
    private URLShortenerManager urlShortenerManager;

    @Inject
    private DocumentModificationLock documentModificationLock;

    @Override
    public String createShortenedURL(DocumentReference documentReference) throws URLShortenerException
    {
        this.documentModificationLock.lock(documentReference);
        try {
            // The document cache can still hold a version saved before the id was added by another request.
            BaseObject idObject =
                this.documentModificationLock.loadLatestDocument(documentReference).getXObject(URL_SHORTENER_CLASS);
            if (idObject != null) {
                return idObject.getStringValue(PAGE_ID);
            }
            return this.urlShortenerManager.createShortenedURL(documentReference);
        } catch (XWikiException e) {
            throw new URLShortenerException(String.format("Failed to load the document [%s].", documentReference),
                e);
        } finally {
            this.documentModificationLock.unlock(documentReference);
        }
    }

    @Override
    public String regenerateShortenedURL(DocumentReference documentReference, String oldPageID)
        throws URLShortenerException
    {
        return this.urlShortenerManager.regenerateShortenedURL(documentReference, oldPageID);
    }

    @Override
    public DocumentReference getDocumentReference(String wiki, String id) throws URLShortenerException
    {
        return this.urlShortenerManager.getDocumentReference(wiki, id);
    }
}
