package org.simpleyaml.configuration.comments;

import org.hamcrest.MatcherAssert;
import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsNull;
import org.junit.jupiter.api.Test;
import org.simpleyaml.configuration.comments.format.YamlCommentFormat;
import org.simpleyaml.configuration.file.YamlConfiguration;
import org.simpleyaml.configuration.file.YamlConfigurationOptions;
import org.simpleyaml.configuration.file.YamlFile;

import java.io.IOException;
import java.io.StringReader;
import java.util.Arrays;

final class YamlCommentParserTest {

    @Test
    void parseFirstListMapElementComment() throws IOException {
        // https://github.com/Carleslc/Simple-YAML/issues/84
        final String content = "test:\n" +
                "  # the list\n" +
                "  list:\n" +
                "    # the first element\n" +
                "      # comment 0\n" +
                "    - key0: val0\n" +
                "      # comment 1\n" +
                "      key1: val1\n" +
                "    # the second element\n" +
                "    - key0: val2\n";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString(content);

        MatcherAssert.assertThat(yamlFile.getComment("test.list"), new IsEqual<>("the list"));
        MatcherAssert.assertThat(yamlFile.getComment("test.list[0]"), new IsEqual<>("the first element"));
        MatcherAssert.assertThat(yamlFile.getComment("test.list[0].key0"), new IsEqual<>("comment 0"));
        MatcherAssert.assertThat(yamlFile.getComment("test.list[0].key1"), new IsEqual<>("comment 1"));
        MatcherAssert.assertThat(yamlFile.getComment("test.list[1]"), new IsEqual<>("the second element"));
        MatcherAssert.assertThat(yamlFile.getComment("test.list[1].key0"), new IsNull<>());

        MatcherAssert.assertThat(
                "Comments are not kept saving again!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
    }

    @Test
    void parseListElementContentInNextLine() throws IOException {
        // Formats of https://github.com/Carleslc/Simple-YAML/issues/84
        final String dashLine = "test:\n" +
                "  # the list\n" +
                "  list:\n" +
                "    # the first element\n" +
                "    -\n" +
                "      # comment 0\n" +
                "      key0: val0\n" +
                "      # comment 1\n" +
                "      key1: val1\n";
        final String dashComment = "test:\n" +
                "  # the list\n" +
                "  list:\n" +
                "    # the first element\n" +
                "    - # comment 0\n" +
                "      key0: val0\n" +
                "      # comment 1\n" +
                "      key1: val1\n";
        final String dumped = "test:\n" +
                "  # the list\n" +
                "  list:\n" +
                "    # the first element\n" +
                "      # comment 0\n" +
                "    - key0: val0\n" +
                "      # comment 1\n" +
                "      key1: val1\n";

        for (final String content : new String[] { dashLine, dashComment }) {
            final YamlFile yamlFile = new YamlFile();
            yamlFile.options().useComments(true);
            yamlFile.loadFromString(content);

            MatcherAssert.assertThat(yamlFile.getMapList("test.list").size(), new IsEqual<>(1));
            MatcherAssert.assertThat(yamlFile.getString("test.list[0].key0"), new IsEqual<>("val0"));
            MatcherAssert.assertThat(yamlFile.getString("test.list[0].key1"), new IsEqual<>("val1"));

            MatcherAssert.assertThat(yamlFile.getComment("test.list"), new IsEqual<>("the list"));
            MatcherAssert.assertThat(yamlFile.getComment("test.list[0]"), new IsEqual<>("the first element"));
            MatcherAssert.assertThat(yamlFile.getComment("test.list[0]", CommentType.SIDE), new IsNull<>());
            MatcherAssert.assertThat(yamlFile.getComment("test.list[0].key0"), new IsEqual<>("comment 0"));
            MatcherAssert.assertThat(yamlFile.getComment("test.list[0].key1"), new IsEqual<>("comment 1"));
            MatcherAssert.assertThat(yamlFile.getComment("test.list[1]"), new IsNull<>());

            MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>(dumped));
        }
    }

    @Test
    void parseEmptyListElement() throws IOException {
        final String content = "list:\n" +
                "  - # null element\n" +
                "  -\n" +
                "  # b element\n" +
                "  - b\n" +
                "  - # last null element\n";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString(content);

        MatcherAssert.assertThat(yamlFile.getList("list"), new IsEqual<>(Arrays.asList(null, null, "b", null)));

        MatcherAssert.assertThat(yamlFile.getComment("list[0]", CommentType.SIDE), new IsEqual<>("null element"));
        MatcherAssert.assertThat(yamlFile.getComment("list[1]"), new IsNull<>());
        MatcherAssert.assertThat(yamlFile.getComment("list[2]"), new IsEqual<>("b element"));
        MatcherAssert.assertThat(yamlFile.getComment("list[-1]", CommentType.SIDE), new IsEqual<>("last null element"));

        MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>("list:\n" +
                "  - null # null element\n" +
                "  - null\n" +
                "  # b element\n" +
                "  - b\n" +
                "  - null # last null element\n"));
    }

    @Test
    void parseListElementValueInNextLine() throws IOException {
        final String content = "list:\n" +
                "  - a\n" +
                "  # above\n" +
                "  - # dash\n" +
                "    # below\n" +
                "    b\n" +
                "  - c\n";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString(content);

        MatcherAssert.assertThat(yamlFile.getList("list"), new IsEqual<>(Arrays.asList("a", "b", "c")));

        MatcherAssert.assertThat(yamlFile.getComment("list[0]"), new IsNull<>());
        MatcherAssert.assertThat(yamlFile.getComment("list[1]"), new IsEqual<>("above\ndash\nbelow"));
        MatcherAssert.assertThat(yamlFile.getComment("list[1]", CommentType.SIDE), new IsNull<>());
        MatcherAssert.assertThat(yamlFile.getComment("list[2]"), new IsNull<>());

        // The comment of the value is the comment of the list element, written above the - line
        MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>("list:\n" +
                "  - a\n" +
                "  # above\n" +
                "  # dash\n" +
                "  # below\n" +
                "  - b\n" +
                "  - c\n"));
    }

    @Test
    void parseNestedListComments() throws IOException {
        final String content = "list:\n" +
                "  # outer\n" +
                "    # inner\n" +
                "  - - a # side a\n" +
                "    # b\n" +
                "    - b\n" +
                "  # three levels\n" +
                "    # level 2\n" +
                "      # level 3\n" +
                "  - - - c\n" +
                "  # d\n" +
                "  - d\n";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString(content);

        final String saved = yamlFile.saveToString();

        final YamlFile loaded = new YamlFile();
        loaded.options().useComments(true);
        loaded.loadFromString(saved);

        for (final YamlFile file : new YamlFile[] { yamlFile, loaded }) {
            MatcherAssert.assertThat(file.getComment("list[0]"), new IsEqual<>("outer"));
            MatcherAssert.assertThat(file.getComment("list[0][0]"), new IsEqual<>("inner"));
            MatcherAssert.assertThat(file.getComment("list[0][0]", CommentType.SIDE), new IsEqual<>("side a"));
            MatcherAssert.assertThat(file.getComment("list[0][1]"), new IsEqual<>("b"));
            MatcherAssert.assertThat(file.getComment("list[1]"), new IsEqual<>("three levels"));
            MatcherAssert.assertThat(file.getComment("list[1][0]"), new IsEqual<>("level 2"));
            MatcherAssert.assertThat(file.getComment("list[1][0][0]"), new IsEqual<>("level 3"));
            MatcherAssert.assertThat(file.getComment("list[2]"), new IsEqual<>("d"));
        }

        MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(saved));
    }

    @Test
    void parseNestedListLayouts() throws IOException {
        final String content = "list:\n" +
                "- - k: v\n" +
                "    # j\n" +
                "    j: w\n" +
                "- key: |-\n" +
                "    text\n" +
                "  # literal j\n" +
                "  j: x\n" +
                "-   - |-\n" +
                "      text\n" +
                "    # literal b\n" +
                "    - b\n" +
                "# d\n" +
                "- d\n" +
                "# key\n" +
                "key: v\n";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString(content);

        final String saved = yamlFile.saveToString();

        final YamlFile loaded = new YamlFile();
        loaded.options().useComments(true);
        loaded.loadFromString(saved);

        for (final YamlFile file : new YamlFile[] { yamlFile, loaded }) {
            MatcherAssert.assertThat(file.getComment("list[0][0].j"), new IsEqual<>("j"));
            MatcherAssert.assertThat(file.getComment("list[1].j"), new IsEqual<>("literal j"));
            MatcherAssert.assertThat(file.getComment("list[2][1]"), new IsEqual<>("literal b"));
            MatcherAssert.assertThat(file.getComment("list[3]"), new IsEqual<>("d"));
            MatcherAssert.assertThat(file.getComment("key"), new IsEqual<>("key"));
            MatcherAssert.assertThat(file.getList("list[2]"), new IsEqual<>(Arrays.asList("text", "b")));
        }

        MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(saved));
    }

    @Test
    void parseReindentedComments() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString("root:\n" +
                "    # list\n" +
                "    list:\n" +
                "        # first\n" +
                "        - k: a\n" +
                "          # j\n" +
                "          j: b\n" +
                "    # key\n" +
                "    key: v\n");

        // Comments are moved with their keys
        MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>("root:\n" +
                "  # list\n" +
                "  list:\n" +
                "    # first\n" +
                "    - k: a\n" +
                "      # j\n" +
                "      j: b\n" +
                "  # key\n" +
                "  key: v\n"));
    }

    @Test
    void parseFirstListMapElementSectionComments() throws IOException {
        final String content = "list:\n" +
                "  # element\n" +
                "    # section\n" +
                "  - section:\n" +
                "      # nested\n" +
                "      nested: value\n" +
                "    # key\n" +
                "    key: value\n";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString(content);

        MatcherAssert.assertThat(yamlFile.getComment("list[0]"), new IsEqual<>("element"));
        MatcherAssert.assertThat(yamlFile.getComment("list[0].section"), new IsEqual<>("section"));
        MatcherAssert.assertThat(yamlFile.getComment("list[0].section.nested"), new IsEqual<>("nested"));
        MatcherAssert.assertThat(yamlFile.getComment("list[0].key"), new IsEqual<>("key"));

        MatcherAssert.assertThat(
                "Comments are not kept saving again!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
    }

    @Test
    void parse() throws IOException {
        final StringReader reader = new StringReader(YamlCommentReaderTest.COMMENT);
        final YamlConfiguration configuration = new YamlConfiguration();
        final YamlConfigurationOptions options = configuration.options();

        final YamlCommentParser parser = new YamlCommentParser(options, reader);
        parser.parse();

        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("te'st"),
                new IsEqual<>("test comment")
        );
        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("test-section"),
                new IsEqual<>("test-section # comment # character\n  - multiline comment # character")
        );
        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("test-section", CommentType.SIDE),
                new IsEqual<>("comment # character")
        );
        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("test-section.test", CommentType.SIDE),
                new IsEqual<>("comment # character")
        );

        options.commentFormatter().stripPrefix(false);

        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("test-section"),
                new IsEqual<>("# test-section # comment # character\n#   - multiline comment # character")
        );

        options.commentFormatter().trim(false);

        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("test-section"),
                new IsEqual<>("\n# test-section # comment # character\n#   - multiline comment # character ")
        );

        options.commentFormatter().stripPrefix(true);

        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("test-section"),
                new IsEqual<>("\ntest-section # comment # character\n  - multiline comment # character ")
        );

        YamlCommentFormat.reset();
    }

    @Test
    void parseTag() throws IOException {
        final StringReader reader = new StringReader("tag: !!comment ' # not a comment'\n");
        final YamlConfiguration configuration = new YamlConfiguration();

        final YamlCommentParser parser = new YamlCommentParser(configuration.options(), reader);
        parser.parse();

        MatcherAssert.assertThat(
                "Comments are wrong!",
                parser.getComment("tag", CommentType.SIDE),
                new IsNull<>()
        );
    }

    @Test
    void testExplicitStyle() throws IOException {
        YamlFile yamlFile = YamlFile.loadConfigurationFromString("# block comment\n" +
                "? - key 1 # comment 1\n" +
                "  - key 2 # comment 2\n" +
                ": - list value # comment 3", true);

        String output = "# block comment\n" +
                "# comment 1\n" +
                "# comment 2\n" +
                "'[key 1, key 2]':\n" +
                "  - list value # comment 3\n";

        MatcherAssert.assertThat(
                "Couldn't parse the comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments!",
                yamlFile.getComment("[key 1, key 2]", CommentType.BLOCK),
                new IsEqual<>("block comment\ncomment 1\ncomment 2")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments!",
                yamlFile.getComment("[key 1, key 2][0]", CommentType.SIDE),
                new IsEqual<>("comment 3")
        );

        yamlFile = YamlFile.loadConfigurationFromString("# block comment\n? blank\n?\n:", true);

        MatcherAssert.assertThat(
                "Couldn't parse the comments!",
                yamlFile.getCommentMapper().getComment("blank"),
                new IsEqual<>("block comment")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments!",
                yamlFile.getCommentMapper().getComment(""),
                new IsNull<>()
        );

        yamlFile = YamlFile.loadConfigurationFromString(
                "# block comment\n" +
                "? | # comment 1\n" +
                "    key\n" +
                ": - list value # comment 2", true);

        output = "# block comment\n" +
                "# comment 1\n" +
                "? |\n" +
                "  key\n" +
                ":   - list value # comment 2\n";

        MatcherAssert.assertThat(
                "Couldn't parse the comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );
    }

    @Test
    void testExplicitBlockScalarKey() throws IOException {
        final String output = "explicit:\n" +
                "  # key comment\n" +
                "  ? |\n" +
                "    key\n" +
                "  : value\n" +
                "other: 1\n";

        // The block scalar header (| or > with its indicators) is not a comment
        for (final String header : new String[] { "|", "|+", "|2", ">", ">+" }) {
            final String content = "explicit:\n" +
                    "  # key comment\n" +
                    "  ? " + header + "\n" +
                    "    key\n" +
                    "  : value\n" +
                    "other: 1\n";

            final YamlFile yamlFile = YamlFile.loadConfigurationFromString(content, true);
            final String saved = yamlFile.saveToString();

            MatcherAssert.assertThat("Wrong output for ? " + header, saved, new IsEqual<>(output));

            final YamlFile loaded = YamlFile.loadConfigurationFromString(saved, true);

            MatcherAssert.assertThat(loaded.getValues(true).toString(), new IsEqual<>(yamlFile.getValues(true).toString()));
            MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(saved));
        }

        // The comment after the block scalar header is written above the key
        final YamlFile yamlFile = YamlFile.loadConfigurationFromString("explicit:\n" +
                "  ? |- # key side\n" +
                "    key\n" +
                "    lines\n" +
                "  : value\n", true);

        final String saved = yamlFile.saveToString();

        MatcherAssert.assertThat(saved, new IsEqual<>("explicit:\n" +
                "  # key side\n" +
                "  ? |-\n" +
                "    key\n" +
                "    lines\n" +
                "  : value\n"));

        MatcherAssert.assertThat(YamlFile.loadConfigurationFromString(saved, true).saveToString(), new IsEqual<>(saved));
    }

    /**
     * Load the content with comments, save it and check the output,
     * then load the output and check that the data and the output are the same.
     *
     * @return the output loaded
     */
    private static YamlFile assertSaved(final String content, final String expected) throws IOException {
        final YamlFile yamlFile = YamlFile.loadConfigurationFromString(content, true);
        final String saved = yamlFile.saveToString();

        MatcherAssert.assertThat(saved, new IsEqual<>(expected));

        final YamlFile loaded = YamlFile.loadConfigurationFromString(saved, true);

        MatcherAssert.assertThat(loaded.getValues(true).toString(), new IsEqual<>(yamlFile.getValues(true).toString()));
        MatcherAssert.assertThat("Comments are not kept saving again!", loaded.saveToString(), new IsEqual<>(saved));

        return loaded;
    }

    @Test
    void testWrappedPlainValueSideComment() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("key", "long value that will be wrapped by the dumper when the width is small enough to split it");
        yamlFile.setComment("key", "side", CommentType.SIDE);
        yamlFile.set("next", 1);

        // The side comment is written after the last line of the value
        final String expected = "key: long value that will be wrapped by the dumper when the width is small enough\n" +
                "  to split it # side\n" +
                "next: 1\n";

        MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>(expected));

        final YamlFile loaded = assertSaved(expected, expected);

        MatcherAssert.assertThat(loaded.getString("key"), new IsEqual<>(yamlFile.getString("key")));
        MatcherAssert.assertThat(loaded.getComment("key", CommentType.SIDE), new IsEqual<>("side"));
    }

    @Test
    void testBlockScalarContent() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("text", "a\n\nb\n\n\nc");
        yamlFile.setComment("text", "literal");

        // The blank lines are content of the block scalar
        final String expected = "# literal\n" +
                "text: |-\n" +
                "  a\n" +
                "\n" +
                "  b\n" +
                "\n" +
                "\n" +
                "  c\n";

        MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>(expected));
        MatcherAssert.assertThat(assertSaved(expected, expected).getString("text"), new IsEqual<>("a\n\nb\n\n\nc"));

        // The lines of a block scalar starting with ? or - are content
        final String content = "k: |-\n" +
                "  ? not a key\n" +
                "  - not a list\n" +
                "j: 1 # side\n";

        MatcherAssert.assertThat(assertSaved(content, content).getComment("j", CommentType.SIDE), new IsEqual<>("side"));
    }

    @Test
    void testQuotedValuesAndKeys() throws IOException {
        // An empty quoted list element is not a comment
        String content = "list:\n" +
                "  - '' # side\n" +
                "  - x\n";

        MatcherAssert.assertThat(assertSaved(content, content).getComment("list[0]", CommentType.SIDE), new IsEqual<>("side"));

        // The first key of a list map element with a quoted value
        content = "list:\n" +
                "  # c0\n" +
                "  - k: '#' # side\n" +
                "    j: 1\n";

        YamlFile loaded = assertSaved(content, content);

        MatcherAssert.assertThat(loaded.getComment("list[0]"), new IsEqual<>("c0"));
        MatcherAssert.assertThat(loaded.getComment("list[0]", CommentType.SIDE), new IsEqual<>("side"));

        // A quoted value in multiple lines with a blank line
        loaded = assertSaved("k9: '\n\n   lead' # side0\nk4: 1\n", "k9: |2- # side0\n\n  lead\nk4: 1\n");

        MatcherAssert.assertThat(loaded.getComment("k9", CommentType.SIDE), new IsEqual<>("side0"));

        // Quoted keys with a colon or escape sequences
        loaded = assertSaved("a:\n" +
                "  # block\n" +
                "  \"x: y\": |2- # side\n" +
                "\n" +
                "    lead\n" +
                "  \"tab\\tkey\": v # side2\n", "a:\n" +
                "  # block\n" +
                "  'x: y': |2- # side\n" +
                "\n" +
                "    lead\n" +
                "  \"tab\\tkey\": v # side2\n");

        MatcherAssert.assertThat(loaded.getComment("a.x: y"), new IsEqual<>("block"));
        MatcherAssert.assertThat(loaded.getComment("a.x: y", CommentType.SIDE), new IsEqual<>("side"));
        MatcherAssert.assertThat(loaded.getComment("a.tab\tkey", CommentType.SIDE), new IsEqual<>("side2"));

        // A dash within the quotes of the first key of a nested list element is not a nested list element
        content = "l:\n" +
                "  -   - '- z': x\n" +
                "        # comment\n" +
                "        k: y\n";

        MatcherAssert.assertThat(assertSaved(content, content).getComment("l[0][0].k"), new IsEqual<>("comment"));
    }

    @Test
    void testSpecialKeysComments() throws IOException {
        final String[] keys = { "multi\nline", "tab\tkey", "a\n\nb", "\nlead", "quote\"d", "a  b", "a b" };

        final YamlFile yamlFile = new YamlFile();

        for (final String key : keys) {
            yamlFile.set(key, 1);
            yamlFile.setComment(key, "block " + key);
            yamlFile.setComment(key, "side", CommentType.SIDE);
        }

        final String saved = yamlFile.saveToString();
        final YamlFile loaded = YamlFile.loadConfigurationFromString(saved, true);

        for (final String key : keys) {
            MatcherAssert.assertThat("Wrong comment for " + key, loaded.getComment(key), new IsEqual<>("block " + key));
            MatcherAssert.assertThat("Wrong side comment for " + key, loaded.getComment(key, CommentType.SIDE), new IsEqual<>("side"));
        }

        MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(saved));
    }

    @Test
    void testExplicitKeyValues() throws IOException {
        // Map value
        String content = "e:\n" +
                "  ? |-\n" +
                "    a\n" +
                "    b\n" +
                "  : k1: 1 # s1\n" +
                "    # c2\n" +
                "    k2: 2 # s2\n";

        YamlFile loaded = assertSaved(content, content);

        MatcherAssert.assertThat(loaded.getComment("e.a\nb.k1", CommentType.SIDE), new IsEqual<>("s1"));
        MatcherAssert.assertThat(loaded.getComment("e.a\nb.k2"), new IsEqual<>("c2"));
        MatcherAssert.assertThat(loaded.getComment("e.a\nb.k2", CommentType.SIDE), new IsEqual<>("s2"));

        // List value
        loaded = assertSaved("e:\n" +
                "  ? |-\n" +
                "    a\n" +
                "    b\n" +
                "  : - 1 # s1\n" +
                "    # c2\n" +
                "    - k: 2 # s2\n", "e:\n" +
                "  ? |-\n" +
                "    a\n" +
                "    b\n" +
                "  :   - 1 # s1\n" +
                "      # c2\n" +
                "      - k: 2 # s2\n");

        MatcherAssert.assertThat(loaded.getComment("e.a\nb[0]", CommentType.SIDE), new IsEqual<>("s1"));
        MatcherAssert.assertThat(loaded.getComment("e.a\nb[1]"), new IsEqual<>("c2"));
        MatcherAssert.assertThat(loaded.getComment("e.a\nb[1]", CommentType.SIDE), new IsEqual<>("s2"));

        // A comment between the key and its value
        loaded = assertSaved("? |- # side\n" +
                "  a\n" +
                "# between\n" +
                ": v # value side\n", "# side\n" +
                "# between\n" +
                "a: v # value side\n");

        MatcherAssert.assertThat(loaded.getComment("a"), new IsEqual<>("side\nbetween"));
        MatcherAssert.assertThat(loaded.getComment("a", CommentType.SIDE), new IsEqual<>("value side"));

        // A blank line in the key, written in another style
        loaded = assertSaved("? \"a\\n\\nb\"\n" +
                ": v # side\n", "? |-\n" +
                "  a\n" +
                "\n" +
                "  b\n" +
                ": v # side\n");

        MatcherAssert.assertThat(loaded.getComment("a\n\nb", CommentType.SIDE), new IsEqual<>("side"));

        // Keys of list elements, also nested
        content = "l:\n" +
                "  # c0\n" +
                "  - ? |- # s0\n" +
                "      a\n" +
                "      b\n" +
                "    : v # s1\n" +
                "  -   - ? |-\n" +
                "          c\n" +
                "          d\n" +
                "        : w # s2\n";

        loaded = assertSaved(content, content);

        MatcherAssert.assertThat(loaded.getComment("l[0]", CommentType.SIDE), new IsEqual<>("s0"));
        MatcherAssert.assertThat(loaded.getComment("l[0].a\nb", CommentType.SIDE), new IsEqual<>("s1"));
        MatcherAssert.assertThat(loaded.getComment("l[1][0].c\nd", CommentType.SIDE), new IsEqual<>("s2"));

        // A value starting with another explicit key is written below the :
        loaded = assertSaved("a:\n" +
                "  ? |-\n" +
                "    a\n" +
                "    b\n" +
                "  : - ? |- # s\n" +
                "        c\n" +
                "        d\n" +
                "      : v\n", "a:\n" +
                "  ? |-\n" +
                "    a\n" +
                "    b\n" +
                "  :\n" +
                "      - ? |- # s\n" +
                "          c\n" +
                "          d\n" +
                "        : v\n");

        MatcherAssert.assertThat(loaded.getComment("a.a\nb[0]", CommentType.SIDE), new IsEqual<>("s"));
    }

    @Test
    void testCommentWithinQuotedScalar() throws IOException {
        // A line of a quoted scalar in several lines starting with # is content, also in the first column
        final String content = "'?': 'a\n" +
                "\n" +
                "# c\n" +
                "\n" +
                "   b'\n" +
                "# k comment\n" +
                "k: 1\n";

        final YamlFile loaded = assertSaved(content, "'?': |-\n" +
                "  a\n" +
                "  # c\n" +
                "  b\n" +
                "# k comment\n" +
                "k: 1\n");

        MatcherAssert.assertThat(loaded.getString("?"), new IsEqual<>("a\n# c\nb"));
        MatcherAssert.assertThat(loaded.getComment("?"), new IsNull<>());
        MatcherAssert.assertThat(loaded.getComment("?", CommentType.SIDE), new IsNull<>());
        MatcherAssert.assertThat(loaded.getComment("k"), new IsEqual<>("k comment"));
    }

    @Test
    void testExplicitKeyScalarValues() throws IOException {
        // Quoted value in several lines
        String content = "? |-\n" +
                "  multi\n" +
                "  line\n" +
                ": 'long value that will be wrapped by the dumper when the width is small enough to\n" +
                "  split it: x'\n";

        YamlFile loaded = assertSaved(content, content);

        MatcherAssert.assertThat(loaded.getString("multi\nline"),
                new IsEqual<>("long value that will be wrapped by the dumper when the width is small enough to split it: x"));

        // Plain value in several lines (a long value split by the dumper)
        content = "k0: \"1\"\n" +
                "# comment\n" +
                "? \"multi\\nline\\n\"\n" +
                ": \"long value that will be wrapped by the dumper when the width is small enough to split it\"\n";

        loaded = assertSaved(content, "k0: '1'\n" +
                "# comment\n" +
                "? |\n" +
                "  multi\n" +
                "  line\n" +
                ": long value that will be wrapped by the dumper when the width is small enough to\n" +
                "  split it\n");

        MatcherAssert.assertThat(loaded.getComment("multi\nline\n"), new IsEqual<>("comment"));

        // Block scalar of the first key of a map value
        content = "? |\n" +
                "   multi\n" +
                "   line\n" +
                ": \"k12\": |-\n" +
                "    {\n" +
                "  # comment\n" +
                "  \"k19\": 1\n";

        loaded = assertSaved(content, "? |\n" +
                "  multi\n" +
                "  line\n" +
                ": k12: '{'\n" +
                "  # comment\n" +
                "  k19: 1\n");

        MatcherAssert.assertThat(loaded.getComment("multi\nline\n.k19"), new IsEqual<>("comment"));
    }

    @Test
    void testExplicitQuotedKeyInNextLine() throws IOException {
        final String content = "# comment\n" +
                "? '\n" +
                "  x\n" +
                "  lead'\n" +
                ": v\n";

        final YamlFile loaded = assertSaved(content, "# comment\n" +
                "' x lead': v\n");

        MatcherAssert.assertThat(loaded.getComment(" x lead"), new IsEqual<>("comment"));
        MatcherAssert.assertThat(YamlFile.loadConfigurationFromString(content, true).getComment(" x lead"), new IsEqual<>("comment"));
    }

    @Test
    void testExplicitKeyInNestedListElementComments() throws IOException {
        final String content = "k5:\n" +
                "  # element comment\n" +
                "  - - ? |- # side\n" +
                "        multi\n" +
                "        line\n" +
                "      # key comment\n" +
                "      : x # value side\n" +
                "    - 36.2\n";

        final YamlFile yamlFile = YamlFile.loadConfigurationFromString(content, true);

        MatcherAssert.assertThat(yamlFile.getComment("k5[0]"), new IsEqual<>("element comment"));
        MatcherAssert.assertThat(yamlFile.getComment("k5[0][0]", CommentType.SIDE), new IsEqual<>("side"));

        // The side comment of the nested list element is not repeated in the line of the value
        final YamlFile loaded = assertSaved(content, "k5:\n" +
                "  # element comment\n" +
                "        # key comment\n" +
                "  -   - ? |- # side\n" +
                "          multi\n" +
                "          line\n" +
                "        : x # value side\n" +
                "      - 36.2\n");

        MatcherAssert.assertThat(loaded.getComment("k5[0]"), new IsEqual<>("element comment"));
        MatcherAssert.assertThat(loaded.getComment("k5[0][0]", CommentType.SIDE), new IsEqual<>("side"));
    }

    @Test
    void testCommentsAfterBlockScalars() throws IOException {
        assertSaved("empty: |-\nnext: value # next\n", "empty: ''\nnext: value # next\n");
        assertSaved("key: |\n    text\n  # outside\nnext: value\n", "key: |\n  text\n# outside\nnext: value\n");
        final String indented = "key: |2-\n    text\n  # inside\n  more\nnext: value # next\n";
        assertSaved(indented, indented);
    }

    @Test
    void testExplicitBlockKeysWithSameFoldedText() throws IOException {
        final String content = "# first\n? |-\n  a\n  b\n: one\n" +
                "# second\n? |\n  a\n  b\n: two\n" +
                "# third\n? |-\n  a\n\n  b\n: three\n";
        final YamlFile loaded = assertSaved(content, content);
        MatcherAssert.assertThat(loaded.getComment("a\nb"), new IsEqual<>("first"));
        MatcherAssert.assertThat(loaded.getComment("a\nb\n"), new IsEqual<>("second"));
        MatcherAssert.assertThat(loaded.getComment("a\n\nb"), new IsEqual<>("third"));
    }

    @Test
    void testExplicitBlockValueWithProperties() throws IOException {
        final String key = "? |-\n  a\n  b\n: ";
        final String value = "|-\n  # data\n  hello\n";
        assertSaved(key + "!!str &text " + value, key + value);
    }
}
