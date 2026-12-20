package org.simpleyaml.configuration.comments;

import org.simpleyaml.configuration.file.YamlConfigurationOptions;
import org.simpleyaml.utils.StringUtils;

import java.io.Closeable;
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.regex.Pattern;

public abstract class YamlCommentReader extends YamlCommentMapper implements Closeable {

    /**
     * A list element without content in its line: <code>-</code> or <code>- # comment</code>, also nested: <code>- -</code>
     */
    protected static final Pattern EMPTY_LIST_ELEMENT = Pattern.compile("^-(\\s+-)*(\\s+#.*)?$");

    protected String currentLine;
    protected String trim;

    protected int indent;
    protected String key;

    /**
     * Indentation of the content of the last line read that is not in a literal block:
     * the indentation of the line, or the column of the innermost content of a list element line (<code>- - key: |</code>).
     * <p>A literal block ends in the first line that is not indented deeper.</p>
     */
    protected int contentIndent;

    protected int position = -1;
    protected char currentChar;

    protected boolean isEscaping = false;
    protected boolean isLiteral = false;
    protected ReadingQuoteStyle quoteNotation = ReadingQuoteStyle.NONE;

    protected boolean beginExplicit = false;
    protected ReadingExplicitStyle explicitNotation;

    protected KeyTree.Node currentNode;
    protected KeyTree.Node currentList;
    protected KeyTree.Node firstListMapKey;
    protected boolean isListElement = false;

    /**
     * Columns of the <code>-</code> of the nested list elements in the current line after the first one (<code>- - value</code>), or null.
     */
    protected List<Integer> nestedListColumns;

    /**
     * List elements of the last line tracked, from the outermost to the innermost (<code>- - value</code>), or null if it is not a list element.
     */
    protected List<KeyTree.Node> lineElements;

    /**
     * Columns of the <code>-</code> of the {@link #lineElements}.
     */
    protected List<Integer> lineElementColumns;

    /**
     * Lists being read, from the outermost to the innermost.
     */
    protected final Deque<ListLevel> lists = new ArrayDeque<>();

    /**
     * If the current line is a list element without content in the same line (<code>-</code> or <code>- # comment</code>).
     */
    protected boolean isEmptyListElement = false;

    /**
     * The last list element without content in its line, until its content is read in the next lines.
     */
    protected KeyTree.Node emptyListElement;

    /**
     * The list element whose content starts in the current line, if the line above was an empty list element.
     */
    protected KeyTree.Node listElementContent;

    protected ReaderStage stage = ReaderStage.START;

    protected YamlCommentReader(final YamlConfigurationOptions options) {
        super(options);
    }

    protected abstract String readLine() throws IOException;

    protected synchronized boolean nextLine() throws IOException {
        this.currentLine = this.readLine();
        this.position = -1;
        this.currentChar = '\0';
        this.isListElement = false;
        this.isEmptyListElement = false;
        this.nestedListColumns = null;
        if (this.currentLine != null) {
            this.stage = ReaderStage.NEW_LINE;
            boolean literal = this.isLiteral;
            int indent = this.readIndent();
            this.trim = this.currentLine.substring(indent).trim();
            this.checkSpecialLines(literal, indent);
            this.readNestedListElements();
            this.isEmptyListElement = this.isListElement && !this.isExplicit() && !this.isLiteral
                    && this.quoteNotation == ReadingQuoteStyle.NONE && EMPTY_LIST_ELEMENT.matcher(this.trim).matches();
            return true;
        } else {
            this.indent = 0;
            this.trim = null;
            this.stage = ReaderStage.END_OF_FILE;
            this.endExplicitNotation();
            return false;
        }
    }

    protected boolean nextChar() {
        if (this.hasNext()) {
            this.position++;
            this.currentChar = this.currentLine.charAt(this.position);
            return this.checkSpecialChars();
        }
        this.stage = ReaderStage.END_OF_LINE;
        return false;
    }

    protected boolean hasChar() {
        return this.stage != ReaderStage.END_OF_LINE && this.stage != ReaderStage.END_OF_FILE;
    }

    protected boolean hasNext() {
        return this.position + 1 < this.currentLine.length();
    }

    protected char peek(int offset) {
        return this.currentLine.charAt(this.position + offset);
    }

    protected boolean isBlank() {
        return this.trim.isEmpty();
    }

    public static boolean isSpace(char c) {
        return c == ' ' || c == '\t';
    }

    protected boolean isComment() {
        if (this.stage == ReaderStage.COMMENT) {
            return true;
        }
        if (this.currentChar == '#' && this.canStartComment()) {
            this.stage = ReaderStage.COMMENT;
            return true;
        }
        return false;
    }

    protected boolean canStartComment() {
        return this.position == 0 || this.stage == ReaderStage.QUOTE_CLOSE ||
                (!this.isInQuote() && this.position > 0 && isSpace(this.peek(-1)));
    }

    protected boolean isInQuote() {
        return this.quoteNotation != ReadingQuoteStyle.NONE;
    }

    protected boolean isExplicit() {
        return this.explicitNotation != null;
    }

    protected void endExplicitNotation() throws IOException {
        if (this.isExplicit()) {
            this.explicitNotation.finish();
            this.currentNode = this.explicitNotation.getNode();
            this.endExplicitBlock();
        }
        this.explicitNotation = null;
    }

    protected void processLine() throws IOException {
        // overriden in children to process the current line
    }

    @SuppressWarnings("unused")
    protected void processMultiline(boolean inQuoteBlock) throws IOException {
        // overriden in children to process the current line while reading a multiline value
    }

    @SuppressWarnings("unused")
    protected void endExplicitBlock() throws IOException {
        // overriden in children to process an explicit block
    }

    protected boolean isLiteralChar() {
        return this.currentChar == '|' || this.currentChar == '>';
    }

    protected void checkSpecialLines(final boolean wasLiteral, final int indent) throws IOException {
        if (wasLiteral && this.isLiteral) {
            if (this.quoteNotation != ReadingQuoteStyle.LITERAL) {
                // First line of the block scalar literal
                this.quoteNotation = ReadingQuoteStyle.LITERAL;
            } else if (indent <= this.contentIndent) {
                // Indentation reset, block scalar literal finished
                this.quoteNotation = ReadingQuoteStyle.NONE;
                this.isLiteral = false;
                this.indent = indent;
                this.contentIndent = indent;
                this.checkSpecialChars();
            }
        } else {
            this.indent = indent;
            this.contentIndent = indent;
        }
        if (this.beginExplicit) {
            this.beginExplicit = false;
            this.endExplicitNotation();
            this.explicitNotation = new ReadingExplicitStyle(indent);
        } else if (this.isExplicit() && !this.isBlank() && indent <= this.explicitNotation.getIndentation()
                && this.trim.charAt(0) != ReadingExplicitStyle.VALUE) {
            this.endExplicitNotation();
        }
    }

    /**
     * Read the nested list elements of a list element line in compact notation (<code>- - value</code>).
     */
    protected void readNestedListElements() {
        if (this.isListElement && this.quoteNotation == ReadingQuoteStyle.NONE) {
            while (this.hasChar() && this.currentChar == '-' && (!this.hasNext() || this.nextIsSpace())) {
                if (this.nestedListColumns == null) {
                    this.nestedListColumns = new ArrayList<>();
                }
                this.nestedListColumns.add(this.position);
                if (this.nextChar()) {
                    this.readIndent(false); // spaces after -
                }
            }
        }
    }

    protected boolean checkSpecialChars() {
        if (this.quoteNotation == ReadingQuoteStyle.NONE) {
            // Default notation
            if (!this.isLiteral && (this.stage == ReaderStage.NEW_LINE || this.stage == ReaderStage.AFTER_KEY)) {
                // Check opening quote
                if (this.currentChar == ReadingQuoteStyle.SINGLE.getChar()) {
                    this.inQuote(ReadingQuoteStyle.SINGLE);
                    return this.nextChar();
                } else if (this.currentChar == ReadingQuoteStyle.DOUBLE.getChar()) {
                    this.inQuote(ReadingQuoteStyle.DOUBLE);
                    return this.nextChar();
                } else if (this.isLiteralChar()) {
                    this.isLiteral = true; // Flag new lines to be a block scalar literal until indentation resets
                }
            }
        } else if (this.quoteNotation == ReadingQuoteStyle.SINGLE) {
            // Single quote notation
            if (!this.isEscaping) {
                if (this.currentChar == this.quoteNotation.getChar()) {
                    // Check if it is an escape or closing quote
                    this.isEscaping = true;
                    boolean hasChar = this.nextChar();
                    if (!hasChar || this.currentChar != this.quoteNotation.getChar()) {
                        // Closing single quote
                        this.inQuote(ReadingQuoteStyle.NONE);
                        this.isEscaping = false;
                    }
                    return hasChar;
                }
            } else {
                this.isEscaping = false;
            }
        } else if (this.quoteNotation == ReadingQuoteStyle.DOUBLE) {
            // Double quote notation
            if (!this.isEscaping) {
                if (this.currentChar == this.quoteNotation.getChar()) {
                    // Closing double quote
                    this.inQuote(ReadingQuoteStyle.NONE);
                    return this.nextChar();
                } else if (this.currentChar == '\\') {
                    this.isEscaping = true;
                    return this.nextChar();
                }
            } else {
                this.isEscaping = false;
            }
        }
        return true;
    }

    protected void inQuote(ReadingQuoteStyle quoteStyle) {
        this.quoteNotation = quoteStyle;

        if (this.hasChar()) {
            if (quoteStyle == ReadingQuoteStyle.NONE) {
                this.stage = ReaderStage.QUOTE_CLOSE;
            } else {
                this.stage = ReaderStage.QUOTE_OPEN;
            }
        }
    }

    protected boolean isSectionKey() {
        if (this.currentChar == ':' && (this.stage == ReaderStage.KEY || this.stage == ReaderStage.QUOTE_CLOSE)) {
            if (this.hasNext()) {
                if (isSpace(this.peek(+1))) {
                    // space after colon, valid key
                    this.nextChar();
                    this.stage = ReaderStage.AFTER_KEY;
                    this.readTag();
                    return true;
                }
                // no space after colon, thus the colon is not a key-value delimiter
                return false;
            }
            // end of line after colon, valid key
            return true;
        }
        return false;
    }

    protected void readTag() {
        this.readIndent(false);

        if (this.hasChar() && this.currentChar == '!' && this.hasNext() && this.peek(+1) == '!') {
            this.nextChar();

            //noinspection StatementWithEmptyBody
            while (this.nextChar() && !isSpace(this.currentChar)) {
                // skip
            }

            this.readIndent(false);
        }
    }

    protected int readIndent(boolean special) {
        int indent = 0;
        while (this.nextChar() && this.stage != ReaderStage.QUOTE_OPEN) {
            if (isSpace(this.currentChar)) {
                indent++;
            } else {
                if (special && this.canStartSpecialIndent(indent) && (this.isListChar() || this.isExplicitChar())) {
                    // Skip special indent (do not increment indent)
                    this.nextChar();
                    this.readIndent(!this.isListElement); // read additional spaces (like after - on a list item)
                }
                break;
            }
        }
        return indent;
    }

    protected int readIndent() {
        return readIndent(true);
    }

    protected boolean canStartSpecialIndent(int indent) {
        return this.stage == ReaderStage.NEW_LINE &&
                (this.quoteNotation == ReadingQuoteStyle.NONE || (this.quoteNotation == ReadingQuoteStyle.LITERAL && indent <= this.contentIndent));
    }

    protected boolean isListChar() {
        if (this.currentChar == '-') {
            this.isListElement = !this.hasNext() || this.nextIsSpace(); // - value or - (value in the next lines)
            return this.isListElement;
        }
        return false;
    }

    protected boolean isExplicitChar() {
        if (this.currentChar == ReadingExplicitStyle.KEY && this.nextIsSpace()) {
            this.beginExplicit = true;
            return true;
        } else if (this.isExplicit() && this.currentChar == ReadingExplicitStyle.VALUE && this.nextIsSpace()) {
            this.explicitNotation.valueStep();
            return true;
        }
        return false;
    }

    protected final boolean nextIsSpace() {
        return this.hasNext() && isSpace(this.peek(+1));
    }

    protected final boolean isMultiline() {
        return !this.hasChar() && this.isInQuote();
    }

    protected boolean hasKey() {
        if (this.isExplicit()) {
            return this.explicitNotation.isKey() || this.explicitNotation.isListKey;
        }
        return !this.isLiteral; // - |
    }

    protected String readKey() throws IOException {
        String key = null;

        boolean hasChar = this.hasChar();

        if (hasChar && this.hasKey()) {
            StringBuilder keyBuilder = new StringBuilder();

            boolean withinQuotes = this.isInQuote();

            this.stage = ReaderStage.KEY;

            boolean explicitLiteral = this.isLiteral && this.isExplicit();

            if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
                keyBuilder.append(this.currentLine.substring(this.position));
                this.skipToEnd();
            } else if (explicitLiteral) { // ? |
                if (this.isLiteralChar()) {
                    this.nextChar();
                }
                this.stage = ReaderStage.COMMENT;
                this.processMultiline(true);
                this.skipToEnd();
            } else {
                while (hasChar && !this.isSectionKey() && this.stage != ReaderStage.QUOTE_CLOSE && !this.isComment()) {
                    keyBuilder.append(this.currentChar);
                    hasChar = this.nextChar();
                }
            }

            if (explicitLiteral || this.isMultiline()) {
                this.readKeyMultiline(keyBuilder);
            }

            key = keyBuilder.toString();

            if (!withinQuotes) {
                key = key.trim();
            }
        }

        return key;
    }

    protected void readKeyMultiline(final StringBuilder keyBuilder) throws IOException {
        ReadingQuoteStyle lastQuote = this.quoteNotation;
        if (this.nextLine() && (!this.isExplicit() || this.explicitNotation.isKey())) {
            boolean inQuoteBlock = lastQuote != ReadingQuoteStyle.LITERAL || this.quoteNotation == lastQuote;
            this.processMultiline(inQuoteBlock);
            if (inQuoteBlock) {
                final String nextKey = this.readKey();
                if (nextKey != null) {
                    if (keyBuilder.length() > 0) {
                        keyBuilder.append(' ');
                    }
                    keyBuilder.append(nextKey);
                }
            } else {
                // End literal block, it is not multiline anymore
                this.processLine();
            }
        }
    }

    protected void readValue() throws IOException {
        boolean hasChar = this.hasChar();

        if (hasChar) {
            if (this.stage != ReaderStage.QUOTE_CLOSE) {
                this.stage = ReaderStage.VALUE;
            }
            if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
                this.skipToEnd();
            } else if (!this.isComment()) {
                while (hasChar && !this.isComment()) {
                    hasChar = this.nextChar();
                }
            }
        }

        if (this.isMultiline()) {
            this.readValueMultiline();
        }

        if (this.isComment()) {
            // Do not skip the comment indent
            while (this.position > 0 && isSpace(this.peek(-1))) {
                this.position--;
            }
        }

        // Value is not stored because is not relevant to track comments (we are only handling quotes and literal blocks here)
    }

    protected void readValueMultiline() throws IOException {
        ReadingQuoteStyle lastQuote = this.quoteNotation;
        if (this.nextLine() && (!this.isExplicit() || this.explicitNotation.isValue())) {
            boolean inQuoteBlock = lastQuote != ReadingQuoteStyle.LITERAL || this.quoteNotation == lastQuote;
            this.processMultiline(inQuoteBlock);
            if (inQuoteBlock) {
                this.readValue();
            } else {
                // End literal block, it is not multiline anymore
                this.processLine();
            }
        }
    }

    protected void skipToEnd() {
        this.position = this.currentLine.length() - 1;
        this.currentChar = this.peek(0);
        this.nextChar();
    }

    protected boolean isSectionEnd() {
        // The lines of a literal block are content of the current node
        return this.currentNode != null && this.quoteNotation != ReadingQuoteStyle.LITERAL
                && this.indent <= (this.currentNode.getIndentation() - this.options().indent());
    }

    protected KeyTree.Node track() throws IOException {
        // Nodes of the line tracked
        this.listElementContent = null;
        this.firstListMapKey = null;
        this.lineElements = null;
        this.lineElementColumns = null;

        if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
            // Currently in a literal block, cannot add comments in this line
            return null;
        }

        final KeyTree.Node emptyListElement = this.emptyListElement;
        this.emptyListElement = null;

        this.closeLists(this.currentLine != null ? this.indent : 0, this.isListElement);

        if (this.isExplicit()) {
            return this.trackExplicit();
        }

        // Save the line values before reading the key, because reading a multiline key advances to its continuation lines
        final int indent = this.indent;
        final boolean isListElement = this.isListElement;
        final boolean isEmptyListElement = this.isEmptyListElement;
        final List<Integer> nestedListColumns = this.nestedListColumns;
        final String line = this.currentLine;

        this.key = this.readKey();

        final boolean isContent = emptyListElement != null && indent > emptyListElement.getIndentation();

        if (isContent) {
            // Content of the list element of the line above
            this.listElementContent = emptyListElement;
        }

        if (isListElement) {
            this.trackListElements(indent, nestedListColumns, isEmptyListElement, line);
            return this.lineElements.get(0); // outermost list element of the line
        } else if (isContent) {
            this.trackListElementContent(emptyListElement, indent);
        } else {
            this.track(indent, this.key);
        }

        return this.currentNode;
    }

    /**
     * Close the lists that cannot have more elements from the current line.
     *
     * @param indent the indentation of the current line
     * @param isListElement if the current line is a list element
     */
    protected void closeLists(final int indent, final boolean isListElement) {
        ListLevel last = this.lists.peekLast();
        while (last != null && (last.column > indent || (!isListElement && last.column == indent))) {
            this.lists.removeLast();
            last = this.lists.peekLast();
        }
        this.currentList = last != null ? last.list : null;
    }

    /**
     * Track the list elements of a line (<code>- value</code>), also nested (<code>- - value</code>).
     * <p>The current node is the innermost list element.</p>
     *
     * @param column the column of the first <code>-</code>
     * @param nestedListColumns the columns of the nested <code>-</code>, or null
     * @param isEmptyListElement if the content of the innermost list element starts in the next lines
     * @param line the list element line
     */
    protected void trackListElements(final int column, final List<Integer> nestedListColumns, final boolean isEmptyListElement, final String line) {
        final boolean isNested = nestedListColumns != null;
        this.trackListElement(column, isNested ? null : this.key);

        final KeyTree.Node element = this.currentNode;
        KeyTree.Node innermost = element;
        int innermostColumn = column;

        this.lineElements = new ArrayList<>();
        this.lineElements.add(element);
        this.lineElementColumns = new ArrayList<>();
        this.lineElementColumns.add(column);

        if (isNested) {
            for (int i = 0; i < nestedListColumns.size(); i++) {
                innermostColumn = nestedListColumns.get(i);
                final String key = i == nestedListColumns.size() - 1 ? this.key : null;
                this.setListSize(innermost, 0);
                this.openList(innermost, innermostColumn);
                innermost = this.addListElement(innermost, innermostColumn, key);
                this.lineElements.add(innermost);
                this.lineElementColumns.add(innermostColumn);
            }
        }

        this.currentNode = innermost;
        this.contentIndent = innermostColumn;

        if (isEmptyListElement) {
            this.emptyListElement = innermost; // content in the next lines
        } else if (this.key != null && this.isMapKey()) {
            // The first key of a list map element shares its line with the element (- key: value)
            this.firstListMapKey = innermost.add(keyIndentation(line, innermostColumn), this.key);
            this.contentIndent = this.firstListMapKey.getIndentation();
        }
    }

    protected void trackListElement() {
        this.trackListElement(this.indent, this.key);
    }

    protected void trackListElement(final int indent) {
        this.trackListElement(indent, this.key);
    }

    /**
     * Track a list element.
     *
     * @param column the column of the <code>-</code>
     * @param key the value of the list element in its line, or null
     */
    protected void trackListElement(final int column, final String key) {
        final boolean explicitValue = this.isExplicit() && column == this.explicitNotation.getIndentation(); // : - value
        final int listColumn = explicitValue ? Math.max(column, this.currentLine.indexOf('-', column)) : column;

        final ListLevel last = this.lists.peekLast();
        KeyTree.Node list;

        if (last != null && last.column == listColumn) {
            list = last.list;
        } else {
            list = this.keyTree.findParent(listColumn + 2); // "- " prefix
            if (list.listSize == null || list.size() == 0) {
                this.setListSize(list, 0);
            }
            this.openList(list, listColumn);
        }

        if (explicitValue) {
            this.currentNode = list.add(key);
            this.setListSize(list, list.listSize + 1);
            this.currentNode.setElementIndex(list.listSize - 1);
        } else {
            this.currentNode = this.addListElement(list, column, key);
        }
    }

    protected KeyTree.Node addListElement(final KeyTree.Node list, final int column, final String key) {
        final KeyTree.Node element = list.add(column, key);
        this.setListSize(list, list.listSize + 1);
        element.setElementIndex(list.listSize - 1);
        return element;
    }

    /**
     * Set the size of a list, keeping the indentation read.
     *
     * @param list the list node
     * @param size the list size
     */
    protected void setListSize(final KeyTree.Node list, final int size) {
        final int indent = list.indent;
        list.isList(size);
        list.indent = indent; // the indentation of nested lists may be changed for comments added programmatically
    }

    protected void openList(final KeyTree.Node list, final int column) {
        this.lists.addLast(new ListLevel(list, column));
        this.currentList = list;
    }

    /**
     * Track the first line of content of a list element without content in its own line (<code>-</code> or <code>- # comment</code>).
     * <p>If the content is a map, its first key is the first key of the list element.</p>
     *
     * @param element the list element
     * @param indent the indentation of the content
     */
    protected void trackListElementContent(final KeyTree.Node element, final int indent) {
        this.currentNode = element;
        if (this.key != null && this.isMapKey()) {
            this.firstListMapKey = element.add(indent, this.key);
        }
    }

    /**
     * Get the column of the first node of the current list element line after its outermost list element:
     * a nested list element (<code>- - value</code>) or the first key of a list map element (<code>- key: value</code>).
     *
     * @return the column of the first inner node of the current line, or {@link Integer#MAX_VALUE} if it has no inner nodes
     */
    protected int firstInnerColumn() {
        if (!this.isListElement || this.isEmptyListElement || this.isExplicit()) {
            return Integer.MAX_VALUE;
        }
        if (this.nestedListColumns != null) {
            return this.nestedListColumns.get(0);
        }
        final int column = keyIndentation(this.currentLine, this.indent);
        return isMapKey(this.currentLine.substring(column)) ? column : Integer.MAX_VALUE;
    }

    /**
     * Check if the content of a line starts with a map key (<code>key: value</code>).
     *
     * @param content the content of the line
     * @return true if the content starts with a map key
     */
    protected static boolean isMapKey(final String content) {
        if (content.isEmpty()) {
            return false;
        }
        final char first = content.charAt(0);
        int i = 0;
        if (first == '\'' || first == '"') {
            // Quoted key
            i = 1;
            while (i < content.length()) {
                final char c = content.charAt(i);
                if (first == '"' && c == '\\') {
                    i += 2; // escaped character
                } else if (c == first) {
                    if (first == '\'' && i + 1 < content.length() && content.charAt(i + 1) == first) {
                        i += 2; // escaped single quote
                    } else {
                        break;
                    }
                } else {
                    i++;
                }
            }
            i++; // closing quote
            while (i < content.length() && isSpace(content.charAt(i))) {
                i++;
            }
            return i < content.length() && content.charAt(i) == ':' && (i + 1 == content.length() || isSpace(content.charAt(i + 1)));
        }
        if (first == '{' || first == '[' || first == '#' || first == '|' || first == '>') {
            return false;
        }
        for (; i < content.length(); i++) {
            final char c = content.charAt(i);
            if (c == '#' && i > 0 && isSpace(content.charAt(i - 1))) {
                return false; // comment
            }
            if (c == ':' && (i + 1 == content.length() || isSpace(content.charAt(i + 1)))) {
                return true;
            }
        }
        return false;
    }

    /**
     * Whether the last key read is a map key (followed by <code>:</code>) rather than a scalar value.
     *
     * @return true if the last key read is a map key
     */
    protected boolean isMapKey() {
        return this.stage == ReaderStage.AFTER_KEY || this.currentChar == ':';
    }

    /**
     * Get the indentation of the first key of a list map element.
     *
     * @param line the line of the list element (<code>- key: value</code>)
     * @param indent the indentation of the <code>-</code>
     * @return the indentation of the key
     */
    protected static int keyIndentation(final String line, final int indent) {
        return indent + 1 + leadingSpaces(line.substring(Math.min(indent + 1, line.length())));
    }

    protected static int leadingSpaces(final String line) {
        int i = 0;
        while (i < line.length() && isSpace(line.charAt(i))) {
            i++;
        }
        return i;
    }

    protected KeyTree.Node trackExplicit() throws IOException {
        boolean addKey = this.explicitNotation.isKey();
        boolean isListKey = addKey && this.isListElement; // ? -

        this.key = this.readKey();

        if (addKey) {
            this.explicitNotation.addKey(this.key, isListKey);

            if (this.explicitNotation.isKey()) {
                return null; // may be more key lines to add
            }
        }

        this.currentNode = this.explicitNotation.track();

        if (!addKey && this.isListElement) {
            this.trackListElement();
        }

        return this.currentNode;
    }

    protected KeyTree.Node track(final int indent, final String key) {
        final KeyTree.Node parent = this.keyTree.findParent(indent);
        this.currentNode = parent.add(indent, key);
        return this.currentNode;
    }

    protected void clearCurrentNode() {
        super.clearNode(this.currentNode);
        this.currentNode = null;
    }

    protected void clearCurrentNodeIfNoComments() {
        super.clearNodeIfNoComments(this.currentNode);
        this.currentNode = null;
    }

    @Override
    public String toString() {
        return "YamlCommentReader{" +
                "currentLine='" + currentLine + '\'' +
                ", trim='" + trim + '\'' +
                ", stage=" + stage +
                ", indent=" + indent +
                ", key='" + key + '\'' +
                ", position=" + position +
                ", currentChar=" + currentChar +
                ", isEscaping=" + isEscaping +
                ", isLiteral=" + isLiteral +
                ", quoteNotation=" + quoteNotation +
                ", explicit= " + explicitNotation +
                ", keyTree=" + keyTree +
                '}';
    }

    /**
     * A list being read, with the column of the <code>-</code> of its elements.
     */
    protected static final class ListLevel {

        protected final KeyTree.Node list;
        protected final int column;

        protected ListLevel(final KeyTree.Node list, final int column) {
            this.list = list;
            this.column = column;
        }
    }

    protected enum ReaderStage {
        START,
        NEW_LINE,
        KEY,
        AFTER_KEY,
        VALUE,
        COMMENT,
        QUOTE_OPEN,
        QUOTE_CLOSE,
        END_OF_LINE,
        END_OF_FILE
    }

    public enum ReadingQuoteStyle {
        NONE ('\0'),
        SINGLE ('\''),
        DOUBLE ('"'),
        LITERAL ('|');

        private final char quote;

        ReadingQuoteStyle(char quote) {
            this.quote = quote;
        }

        public char getChar() {
            return this.quote;
        }
    }

    public final class ReadingExplicitStyle {

        public static final char KEY = '?';
        public static final char VALUE = ':';

        private char step;
        private final int indent;

        private StringBuilder key;
        private StringBuilder keyComment;
        private StringBuilder valueComment;

        private KeyTree.Node node;

        private boolean finished = false;
        private boolean isListKey = false;

        ReadingExplicitStyle(int indent) {
            this.step = KEY;
            this.indent = indent;
        }

        public boolean isKey() {
            return this.step == KEY;
        }

        public boolean isValue() {
            return this.step == VALUE;
        }

        public void valueStep() {
            this.step = VALUE;
        }

        public boolean isFinished() {
            return this.finished;
        }

        public KeyTree.Node track() {
            if (this.node == null) {
                this.node = YamlCommentReader.this.track(this.getIndentation(), this.getKey());
            }
            return this.node;
        }

        public void finish() {
            this.track();
            this.finished = true;
        }

        public int getIndentation() {
            return this.indent;
        }

        public KeyTree.Node getNode() {
            return this.node;
        }

        public String getKey() {
            if (this.key == null) {
                return "";
            }
            String key = this.key.toString();
            return this.isListKey ? key + ']' : key;
        }

        public void addKey(String key, final boolean isListKey) {
            if (key != null && !key.isEmpty()) {
                if (this.key == null) {
                    if (isListKey) {
                        this.isListKey = true;
                        key = '[' + key;
                    }
                    this.key = new StringBuilder(key);
                } else {
                    this.key.append(this.isListKey ? ", " : " ").append(key);
                }
            }
        }

        public String getKeyComment() {
            return this.keyComment != null ? this.keyComment.toString() : null;
        }

        public String getValueComment() {
            return this.valueComment != null ? this.valueComment.toString() : null;
        }

        public void addComment(final String comment) {
            if (this.isKey()) {
                this.keyComment = this.addComment(comment, this.keyComment);
            } else {
                this.valueComment = this.addComment(comment, this.valueComment);
            }
        }

        private StringBuilder addComment(final String comment, StringBuilder commentBuilder) {
            if (commentBuilder == null) {
                commentBuilder = new StringBuilder();
                if (this.isKey()) {
                    this.appendIndentComment(comment, commentBuilder);
                } else {
                    commentBuilder.append(comment);
                }
            } else {
                commentBuilder.append('\n');
                this.appendIndentComment(comment, commentBuilder);
            }
            return commentBuilder;
        }

        private void appendIndentComment(final String comment, final StringBuilder commentBuilder) {
            commentBuilder.append(StringUtils.indentation(this.getIndentation()));
            commentBuilder.append(StringUtils.stripIndentation(comment));
        }

        public String getStep() {
            return this.isFinished() ? "END" : (this.isKey() ? "KEY" : "VALUE");
        }

        @Override
        public String toString() {
            return "{" +
                    "step = " + this.getStep() +
                    ", indent = " + this.getIndentation() +
                    ", key = " + this.getKey() +
                    ", keyComment = " + this.getKeyComment() +
                    ", valueComment = " + this.getValueComment() +
                    "}";
        }
    }

}
