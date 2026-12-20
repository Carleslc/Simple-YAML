package org.simpleyaml.configuration.comments;

import org.simpleyaml.configuration.file.YamlConfigurationOptions;
import org.simpleyaml.utils.StringUtils;
import org.simpleyaml.utils.Validate;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.util.Arrays;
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

    @Override
    protected void processLine() throws IOException {
        if (this.isBlank()) {
            this.appendLine();
        } else if (this.isEmptyListElement) {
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
        this.trackSideCommentBelow();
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
        this.trackSideCommentBelow();
        this.currentNode = super.track();
        if (this.listElementContent != null) {
            this.trackListElementContentComment();
        } else {
            this.trackFirstListMapKeyComment();
        }
        this.trackBlockComment(this.currentNode);
        this.trackSideComment(this.currentNode);
        return this.currentNode;
    }

    @Override
    protected void endExplicitBlock() throws IOException {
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
     * The first key of a list map element shares its line with the element (<code>- key: value</code>).
     * <p>The block comment lines above the element that are indented deeper than the <code>-</code>
     * are the comment of the first key, and the lines above them are the comment of the element.</p>
     */
    protected void trackFirstListMapKeyComment() {
        if (this.firstListMapKey != null && this.currentNode != null && this.blockComment != null) {
            final String[] comments = splitFirstListMapKeyComment(this.blockComment.toString(), this.currentNode.getIndentation());
            if (comments != null) {
                if (comments[0] == null) {
                    this.blockComment = null;
                    this.blockCommentStarted = false;
                } else {
                    this.blockComment = new StringBuilder(comments[0]);
                }
                this.setRawComment(this.firstListMapKey, comments[1], CommentType.BLOCK);
            }
        }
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
        if (this.blockComment != null) {
            comment = comment == null ? this.blockComment.toString() : comment + '\n' + this.blockComment;
            this.blockComment = null;
            this.blockCommentStarted = false;
        }
        if (comment != null) {
            if (this.firstListMapKey != null) {
                this.setRawComment(this.firstListMapKey, comment, CommentType.BLOCK);
            } else {
                final String elementComment = this.getRawComment(element, CommentType.BLOCK);
                this.setRawComment(element, elementComment == null ? comment : elementComment + '\n' + comment, CommentType.BLOCK);
            }
        }
    }

    /**
     * Split the block comment above a list map element into the element comment and its first key comment.
     *
     * @param blockComment the block comment above the list element
     * @param indent the indentation of the <code>-</code>
     * @return the element comment (null if empty) and the first key comment,
     * or null if the block comment does not end with comment lines indented deeper than the <code>-</code>
     */
    protected static String[] splitFirstListMapKeyComment(final String blockComment, final int indent) {
        final String[] lines = blockComment.split("\n", -1);
        int start = lines.length;
        boolean hasKeyComment = false;
        for (int i = lines.length - 1; i >= 0; i--) {
            final String line = lines[i];
            final int lineIndent = leadingSpaces(line);
            if (lineIndent == line.length()) {
                start = i; // blank lines between the first key comment lines
            } else if (line.charAt(lineIndent) == '#' && lineIndent > indent) {
                start = i;
                hasKeyComment = true;
            } else {
                break;
            }
        }
        if (!hasKeyComment) {
            return null;
        }
        // Leading blank lines belong to the element comment
        while (leadingSpaces(lines[start]) == lines[start].length()) {
            start++;
        }
        final String elementComment = start == 0 ? null : String.join("\n", Arrays.copyOfRange(lines, 0, start));
        final String keyComment = String.join("\n", Arrays.copyOfRange(lines, start, lines.length));
        return new String[] { elementComment, keyComment };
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
        if (this.isSectionEnd()) {
            // Indent level changed
            if (this.blockComment != null && this.blockCommentStarted) {
                // Add current block comment as a side comment below the last key
                String sideComment = this.getRawComment(this.currentNode, CommentType.SIDE);
                if (sideComment == null) {
                    sideComment = "";
                }
                sideComment += '\n';
                // Split trailing blank lines for next key
                final String[] split = StringUtils.splitTrailingNewLines(this.blockComment.toString());
                sideComment += split[0];
                if (split[1].isEmpty()) {
                    this.blockComment = null;
                } else {
                    this.blockComment = new StringBuilder(split[1]);
                }
                this.blockCommentStarted = false;
                this.setRawComment(this.currentNode, sideComment, CommentType.SIDE);
            }
            // Last key is not on the same indent level so next comment lines belong to the next key
            this.clearCurrentNodeIfNoComments();
        }
    }

    @Override
    protected void processMultiline(boolean inQuoteBlock) {
        if (this.isExplicit() && this.isComment()) {
            this.explicitNotation.addComment(this.currentLine.substring(this.position));
        }
    }

    @Override
    public void close() throws IOException {
        this.reader.close();
    }
}
