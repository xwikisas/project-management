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
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.FormatBlock;
import org.xwiki.rendering.block.LinkBlock;
import org.xwiki.rendering.block.MacroBlock;
import org.xwiki.rendering.block.ParagraphBlock;
import org.xwiki.rendering.block.SpaceBlock;
import org.xwiki.rendering.block.SpecialSymbolBlock;
import org.xwiki.rendering.block.TableBlock;
import org.xwiki.rendering.block.TableCellBlock;
import org.xwiki.rendering.block.TableRowBlock;
import org.xwiki.rendering.block.WordBlock;
import org.xwiki.rendering.block.XDOM;
import org.xwiki.rendering.listener.Format;
import org.xwiki.rendering.listener.reference.ResourceReference;
import org.xwiki.rendering.listener.reference.ResourceType;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link SelectionReplacer}.
 *
 * @version $Id$
 */
class SelectionReplacerTest
{
    private static final MacroBlock MACRO = new MacroBlock("openproject", Map.of("source", "list"), "1", true);

    @Test
    void replaceTableCell()
    {
        XDOM line = row(cell(words("Reporting overhaul")), cell(words("Alice")));

        assertTrue(SelectionReplacer.replace(line, "Reporting overhaul", 0, MACRO.clone()));

        assertEquals(row(cell(List.of(MACRO.clone())), cell(words("Alice"))), line);
    }

    @Test
    void replaceWordsOfAParagraph()
    {
        XDOM line = paragraph(words("We must fix the login bug, soon"));

        assertTrue(SelectionReplacer.replace(line, "fix the login bug", 0, MACRO.clone()));

        List<Block> expected = words("We must ");
        expected.add(MACRO.clone());
        expected.addAll(words(", soon"));
        assertEquals(paragraph(expected), line);
    }

    @Test
    void replaceSelectionAcrossFormattingAndInsideWords()
    {
        List<Block> blocks = words("Fix the ");
        blocks.add(new FormatBlock(words("login"), Format.BOLD));
        blocks.addAll(words(" bug"));
        XDOM line = paragraph(blocks);

        // The selection starts and ends inside words, and holds the whole bold text.
        assertTrue(SelectionReplacer.replace(line, "x the login b", 0, MACRO.clone()));

        assertEquals(paragraph(List.of(new WordBlock("Fi"), MACRO.clone(), new WordBlock("ug"))), line);
    }

    @Test
    void replaceKeepsTheRestOfAFormatting()
    {
        List<Block> blocks = new ArrayList<>();
        blocks.add(new FormatBlock(words("Fix it now"), Format.BOLD));
        XDOM line = paragraph(blocks);

        assertTrue(SelectionReplacer.replace(line, "Fix it", 0, MACRO.clone()));

        List<Block> bold = new ArrayList<>();
        bold.add(MACRO.clone());
        bold.addAll(words(" now"));
        assertEquals(paragraph(List.of(new FormatBlock(bold, Format.BOLD))), line);
    }

    @Test
    void replaceGivenOccurrence()
    {
        XDOM line = paragraph(words("bug and bug"));

        assertTrue(SelectionReplacer.replace(line, "bug", 1, MACRO.clone()));

        List<Block> expected = words("bug and ");
        expected.add(MACRO.clone());
        assertEquals(paragraph(expected), line);
    }

    @Test
    void replaceMissingOccurrence()
    {
        XDOM line = paragraph(words("bug and bug"));
        XDOM original = line.clone();

        assertFalse(SelectionReplacer.replace(line, "bug", 2, MACRO.clone()));

        assertEquals(original, line);
    }

    @Test
    void replaceDoesNotSpanCells()
    {
        XDOM line = row(cell(words("cellA")), cell(words("cellB")));
        XDOM original = line.clone();

        // The text of the two cells isn't a text that the user can select in one cell.
        assertFalse(SelectionReplacer.replace(line, "AcellB", 0, MACRO.clone()));

        assertEquals(original, line);
    }

    @Test
    void replaceDoesNotChangeALink()
    {
        List<Block> blocks = words("See ");
        blocks.add(new LinkBlock(words("the login bug"), new ResourceReference("Page", ResourceType.DOCUMENT), false));
        XDOM line = paragraph(blocks);
        XDOM original = line.clone();

        assertFalse(SelectionReplacer.replace(line, "login", 0, MACRO.clone()));

        assertEquals(original, line);
    }

    @Test
    void replaceTextThatIsNotInTheLine()
    {
        XDOM line = paragraph(words("Hello world"));
        XDOM original = line.clone();

        assertFalse(SelectionReplacer.replace(line, "moon", 0, MACRO.clone()));
        assertFalse(SelectionReplacer.replace(line, "", 0, MACRO.clone()));
        assertFalse(SelectionReplacer.replace(line, null, 0, MACRO.clone()));

        assertEquals(original, line);
    }

    /**
     * @return the blocks of the given text, as the XWiki syntax parser creates them: a word block per sequence of
     *     letters and digits, a space block per space and a special symbol block per punctuation character
     */
    private static List<Block> words(String text)
    {
        List<Block> blocks = new ArrayList<>();
        StringBuilder word = new StringBuilder();
        for (char character : text.toCharArray()) {
            if (Character.isLetterOrDigit(character)) {
                word.append(character);
                continue;
            }
            if (word.length() > 0) {
                blocks.add(new WordBlock(word.toString()));
                word.setLength(0);
            }
            blocks.add(character == ' ' ? new SpaceBlock() : new SpecialSymbolBlock(character));
        }
        if (word.length() > 0) {
            blocks.add(new WordBlock(word.toString()));
        }
        return blocks;
    }

    private static XDOM paragraph(List<Block> blocks)
    {
        return new XDOM(List.of(new ParagraphBlock(blocks)));
    }

    private static TableCellBlock cell(List<Block> blocks)
    {
        return new TableCellBlock(blocks);
    }

    private static XDOM row(Block... cells)
    {
        return new XDOM(List.of(new TableBlock(List.of(new TableRowBlock(List.of(cells))))));
    }
}
