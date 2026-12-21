package org.simpleyaml.configuration.comments;

/** Inspects a single line without advancing the reader or changing its quote state. */
final class YamlLine {

    private YamlLine() {}

    static boolean isSpace(char c) {
        return c == ' ' || c == '\t';
    }

    static int leadingSpaces(final String line) {
        int i = 0;
        while (i < line.length() && isSpace(line.charAt(i))) {
            i++;
        }
        return i;
    }

    static boolean isLiteralKeep(final String line, final int position) {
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

    static int blockIndentIndicator(final String line, final int position) {
        int i = position + 1;
        if (i < line.length() && (line.charAt(i) == '+' || line.charAt(i) == '-')) {
            i++;
        }
        return i < line.length() && line.charAt(i) >= '1' && line.charAt(i) <= '9' ? line.charAt(i) - '0' : 0;
    }

    static int mapValueStart(final String content) {
        if (content.isEmpty()) {
            return -1;
        }
        final char first = content.charAt(0);
        if (first == '\'' || first == '"') {
            int i = afterQuotedKey(content, first);
            while (i < content.length() && isSpace(content.charAt(i))) {
                i++;
            }
            return isValueIndicator(content, i) ? i + 1 : -1;
        }
        if (first == '{' || first == '[' || first == '#' || first == '|' || first == '>') {
            return -1;
        }
        for (int i = 0; i < content.length(); i++) {
            if (content.charAt(i) == '#' && i > 0 && isSpace(content.charAt(i - 1))) {
                return -1;
            }
            if (isValueIndicator(content, i)) {
                return i + 1;
            }
        }
        return -1;
    }

    private static boolean isValueIndicator(final String line, final int i) {
        return i < line.length() && line.charAt(i) == ':' && (i + 1 == line.length() || isSpace(line.charAt(i + 1)));
    }

    private static int afterQuotedKey(final String line, final char quote) {
        for (int i = 1; i < line.length(); i++) {
            final char c = line.charAt(i);
            if (quote == '"' && c == '\\') {
                i++; // escaped character
            } else if (c == quote) {
                if (quote == '\'' && i + 1 < line.length() && line.charAt(i + 1) == quote) {
                    i++; // escaped single quote
                } else {
                    return i + 1;
                }
            }
        }
        return line.length();
    }

    static boolean isPlainScalar(final String value) {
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

    /** Decode an escape and return the position of its final character. */
    static int appendEscaped(final StringBuilder builder, final String line, final int position) {
        final char escaped = line.charAt(position);
        int hexDigits = 0;
        switch (escaped) {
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
            default: builder.append(escaped); // \" \\ \/ \ (space) and tab
        }
        if (hexDigits > 0) {
            final int start = position + 1;
            final int end = start + hexDigits;
            int codePoint = -1;
            if (end <= line.length()) {
                try {
                    codePoint = Integer.parseInt(line.substring(start, end), 16);
                } catch (NumberFormatException ignored) {
                    // not an escape sequence
                }
            }
            if (codePoint >= 0 && Character.isValidCodePoint(codePoint)) {
                builder.appendCodePoint(codePoint);
                return end - 1; // the hex digits are not special chars
            } else {
                builder.append(escaped);
            }
        }
        return position;
    }
}
