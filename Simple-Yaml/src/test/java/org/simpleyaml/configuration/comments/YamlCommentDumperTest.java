package org.simpleyaml.configuration.comments;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.hamcrest.MatcherAssert;
import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsNull;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.simpleyaml.configuration.file.YamlConfiguration;
import org.simpleyaml.configuration.file.YamlFile;
import org.simpleyaml.utils.StringUtils;

class YamlCommentDumperTest {

    @Test
    void failedWriterStopsTheProducer() throws Exception {
        final CountDownLatch stopped = new CountDownLatch(1);
        final IOException failure = new IOException("Cannot write output");
        final BufferedWriter output = new BufferedWriter(new StringWriter()) {
            @Override
            public void write(final String text, final int offset, final int length) throws IOException {
                throw failure;
            }
        };
        final YamlCommentDumper dumper = new YamlCommentDumper(new YamlCommentMapper(new YamlFile().options()), writer -> {
            try {
                for (int i = 0; i < 1000; i++) {
                    writer.write("key" + i + ": value\n");
                }
            } finally {
                stopped.countDown();
            }
        }, output);
        Assertions.assertSame(failure, Assertions.assertThrows(IOException.class, dumper::dump));
        Assertions.assertTrue(stopped.await(5, TimeUnit.SECONDS));
    }

    @Test
    void consecutiveBlockValuesWithSideComments() throws IOException {
        final YamlFile file = new YamlFile();
        final StringBuilder expected = new StringBuilder();
        for (final String key : Arrays.asList("one", "two", "three")) {
            file.set(key, "a\nb");
            file.setComment(key, "side " + key + "\nbelow " + key, CommentType.SIDE);
            expected.append(key).append(": |- # side ").append(key).append("\n  a\n  b\n# below ").append(key).append('\n');
        }
        final String saved = file.saveToString();
        Assertions.assertEquals(expected.toString(), saved);
        Assertions.assertEquals(saved, YamlFile.loadConfigurationFromString(saved, true).saveToString());
    }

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
    void dumpNestedListComments() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("list", Arrays.asList(Arrays.asList("a", "b"), "d"));

        yamlFile.setComment("list[0]", "outer");
        yamlFile.setComment("list[0][0]", "a");
        yamlFile.setComment("list[0][0]", "side a", CommentType.SIDE);
        yamlFile.setComment("list[0][1]", "b");
        yamlFile.setComment("list[1]", "d");

        final String expected = "list:\n" +
                "  # outer\n" +
                "      # a\n" +
                "  -   - a # side a\n" +
                "      # b\n" +
                "      - b\n" +
                "  # d\n" +
                "  - d\n";

        MatcherAssert.assertThat("Nested list comments are wrong!", yamlFile.saveToString(), new IsEqual<>(expected));

        final YamlFile loaded = new YamlFile();
        loaded.options().useComments(true);
        loaded.loadFromString(expected);

        MatcherAssert.assertThat(loaded.getComment("list[0]"), new IsEqual<>("outer"));
        MatcherAssert.assertThat(loaded.getComment("list[0][0]"), new IsEqual<>("a"));
        MatcherAssert.assertThat(loaded.getComment("list[0][0]", CommentType.SIDE), new IsEqual<>("side a"));
        MatcherAssert.assertThat(loaded.getComment("list[0][1]"), new IsEqual<>("b"));
        MatcherAssert.assertThat(loaded.getComment("list[1]"), new IsEqual<>("d"));
        MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(expected));
    }

    @Test
    void dumpListMapComments() throws IOException {
        final Map<String, Object> first = new LinkedHashMap<>();
        first.put("k", "a");
        first.put("j", "b");
        final Map<String, Object> second = new LinkedHashMap<>();
        second.put("k", "c");
        second.put("j", "d");

        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("list", Arrays.asList(first, second));

        // Side comments of the nodes that share a line are merged
        yamlFile.setComment("list[0]", "element side", CommentType.SIDE);
        yamlFile.setComment("list[0].k", "key side", CommentType.SIDE);
        // First key comment below the keys of the previous element
        yamlFile.setComment("list[1].k", "second k");

        final String expected = "list:\n" +
                "  - k: a # element side # key side\n" +
                "    j: b\n" +
                "    # second k\n" +
                "  - k: c\n" +
                "    j: d\n";

        MatcherAssert.assertThat("List map comments are wrong!", yamlFile.saveToString(), new IsEqual<>(expected));

        final YamlFile loaded = new YamlFile();
        loaded.options().useComments(true);
        loaded.loadFromString(expected);

        MatcherAssert.assertThat(loaded.getComment("list[0]", CommentType.SIDE), new IsEqual<>("element side # key side"));
        MatcherAssert.assertThat(loaded.getComment("list[0].j", CommentType.SIDE), new IsNull<>());
        MatcherAssert.assertThat(loaded.getComment("list[1].k"), new IsEqual<>("second k"));
        MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(expected));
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
