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

package com.xwiki.projectmanagement.openproject.internal.rest;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Singleton;
import javax.ws.rs.WebApplicationException;
import javax.ws.rs.core.Response;

import org.apache.commons.lang3.StringUtils;
import org.xwiki.component.annotation.Component;
import org.xwiki.component.manager.ComponentLookupException;
import org.xwiki.model.document.DocumentAuthors;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.LinkBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.block.match.ClassBlockMatcher;
import org.xwiki.rendering.parser.ContentParser;
import org.xwiki.rendering.parser.MissingParserException;
import org.xwiki.rendering.parser.ParseException;
import org.xwiki.rendering.syntax.Syntax;
import org.xwiki.rest.XWikiResource;
import org.xwiki.rest.XWikiRestException;
import org.xwiki.security.authorization.ContextualAuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.user.UserReference;
import org.xwiki.user.UserReferenceResolver;

import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xpn.xwiki.doc.XWikiDocument;
import com.xpn.xwiki.doc.XWikiLock;
import com.xwiki.commons.document.MacroUtils;
import com.xwiki.projectmanagement.openproject.internal.DocumentModificationLock;
import com.xwiki.projectmanagement.openproject.internal.OpenProjectClient;
import com.xwiki.projectmanagement.openproject.model.MacroInsertion;
import com.xwiki.projectmanagement.openproject.rest.OpenProjectMacroInsertResource;

/**
 * Default implementation of {@link OpenProjectMacroInsertResource}. Splits the document in lines, renders each as
 * plain text, looks for matching words, calculates some scores for each match, replaces the selected text of the best
 * line with the macro.
 *
 * @version $Id$
 * @since 1.2.0
 */
@Component
@Named("com.xwiki.projectmanagement.openproject.internal.rest.DefaultOpenProjectMacroInsertResource")
@Singleton
public class DefaultOpenProjectMacroInsertResource extends XWikiResource implements OpenProjectMacroInsertResource
{
    class SelectionSearch
    {
        private List<FoundLine> foundLines;

        private List<String> splitText;

        SelectionSearch(List<FoundLine> foundLines, List<String> splitText)
        {
            this.foundLines = foundLines;
            this.splitText = splitText;
        }

        public List<FoundLine> getFoundLines()
        {
            return foundLines;
        }

        public void setFoundLines(
            List<FoundLine> foundLines)
        {
            this.foundLines = foundLines;
        }

        public List<String> getSplitText()
        {
            return splitText;
        }

        public void setSplitText(List<String> splitText)
        {
            this.splitText = splitText;
        }
    }

    class Candidate
    {
        private final FoundLine foundLine;

        private final int score;

        Candidate(FoundLine foundLine, int score)
        {
            this.foundLine = foundLine;
            this.score = score;
        }

        public int getScore()
        {
            return score;
        }

        public FoundLine getFoundLine()
        {
            return foundLine;
        }
    }

    class FoundLine
    {
        private String plainText;

        private int position;

        private int lineIndex;

        private int fullTextOffset;

        /**
         * The number of occurrences of the selected text before this one in the line.
         */
        private int occurrence;

        FoundLine(String plainText, int position, int lineIndex, int fullTextOffset)
        {

            this.plainText = plainText;
            this.position = position;
            this.lineIndex = lineIndex;
            this.fullTextOffset = fullTextOffset;
        }

        FoundLine(String plainText, int position, int lineIndex, int fullTextOffset, int occurrence)
        {
            this(plainText, position, lineIndex, fullTextOffset);
            this.occurrence = occurrence;
        }

        public String getPlainText()
        {
            return plainText;
        }

        public void setPlainText(String plainText)
        {
            this.plainText = plainText;
        }

        public int getPosition()
        {
            return position;
        }

        public void setPosition(int position)
        {
            this.position = position;
        }

        public int getLineIndex()
        {
            return lineIndex;
        }

        public void setLineIndex(int lineIndex)
        {
            this.lineIndex = lineIndex;
        }

        public int getFullTextOffset()
        {
            return fullTextOffset;
        }

        public void setFullTextOffset(int fullTextOffset)
        {
            this.fullTextOffset = fullTextOffset;
        }
    }

    private static final String LINE_BREAK = "\n";

    /**
     * The macro inserted in the pages.
     */
    private static final String INSERTED_MACRO_ID = "openproject";

    /**
     * The macro parameter names are written as is in the page content.
     */
    private static final Pattern MACRO_PARAMETER_NAME = Pattern.compile("[a-zA-Z0-9_]+");

    @Inject
    private ContentParser contentParser;

    @Inject
    private MacroUtils macroUtils;

    @Inject
    private ContextualAuthorizationManager authorizationManager;

    @Inject
    @Named("document")
    private UserReferenceResolver<DocumentReference> userReferenceResolver;

    @Inject
    private DocumentModificationLock documentModificationLock;

    @Override
    public Response insetIntoPage(String wikiName, String spaces, String pageName, MacroInsertion macroInsertion)
    {
        XWikiContext context = getXWikiContext();
        try {
            DocumentReference documentReference = new DocumentReference(wikiName, parseSpaceSegments(spaces), pageName);
            if (!authorizationManager.hasAccess(Right.EDIT, documentReference)) {
                return Response.status(Response.Status.UNAUTHORIZED).build();
            }
            this.documentModificationLock.lock(documentReference);
            try {
                // Load the document only once the lock is held, so that the content saved by a concurrent
                // modification of the page is not overwritten.
                XWikiDocument document = this.documentModificationLock.loadLatestDocument(documentReference);

                maybeEarlyExit(document, macroInsertion);

                // Return is doc syntax is not xwiki syntax.
                String docContent = document.getContent();
                SelectionSearch selectionSearch = findSelectionLine(macroInsertion, docContent);
                if (selectionSearch.foundLines.isEmpty()) {
                    return Response.status(Response.Status.NOT_FOUND).build();
                }
                // Parse the with xwiki syntax the line.
                // Replace the line.
                String newContent = insertAndGetContent(selectionSearch, macroInsertion);
                if (!document.getContent().equals(newContent)) {
                    document.setContent(newContent);
                    setAuthors(document, context);
                    context.getWiki().saveDocument(document, "Inserted OpenProject mention.", true, context);
                }
            } finally {
                this.documentModificationLock.unlock(documentReference);
            }
        } catch (XWikiRestException | XWikiException | MissingParserException | ParseException
                 | ComponentLookupException e) {
            throw new RuntimeException(e);
        }
        return Response.ok().build();
    }

    private void setAuthors(XWikiDocument document, XWikiContext context)
    {
        UserReference currentUser = this.userReferenceResolver.resolve(context.getUserReference());
        DocumentAuthors authors = document.getAuthors();
        authors.setContentAuthor(currentUser);
        authors.setEffectiveMetadataAuthor(currentUser);
        authors.setOriginalMetadataAuthor(currentUser);
    }

    private SelectionSearch findSelectionLine(MacroInsertion selection, String docContent)
    {
        List<FoundLine> foundLines = new ArrayList<>();
        List<String> searchLines = List.of(docContent.split("\\n"));

        // Try to find with REGEX line that contains the selection.

        int currentTextOffset = 0;
        for (int i = 0; i < searchLines.size(); i++) {
            String line = searchLines.get(i);
            String plainTextLine = maybeGetPlainLine(line);
            // Each occurrence of the selected text is a candidate: the user may have selected any of them.
            int occurrence = 0;
            int position = plainTextLine.indexOf(selection.getSelectedText());
            while (position >= 0) {
                foundLines.add(new FoundLine(plainTextLine, position, i, currentTextOffset + position, occurrence));
                occurrence++;
                position = plainTextLine.indexOf(selection.getSelectedText(), position + 1);
            }
            currentTextOffset += plainTextLine.length();
        }
        return new SelectionSearch(foundLines, searchLines);
    }

    private String insertAndGetContent(SelectionSearch selectionSearch, MacroInsertion macroInsertion)
        throws ParseException, MissingParserException, ComponentLookupException
    {
        // Compute the best line.
        FoundLine bestLine =
            calculateScores(selectionSearch, macroInsertion)
                .stream()
                .max(Comparator.comparingInt(Candidate::getScore))
                .orElseThrow().foundLine;

        String newLine = getNewLine(selectionSearch, macroInsertion, bestLine);
        // Reconstruct the document content.
        return getNewContent(selectionSearch, bestLine, newLine);
    }

    private String getNewLine(SelectionSearch selectionSearch, MacroInsertion macroInsertion, FoundLine bestLine)
        throws ParseException, MissingParserException, ComponentLookupException
    {
        XDOM xdom = contentParser.parse(selectionSearch.splitText.get(bestLine.lineIndex), Syntax.XWIKI_2_1);
        Block opBLock = new MacroBlock(macroInsertion.getMacroId(), macroInsertion.getMacroParameters(),
            macroInsertion.getMacroContent(), true);
        // The macro displays the work package created from the selected text, including its subject: put it in place
        // of the text, so that the text isn't displayed twice.
        if (SelectionReplacer.replace(xdom, macroInsertion.getSelectedText(), bestLine.occurrence,
            opBLock)) {
            return macroUtils.renderMacroContent(xdom.getChildren(), Syntax.XWIKI_2_1);
        }
        // Otherwise, e.g. when the selection is a part of the label of a link, insert the macro at the beginning of
        // the line.
        Block workBlock = xdom.getFirstBlock(new ClassBlockMatcher(WordBlock.class), Block.Axes.DESCENDANT_OR_SELF);
        List<Block> listToPrepend = xdom.getChildren();
        if (workBlock != null && workBlock.getParent() != null) {
            // Not inside the label of a link, which would make the macro a part of the link.
            Block linkOrWord = workBlock;
            for (Block parent = workBlock.getParent(); parent != null; parent = parent.getParent()) {
                if (parent instanceof LinkBlock) {
                    linkOrWord = parent;
                }
            }
            listToPrepend = linkOrWord.getParent().getChildren();
        }
        listToPrepend.add(0, opBLock);
        // Render the block in xwiki syntax again.
        String newLine = macroUtils.renderMacroContent(xdom.getChildren(), Syntax.XWIKI_2_1);
        return newLine;
    }

    private static String getNewContent(SelectionSearch selectionSearch, FoundLine bestLine, String newLine)
    {
        StringBuilder newContent = new StringBuilder();
        if (bestLine.lineIndex == 0) {
            newContent.append(newLine);
            newContent.append(LINE_BREAK);
            newContent.append(
                String.join(LINE_BREAK, selectionSearch.splitText.subList(1, selectionSearch.splitText.size())));
        } else if (bestLine.lineIndex == selectionSearch.splitText.size() - 1) {
            newContent.append(
                String.join(LINE_BREAK, selectionSearch.splitText.subList(0, selectionSearch.splitText.size() - 1)));
            newContent.append(LINE_BREAK);
            newContent.append(newLine);
        } else {
            newContent.append(
                String.join(LINE_BREAK, selectionSearch.splitText.subList(0, bestLine.lineIndex)));
            newContent.append(LINE_BREAK);
            newContent.append(newLine);
            newContent.append(LINE_BREAK);
            newContent.append(String.join(LINE_BREAK,
                selectionSearch.splitText.subList(bestLine.lineIndex + 1, selectionSearch.splitText.size())));
        }
        return newContent.toString();
    }

    private void maybeEarlyExit(XWikiDocument document, MacroInsertion macroInsertion) throws XWikiException
    {
        if (!Syntax.XWIKI_2_1.equals(document.getSyntax())) {
            throw new WebApplicationException(
                Response.status(Response.Status.BAD_REQUEST).entity("Document syntax is not xwiki/2.1.").build());
        }

        XWikiLock lock = document.getLock(getXWikiContext());
        if (!macroInsertion.isForce() && lock != null && !getXWikiContext().getUser().equals(lock.getUserName())) {
            throw new WebApplicationException(Response.status(423).build());
        }

        if (document.isNew()) {
            throw new WebApplicationException(Response.status(Response.Status.NOT_FOUND).build());
        }

        if (StringUtils.isEmpty(macroInsertion.getMacroId())) {
            throw new WebApplicationException(Response.status(Response.Status.BAD_REQUEST).build());
        }

        if (!INSERTED_MACRO_ID.equals(macroInsertion.getMacroId())) {
            throw new WebApplicationException(Response.status(Response.Status.BAD_REQUEST)
                .entity(String.format("Only the [%s] macro can be inserted.", INSERTED_MACRO_ID)).build());
        }

        checkMacroCall(macroInsertion);
    }

    private void checkMacroCall(MacroInsertion macroInsertion)
    {
        if (macroInsertion.getMacroParameters() != null && macroInsertion.getMacroParameters().keySet().stream()
            .anyMatch(name -> name == null || !MACRO_PARAMETER_NAME.matcher(name).matches()))
        {
            throw new WebApplicationException(
                Response.status(Response.Status.BAD_REQUEST).entity("Invalid macro parameter name.").build());
        }
        // The macro content is written as is in a line of the page content: only the work packages listed by the
        // inserted macro are accepted, so that the content can't end the line, the macro (e.g. with a closing tag, or
        // a tilde escaping it) or start another macro.
        String content = macroInsertion.getMacroContent();
        if (content != null && !OpenProjectClient.isWorkPackageList(content)) {
            throw new WebApplicationException(
                Response.status(Response.Status.BAD_REQUEST).entity("Invalid macro content.").build());
        }
    }

    private List<Candidate> calculateScores(SelectionSearch selectionSearch, MacroInsertion macroInsertion)
    {
        List<Candidate> candidates = new ArrayList<>();
        for (FoundLine foundLine : selectionSearch.foundLines) {
            int score = 0;

            // Compare the candidate with the occurrence of the same rank in the line displayed to the user.
            int htmlPos = indexOf(macroInsertion.getFullLine(), macroInsertion.getSelectedText(),
                foundLine.occurrence);

            // left
            int i = 1;
            while (htmlPos - i >= 0 && foundLine.position - i >= 0) {

                if (macroInsertion.getFullLine().charAt(htmlPos - i)
                    != foundLine.plainText.charAt(foundLine.position - i))
                {
                    break;
                }

                score++;
                i++;
            }

            // right
            i = 0;
            int selectionLength = macroInsertion.getSelectedText().length();
            while (htmlPos + selectionLength + i < macroInsertion.getFullLine().length()
                && foundLine.position + selectionLength + i < foundLine.plainText.length()) {

                if (macroInsertion.getFullLine().charAt(htmlPos + selectionLength + i)
                    != foundLine.plainText.charAt(foundLine.position + selectionLength + i))
                {
                    break;
                }

                score++;
                i++;
            }

            // Distance from original offset
            score -= Math.abs(foundLine.fullTextOffset - macroInsertion.getOffset()) / 10;

            candidates.add(new Candidate(foundLine, score));
        }
        return candidates;
    }

    /**
     * @return the position of the given occurrence of the text, else of its first occurrence
     */
    private static int indexOf(String line, String text, int occurrence)
    {
        int position = line.indexOf(text);
        for (int i = 0; i < occurrence && position >= 0; i++) {
            position = line.indexOf(text, position + 1);
        }
        return position >= 0 ? position : line.indexOf(text);
    }

    private String maybeGetPlainLine(String line)
    {
        try {
            XDOM xdom = contentParser.parse(line, Syntax.XWIKI_2_1);
            return macroUtils.renderMacroContent(xdom.getChildren(), Syntax.PLAIN_1_0);
        } catch (Exception e) {
            return line;
        }
    }
}
