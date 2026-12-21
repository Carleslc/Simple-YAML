package org.simpleyaml.configuration.comments;

import org.simpleyaml.configuration.file.YamlConfigurationOptions;
import org.simpleyaml.utils.StringUtils;
import org.simpleyaml.utils.Validate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.regex.Pattern;

public class YamlCommentParser extends YamlCommentReader {

    protected final BufferedReader reader;

    protected StringBuilder blockComment;
    protected boolean blockCommentStarted = false;
    protected boolean headerParsed = false;

    public YamlCommentParser(final YamlConfigurationOptions options, final Reader reader) {
        super(options);
        Validate.notNull(reader, "Reader is null!");
        this.reader = reader instanceof BufferedReader ? (BufferedReader) reader : new BufferedReader(reader);
    }

    public void parse() throws IOException {
        while (this.nextLine()) {
            this.processLine();
        }

        // Footer
        this.track();

        this.close();
    }

    @Override
    protected String readLine() throws IOException {
        return this.reader.readLine();
    }

    /**
     * Blank lines read in a block scalar, which are content of the block scalar if it continues.
     */
    protected int literalBlankLines = 0;

    @Override
    protected void processLine() throws IOException {
        if (this.isBlank()) {
            if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
                this.literalBlankLines++;
            } else {
                this.appendLine();
            }
            return;
        }
        if (this.literalBlankLines > 0) {
            if (this.quoteNotation != ReadingQuoteStyle.LITERAL && !this.isLiteralKeep) {
                // The block scalar ended: the blank lines below it are not content
                for (int i = 0; i < this.literalBlankLines; i++) {
                    this.appendLine();
                }
            }
            this.literalBlankLines = 0;
        }
        if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
            // The whole line belongs to the scalar, including any # characters.
            return;
        }
        if (this.isEmptyListElement) {
            this.track(); // - # comment
        } else if (this.isComment()) {
            this.appendCommentLine();
        } else {
            this.track();
        }
    }

    protected void appendLine() {
        if (!this.isExplicit()) {
            if (this.blockComment == null) {
                this.blockComment = new StringBuilder();
            }
            this.blockComment.append('\n');
        }
    }

    protected void appendCommentLine() {
        // A comment line less indented does not end the section of the current node if the next content is indented deeper
        this.trackSideCommentBelow(false);
        if (this.isExplicit()) {
            this.explicitNotation.addComment(this.currentLine);
        } else {
            if (this.blockComment == null) {
                this.blockComment = new StringBuilder(this.currentLine);
            } else {
                if (this.blockCommentStarted) {
                    // multiline comment
                    this.blockComment.append('\n');
                }
                this.blockComment.append(this.currentLine);
            }
            this.blockCommentStarted = true;
        }
    }

    @Override
    protected KeyTree.Node track() throws IOException {
        if (this.isPlainContinuation) {
            // The side comment of a multiline plain scalar is in its last line
            this.trackSideComment(this.plainScalarNode);
            return null;
        }
        this.trackSideCommentBelow(true, this.firstInnerColumn());
        // The current node is the innermost list element of a list element line, and the node returned the outermost
        final KeyTree.Node node = super.track();
        if (this.listElementContent != null) {
            this.trackListElementContentComment();
        }
        if (this.lineElements != null) {
            this.trackListElementComments();
        }
        if (this.isExplicit() && node != null && node == this.explicitNotation.getNode()) {
            // The lines of a - ? key have been read until its : line
            this.trackExplicitListElementComments();
        }
        this.trackBlockComment(node);
        // The side comment of a list element line belongs to the innermost list element (- - value # comment)
        this.trackSideComment(this.lineElements != null ? this.currentNode : node);
        return node;
    }

    @Override
    protected void endExplicitBlock() throws IOException {
        this.trackExplicitListElementComments();
        this.trackBlockCommentExplicit(this.currentNode);
        this.trackSideComment(this.currentNode);
    }

    protected String trackBlockComment(final KeyTree.Node node) {
        String blockComment = null;
        if (node != null && this.blockComment != null && (!this.isExplicit() || this.explicitNotation.getNode() == node)) {
            blockComment = this.blockComment.toString();
            if (!this.headerParsed) {
                // Remove header from first key comment
                blockComment = removeHeader(blockComment, this.options());
                this.headerParsed = true;
            }
            this.setRawComment(node, blockComment, CommentType.BLOCK);
            this.blockComment = null;
            this.blockCommentStarted = false;
        }
        return blockComment;
    }

    /**
     * A list element line may have more nodes that share the line with the outermost list element:
     * nested list elements (<code>- - value</code>) and the first key of a list map element (<code>- key: value</code>).
     * <p>The block comment lines above the line are split between these nodes by their indentation,
     * from the outermost to the innermost: the trailing lines indented at least like a node belong to that node.
     * The remaining lines are the comment of the outermost list element.</p>
     */
    protected void trackListElementComments() {
        if (this.blockComment == null) {
            return;
        }
        final List<KeyTree.Node> nodes = new ArrayList<>();
        final List<Integer> columns = new ArrayList<>();
        for (int i = 1; i < this.lineElements.size(); i++) {
            nodes.add(this.lineElements.get(i));
            columns.add(this.lineElementColumns.get(i));
        }
        if (this.firstListMapKey != null) {
            nodes.add(this.firstListMapKey);
            columns.add(this.firstListMapKey.getIndentation());
        }
        if (nodes.isEmpty()) {
            return;
        }
        final String[] comments = splitListElementComment(this.blockComment.toString(), columns);
        for (int i = 0; i < nodes.size(); i++) {
            if (comments[i + 1] != null) {
                this.setRawComment(nodes.get(i), comments[i + 1], CommentType.BLOCK);
            }
        }
        if (comments[0] == null) {
            this.blockComment = null;
            this.blockCommentStarted = false;
        } else {
            this.blockComment = new StringBuilder(comments[0]);
        }
    }

    /**
     * Split the block comment above a list element line with an explicit key (<code>- ? key</code>, also nested <code>- - ? key</code>)
     * between the list elements of the line and the explicit key by their indentation, as {@link #trackListElementComments()}.
     * <p>The comment of the explicit key remains in {@link #blockComment}.</p>
     */
    protected void trackExplicitListElementComments() {
        final List<KeyTree.Node> elements = this.explicitLineElements;
        final List<Integer> columns = this.explicitLineElementColumns;
        if (this.blockComment == null || elements == null || elements.isEmpty() || columns == null || columns.size() != elements.size() + 1) {
            return;
        }
        final String[] comments = splitListElementComment(this.blockComment.toString(), columns.subList(1, columns.size()));
        String outerComment = comments[0];
        if (outerComment != null && !this.headerParsed) {
            outerComment = removeHeader(outerComment, this.options());
            this.headerParsed = true;
        }
        if (outerComment != null) {
            this.setRawComment(elements.get(0), outerComment, CommentType.BLOCK);
        }
        for (int i = 1; i < elements.size(); i++) {
            if (comments[i] != null) {
                this.setRawComment(elements.get(i), comments[i], CommentType.BLOCK);
            }
        }
        this.explicitLineElementColumns = null; // the comments above the line have been split
        final String keyComment = comments[elements.size()];
        this.blockComment = keyComment != null ? new StringBuilder(keyComment) : null;
        this.blockCommentStarted = keyComment != null;
    }

    /**
     * The comments of a list element without content in its line (<code>- # comment</code>) and the comments below it
     * belong to its content: the first key if the content is a map, or the list element otherwise.
     * <p>The comment after the <code>-</code> is the side comment of the list element until its content is read.</p>
     */
    protected void trackListElementContentComment() {
        final KeyTree.Node element = this.listElementContent;
        String comment = null;
        final String sideComment = this.getRawComment(element, CommentType.SIDE);
        if (sideComment != null) {
            // Indent the comment of the - line like the content
            final String[] lines = StringUtils.splitNewLines(sideComment, 2);
            comment = StringUtils.indentation(this.indent) + lines[0].trim();
            if (lines.length > 1) {
                comment += '\n' + lines[1];
            }
            this.setRawComment(element, null, CommentType.SIDE);
        }
        if (this.lineElements != null) {
            // The content is a list: the comments are split with the comments of its first line
            if (comment != null) {
                this.blockComment = this.blockComment == null ? new StringBuilder(comment) : new StringBuilder(comment).append('\n').append(this.blockComment);
                this.blockCommentStarted = true;
            }
            return;
        }
        if (this.blockComment != null) {
            comment = comment == null ? this.blockComment.toString() : comment + '\n' + this.blockComment;
            this.blockComment = null;
            this.blockCommentStarted = false;
        }
        if (comment != null) {
            if (this.firstListMapKey != null) {
                this.setRawComment(this.firstListMapKey, comment, CommentType.BLOCK);
            } else {
                // The content is the value of the list element: its comment is written above the - line
                comment = YamlCommentDumper.indentComment(comment, element.getIndentation() - this.indent);
                final String elementComment = this.getRawComment(element, CommentType.BLOCK);
                this.setRawComment(element, elementComment == null ? comment : elementComment + '\n' + comment, CommentType.BLOCK);
            }
        }
    }

    /**
     * Split the block comment above a list element line between the nodes of the line.
     *
     * @param blockComment the block comment above the list element line
     * @param columns the minimum indentation of the comment lines of each inner node, from the outermost to the innermost
     * @return the comment of the outermost list element followed by the comment of each inner node, null if empty
     */
    protected static String[] splitListElementComment(final String blockComment, final List<Integer> columns) {
        final String[] lines = blockComment.split("\n", -1);
        final String[] comments = new String[columns.size() + 1];
        int end = lines.length;
        for (int c = columns.size() - 1; c >= 0 && end > 0; c--) {
            final int column = columns.get(c);
            int start = end;
            boolean hasComment = false;
            for (int i = end - 1; i >= 0; i--) {
                final String line = lines[i];
                final int lineIndent = leadingSpaces(line);
                if (lineIndent == line.length()) {
                    start = i; // blank lines between the comment lines
                } else if (line.charAt(lineIndent) == '#' && lineIndent >= column) {
                    start = i;
                    hasComment = true;
                } else {
                    break;
                }
            }
            if (hasComment) {
                // Leading blank lines belong to the outer comment
                while (leadingSpaces(lines[start]) == lines[start].length()) {
                    start++;
                }
                comments[c + 1] = String.join("\n", Arrays.copyOfRange(lines, start, end));
                end = start;
            }
        }
        comments[0] = end == 0 ? null : String.join("\n", Arrays.copyOfRange(lines, 0, end));
        return comments;
    }

    protected void trackBlockCommentExplicit(final KeyTree.Node node) {
        String blockComment = this.trackBlockComment(node);
        final String explicitBlockComment = this.explicitNotation.getKeyComment();
        if (explicitBlockComment != null) {
            if (blockComment == null) {
                blockComment = node.getComment();
            }
            if (blockComment == null) {
                blockComment = explicitBlockComment;
            } else {
                blockComment += '\n' + explicitBlockComment;
            }
            this.setRawComment(node, blockComment, CommentType.BLOCK);
        }
    }

    public static String removeHeader(String blockComment, final YamlConfigurationOptions options) {
        final String header = options.headerFormatter().dump(options.header());
        if (header != null && !header.isEmpty()) {
            boolean headerWithBlankLine = header.endsWith("\n\n");
            if (headerWithBlankLine) {
                // header ends with a blank new line, but block comments end one line above, so we add a '\n' to strip the header
                blockComment += '\n';
            }
            blockComment = blockComment.replaceFirst(Pattern.quote(header), "");
            if (blockComment.isEmpty()) {
                blockComment = null; // blockComment was the header
            } else if (headerWithBlankLine) {
                blockComment = blockComment.substring(0, blockComment.length() - 1); // restore extra '\n'
            }
        }
        return blockComment;
    }

    protected void trackSideComment(final KeyTree.Node node) throws IOException {
        if (this.isExplicit()) {
            if (this.currentLine != null && !this.explicitNotation.isFinished()) {
                if (this.trim.startsWith("#")) {
                    return; // reading a multiline key advanced to a comment line between the key and its value, already processed
                }
                this.readValue();

                if (this.isComment() && this.isExplicit()) { // ensure it is still explicit, because reading multiline value it can be finished
                    final String comment = this.currentLine.substring(this.position);
                    if (node == null || node == this.explicitNotation.getNode()) {
                        this.explicitNotation.addComment(comment);
                    } else {
                        this.setSideComment(node, comment);
                    }
                }
            } else if (node != null) {
                this.setSideComment(node, this.explicitNotation.getValueComment());
            }
        } else if (this.currentLine != null && node != null) {
            this.readValue();

            if (this.isComment()) {
                this.setSideComment(node, this.currentLine.substring(this.position));
            }
        }
    }

    protected void setSideComment(final KeyTree.Node node, String sideComment) {
        if (sideComment != null && !sideComment.isEmpty() && !isSpace(sideComment.charAt(0))) {
            sideComment = " " + sideComment;
        }
        this.setRawComment(node, sideComment, CommentType.SIDE);
    }

    protected void trackSideCommentBelow() {
        this.trackSideCommentBelow(true);
    }

    /**
     * If the indentation changed, the block comment read since the last key is added as a side comment below the last key.
     *
     * @param clear if the nodes of the section without comments can be removed (the next content line ends the section)
     */
    protected void trackSideCommentBelow(final boolean clear) {
        this.trackSideCommentBelow(clear, Integer.MAX_VALUE);
    }

    /**
     * If the indentation changed, the block comment read since the last key is added as a side comment below the last key.
     * <p>The trailing comment lines indented at least like the first inner node of the current line
     * (a nested list element or the first key of a list map element) belong to the current line.</p>
     *
     * @param clear if the nodes of the section without comments can be removed (the next content line ends the section)
     * @param innerColumn the column of the first inner node of the current line, or {@link Integer#MAX_VALUE} if none
     */
    protected void trackSideCommentBelow(final boolean clear, final int innerColumn) {
        if (this.isSectionEnd()) {
            // Indent level changed
            if (this.blockComment != null && this.blockCommentStarted) {
                String belowComment = this.blockComment.toString();
                String innerComment = null;
                if (innerColumn != Integer.MAX_VALUE) {
                    final String[] comments = splitListElementComment(belowComment, Collections.singletonList(innerColumn));
                    belowComment = comments[0];
                    innerComment = comments[1];
                }
                String nextComment = innerComment;
                if (belowComment != null) {
                    // Add current block comment as a side comment below the last key
                    String sideComment = this.getRawComment(this.currentNode, CommentType.SIDE);
                    if (sideComment == null) {
                        sideComment = "";
                    }
                    sideComment += '\n';
                    // Split trailing blank lines for next key
                    final String[] split = StringUtils.splitTrailingNewLines(belowComment);
                    sideComment += split[0];
                    nextComment = innerComment != null ? split[1] + innerComment : split[1];
                    this.setRawComment(this.currentNode, sideComment, CommentType.SIDE);
                }
                if (nextComment == null || nextComment.isEmpty()) {
                    this.blockComment = null;
                } else {
                    this.blockComment = new StringBuilder(nextComment);
                }
                this.blockCommentStarted = innerComment != null;
            }
            // Last key is not on the same indent level so next comment lines belong to the next key
            if (clear) {
                this.clearCurrentNodeIfNoComments();
            } else {
                this.currentNode = null;
            }
        }
    }

    @Override
    protected void processMultiline(boolean inQuoteBlock) {
        // If the block scalar of the key ended, the line is processed as a new line
        if (inQuoteBlock && this.isExplicit() && this.isComment()) {
            final String comment = this.currentLine.substring(this.position);
            if (this.explicitInListElement && this.explicitNotation.isKey() && this.currentNode != null) {
                this.setSideComment(this.currentNode, comment); // the side comment of the list element (- ? | # comment)
            } else {
                this.explicitNotation.addComment(comment);
            }
        }
    }

    @Override
    public void close() throws IOException {
        this.reader.close();
    }
}
