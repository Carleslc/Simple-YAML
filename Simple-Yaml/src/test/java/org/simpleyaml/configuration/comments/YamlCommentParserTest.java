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

}
