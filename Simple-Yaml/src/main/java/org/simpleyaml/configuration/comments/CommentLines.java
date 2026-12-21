package org.simpleyaml.configuration.comments;

import org.simpleyaml.utils.StringUtils;

import java.util.Arrays;
import java.util.List;

import static org.simpleyaml.configuration.comments.YamlCommentReader.isSpace;
import static org.simpleyaml.configuration.comments.YamlCommentReader.leadingSpaces;

/** Layout rules shared by the reader and writer, independent of their current line. */
final class CommentLines {

    private CommentLines() {}

    static String indentComment(final String comment, final int shift) {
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

    static String alignComment(final String comment, final int min, final int max, final int column) {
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
        return aligned ? comment : indentComment(comment, column - minIndent);
    }

    static String mergeSideComments(final List<String> sideComments) {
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
                line.append(separated(parts[0]));
            }
            if (parts.length > 1) {
                below.append('\n').append(parts[1]); // side comment below
            }
        }
        return line.append(below).toString();
    }

    static String[] splitListElementComment(final String blockComment, final List<Integer> columns) {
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

    static String separated(final String comment) {
        return comment.isEmpty() || isSpace(comment.charAt(0)) ? comment : " " + comment;
    }
}
