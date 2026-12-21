package org.simpleyaml.configuration.comments;

import org.simpleyaml.utils.DumperBus;
import org.simpleyaml.utils.StringUtils;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class YamlCommentDumper extends YamlCommentReader {

    protected final YamlCommentMapper yamlCommentMapper;

    protected final DumperBus bus;
    protected BufferedWriter writer;
    protected StringWriter explicitBlock;

    /**
     * If the current line has been read ahead and it is pending to be processed.
     */
    protected boolean lineAhead = false;
    protected StringWriter multilineKeyBlock;

    protected KeyTree.Node commentNode, commentNodeFallback, firstListMapElement;

    /**
     * The node of the current line in the dumped content.
     */
    protected KeyTree.Node readerNode;

    /**
     * Comment nodes of the nested list elements in the current line (<code>- - value</code>), from the outermost to the innermost.
     * <p>An element is null if the nested list element has no comment node.</p>
     */
    protected List<KeyTree.Node> nestedListElements;

    public YamlCommentDumper(final YamlCommentMapper yamlCommentMapper, final DumperBus.Dumper source, final Writer writer) {
        super(yamlCommentMapper.options());
        this.yamlCommentMapper = yamlCommentMapper;
        this.writer = writer instanceof BufferedWriter ? (BufferedWriter) writer : new BufferedWriter(writer);
        this.bus = new DumperBus(source);
    }

    /**
     * Merge comments from the comment mapper with lines from the source.
     * <p>The result is written to the writer.</p>
     *
     * @throws IOException if any problem arise while reading or writing
     */
    public void dump() throws IOException {
        try (DumperBus source = this.bus) {
            source.dump();
            while (this.lineAhead || this.nextLine()) {
                this.lineAhead = false;
                this.processLine();
                this.writer.write('\n');
            }
        }

        // Append end of file (footer) comment (null path), if found
        this.clearSection();
        this.commentNode = this.getNode(null);
        this.appendBlockComment();

        this.close();
    }

    @Override
    protected String readLine() throws IOException {
        return this.bus.await();
    }

    @Override
    protected void processLine() throws IOException {
        if (this.isBlank()) {
            // The blank lines of the dump source are content of a scalar value, they do not have comments
            this.writer.write(this.currentLine);
            return;
        }
        this.clearSection();
        final String line = this.currentLine; // reading a multiline key advances currentLine to its last continuation line
        final KeyTree.Node node = this.track();
        this.appendExplicitListElement();
        if (this.explicitValueNode != null) {
            this.appendExplicitValue(node);
            return;
        }
        this.getCommentNode(node);
        this.appendBlockComment();
        if (this.multilineKeyBlock != null) {
            this.writer.write(line);
            this.writer.write(this.multilineKeyBlock.toString());
            this.multilineKeyBlock = null;
        } else {
            this.writer.write(this.currentLine);
        }
        this.appendSideComment();
    }

    protected void clearSection() {
        this.commentNode = this.commentNodeFallback = this.firstListMapElement = this.readerNode = null;
        this.nestedListElements = null;
        if (this.isSectionEnd()) {
            this.clearCurrentNode();
        }
    }

    public void getCommentNode(final KeyTree.Node readerNode) {
        this.readerNode = readerNode;
        if (readerNode == null) {
            return;
        }

        this.commentNode = this.getNode(readerNode.getPath());
        KeyTree.Node innermost = this.commentNode;
        if (this.lineElements != null && this.lineElements.size() > 1) {
            this.nestedListElements = new ArrayList<>();
            for (int i = 1; i < this.lineElements.size(); i++) {
                innermost = this.getNode(this.lineElements.get(i).getPath());
                this.nestedListElements.add(innermost);
            }
        }
        if (innermost != null && this.firstListMapKey != null) {
            this.checkFirstListMapElement(innermost, this.firstListMapKey);
        }

        // Comments set by name fill in missing comments on indexed list elements.
        final boolean missing = this.commentNode == null || (readerNode.name != null
                && (this.commentNode.comment == null || this.commentNode.sideComment == null));
        if (missing && readerNode.parent != null && readerNode.parent.isList && readerNode.elementIndex != null) {
            this.commentNodeFallback = this.getNode(readerNode.getPathWithName());
        }
    }

    /**
     * Write the comments of the list element of a <code>- ? |</code> line, which has been read with the lines of its explicit key.
     * <p>The block comment is written above the lines of the explicit key,
     * and the side comment in the first line, after the block scalar header (<code>- ? | # comment</code>).</p>
     *
     * @throws IOException if any problem arise while writing
     */
    protected void appendExplicitListElement() throws IOException {
        final KeyTree.Node element = this.explicitListElement;
        if (element == null || this.explicitBlock == null) {
            return;
        }
        // The list elements of the line, also nested (- - ? |), from the outermost to the innermost
        final List<KeyTree.Node> elements = this.explicitLineElements != null && !this.explicitLineElements.isEmpty()
                && this.explicitLineElements.get(0) == element ? this.explicitLineElements : Collections.singletonList(element);
        KeyTree.Node commentNode = null;
        for (final KeyTree.Node lineElement : elements) {
            commentNode = this.getNode(lineElement.getPath());
            if (commentNode == null && lineElement.getName() != null) {
                commentNode = this.getNode(lineElement.getPathWithName());
            }
            this.appendBlockComment(getComment(commentNode, lineElement.getIndentation()));
        }

        // The side comment of the innermost list element
        final String sideComment = commentNode != null ? commentNode.getSideComment() : null;
        if (sideComment != null && !sideComment.isEmpty()) {
            // Only the first line, the lines below would be content of the block scalar
            final String sideCommentLine = StringUtils.splitNewLines(sideComment, 2)[0];
            final StringBuffer lines = this.explicitBlock.getBuffer();
            final int end = lines.indexOf("\n");
            lines.insert(end < 0 ? lines.length() : end, CommentLines.separated(sideCommentLine));
        }
        // These list elements were written with the key. Do not repeat their comments on its value line.
        this.lineElements = null;
    }

    /**
     * Write the line that starts the value of an explicit key (<code>: key: value</code> or <code>: - value</code>),
     * with the comments of the explicit key and the comments of the content of its value in the line.
     * <p>The first key or list element of the value shares its line with the <code>:</code> of the explicit key,
     * so if they have block comments or the explicit key has a side comment
     * the content is written in the next line, below the <code>:</code> line with the side comment of the explicit key.</p>
     *
     * @param node the node of the value content in the line
     * @throws IOException if any problem arise while writing
     */
    protected void appendExplicitValue(final KeyTree.Node node) throws IOException {
        final KeyTree.Node explicitNode = this.explicitValueNode;
        final String line = this.currentLine; // the : line, also after the lines of a multiline explicit key
        final int column = this.explicitValueStart;

        // The block comment of the explicit key, above its lines
        final KeyTree.Node explicitCommentNode = this.getNode(explicitNode.getPath());
        final String explicitSideComment = getSideComment(explicitCommentNode, explicitNode.getIndentation());
        this.appendBlockComment(getComment(explicitCommentNode, explicitNode.getIndentation()));
        this.appendExplicitBlock();

        this.getCommentNode(node);
        if (explicitSideComment == null && !this.hasBlockComments()) {
            this.writer.write(line);
        } else {
            // Write the indicator separately to leave room for the comments of the value.
            this.writer.write(line, 0, line.indexOf(':') + 1);
            if (explicitSideComment != null) {
                this.writer.write(CommentLines.separated(explicitSideComment));
            }
            this.writer.write('\n');
            this.appendBlockComment();
            this.writer.write(StringUtils.indentation(column));
            this.writer.write(line.substring(column));
        }
        this.appendSideComment();
    }

    protected void checkFirstListMapElement(final KeyTree.Node commentNode, final KeyTree.Node readerNode) {
        // The first key of a list map element shares its line with the element (- key: value).
        // It may not be the first child if its comment was added later.
        final String name = readerNode.getName();
        if (name != null) {
            for (final KeyTree.Node child : commentNode) {
                if (child.getElementIndex() == null && name.equals(child.getName())) {
                    this.firstListMapElement = child;
                    break;
                }
            }
        }
    }

    @Override
    public KeyTree.Node getNode(final String path) {
        return this.yamlCommentMapper.getPriorityNode(path);
    }

    private static boolean hasBlockComment(final KeyTree.Node node) {
        return node != null && node.getComment() != null;
    }

    private boolean hasBlockComments() {
        return hasBlockComment(this.commentNode) || hasBlockComment(this.commentNodeFallback)
                || hasBlockComment(this.firstListMapElement)
                || (this.nestedListElements != null && this.nestedListElements.stream().anyMatch(YamlCommentDumper::hasBlockComment));
    }

    protected void appendBlockComment() throws IOException {
        KeyTree.Node blockCommentNode = this.commentNode;

        if ((blockCommentNode == null || blockCommentNode.getComment() == null) && this.commentNodeFallback != null) {
            blockCommentNode = this.commentNodeFallback;
        }

        final String blockComment = this.readerNode != null
                ? getComment(blockCommentNode, this.readerNode.getIndentation())
                : (blockCommentNode != null ? blockCommentNode.getComment() : null);

        if (this.lineElementColumns != null && (this.nestedListElements != null || this.firstListMapKey != null)) {
            this.appendListElementComments(blockComment);
        } else {
            this.appendBlockComment(blockComment);

            if (this.firstListMapElement != null) {
                this.appendBlockComment(getComment(this.firstListMapElement, this.firstListMapKey.getIndentation()));
            }
        }

        this.appendExplicitBlock();
    }

    private void appendExplicitBlock() throws IOException {
        if (this.explicitBlock != null) {
            this.writer.write(this.explicitBlock.toString());
            this.writer.write('\n');
            this.explicitBlock = null;
        }
    }

    /**
     * Append the block comments of the nodes that share a list element line:
     * the outermost list element, the nested list elements (<code>- - value</code>)
     * and the first key of a list map element (<code>- key: value</code>).
     * <p>The comments are read back by their indentation, so every comment line must be indented
     * at least like its node and less than the next inner node, and the comment of the outermost list element
     * not deeper than its <code>-</code>.
     * Otherwise the comment is indented like its node (e.g. if the comment was read with other indentation).</p>
     *
     * @param elementComment the comment of the outermost list element
     * @throws IOException if any problem arise while writing
     */
    protected void appendListElementComments(final String elementComment) throws IOException {
        final int outer = this.lineElementColumns.get(0);
        this.appendBlockComment(alignComment(elementComment, 0, outer + 1, outer));

        final int keyColumn = this.firstListMapKey == null ? Integer.MAX_VALUE : this.firstListMapKey.getIndentation();
        if (this.nestedListElements != null) {
            for (int i = 0; i < this.nestedListElements.size(); i++) {
                final int column = this.lineElementColumns.get(i + 1);
                final int next = i + 1 < this.nestedListElements.size() ? this.lineElementColumns.get(i + 2) : keyColumn;
                final String comment = getComment(this.nestedListElements.get(i), column);
                this.appendBlockComment(alignComment(comment, column, next, column));
            }
        }
        if (this.firstListMapElement != null) {
            final String comment = getComment(this.firstListMapElement, keyColumn);
            this.appendBlockComment(alignComment(comment, keyColumn, Integer.MAX_VALUE, keyColumn));
        }
    }

    /**
     * Get the block comment of a node, indented for a column.
     * <p>The comment is moved like its node if the node is dumped in other column
     * (e.g. if the comment was read with other indentation), so it is kept relative to its node.</p>
     *
     * @param node the comment node, or null
     * @param column the column of the node in the dumped content
     * @return the raw block comment indented for the column, or null if the node has no comment
     */
    protected static String getComment(final KeyTree.Node node, final int column) {
        return node != null ? indentComment(node.getComment(), column - node.getIndentation()) : null;
    }

    /**
     * Get the side comment of a node, with the side comment lines below the node indented for a column.
     *
     * @param node the comment node, or null
     * @param column the column of the node in the dumped content
     * @return the raw side comment, or null if the node has no side comment
     */
    protected static String getSideComment(final KeyTree.Node node, final int column) {
        if (node == null || node.getSideComment() == null) {
            return null;
        }
        final String[] parts = StringUtils.splitNewLines(node.getSideComment(), 2);
        if (parts.length < 2) {
            return node.getSideComment();
        }
        return parts[0] + '\n' + indentComment(parts[1], column - node.getIndentation());
    }

    /**
     * Indent the lines of a comment.
     *
     * @param comment the raw comment
     * @param shift the indentation to add to every comment line, or to remove if negative
     * @return the comment indented
     */
    protected static String indentComment(final String comment, final int shift) {
        return CommentLines.indentComment(comment, shift);
    }

    /**
     * Indent a comment like a column if any comment line is not indented within a range.
     *
     * @param comment the raw comment
     * @param min the minimum indentation of the comment lines
     * @param max the indentation that the comment lines cannot reach
     * @param column the indentation of the comment if it is not within the range
     * @return the comment, indented like the column if needed
     */
    protected static String alignComment(final String comment, final int min, final int max, final int column) {
        return CommentLines.alignComment(comment, min, max, column);
    }

    protected void appendBlockComment(final String comment) throws IOException {
        if (comment != null) {
            this.writer.write(comment);

            if (!comment.endsWith("\n")) {
                this.writer.write('\n');
            }
        }
    }

    protected void appendSideComment() throws IOException {
        final String sideComment = this.sideCommentForLine();
        this.readValue();

        if (sideComment != null && !sideComment.isEmpty()) {
            if (this.isLiteral) {
                this.appendSideCommentLiteral(sideComment);
            } else if (this.plainScalarNode != null) {
                this.appendSideCommentPlain(sideComment);
            } else {
                this.writer.write(sideComment);
            }
        }
    }

    private String sideCommentForLine() {
        // Several list elements and their first map key can share the same line.
        final List<String> sideComments = new ArrayList<>();
        final KeyTree.Node node = this.commentNode != null && this.commentNode.getSideComment() != null
                ? this.commentNode : this.commentNodeFallback;
        if (node != null) {
            addSideComment(sideComments, this.readerNode == null ? node.getSideComment() : getSideComment(node, this.readerNode.getIndentation()));
        }
        if (this.nestedListElements != null) {
            for (int i = 0; i < this.nestedListElements.size(); i++) {
                addSideComment(sideComments, getSideComment(this.nestedListElements.get(i), this.lineElementColumns.get(i + 1)));
            }
        }

        if (this.firstListMapElement != null) {
            addSideComment(sideComments, getSideComment(this.firstListMapElement, this.firstListMapKey.getIndentation()));
        }

        return mergeSideComments(sideComments);
    }

    private static void addSideComment(final List<String> sideComments, final String sideComment) {
        if (sideComment != null && !sideComment.isEmpty()) {
            sideComments.add(sideComment);
        }
    }

    /**
     * Merge the side comments of the nodes that share a line, so none of them is lost.
     *
     * @param sideComments the raw side comments, in the order of the nodes in the line
     * @return the side comment of the line, or null if there are no side comments
     */
    protected static String mergeSideComments(final List<String> sideComments) {
        return CommentLines.mergeSideComments(sideComments);
    }

    /**
     * Append the side comment of a plain scalar value after its last line,
     * because it may continue in the next lines (a long value split by the dumper).
     *
     * @param sideComment the side comment
     * @throws IOException if any problem arise while reading or writing
     */
    protected void appendSideCommentPlain(final String sideComment) throws IOException {
        while (this.nextLine() && this.isPlainContinuation) {
            this.writer.write('\n');
            this.writer.write(this.currentLine);
        }

        this.writer.write(sideComment);

        // The line read after the plain scalar is processed next
        this.lineAhead = this.stage != ReaderStage.END_OF_FILE;
    }

    protected void appendSideCommentLiteral(final String sideComment) throws IOException {
        final String[] sideCommentParts = StringUtils.splitNewLines(sideComment, 2);

        // Append first side comment line
        this.writer.write(sideCommentParts[0]);

        if (sideCommentParts.length > 1) {
            while (this.nextLine() && this.quoteNotation == ReadingQuoteStyle.LITERAL) {
                this.writer.write('\n');
                this.writer.write(this.currentLine);
            }
            this.writer.write('\n');
            this.writer.write(sideCommentParts[1]);
            this.lineAhead = this.stage != ReaderStage.END_OF_FILE;
        }
    }

    @Override
    protected void readValue() throws IOException {
        if (this.hasChar()) {
            this.stage = ReaderStage.VALUE;

            if (this.isInQuote() && !this.isLiteral) {
                // Could be a multi line value
                this.skipMultiline();
            } else {
                // Skip to the end of the line (there are no comments in the dump source)
                this.skipToEnd();
            }
        }
    }

    protected void skipMultiline() throws IOException {
        boolean hasChar = this.hasChar() && this.nextChar();

        while (hasChar) {
            hasChar = this.nextChar();
        }

        if (this.isMultiline()) {
            this.readValueMultiline();
        }
    }

    @Override
    protected void readKeyMultiline(final StringBuilder keyBuilder) throws IOException {
        // Continuation lines of a multiline key are buffered so processLine can write them
        // after the block comment and the first line of the key
        if (!this.isExplicit() && this.multilineKeyBlock == null) {
            this.multilineKeyBlock = new StringWriter();
        }
        super.readKeyMultiline(keyBuilder);
    }

    @Override
    protected void processMultiline(boolean inQuoteBlock) throws IOException {
        Writer writer;
        if (this.isExplicit() && this.explicitNotation.isKey()) {
            // The lines of an explicit key are written with its block comment
            // (the continuation lines of a scalar value are written after its first line)
            if (this.explicitBlock == null) {
                this.explicitBlock = new StringWriter();
            }
            writer = this.explicitBlock;
        } else if (this.multilineKeyBlock != null) {
            writer = this.multilineKeyBlock;
        } else {
            writer = this.writer;
        }
        if (this.isLiteral && this.quoteNotation != ReadingQuoteStyle.LITERAL) {
            writer.write(this.currentLine); // ? | # comment
        } else {
            writer.write('\n');

            if (inQuoteBlock) {
                writer.write(this.currentLine);
            }
        }
    }

    @Override
    public void close() throws IOException {
        this.writer.close();
    }
}
