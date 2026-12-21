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
        this.bus.dump();

        while (this.lineAhead || this.nextLine()) {
            this.lineAhead = false;
            this.processLine();
            this.writer.write('\n');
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
        if (this.appendExplicitListElement()) {
            // The comments of the list elements of the line have been written with the lines of the explicit key
            this.lineElements = null;
        }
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
        if (readerNode != null) {
            this.commentNode = this.getNode(readerNode.getPath()); // key or list element by index

            KeyTree.Node innermost = this.commentNode;

            if (this.lineElements != null) {
                // Nested list elements in the same line (- - value)
                for (int i = 1; i < this.lineElements.size(); i++) {
                    innermost = this.getNode(this.lineElements.get(i).getPath());
                    if (this.nestedListElements == null) {
                        this.nestedListElements = new ArrayList<>();
                    }
                    this.nestedListElements.add(innermost);
                }
            }

            if (innermost != null && this.firstListMapKey != null) {
                this.checkFirstListMapElement(innermost, this.firstListMapKey); // first key for list maps
            }

            if (this.commentNode == null ||
                    (readerNode.name != null && (this.commentNode.comment == null || this.commentNode.sideComment == null))) {
                if (readerNode.parent != null && readerNode.parent.isList && readerNode.elementIndex != null) {
                    this.commentNodeFallback = this.getNode(readerNode.getPathWithName()); // list element by name
                }
            }
        }
    }

    /**
     * Write the comments of the list element of a <code>- ? |</code> line, which has been read with the lines of its explicit key.
     * <p>The block comment is written above the lines of the explicit key,
     * and the side comment in the first line, after the block scalar header (<code>- ? | # comment</code>).</p>
     *
     * @return true if the comments of the list elements of the line have been written
     * @throws IOException if any problem arise while writing
     */
    protected boolean appendExplicitListElement() throws IOException {
        final KeyTree.Node element = this.explicitListElement;
        if (element == null || this.explicitBlock == null) {
            return false;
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
            final String lines = this.explicitBlock.toString();
            final int firstLineEnd = lines.indexOf('\n');
            final StringWriter explicitBlock = new StringWriter();
            explicitBlock.write(firstLineEnd >= 0 ? lines.substring(0, firstLineEnd) : lines);
            if (!sideCommentLine.isEmpty() && !isSpace(sideCommentLine.charAt(0))) {
                explicitBlock.write(' ');
            }
            explicitBlock.write(sideCommentLine);
            if (firstLineEnd >= 0) {
                explicitBlock.write(lines.substring(firstLineEnd));
            }
            this.explicitBlock = explicitBlock;
        }
        return true;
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
        if (this.explicitBlock != null) {
            this.writer.write(this.explicitBlock.toString());
            this.writer.write('\n');
            this.explicitBlock = null;
        }

        // The block comments of the value content in the line
        this.getCommentNode(node);
        final BufferedWriter writer = this.writer;
        final StringWriter contentComments = new StringWriter();
        this.writer = new BufferedWriter(contentComments);
        try {
            this.appendBlockComment();
            this.writer.flush();
        } finally {
            this.writer = writer;
        }

        if (contentComments.getBuffer().length() > 0 || explicitSideComment != null) {
            final String valueIndicator = line.substring(0, column).replaceFirst("\\s+$", ""); // :
            this.writer.write(valueIndicator);
            if (explicitSideComment != null) {
                if (!isSpace(explicitSideComment.charAt(0))) {
                    this.writer.write(' ');
                }
                this.writer.write(explicitSideComment);
            }
            this.writer.write('\n');
            this.writer.write(contentComments.toString());
            this.writer.write(StringUtils.indentation(column));
            this.writer.write(line.substring(column));
        } else {
            this.writer.write(line);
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
        final List<String> comments = new ArrayList<>();
        final List<Integer> columns = new ArrayList<>();

        comments.add(elementComment);
        columns.add(this.lineElementColumns.get(0));

        if (this.nestedListElements != null) {
            for (int i = 0; i < this.nestedListElements.size(); i++) {
                final KeyTree.Node nested = this.nestedListElements.get(i);
                final int column = this.lineElementColumns.get(i + 1);
                comments.add(getComment(nested, column));
                columns.add(column);
            }
        }

        if (this.firstListMapKey != null) {
            final int column = this.firstListMapKey.getIndentation();
            comments.add(getComment(this.firstListMapElement, column));
            columns.add(column);
        }

        for (int i = 0; i < comments.size(); i++) {
            final int column = columns.get(i);
            final int min = i == 0 ? 0 : column;
            // The comment of the outermost list element is not indented deeper than its -,
            // otherwise it could be read as a side comment below the last key above it
            final int max = i == 0 ? column + 1 : (i + 1 < columns.size() ? columns.get(i + 1) : Integer.MAX_VALUE);
            this.appendBlockComment(alignComment(comments.get(i), min, max, column));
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
        if (comment == null || shift == 0) {
            return comment;
        }
        final String[] lines = comment.split("\n", -1);
        final StringBuilder indented = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            final String line = lines[i];
            if (i > 0) {
                indented.append('\n');
            }
            final int lineIndent = leadingSpaces(line);
            if (lineIndent == line.length()) {
                indented.append(line); // blank line
            } else if (shift > 0) {
                indented.append(StringUtils.indentation(shift)).append(line);
            } else {
                indented.append(line.substring(Math.min(-shift, lineIndent)));
            }
        }
        return indented.toString();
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
        if (comment == null) {
            return null;
        }
        final String[] lines = comment.split("\n", -1);
        int minIndent = Integer.MAX_VALUE;
        boolean aligned = true;
        for (final String line : lines) {
            final int lineIndent = leadingSpaces(line);
            if (lineIndent < line.length()) {
                minIndent = Math.min(minIndent, lineIndent);
                aligned &= lineIndent >= min && lineIndent < max;
            }
        }
        if (aligned) {
            return comment;
        }
        final int shift = column - minIndent;
        final StringBuilder aligner = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            final String line = lines[i];
            if (i > 0) {
                aligner.append('\n');
            }
            if (leadingSpaces(line) == line.length()) {
                aligner.append(line); // blank line
            } else if (shift >= 0) {
                aligner.append(StringUtils.indentation(shift)).append(line);
            } else {
                aligner.append(line.substring(-shift));
            }
        }
        return aligner.toString();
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
        // A line may have more nodes: nested list elements (- - value) and the first key of a list map element (- key: value)
        final List<String> sideComments = new ArrayList<>();

        final int column = this.readerNode != null ? this.readerNode.getIndentation() : 0;

        String sideComment = null;

        if (this.commentNode != null) {
            sideComment = this.readerNode != null ? getSideComment(this.commentNode, column) : this.commentNode.getSideComment();
        }

        if (sideComment == null && this.commentNodeFallback != null) {
            sideComment = this.readerNode != null ? getSideComment(this.commentNodeFallback, column) : this.commentNodeFallback.getSideComment();
        }

        addSideComment(sideComments, sideComment);

        if (this.nestedListElements != null) {
            for (int i = 0; i < this.nestedListElements.size(); i++) {
                addSideComment(sideComments, getSideComment(this.nestedListElements.get(i), this.lineElementColumns.get(i + 1)));
            }
        }

        if (this.firstListMapElement != null) {
            addSideComment(sideComments, getSideComment(this.firstListMapElement, this.firstListMapKey.getIndentation()));
        }

        sideComment = mergeSideComments(sideComments);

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
        if (sideComments.isEmpty()) {
            return null;
        }
        if (sideComments.size() == 1) {
            return sideComments.get(0);
        }
        final StringBuilder line = new StringBuilder();
        final StringBuilder below = new StringBuilder();
        for (final String sideComment : sideComments) {
            final String[] parts = StringUtils.splitNewLines(sideComment, 2);
            if (!parts[0].isEmpty()) {
                if (!isSpace(parts[0].charAt(0))) {
                    line.append(' ');
                }
                line.append(parts[0]);
            }
            if (parts.length > 1) {
                below.append('\n').append(parts[1]); // side comment below
            }
        }
        return line.append(below).toString();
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

        // Read multiline block literal
        if (sideCommentParts.length > 1 && this.nextLine()) {
            this.writer.write('\n');
            this.writer.write(this.currentLine);

            while (this.nextLine() && this.isLiteral) { // is still literal after reading next line
                this.writer.write('\n');
                this.writer.write(this.currentLine);
            }

            // Append side comment below
            this.writer.write('\n');
            this.writer.write(sideCommentParts[1]);

            if (this.stage != ReaderStage.END_OF_FILE) {
                // Track last line read that is not literal
                this.writer.write('\n');
                this.processLine();
            }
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
