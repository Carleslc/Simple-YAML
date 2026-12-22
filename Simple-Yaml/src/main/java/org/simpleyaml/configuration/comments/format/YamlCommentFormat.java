package org.simpleyaml.configuration.comments.format;

public enum YamlCommentFormat {

    /**
     * DEFAULT comment format gets comments in a readable way stripping the # comment prefix,
     * without leading and trailing spaces or blank lines and without indentation.
     * <p/>
     * The prefix for setting new comments is:
     * <p>  - BLOCK comments: "# ", i.e. a # followed by a space.
     * <p>  - SIDE comments: " # ", i.e. a space followed by # with a space.
     * <p/>
     * If when setting a comment all lines are blank or already prefixed with a comment prefix # then it does not add additional formatting.
     */
    DEFAULT (YamlCommentFormatter::new),

    /**
     * PRETTY comment format gets comments in a readable way stripping the # comment prefix,
     * without leading and trailing spaces or blank lines and without indentation.
     * <p/>
     * The prefix for setting new comments is:
     * <p>  - BLOCK comments with 0 indentation (root keys) except first key: "\n# ", i.e. a blank line followed by # with a space.
     *        Multiline comments do not add additional blank lines.
     * <p>  - BLOCK comments with some indentation (child keys) or first key: "# ", i.e. a # followed by a space.
     * <p>  - SIDE comments: " # ", i.e. a space followed by # with a space.
     * <p/>
     * If when setting a comment all lines are blank or already prefixed with a comment prefix # then it does not add additional formatting.
     */
    PRETTY (PrettyYamlCommentFormatter::new),

    /**
     * BLANK_LINE comment format gets comments in a readable way stripping the # comment prefix and without indentation,
     * but it keeps trailing spaces and blank lines.
     * <p/>
     * The prefix for setting new comments is:
     * <p>  - BLOCK comments: "\n# ", i.e. a blank line followed by # with a space.
     *        Multiline comments do not add additional blank lines.
     * <p>  - SIDE comments: "\n# ", i.e. a new line followed by # with a space.
     *        This will add the comment below.
     * <p/>
     * If when setting a comment all lines are blank or already prefixed with a comment prefix # then it does not add additional formatting.
     */
    BLANK_LINE (BlankLineYamlCommentFormatter::new),

    /**
     * RAW comment format gets comments as they are in the file configuration,
     * with blank lines and the comment prefix with # character,
     * but without the indentation prefix.
     * <p/>
     * The prefix for setting new comments is:
     * <p>  - BLOCK comments: "# ", i.e. a # followed by a space.
     * <p>  - SIDE comments: " # ", i.e. a space followed by # with a space.
     * <p/>
     * If when setting a comment all lines are blank or already prefixed with a comment prefix # then it does not add additional formatting.
     */
    RAW (() -> new YamlCommentFormatter().stripPrefix(false).trim(false));

    private volatile YamlCommentFormatter yamlCommentFormatter;
    private final YamlCommentFormatterFactory yamlCommentFormatterFactory;

    YamlCommentFormat(final YamlCommentFormatterFactory yamlCommentFormatterFactory) {
        this.yamlCommentFormatterFactory = yamlCommentFormatterFactory;
        this.buildCommentFormatter();
    }

    /**
     * Get the formatter shared by everything that uses this format.
     * <p/>
     * Changes to this formatter apply to the files that start using this format later.
     * To change the format of a single file use {@link org.simpleyaml.configuration.file.YamlConfigurationOptions#commentFormatter()}.
     *
     * @return the shared formatter
     * @see #newCommentFormatter()
     * @see #reset()
     */
    public YamlCommentFormatter commentFormatter() {
        return this.yamlCommentFormatter;
    }

    /**
     * Create a formatter with this format, including the changes made to the shared {@link #commentFormatter()}.
     * <p/>
     * Changes to the new formatter do not affect other files.
     *
     * @return a new formatter
     */
    public YamlCommentFormatter newCommentFormatter() {
        return this.yamlCommentFormatterFactory.commentFormatter().copyConfiguration(this.yamlCommentFormatter);
    }

    private void buildCommentFormatter() {
        this.yamlCommentFormatter = this.yamlCommentFormatterFactory.commentFormatter();
    }

    /**
     * Discard the changes made to the shared formatters ({@link #commentFormatter()}).
     */
    public static void reset() {
        for (YamlCommentFormat format : values()) {
            format.buildCommentFormatter();
        }
    }

    @FunctionalInterface
    public interface YamlCommentFormatterFactory {
        YamlCommentFormatter commentFormatter();
    }
}
