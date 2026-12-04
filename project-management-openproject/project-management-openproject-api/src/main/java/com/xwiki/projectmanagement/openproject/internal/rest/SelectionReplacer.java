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

import org.xwiki.rendering.block.Block;
import org.xwiki.rendering.block.FormatBlock;
import org.xwiki.rendering.block.LinkBlock;
import org.xwiki.rendering.block.MetaDataBlock;
import org.xwiki.rendering.block.SpaceBlock;
import org.xwiki.rendering.block.SpecialSymbolBlock;
import org.xwiki.rendering.block.WordBlock;

/**
 * Replaces the text selected by the user in a line of a page with a block, e.g. the macro displaying the work package
 * created from this text, so that the text isn't displayed twice.
 *
 * @version $Id$
 * @since 1.6.0
 */
final class SelectionReplacer
{
    /**
     * Stands for what separates two pieces of text that a selection can't span in the line, e.g. two cells of a table,
     * a line break or an image.
     */
    private static final String SEPARATOR = "\n";

    /**
     * A block of text of the line, with its position in the text of the line.
     */
    private static final class TextBlock
    {
        private Block block;

        private String text;

        private int start;

        TextBlock(Block block, String text, int start)
        {
            this.block = block;
            this.text = text;
            this.start = start;
        }

        int end()
        {
            return this.start + this.text.length();
        }
    }

    private SelectionReplacer()
    {
    }

    /**
     * Replaces an occurrence of the selected text in the given line with the given block. The selected text can span
     * several words and formattings (e.g. bold), and start or end inside a word.
     *
     * @param line the parsed line
     * @param selectedText the text selected by the user, as displayed (plain text)
     * @param occurrence the number of occurrences of the selected text in the line before the one to replace
     * @param replacement the block to put in place of the selected text
     * @return {@code true} if the text was replaced, {@code false} if the line doesn't hold it or it can't be
     *     replaced without breaking the line (e.g. a part of the label of a link)
     */
    static boolean replace(Block line, String selectedText, int occurrence, Block replacement)
    {
        if (selectedText == null || selectedText.isEmpty()) {
            return false;
        }
        List<TextBlock> textBlocks = getTextBlocks(line);
        StringBuilder text = new StringBuilder();
        textBlocks.forEach(textBlock -> text.append(textBlock.text));
        int start = indexOf(text, selectedText, occurrence);
        if (start < 0) {
            return false;
        }
        int end = start + selectedText.length();
        List<TextBlock> selection = new ArrayList<>();
        for (TextBlock textBlock : textBlocks) {
            if (textBlock.start < end && textBlock.end() > start) {
                selection.add(textBlock);
            }
        }
        if (selection.stream().anyMatch(textBlock -> textBlock.block == null || isInLink(textBlock.block))) {
            return false;
        }
        replace(selection, start, end, replacement);
        return true;
    }

    private static int indexOf(CharSequence text, String selectedText, int occurrence)
    {
        String textString = text.toString();
        int start = textString.indexOf(selectedText);
        for (int i = 0; i < occurrence && start >= 0; i++) {
            start = textString.indexOf(selectedText, start + 1);
        }
        return start;
    }

    private static void replace(List<TextBlock> selection, int start, int end, Block replacement)
    {
        // Keep the text of the first and the last words that is outside the selection.
        TextBlock first = selection.get(0);
        if (first.start < start) {
            splitWord(first, start - first.start, true);
        }
        TextBlock last = selection.get(selection.size() - 1);
        if (last.end() > end) {
            splitWord(last, end - last.start, false);
        }

        first.block.getParent().insertChildBefore(replacement, first.block);
        for (TextBlock textBlock : selection) {
            Block parent = textBlock.block.getParent();
            parent.removeBlock(textBlock.block);
            removeIfEmptyFormat(parent);
        }
    }

    private static List<TextBlock> getTextBlocks(Block line)
    {
        List<TextBlock> textBlocks = new ArrayList<>();
        addTextBlocks(line, textBlocks);
        return textBlocks;
    }

    /**
     * Adds the text of the given block, and a separator (a text block without block) before each block that isn't
     * text nor an inline formatting.
     */
    private static void addTextBlocks(Block block, List<TextBlock> textBlocks)
    {
        String text = null;
        if (block instanceof WordBlock) {
            text = ((WordBlock) block).getWord();
        } else if (block instanceof SpecialSymbolBlock) {
            text = String.valueOf(((SpecialSymbolBlock) block).getSymbol());
        } else if (block instanceof SpaceBlock) {
            text = " ";
        }
        int position = textBlocks.isEmpty() ? 0 : textBlocks.get(textBlocks.size() - 1).end();
        if (text != null) {
            textBlocks.add(new TextBlock(block, text, position));
            return;
        }
        if (!(block instanceof FormatBlock || block instanceof MetaDataBlock)) {
            textBlocks.add(new TextBlock(null, SEPARATOR, position));
        }
        block.getChildren().forEach(child -> addTextBlocks(child, textBlocks));
    }

    private static boolean isInLink(Block block)
    {
        for (Block parent = block.getParent(); parent != null; parent = parent.getParent()) {
            if (parent instanceof LinkBlock) {
                return true;
            }
        }
        return false;
    }

    /**
     * Removes the formatting (e.g. bold) left without text once the selection is replaced, and the formattings holding
     * only it.
     */
    private static void removeIfEmptyFormat(Block block)
    {
        Block current = block;
        while (current instanceof FormatBlock && current.getChildren().isEmpty() && current.getParent() != null) {
            Block parent = current.getParent();
            parent.removeBlock(current);
            current = parent;
        }
    }

    /**
     * Splits a word in two at the given index, the text block keeping the part that is inside the selection.
     */
    private static void splitWord(TextBlock textBlock, int index, boolean selectionAfter)
    {
        // Only words are longer than one character.
        String word = ((WordBlock) textBlock.block).getWord();
        WordBlock before = new WordBlock(word.substring(0, index));
        WordBlock after = new WordBlock(word.substring(index));
        textBlock.block.getParent().replaceChild(List.of(before, after), textBlock.block);
        if (selectionAfter) {
            textBlock.block = after;
            textBlock.text = after.getWord();
            textBlock.start += index;
        } else {
            textBlock.block = before;
            textBlock.text = before.getWord();
        }
    }
}
