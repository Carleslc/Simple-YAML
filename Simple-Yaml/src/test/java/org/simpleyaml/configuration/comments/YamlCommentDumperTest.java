package org.simpleyaml.configuration.comments;

import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

import org.hamcrest.MatcherAssert;
import org.hamcrest.core.IsEqual;
import org.junit.jupiter.api.Test;
import org.simpleyaml.configuration.file.YamlConfiguration;
import org.simpleyaml.configuration.file.YamlFile;
import org.simpleyaml.utils.StringUtils;

class YamlCommentDumperTest {

    @Test
    void dumpLineBreak() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.setComment("a", "Block\nmultiline comment");
        yamlFile.set("a", "value");
        yamlFile.setComment("a", "side", CommentType.SIDE);
        yamlFile.set("b.c", Arrays.asList("x", "y"));
        yamlFile.setComment("b.c", "list");
        yamlFile.setFooter("footer");

        final String expected = "# Block\n# multiline comment\na: value # side\nb:\n  # list\n  c:\n    - x\n    - y\n# footer\n";

        // Line break is \n in every platform (saveToString strips \r, so the writer output is checked)
        final StringWriter writer = new StringWriter();
        yamlFile.save(writer);

        MatcherAssert.assertThat(
            "Line break must be \\n in every platform!",
            writer.toString(),
            new IsEqual<>(expected)
        );
    }

    @Test
    void dump() throws IOException {
        final String content = "test: 'test'\n" + "test-2: 'test-2'\n" + "test-3: 'test-3 #'\n";
        final YamlConfiguration configuration = new YamlConfiguration();
        final YamlCommentMapper mapper = new YamlCommentMapper(configuration.options());
        mapper.setComment("test", "test comment");
        mapper.setComment("test", "test comment", CommentType.SIDE);
        mapper.setComment("test-2", "test comment");
        mapper.setComment("test-2", "test comment", CommentType.SIDE);
        mapper.setComment("test-3", "test # comment");
        mapper.setComment("test-3", "test # comment", CommentType.SIDE);
        final StringWriter output = new StringWriter();
        final YamlCommentDumper dumper = new YamlCommentDumper(mapper, (writer -> {
            for (String line : StringUtils.lines(content)) {
                writer.write(line);
                writer.write('\n');
            }
        }), output);

        dumper.dump();

        MatcherAssert.assertThat(
            "Comments are wrong!",
            output.toString(),
            new IsEqual<>("# test comment\n" +
                "test: 'test' # test comment\n" +
                "# test comment\n" +
                "test-2: 'test-2' # test comment\n" +
                "# test # comment\n" +
                "test-3: 'test-3 #' # test # comment\n")
        );
    }

    @Test
    void dumpMultilineListElement() throws IOException {
        // https://github.com/Carleslc/Simple-YAML/issues/79
        final String value = "&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8 offers";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.set("test", Arrays.asList(value));

        final String contents = yamlFile.saveToString();

        MatcherAssert.assertThat(
            "Multiline list element is wrong!",
            contents,
            new IsEqual<>("test:\n" +
                "  - '&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8\n" +
                "    offers'\n")
        );

        // Round-trip with comments
        final YamlFile loadedYamlFile = new YamlFile();
        loadedYamlFile.options().useComments(true);
        loadedYamlFile.loadFromString("test:\n" +
            "  # block comment\n" +
            "  - '&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8\n" +
            "    offers'\n" +
            "  - second # side comment\n");

        MatcherAssert.assertThat(
            "Multiline list element value is wrong!",
            loadedYamlFile.getList("test"),
            new IsEqual<>(Arrays.asList(value, "second"))
        );

        MatcherAssert.assertThat(
            "Multiline list element comments are wrong!",
            loadedYamlFile.saveToString(),
            new IsEqual<>("test:\n" +
                "  # block comment\n" +
                "  - '&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8\n" +
                "    offers'\n" +
                "  - second # side comment\n")
        );
    }

    @Test
    void dumpFirstListMapElementComment() throws IOException {
        // https://github.com/Carleslc/Simple-YAML/issues/84
        final Map<String, Object> element = new LinkedHashMap<>();
        element.put("key0", "val0");
        element.put("key1", "val1");
        element.put("key2", "val2");

        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("test.list", Collections.singletonList(element));

        yamlFile.setComment("test.list", "the list");
        yamlFile.setComment("test.list[0]", "the first element");
        yamlFile.setComment("test.list[0].key0", "comment 0");
        yamlFile.setComment("test.list[0].key1", "comment 1");
        yamlFile.setComment("test.list[0].key2", "comment 2");

        MatcherAssert.assertThat(
            "List map element comments are wrong!",
            yamlFile.saveToString(),
            new IsEqual<>("test:\n" +
                "  # the list\n" +
                "  list:\n" +
                "    # the first element\n" +
                "      # comment 0\n" +
                "    - key0: val0\n" +
                "      # comment 1\n" +
                "      key1: val1\n" +
                "      # comment 2\n" +
                "      key2: val2\n")
        );
    }

    @Test
    void dumpFirstListMapElementSectionComments() throws IOException {
        final Map<String, Object> element = new LinkedHashMap<>();
        element.put("section", Collections.singletonMap("nested", "value"));
        element.put("key", "value");

        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("list", Collections.singletonList(element));

        yamlFile.setComment("list[0]", "element");
        yamlFile.setComment("list[0].section", "section");
        yamlFile.setComment("list[0].section.nested", "nested");
        yamlFile.setComment("list[0].key", "key");

        MatcherAssert.assertThat(
            "List map element comments are wrong!",
            yamlFile.saveToString(),
            new IsEqual<>("list:\n" +
                "  # element\n" +
                "    # section\n" +
                "  - section:\n" +
                "      # nested\n" +
                "      nested: value\n" +
                "    # key\n" +
                "    key: value\n")
        );
    }

    @Test
    void dumpFirstListMapElementCommentAfterLoad() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.loadFromString("list:\n" +
                "  - k: a\n" +
                "    # j\n" +
                "    j: b\n");

        yamlFile.setComment("list[-1].k", "k");

        MatcherAssert.assertThat(
            "First key comment is not dumped!",
            yamlFile.saveToString(),
            new IsEqual<>("list:\n" +
                "    # k\n" +
                "  - k: a\n" +
                "    # j\n" +
                "    j: b\n")
        );
    }

    @Test
    void getNode() throws IOException {
        final YamlConfiguration configuration = YamlConfiguration.loadConfigurationFromString("test: 'test'");
        final YamlCommentMapper mapper = new YamlCommentMapper(configuration.options());
        mapper.setComment("test", "test comment");
        mapper.setComment("test", "test comment", CommentType.SIDE);
        final YamlCommentDumper dumper = new YamlCommentDumper(mapper, configuration::dump, new StringWriter());
        final KeyTree.Node testNode = dumper.getNode("test");

        MatcherAssert.assertThat(
            "The indention is not 0!",
            testNode.getIndentation(),
            new IsEqual<>(0)
        );
        MatcherAssert.assertThat(
            "The node name is not correct!",
            testNode.getName(),
            new IsEqual<>("test")
        );
        MatcherAssert.assertThat(
            "The comment's node is wrong",
            testNode.getComment(),
            new IsEqual<>("# test comment")
        );
        MatcherAssert.assertThat(
            "The side comment's node is wrong",
            testNode.getSideComment(),
            new IsEqual<>(" # test comment")
        );
    }

}
