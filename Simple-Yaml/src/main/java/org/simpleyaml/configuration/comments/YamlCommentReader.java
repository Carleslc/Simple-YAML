package org.simpleyaml.configuration.comments;

import org.simpleyaml.configuration.ConfigurationSection;
import org.simpleyaml.configuration.file.YamlConfigurationOptions;
import org.simpleyaml.utils.StringUtils;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.events.ScalarEvent;

import java.io.Closeable;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

public abstract class YamlCommentReader extends YamlCommentMapper implements Closeable {

    /**
     * A list element without content in its line: <code>-</code> or <code>- # comment</code>, also nested: <code>- -</code>
     */
    protected static final Pattern EMPTY_LIST_ELEMENT = Pattern.compile("^-(\\s+-)*(\\s+#.*)?$");

    /**
     * A value of an explicit key that starts with another explicit key (<code>: ? key</code> or <code>: - ? key</code>).
     */
    protected static final Pattern NESTED_EXPLICIT_VALUE = Pattern.compile("^( *):( +)((?:- +)*\\?(?: .*)?)$");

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

    /**
     * If the last block scalar read keeps its trailing blank lines (<code>|+</code> or <code>&gt;+</code>).
     */
    protected boolean isLiteralKeep = false;

    // Relative indentation of a block scalar. Zero until inferred or supplied by the header.
    private int blockIndent;

    protected ReadingQuoteStyle quoteNotation = ReadingQuoteStyle.NONE;

    protected boolean beginExplicit = false;

    /**
     * If an indicator (<code>-</code>, <code>?</code> or <code>:</code>) has been read in the indentation of the current line.
     */
    protected boolean specialIndent = false;

    /**
     * If the current char is the char of an escape sequence of a double-quoted scalar (the <code>n</code> of <code>\n</code>).
     */
    protected boolean isEscaped = false;

    /**
     * If the explicit key of the current line is the first key of a list map element (<code>- ? key</code>).
     */
    protected boolean explicitInListElement = false;

    /**
     * The column of the <code>?</code> of the explicit key of the current line.
     */
    protected int explicitColumn;

    /**
     * If the current line starts the value of an explicit key (<code>: value</code>).
     */
    protected boolean explicitValueLine = false;

    /**
     * The explicit key whose value content starts in the current line (<code>: key: value</code> or <code>: - value</code>), or null.
     * <p>The first key or list element of the value shares its line with the <code>:</code> of the explicit key.</p>
     */
    protected KeyTree.Node explicitValueNode;

    /**
     * The column of the value content of the explicit key in the current line, if {@link #explicitValueNode} is not null.
     */
    protected int explicitValueStart;

    /**
     * The list element of a <code>- ? |</code> line, if the lines of the explicit key have been read until its value.
     */
    protected KeyTree.Node explicitListElement;

    /**
     * The list elements of the last <code>- ? key</code> line (also nested <code>- - ? key</code>), from the outermost to the innermost.
     */
    protected List<KeyTree.Node> explicitLineElements;

    /**
     * The columns of the {@link #explicitLineElements} followed by the column of the explicit key (the <code>?</code>).
     */
    protected List<Integer> explicitLineElementColumns;
    protected ReadingExplicitStyle explicitNotation;

    protected KeyTree.Node currentNode;
    protected KeyTree.Node currentList;
    protected KeyTree.Node firstListMapKey;
    protected boolean isListElement = false;

    /**
     * If the last key read is a map key, followed by <code>:</code>.
     */
    protected boolean mapKeyRead = false;

    /**
     * The node of the plain scalar value of the last line tracked, or null.
     * <p>A plain scalar may continue in the next lines indented deeper than {@link #plainScalarColumn},
     * for instance a long value split by the dumper.</p>
     */
    protected KeyTree.Node plainScalarNode;

    /**
     * The column of the {@link #plainScalarNode}: its continuation lines are indented deeper.
     */
    protected int plainScalarColumn;

    /**
     * If the current line is a continuation line of the plain scalar value of the {@link #plainScalarNode}.
     */
    protected boolean isPlainContinuation = false;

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

    /**
     * Split the line of a value of an explicit key that starts with another explicit key (<code>: - ? key</code>)
     * in two lines: the <code>:</code> and the value below it in the same column (<code>- ? key</code>).
     * <p>The value of the explicit key is the same, and the nested explicit key is read like any other explicit key.</p>
     *
     * @param line the line read
     * @return the line, or its first part if it is split (the second part is the {@link #pendingLine})
     */
    protected String splitNestedExplicitValue(final String line) {
        if (line != null && this.isExplicit()) {
            final java.util.regex.Matcher matcher = NESTED_EXPLICIT_VALUE.matcher(line);
            if (matcher.matches() && matcher.group(1).length() == this.explicitNotation.getIndentation()) {
                final int column = matcher.group(1).length() + 1 + matcher.group(2).length();
                this.pendingLine = StringUtils.indentation(column) + matcher.group(3);
                return line.substring(0, matcher.group(1).length() + 1);
            }
        }
        return line;
    }

    /**
     * The second part of a line split in two lines, to be read as the next line.
     */
    protected String pendingLine;

    protected synchronized boolean nextLine() throws IOException {
        if (this.pendingLine != null) {
            this.currentLine = this.pendingLine;
            this.pendingLine = null;
        } else {
            this.currentLine = this.splitNestedExplicitValue(this.readLine());
        }
        this.position = -1;
        this.currentChar = '\0';
        this.isListElement = false;
        this.isEmptyListElement = false;
        this.nestedListColumns = null;
        this.isPlainContinuation = false;
        this.explicitInListElement = false;
        this.explicitValueLine = false;
        this.explicitValueNode = null;
        this.specialIndent = false;
        if (this.currentLine != null) {
            this.stage = ReaderStage.NEW_LINE;
            if (this.checkPlainContinuation()) {
                return true;
            }
            boolean literal = this.isLiteral;
            int indent = this.readIndent();
            this.trim = this.currentLine.substring(indent).trim();
            this.checkSpecialLines(literal, indent);
            if (this.quoteNotation == ReadingQuoteStyle.LITERAL && this.isExplicit() && this.explicitNotation.isKey()) {
                this.explicitNotation.appendBlockLine(this.currentLine);
            }
            if (this.explicitValueLine && !this.isListElement) {
                this.skipNodeProperties();
            }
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

    /**
     * Check if the current line continues the plain scalar value of the {@link #plainScalarNode}.
     * <p>The content of a continuation line is part of the value, so it is not read as a key, a list element or a quote.</p>
     *
     * @return true if the current line is a continuation line of a plain scalar
     */
    protected boolean checkPlainContinuation() {
        if (this.plainScalarNode != null) {
            final String trim = this.currentLine.trim();
            if (trim.isEmpty()) {
                return false; // a blank line does not end a plain scalar
            }
            final int indent = leadingSpaces(this.currentLine);
            if (indent > this.plainScalarColumn && trim.charAt(0) != '#') {
                this.isPlainContinuation = true;
                this.indent = indent;
                this.trim = trim;
                return true;
            }
            this.plainScalarNode = null; // a comment line or a line not indented deeper ends the plain scalar
        }
        return false;
    }

    protected boolean nextChar() {
        if (this.hasNext()) {
            this.position++;
            this.currentChar = this.currentLine.charAt(this.position);
            this.isEscaped = false;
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
        // A line of a multiline quoted scalar starting with # is content, not a comment
        return (this.position == 0 && (this.quoteNotation == ReadingQuoteStyle.NONE || this.quoteNotation == ReadingQuoteStyle.LITERAL))
                || this.stage == ReaderStage.QUOTE_CLOSE ||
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

    /**
     * Check if the header of a block scalar keeps its trailing blank lines (<code>|+</code> or <code>&gt;+</code>).
     *
     * @param line the line of the block scalar header
     * @param position the position of the <code>|</code> or <code>&gt;</code>
     * @return true if the block scalar has the keep chomping indicator
     */
    protected static boolean isLiteralKeep(final String line, final int position) {
        for (int i = position + 1; i < line.length() && i <= position + 2; i++) {
            final char c = line.charAt(i);
            if (c == '+') {
                return true;
            }
            if (c != '-' && (c < '1' || c > '9')) {
                break;
            }
        }
        return false;
    }

    private static int blockIndentIndicator(final String line, final int position) {
        int i = position + 1;
        if (i < line.length() && (line.charAt(i) == '+' || line.charAt(i) == '-')) {
            i++;
        }
        return i < line.length() && line.charAt(i) >= '1' && line.charAt(i) <= '9' ? line.charAt(i) - '0' : 0;
    }

    protected boolean isLiteralChar() {
        return this.currentChar == '|' || this.currentChar == '>';
    }

    protected void checkSpecialLines(final boolean wasLiteral, final int indent) throws IOException {
        if (wasLiteral && this.isLiteral) {
            final int relativeIndent = indent - this.contentIndent;
            if (this.trim.isEmpty() || relativeIndent >= Math.max(1, this.blockIndent)) {
                this.quoteNotation = ReadingQuoteStyle.LITERAL;
                if (this.blockIndent == 0 && !this.trim.isEmpty()) {
                    this.blockIndent = relativeIndent;
                }
            } else {
                // Even the first line can be outside the block (an empty scalar).
                if (relativeIndent > 0 && this.trim.startsWith("#")) {
                    // Align the comment with the header so a smaller output indent cannot turn it into data.
                    this.currentLine = this.currentLine.substring(relativeIndent);
                    this.position -= relativeIndent;
                }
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
            if (this.explicitInListElement) {
                // The content of the explicit key (- ? |) is indented deeper than the ?
                this.contentIndent = this.explicitColumn;
            }
            this.explicitLineElements = null;
            this.explicitLineElementColumns = null;
            this.explicitNotation = new ReadingExplicitStyle(this.explicitInListElement ? this.explicitColumn : indent);
        } else if (this.isExplicit() && !this.isBlank() && indent <= this.explicitNotation.getIndentation()
                && this.trim.charAt(0) != ReadingExplicitStyle.VALUE && !(this.trim.charAt(0) == '#' && this.explicitNotation.isKey())) {
            // A comment line between the explicit key and its value does not end the explicit notation
            this.endExplicitNotation();
        }
    }

    /**
     * Read the nested list elements of a list element line in compact notation (<code>- - value</code>).
     */
    protected void readNestedListElements() throws IOException {
        if (this.isListElement && this.quoteNotation == ReadingQuoteStyle.NONE) {
            // A - within quotes is not a nested list element (- '- value')
            while (this.hasChar() && !this.isInQuote() && this.currentChar == '-' && (!this.hasNext() || this.nextIsSpace())) {
                if (this.nestedListColumns == null) {
                    this.nestedListColumns = new ArrayList<>();
                }
                this.nestedListColumns.add(this.position);
                if (this.nextChar()) {
                    this.readIndent(false); // spaces after -
                    if (this.hasChar() && !this.isInQuote() && this.currentChar == ReadingExplicitStyle.KEY && (!this.hasNext() || this.nextIsSpace())
                            && !this.isExplicit() && this.isExplicitChar()) {
                        // Explicit key as the first key of a nested list map element (- - ? key)
                        this.explicitInListElement = true;
                        this.beginExplicit = false;
                        this.endExplicitNotation();
                        this.contentIndent = this.explicitColumn; // the content of the explicit key is indented deeper than the ?
                        this.explicitLineElements = null;
                        this.explicitLineElementColumns = null;
                        this.explicitNotation = new ReadingExplicitStyle(this.explicitColumn);
                        if (this.nextChar()) {
                            this.readIndent(false);
                        }
                    }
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
                    this.isLiteralKeep = isLiteralKeep(this.currentLine, this.position);
                    this.blockIndent = blockIndentIndicator(this.currentLine, this.position);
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
                this.isEscaped = true; // the current char is an escape sequence (\n)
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
        // A colon within the quotes of a key is part of the key ("key: with colon": value)
        if (this.currentChar == ':' && !this.isInQuote() && (this.stage == ReaderStage.KEY || this.stage == ReaderStage.QUOTE_CLOSE)) {
            if (this.hasNext()) {
                if (isSpace(this.peek(+1))) {
                    // space after colon, valid key
                    this.mapKeyRead = true;
                    this.nextChar();
                    this.stage = ReaderStage.AFTER_KEY;
                    this.readTag();
                    return true;
                }
                // no space after colon, thus the colon is not a key-value delimiter
                return false;
            }
            // end of line after colon, valid key
            this.mapKeyRead = true;
            return true;
        }
        return false;
    }

    protected void readTag() {
        this.readIndent(false);

        this.skipNodeProperties();
    }

    private void skipNodeProperties() {
        // Tags and anchors can precede a quoted value or a block scalar header.
        while (this.hasChar() && !this.isInQuote() && (this.currentChar == '!' || this.currentChar == '&')) {
            while (this.hasNext() && !isSpace(this.peek(1))) {
                this.position++;
            }
            this.readIndent(false);
        }
    }

    protected int readIndent(boolean special) {
        int indent = 0;
        // A quote ends the indentation, also an empty quote that opens and closes (- '')
        while (this.nextChar() && this.stage != ReaderStage.QUOTE_OPEN && this.stage != ReaderStage.QUOTE_CLOSE) {
            if (isSpace(this.currentChar)) {
                indent++;
            } else {
                if (special && this.canStartSpecialIndent(indent)) {
                    // Skip special indent (do not increment indent)
                    final boolean specialIndent = this.specialIndent;
                    this.specialIndent = true; // the next indicators of the line
                    if (this.isListChar()) {
                        this.nextChar();
                        this.readListElementIndent(); // read additional spaces after - on a list item
                    } else if (this.isExplicitChar()) {
                        this.nextChar();
                        this.readIndent(true); // read additional spaces after ? or : (it may be a list: ? - key or : - value)
                    } else {
                        this.specialIndent = specialIndent;
                    }
                }
                break;
            }
        }
        return indent;
    }

    protected int readIndent() {
        return readIndent(true);
    }

    /**
     * Read the spaces after the <code>-</code> of a list element,
     * which may be followed by an explicit key as the first key of a list map element (<code>- ? key</code>).
     */
    protected void readListElementIndent() {
        while (this.nextChar() && this.stage != ReaderStage.QUOTE_OPEN && this.stage != ReaderStage.QUOTE_CLOSE) {
            if (!isSpace(this.currentChar)) {
                if (this.currentChar == ReadingExplicitStyle.KEY && this.nextIsSpace() && this.isExplicitChar()) {
                    this.explicitInListElement = true;
                    this.nextChar();
                    this.readIndent(false);
                }
                break;
            }
        }
    }

    protected boolean canStartSpecialIndent(int indent) {
        if (this.stage != ReaderStage.NEW_LINE) {
            return false;
        }
        if (this.specialIndent) {
            // An indicator after another indicator of the line (: - value), the line is not content of a block scalar
            return true;
        }
        // The lines of a block scalar indented deeper are content, also its first line (when the quote notation is not set yet)
        return this.isLiteral ? indent <= this.contentIndent : this.quoteNotation == ReadingQuoteStyle.NONE;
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
            this.explicitColumn = this.position;
            return true;
        } else if (this.isExplicit() && this.currentChar == ReadingExplicitStyle.VALUE && (this.nextIsSpace() || !this.hasNext())) {
            this.explicitNotation.valueStep();
            this.explicitValueLine = true;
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

        this.mapKeyRead = false;

        boolean hasChar = this.hasChar();

        // An explicit quoted key may start in the next line (? ' with its content below)
        final boolean quotedKeyBelow = !hasChar && this.isMultiline() && this.isExplicit() && this.explicitNotation.isKey();

        if ((hasChar && this.hasKey()) || quotedKeyBelow) {
            StringBuilder keyBuilder = new StringBuilder();

            boolean withinQuotes = this.isInQuote();

            this.stage = ReaderStage.KEY;

            boolean explicitLiteral = this.isLiteral && this.isExplicit();

            if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
                keyBuilder.append(this.currentLine.substring(this.position));
                this.skipToEnd();
            } else if (explicitLiteral) { // ? |
                // Skip the block scalar header (| or > with its indicators), a comment may follow it (? |- # comment)
                while (hasChar && !isSpace(this.currentChar)) {
                    hasChar = this.nextChar();
                }
                if (hasChar && this.currentLine.substring(this.position).trim().startsWith("#")) {
                    this.stage = ReaderStage.COMMENT;
                }
                this.processMultiline(true);
                this.skipToEnd();
            } else {
                while (hasChar && !this.isSectionKey() && this.stage != ReaderStage.QUOTE_CLOSE && !this.isComment()) {
                    if (this.isEscaped) {
                        hasChar = this.appendEscaped(keyBuilder); // "key with \"escape sequences\"\n"
                    } else {
                        keyBuilder.append(this.currentChar);
                        hasChar = this.nextChar();
                    }
                }
            }

            // A quote opened after the key is the quote of a multiline value (key: 'value)
            if (explicitLiteral || quotedKeyBelow || (this.isMultiline() && !this.mapKeyRead)) {
                this.readKeyMultiline(keyBuilder);
            }

            key = keyBuilder.toString();

            if (!withinQuotes) {
                key = key.trim();
            }
        }

        return key;
    }

    /**
     * Append the character of the escape sequence of a double-quoted scalar at the current position,
     * so the key has the same name as the key of the configuration.
     *
     * @param builder the builder to append the character
     * @return true if there are more characters in the current line
     */
    protected boolean appendEscaped(final StringBuilder builder) {
        int hexDigits = 0;
        switch (this.currentChar) {
            case '0': builder.append('\0'); break;
            case 'a': builder.append('\u0007'); break;
            case 'b': builder.append('\b'); break;
            case 't': builder.append('\t'); break;
            case 'n': builder.append('\n'); break;
            case 'v': builder.append('\u000B'); break;
            case 'f': builder.append('\f'); break;
            case 'r': builder.append('\r'); break;
            case 'e': builder.append('\u001B'); break;
            case 'N': builder.append('\u0085'); break;
            case '_': builder.append('\u00A0'); break;
            case 'L': builder.append('\u2028'); break;
            case 'P': builder.append('\u2029'); break;
            case 'x': hexDigits = 2; break;
            case 'u': hexDigits = 4; break;
            case 'U': hexDigits = 8; break;
            default: builder.append(this.currentChar); // \" \\ \/ \ (space) and tab
        }
        if (hexDigits > 0) {
            final int start = this.position + 1;
            final int end = start + hexDigits;
            int codePoint = -1;
            if (end <= this.currentLine.length()) {
                try {
                    codePoint = Integer.parseInt(this.currentLine.substring(start, end), 16);
                } catch (NumberFormatException ignored) {
                    // not an escape sequence
                }
            }
            if (codePoint >= 0 && Character.isValidCodePoint(codePoint)) {
                builder.appendCodePoint(codePoint);
                this.position = end - 1; // the hex digits are not special chars
            } else {
                builder.append(this.currentChar);
            }
        }
        return this.nextChar();
    }

    protected void readKeyMultiline(final StringBuilder keyBuilder) throws IOException {
        ReadingQuoteStyle lastQuote = this.quoteNotation;
        if (this.nextLine() && (!this.isExplicit() || this.explicitNotation.isKey())) {
            boolean inQuoteBlock = lastQuote != ReadingQuoteStyle.LITERAL || this.quoteNotation == lastQuote;
            this.processMultiline(inQuoteBlock);
            if (inQuoteBlock && this.isBlank() && (this.quoteNotation == ReadingQuoteStyle.LITERAL || this.isInQuote())) {
                // A blank line of a multiline key, the key continues in the next lines
                this.readKeyMultiline(keyBuilder);
            } else if (inQuoteBlock) {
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
        this.explicitListElement = null;
        this.listElementContent = null;
        this.firstListMapKey = null;
        this.lineElements = null;
        this.lineElementColumns = null;

        if (this.isPlainContinuation) {
            // Continuation line of a multiline plain scalar, part of the value of the plain scalar node
            return null;
        }

        this.plainScalarNode = null;

        if (this.quoteNotation == ReadingQuoteStyle.LITERAL) {
            // Currently in a literal block, cannot add comments in this line
            return null;
        }

        final KeyTree.Node emptyListElement = this.emptyListElement;
        this.emptyListElement = null;

        this.closeLists(this.currentLine != null ? this.indent : 0, this.isListElement);

        if (this.isExplicit()) {
            final KeyTree.Node node = this.trackExplicit();
            if (this.explicitValueNode == null) {
                return node;
            }
            // The value of the explicit key starts in the : line (: key: value or : - value), its content is a child of the explicit key
            this.indent = this.explicitValueStart;
            this.contentIndent = this.explicitValueStart; // a block scalar of the content ends in a line less indented than its key
            this.isEmptyListElement = this.isListElement && !this.isLiteral && this.quoteNotation == ReadingQuoteStyle.NONE
                    && EMPTY_LIST_ELEMENT.matcher(this.currentLine.substring(this.indent).trim()).matches();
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
            if (!isEmptyListElement) {
                if (this.firstListMapKey != null) {
                    this.trackPlainScalarValue(line, this.firstListMapKey);
                } else {
                    final int column = this.lineElementColumns.get(this.lineElementColumns.size() - 1);
                    this.trackPlainScalar(line, this.currentNode, column, column + 1); // - value
                }
            }
            return this.lineElements.get(0); // outermost list element of the line
        } else if (isContent) {
            this.trackListElementContent(emptyListElement, indent);
            if (this.firstListMapKey != null) {
                this.trackPlainScalarValue(line, this.firstListMapKey);
            } else {
                this.trackPlainScalar(line, emptyListElement, emptyListElement.getIndentation(), indent);
            }
        } else {
            this.track(indent, this.key);
            if (this.key != null && this.isMapKey()) {
                this.trackPlainScalarValue(line, this.currentNode);
            }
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
        return mapValueStart(content) >= 0;
    }

    /**
     * Get where the value of a map key starts (<code>key: value</code>).
     *
     * @param content the content of the line, starting with the key
     * @return the index of the content after the <code>:</code> of the key, or -1 if the content does not start with a map key
     */
    protected static int mapValueStart(final String content) {
        if (content.isEmpty()) {
            return -1;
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
            return i < content.length() && content.charAt(i) == ':' && (i + 1 == content.length() || isSpace(content.charAt(i + 1))) ? i + 1 : -1;
        }
        if (first == '{' || first == '[' || first == '#' || first == '|' || first == '>') {
            return -1;
        }
        for (; i < content.length(); i++) {
            final char c = content.charAt(i);
            if (c == '#' && i > 0 && isSpace(content.charAt(i - 1))) {
                return -1; // comment
            }
            if (c == ':' && (i + 1 == content.length() || isSpace(content.charAt(i + 1)))) {
                return i + 1;
            }
        }
        return -1;
    }

    /**
     * Track the value of a map key in a line if it is a plain scalar.
     *
     * @param line the line
     * @param keyNode the node of the key
     */
    protected void trackPlainScalarValue(final String line, final KeyTree.Node keyNode) {
        final int column = keyNode.getIndentation();
        if (column < line.length()) {
            final int valueStart = mapValueStart(line.substring(column));
            if (valueStart >= 0) {
                this.trackPlainScalar(line, keyNode, column, column + valueStart);
            }
        }
    }

    /**
     * Track the value of a line if it is a plain scalar, which may continue in the next lines indented deeper than the node.
     *
     * @param line the line
     * @param node the node of the value
     * @param column the column of the node
     * @param valueStart the index of the line where the value starts
     */
    protected void trackPlainScalar(final String line, final KeyTree.Node node, final int column, final int valueStart) {
        if (node != null && valueStart <= line.length() && isPlainScalar(line.substring(valueStart))) {
            this.plainScalarNode = node;
            this.plainScalarColumn = column;
        }
    }

    /**
     * Check if a value is a plain scalar that may continue in the next lines:
     * it is not empty, quoted, a block scalar, a flow collection or an alias, and it is not followed by a comment.
     *
     * @param value the value
     * @return true if the value is a plain scalar that may continue in the next lines
     */
    protected static boolean isPlainScalar(final String value) {
        int i = 0;
        // Skip the tags and anchors of the value
        while (true) {
            while (i < value.length() && isSpace(value.charAt(i))) {
                i++;
            }
            if (i < value.length() && (value.charAt(i) == '!' || value.charAt(i) == '&')) {
                while (i < value.length() && !isSpace(value.charAt(i))) {
                    i++;
                }
            } else {
                break;
            }
        }
        if (i == value.length()) {
            return false;
        }
        final char first = value.charAt(i);
        if (first == '#' || first == '\'' || first == '"' || first == '|' || first == '>' || first == '[' || first == '{' || first == '*') {
            return false;
        }
        if ((first == '?' || first == '-' || first == ':') && (i + 1 == value.length() || isSpace(value.charAt(i + 1)))) {
            return false; // explicit key, list element or explicit value indicator
        }
        for (; i < value.length(); i++) {
            if (value.charAt(i) == '#' && isSpace(value.charAt(i - 1))) {
                return false; // a comment ends the plain scalar
            }
        }
        return true;
    }

    /**
     * Whether the last key read is a map key (followed by <code>:</code>) rather than a scalar value.
     *
     * @return true if the last key read is a map key
     */
    protected boolean isMapKey() {
        // A quoted key ends before its colon ('key': value)
        return this.mapKeyRead || this.currentChar == ':';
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

    /**
     * Check if the current line starts the value of an explicit key and it is a map (<code>: key: value</code>),
     * a list (<code>: - value</code>) or it is in the next lines (<code>:</code> or <code>: # comment</code>).
     *
     * @return true if the explicit notation ends in the current line, and the value content is tracked as children of the explicit key
     */
    protected boolean isExplicitValueEnd() {
        if (!this.explicitValueLine || !this.explicitNotation.isValue()) {
            return false;
        }
        if (this.isListElement) {
            return true; // : - value
        }
        final int column = this.explicitValueColumn();
        if (column < 0) {
            return true; // :
        }
        final String content = this.currentLine.substring(column);
        return content.charAt(0) == '#' || mapValueStart(content) >= 0;
    }

    /**
     * Get the column of the content after the <code>:</code> of an explicit value line (<code>: value</code>).
     * <p>The reader position may be after the content start, e.g. after the opening quote of a quoted key.</p>
     *
     * @return the column of the content of the value, or -1 if the line has no content after the <code>:</code>
     */
    protected int explicitValueColumn() {
        final String line = this.currentLine;
        int column = line.indexOf(ReadingExplicitStyle.VALUE) + 1;
        while (column < line.length() && isSpace(line.charAt(column))) {
            column++;
        }
        return column < line.length() ? column : -1;
    }

    /**
     * End the explicit notation in the line that starts the value of an explicit key when the value is a map or a list.
     * <p>The content of the value is tracked as children of the explicit key.
     * If the value starts in this line (<code>: key: value</code> or <code>: - value</code>)
     * the explicit key is {@link #explicitValueNode} and the content of the line is tracked like a line without explicit notation.</p>
     *
     * @return the explicit key
     */
    protected KeyTree.Node endExplicitValue() throws IOException {
        final int column = this.explicitValueColumn();
        final boolean hasContent = column >= 0 && (this.isListElement || mapValueStart(this.currentLine.substring(column)) >= 0);

        this.endExplicitNotation();

        if (hasContent) {
            this.explicitValueNode = this.currentNode;
            this.explicitValueStart = column;
        }

        return this.currentNode;
    }

    protected KeyTree.Node trackExplicit() throws IOException {
        if (this.isExplicitValueEnd()) {
            return this.endExplicitValue(); // : key: value
        }

        boolean addKey = this.explicitNotation.isKey();
        boolean isListKey = addKey && this.isListElement && !this.explicitInListElement; // ? -

        if (addKey && this.isLiteral) {
            this.explicitNotation.blockKey = new StringBuilder(this.currentLine.substring(this.position)).append('\n');
        }

        KeyTree.Node listElement = null;

        if (addKey && this.explicitInListElement) {
            // The explicit key is the first key of a list map element (- ? key), also of a nested list element (- - ? key)
            this.key = null;
            final int contentIndent = this.contentIndent; // the content of the explicit key is indented deeper than the ?
            this.trackListElements(this.indent, this.nestedListColumns, false, this.currentLine);
            this.contentIndent = contentIndent;
            listElement = this.lineElements.get(0); // outermost list element of the line
            this.explicitLineElements = this.lineElements;
            this.explicitLineElementColumns = new ArrayList<>(this.lineElementColumns);
            this.explicitLineElementColumns.add(this.explicitNotation.getIndentation());
        }

        this.key = this.readKey();

        if (!this.isExplicit()) {
            // Reading a multiline key ended the explicit notation
            return this.currentNode;
        }

        if (addKey) {
            this.explicitNotation.addKey(this.key, isListKey);

            if (this.explicitNotation.isKey()) {
                return listElement; // may be more key lines to add
            }

            this.explicitListElement = listElement; // the lines of the key have been read until the : line

            if (this.isExplicitValueEnd()) {
                return this.endExplicitValue(); // reading a multiline key advanced to the : line
            }
        }

        this.currentNode = this.explicitNotation.track();

        if (!addKey && this.isListElement) {
            this.trackListElement();
        }

        if (this.explicitNotation.isValue() && this.currentLine != null && this.currentLine.trim().startsWith(String.valueOf(ReadingExplicitStyle.VALUE))) {
            // A plain scalar value of the explicit key may continue in the next lines (a long value split by the dumper)
            final int valueStart = this.explicitValueColumn();
            if (valueStart >= 0) {
                this.trackPlainScalar(this.currentLine, this.currentNode, this.explicitNotation.getIndentation(), valueStart);
            }
        }

        return this.currentNode;
    }

    /**
     * Get the key of the configuration for an explicit key.
     * <p>An explicit key may be written in multiple lines, and the lines read are joined with a space
     * (e.g. <code>? |-</code> with the lines <code>multi</code> and <code>line</code> is read as <code>multi line</code>),
     * so its name is the key of the configuration section with the same content in one line (<code>multi\nline</code>).</p>
     *
     * @param indent the indentation of the explicit key
     * @param key the key read
     * @param literal if the key is a block scalar (<code>? |</code>)
     * @return the key of the configuration, or the key read if not found
     */
    protected String resolveKey(final int indent, final String key, final boolean literal) {
        if (key == null || key.isEmpty() || this.options() == null || this.options().configuration() == null) {
            return key;
        }
        final String path = this.keyTree.findParent(indent).getPath();
        final Object section = path == null ? this.options().configuration() : this.options().configuration().get(path);
        final Collection<?> keys;
        if (section instanceof ConfigurationSection) {
            keys = ((ConfigurationSection) section).getKeys(false);
        } else if (section instanceof Map) {
            keys = ((Map<?, ?>) section).keySet();
        } else {
            return key;
        }
        final String folded = foldLines(key);
        String match = null;
        for (final Object k : keys) {
            final String name = String.valueOf(k);
            if (foldLines(name).equals(folded)) {
                if (!literal && name.equals(key)) {
                    return name;
                }
                if (literal && match != null && this.explicitNotation != null) {
                    // Distinct keys can fold to the same text. Only then decode the original scalar.
                    final String exact = this.explicitNotation.blockKeyValue();
                    if (exact != null && keys.contains(exact)) {
                        return exact;
                    }
                }
                if (match == null || (literal && hasLineBreak(name) && !hasLineBreak(match))) {
                    match = name; // a block scalar key has line breaks
                }
            }
        }
        return match != null ? match : key;
    }

    private static final Pattern LINE_BREAKS = Pattern.compile("\\s*[\\r\\n]+\\s*");

    /**
     * Get a key in one line, as it is read from the YAML content when the key has multiple lines.
     * <p>The lines are trimmed and joined with a space, e.g. <code>"multi\n  line\n"</code> is <code>"multi line"</code>.</p>
     *
     * @param key the key
     * @return the key in one line
     */
    protected static String foldLines(final String key) {
        return hasLineBreak(key) ? LINE_BREAKS.matcher(key.trim()).replaceAll(" ") : key.trim();
    }

    private static boolean hasLineBreak(final String key) {
        return key.indexOf('\n') >= 0 || key.indexOf('\r') >= 0;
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

        /**
         * Original block scalar of an explicit key, relative to the column of the question mark.
         */
        private StringBuilder blockKey;

        private void appendBlockLine(final String line) {
            if (this.blockKey != null) {
                this.blockKey.append(line.substring(Math.min(this.indent, line.length()))).append('\n');
            }
        }

        private String blockKeyValue() {
            if (this.blockKey != null) {
                for (final Event event : new Yaml().parse(new StringReader(this.blockKey.toString()))) {
                    if (event instanceof ScalarEvent) {
                        return ((ScalarEvent) event).getValue();
                    }
                }
            }
            return null;
        }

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
                final String key = this.isListKey ? this.getKey() : YamlCommentReader.this.resolveKey(this.getIndentation(), this.getKey(), this.blockKey != null);
                this.node = YamlCommentReader.this.track(this.getIndentation(), key);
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
