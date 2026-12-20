package org.simpleyaml.configuration.comments;

import org.simpleyaml.utils.DumperBus;
import org.simpleyaml.utils.StringUtils;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.io.Writer;

public class YamlCommentDumper extends YamlCommentReader {

    protected final YamlCommentMapper yamlCommentMapper;

    protected final DumperBus bus;
    protected BufferedWriter writer;
    protected StringWriter explicitBlock;
    protected StringWriter multilineKeyBlock;

    protected KeyTree.Node commentNode, commentNodeFallback, firstListMapElement;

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

        while (this.nextLine()) {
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
        this.clearSection();
        final String line = this.currentLine; // reading a multiline key advances currentLine to its last continuation line
        this.getCommentNode(this.track());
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
        this.commentNode = this.commentNodeFallback = this.firstListMapElement = null;
        if (this.isSectionEnd()) {
            this.clearCurrentNode();
        }
    }

    public void getCommentNode(final KeyTree.Node readerNode) {
        if (readerNode != null) {
            this.commentNode = this.getNode(readerNode.getPath()); // key or list element by index

            if (this.commentNode != null) {
                if (this.commentNode.parent != null && this.commentNode.parent.isList && this.commentNode.size() > 0) {
                    this.checkFirstListMapElement(this.commentNode, readerNode); // first key for list maps
                }
            }

            if (this.commentNode == null ||
                    (readerNode.name != null && (this.commentNode.comment == null || this.commentNode.sideComment == null))) {
                if (readerNode.parent != null && readerNode.parent.isList && readerNode.elementIndex != null) {
                    this.commentNodeFallback = this.getNode(readerNode.getPathWithName()); // list element by name
                }
            }
        }
    }

    protected void checkFirstListMapElement(final KeyTree.Node commentNode, final KeyTree.Node readerNode) {
        // First list map element block and side comment can be either the list[0] or first list[0].element node
        final KeyTree.Node first = commentNode.getFirst();
        final Integer elementIndex = first.getElementIndex();
        if (elementIndex != null) {
            if (elementIndex == 0) {
                this.firstListMapElement = first; // first element of a nested list
            }
        } else {
            // First key of the list map element, that may not be the first child if its comment was added later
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
    }

    @Override
    public KeyTree.Node getNode(final String path) {
        return this.yamlCommentMapper.getPriorityNode(path);
    }

    protected void appendBlockComment() throws IOException {
        String blockComment = null;

        if (this.commentNode != null) {
            blockComment = this.commentNode.getComment();
        }

        if (blockComment == null && this.commentNodeFallback != null) {
            blockComment = this.commentNodeFallback.getComment();
        }

        this.appendBlockComment(blockComment);

        if (this.firstListMapElement != null) {
            this.appendBlockComment(this.firstListMapElement.getComment());
        }

        if (this.explicitBlock != null) {
            this.writer.write(this.explicitBlock.toString());
            this.writer.write('\n');
            this.explicitBlock = null;
        }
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
        String sideComment = null;

        if (this.commentNode != null) {
            sideComment = this.commentNode.getSideComment();
        }

        if (sideComment == null && this.firstListMapElement != null) {
            sideComment = this.firstListMapElement.getSideComment();
        }

        if (sideComment == null && this.commentNodeFallback != null) {
            sideComment = this.commentNodeFallback.getSideComment();
        }

        this.readValue();

        if (sideComment != null && !sideComment.isEmpty()) {
            if (this.isLiteral) {
                this.appendSideCommentLiteral(sideComment);
            } else {
                this.writer.write(sideComment);
            }
        }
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
        if (this.isExplicit()) {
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
