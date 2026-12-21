package org.simpleyaml.configuration.file;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.simpleyaml.configuration.comments.CommentType;
import org.simpleyaml.configuration.comments.format.YamlCommentFormat;
import org.simpleyaml.configuration.comments.format.YamlCommentFormatter;
import org.simpleyaml.configuration.comments.format.YamlCommentFormatterConfiguration;
import org.simpleyaml.configuration.implementation.SimpleYamlImplementation;
import org.simpleyaml.configuration.implementation.api.QuoteStyle;
import org.simpleyaml.utils.StringUtils;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Cases reported in the issues fixed in 1.8.5 and 1.8.6, with the code of the reporters when there is one.
 */
class IssuesTest {

    @TempDir
    Path dir;

    @AfterEach
    void resetCommentFormat() {
        // The comment formatter of the options is shared by all files (YamlCommentFormat.DEFAULT)
        YamlCommentFormat.reset();
    }

    private static YamlFile load(final String content) throws IOException {
        return YamlFile.loadConfigurationFromString(content, true);
    }

    private static String read(final File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    // ------------------------------------------------------------------------------------------------ #78

    private static final List<String> WEB_LORE = Arrays.asList(
            "Recruits are just the beginning. Wide-eyed and hopeful, recruits gain many useful perks and commands to use. The path to the top has many different options and requirements.",
            "One could be a crafter, building vast kingdoms and controlling many different animals. Alternatively, one could decide to pursue the path of darkness. Murdering players and bosses alike as they continue the path of becoming the strongest.",
            "However, to be considered the pinnacle of strength in mind and body alike, one must walk every path; obtaining glory in both crafting and combat and claiming a seat among the Overlords.");

    private static final String DECORATION = "#" + StringUtils.padding(30, '-') + "#";

    private static final String WEB_LORE_HEADER = DECORATION + "\n# WebLore\n# Lore in the Web GUI\n" + DECORATION + "\n" + "WebLore:\n";

    @ParameterizedTest
    @CsvSource({"true,false", "true,true", "false,false", "false,true"})
    void issue78LongListElements(final boolean splitLines, final boolean asDefault) throws IOException {
        final File file = this.dir.resolve("issue78.yml").toFile();

        final String expected = WEB_LORE_HEADER + (splitLines
                ? "  - Recruits are just the beginning. Wide-eyed and hopeful, recruits gain many useful\n" +
                  "    perks and commands to use. The path to the top has many different options and\n" +
                  "    requirements.\n" +
                  "  - One could be a crafter, building vast kingdoms and controlling many different\n" +
                  "    animals. Alternatively, one could decide to pursue the path of darkness. Murdering\n" +
                  "    players and bosses alike as they continue the path of becoming the strongest.\n" +
                  "  - However, to be considered the pinnacle of strength in mind and body alike, one\n" +
                  "    must walk every path; obtaining glory in both crafting and combat and claiming\n" +
                  "    a seat among the Overlords.\n"
                : "  - " + String.join("\n  - ", WEB_LORE) + "\n");

        // Create the file, then load it and save it again twice, as the plugin of the reporter does on every start
        for (int round = 0; round < 3; round++) {
            final YamlFile yamlFile = new YamlFile(file);
            yamlFile.createOrLoadWithComments();
            ((SimpleYamlImplementation) yamlFile.getImplementation()).getDumperOptions().setSplitLines(splitLines);
            yamlFile.options().commentFormatter().blockFormatter()
                    .prefix(DECORATION + "\n# ", YamlCommentFormatterConfiguration.DEFAULT_COMMENT_PREFIX)
                    .suffix("\n" + DECORATION);
            if (asDefault) {
                yamlFile.addDefault("WebLore", WEB_LORE);
                yamlFile.options().copyDefaults(true);
            } else {
                yamlFile.set("WebLore", WEB_LORE);
            }
            yamlFile.setComment("WebLore", "WebLore\nLore in the Web GUI");
            yamlFile.save();

            assertEquals(expected, read(file), "round " + round);

            final YamlFile readBack = new YamlFile(file);
            readBack.load();
            assertEquals(WEB_LORE, readBack.getStringList("WebLore"), "round " + round);
        }
    }

    @Test
    void issue78LiteralListElements() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.set("WebLore", WEB_LORE, QuoteStyle.LITERAL);
        yamlFile.setComment("WebLore", "WebLore");

        final String saved = yamlFile.saveToString();
        assertEquals("# WebLore\nWebLore:\n  - |-\n    " + String.join("\n  - |-\n    ", WEB_LORE) + "\n", saved);

        final YamlFile readBack = load(saved);
        assertEquals(WEB_LORE, readBack.getStringList("WebLore"));

        // The quote style of a value is not kept when it is loaded
        final String savedAgain = readBack.saveToString();
        assertEquals(WEB_LORE, load(savedAgain).getStringList("WebLore"));
        assertTrue(savedAgain.startsWith("# WebLore\nWebLore:\n  - Recruits"), savedAgain);
    }

    // ------------------------------------------------------------------------------------------------ #79

    @Test
    void issue79OriginalFile() throws IOException {
        final String content = "test:\n- \"&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8 offers\"\n";

        final YamlFile withComments = load(content);

        assertEquals(YamlFile.loadConfigurationFromString(content, false).saveToString(), withComments.saveToString());
        assertEquals(Collections.singletonList("&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8 offers"),
                withComments.getStringList("test"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8 offers",
            "&8%plugi_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8 offers",
            "&8%plugin_so-sum%&8 in &8%plugin_so-count%&8 offers",
            "abcd&8%plugin_so-sum_{cat}_{sub-cat}%&8 in &8%plugin_so-count_{cat}_{sub-cat}%&8 offers",
            "&8%plugin_so-sum_%cat%_%sub-cat%%&8 in &8%plugin_so-count_%cat%_%sub-cat%%&8 offers",
            "&8%plugin_so-sum_cat%_%sub-cat%%&8 in &8%plugin_so-count_%cat%_%sub-cat%%&8 offers",
            "%plugin_so-sum_{cat}_{sub-cat}% in %plugin_so-count_{cat}_{sub-cat}% offers",
    })
    void issue79ListElements(final String value) throws IOException {
        for (final QuoteStyle quoteStyle : new QuoteStyle[]{null, QuoteStyle.DOUBLE}) {
            final List<String> list = Collections.singletonList(value);

            final YamlFile plain = new YamlFile();
            final YamlFile withComments = new YamlFile();
            withComments.options().useComments(true);
            if (quoteStyle == null) {
                plain.set("test", list);
                withComments.set("test", list);
            } else {
                plain.set("test", list, quoteStyle);
                withComments.set("test", list, quoteStyle);
            }

            final String saved = withComments.saveToString();
            assertEquals(plain.saveToString(), saved, "useComments with " + quoteStyle);

            final YamlFile readBack = load(saved);
            assertEquals(list, readBack.getStringList("test"), "read back with " + quoteStyle);
            assertEquals(YamlFile.loadConfigurationFromString(saved, false).saveToString(), readBack.saveToString(),
                    "load and loadWithComments with " + quoteStyle);
        }
    }

    @ParameterizedTest
    @ValueSource(ints = {10, 100})
    void issue79Width(final int width) throws IOException {
        final String value = "&8%plugin_so-sum_%cat%_%sub-cat%%&8 in &8%plugin_so-count_%cat%_%sub-cat%%&8 offers";

        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("test", Collections.singletonList(value), QuoteStyle.DOUBLE);
        final String saved = yamlFile.saveToString();

        for (final boolean useComments : new boolean[]{false, true}) {
            final DumperOptions dumperOptions = new DumperOptions();
            dumperOptions.setWidth(width);
            final YamlFile other = new YamlFile(new SimpleYamlImplementation(new LoaderOptions(), dumperOptions));
            other.options().useComments(useComments);
            other.loadFromString(saved);

            final String output = other.saveToString();
            assertEquals(Collections.singletonList(value), YamlFile.loadConfigurationFromString(output, false).getStringList("test"),
                    "useComments " + useComments + ":\n" + output);
        }
    }

    // ------------------------------------------------------------------------------------------------ #83

    @Test
    void issue83NullSideFormatter() {
        final IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> new YamlCommentFormatter(new YamlCommentFormatterConfiguration(), null));
        assertTrue(exception.getMessage().contains("sideFormatter"), exception.getMessage());
    }

    // ------------------------------------------------------------------------------------------------ #84

    private static final String ISSUE_84_OUTPUT =
            "test:\n" +
            "  # the list\n" +
            "  list:\n" +
            "    # the first element\n" +
            "      # comment 0\n" +
            "    - key0: val0\n" +
            "      # comment 1\n" +
            "      key1: val1\n" +
            "      # comment 2\n" +
            "      key2: val2\n" +
            "      # comment 3\n" +
            "      key3: val3\n";

    private static void assertIssue84Comments(final YamlFile yamlFile) {
        assertEquals("the list", yamlFile.getComment("test.list"));
        assertEquals("the first element", yamlFile.getComment("test.list[0]"));
        assertNull(yamlFile.getComment("test.list[0]", CommentType.SIDE));
        for (int k = 0; k < 4; k++) {
            assertEquals("comment " + k, yamlFile.getComment("test.list[0].key" + k), "key" + k);
        }
    }

    @Test
    void issue84SampleCode() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);

        final Map<String, Object> map = new LinkedHashMap<>();
        for (int k = 0; k < 4; k++) {
            map.put("key" + k, "val" + k);
        }
        yamlFile.set("test.list", Collections.singletonList(map));
        yamlFile.setComment("test.list", "the list");
        yamlFile.setComment("test.list[0]", "the first element");
        for (int k = 0; k < 4; k++) {
            yamlFile.setComment("test.list[0].key" + k, "comment " + k);
        }

        final String saved = yamlFile.saveToString();
        assertEquals(ISSUE_84_OUTPUT, saved);

        final YamlFile readBack = load(saved);
        assertIssue84Comments(readBack);
        assertEquals(saved, readBack.saveToString());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            // The two formats proposed in the expected output of the issue
            "test:\n  # the list\n  list:\n    # the first element\n    -\n      # comment 0\n      key0: val0\n      # comment 1\n      key1: val1\n      # comment 2\n      key2: val2\n      # comment 3\n      key3: val3\n",
            "test:\n  # the list\n  list:\n    # the first element\n    - # comment 0\n      key0: val0\n      # comment 1\n      key1: val1\n      # comment 2\n      key2: val2\n      # comment 3\n      key3: val3\n",
    })
    void issue84ExpectedOutputFormats(final String content) throws IOException {
        final YamlFile yamlFile = load(content);

        assertIssue84Comments(yamlFile);

        final String saved = yamlFile.saveToString();
        assertEquals(ISSUE_84_OUTPUT, saved);
        assertEquals(YamlFile.loadConfigurationFromString(content, false).getList("test.list"),
                YamlFile.loadConfigurationFromString(saved, false).getList("test.list"));
    }

    // ------------------------------------------------------------------------------------------------ #86

    @Test
    void issue86LineBreaksOfFiles() throws IOException {
        final YamlFile yamlFile = new YamlFile(this.dir.resolve("line-breaks.yml").toFile());
        yamlFile.setHeader("header");
        yamlFile.set("a.b", 1);
        yamlFile.setComment("a", "block\ncomment");
        yamlFile.setComment("a.b", "side", CommentType.SIDE);
        yamlFile.set("list", Arrays.asList("x", "y"));
        yamlFile.setComment("list[1]", "y comment");
        yamlFile.setFooter("footer");
        yamlFile.save();

        final String saved = read(yamlFile.getConfigurationFile());

        assertFalse(saved.contains("\r"), saved);
        assertEquals("# header\n\n# block\n# comment\na:\n  b: 1 # side\nlist:\n  - x\n  # y comment\n  - y\n# footer\n", saved);
    }

    // ------------------------------------------------------------------------------------------------ Negative indexing (1.8)

    @Test
    void negativeIndexComments() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.set("list", new ArrayList<>(Arrays.asList("a", "b", "c")));
        yamlFile.set("nested", Arrays.asList(Arrays.asList(1, 2), Arrays.asList(3, 4)));
        yamlFile.set("maps", Arrays.asList(Collections.singletonMap("k", "v0"), Collections.singletonMap("k", "v1")));

        assertEquals("c", yamlFile.get("list[-1]"));
        assertEquals("a", yamlFile.get("list[-3]"));
        assertNull(yamlFile.get("list[-4]"));
        assertEquals(4, yamlFile.get("nested[-1][-1]"));
        assertEquals("v1", yamlFile.get("maps[-1].k"));

        yamlFile.set("list[-1]", "z"); // appends, as in 1.8
        assertEquals(Arrays.asList("a", "b", "c", "z"), yamlFile.getStringList("list"));
        yamlFile.set("list[-1]", null); // removes the last element
        assertEquals(Arrays.asList("a", "b", "c"), yamlFile.getStringList("list"));
        yamlFile.set("list[-2]", "y");
        assertEquals(Arrays.asList("a", "y", "c"), yamlFile.getStringList("list"));

        yamlFile.setComment("list[-1]", "last");
        yamlFile.setComment("maps[-1].k", "last k");
        yamlFile.setComment("nested[-1][-1]", "four");
        assertEquals("last", yamlFile.getComment("list[2]"));

        final String saved = yamlFile.saveToString();
        assertTrue(saved.contains("# last\n  - c"), saved);

        final YamlFile readBack = load(saved);
        assertEquals("last", readBack.getComment("list[-1]"));
        assertEquals("last", readBack.getComment("list[2]"));
        assertEquals("last k", readBack.getComment("maps[-1].k"));
        assertEquals("last k", readBack.getComment("maps[1].k"));
        assertEquals("four", readBack.getComment("nested[-1][-1]"));
        assertEquals("four", readBack.getComment("nested[1][1]"));
        assertNull(readBack.getComment("list[-4]"));

        // The negative and the positive index of an element share the comment
        readBack.setComment("list[-1]", "changed");
        assertEquals("changed", readBack.getComment("list[2]"));
        final String savedAgain = readBack.saveToString();
        assertTrue(savedAgain.contains("# changed\n  - c"), savedAgain);
        assertFalse(savedAgain.contains("# last\n"), savedAgain);
    }

    // ------------------------------------------------------------------------------------------------ List elements

    @Test
    void listElementsInTheNextLine() throws IOException {
        final String content = "list:\n  # a comment\n  -\n    a\n  - # b side\n    b\n  -\n    # k comment\n    k: v\n";

        final YamlFile yamlFile = load(content);
        assertEquals("[a, b, {k=v}]", yamlFile.getList("list").toString());
        assertEquals("a comment", yamlFile.getComment("list[0]"));
        assertEquals("b side", yamlFile.getComment("list[1]"));
        assertEquals("k comment", yamlFile.getComment("list[2].k"));

        final String saved = yamlFile.saveToString();
        assertEquals("list:\n  # a comment\n  - a\n  # b side\n  - b\n    # k comment\n  - k: v\n", saved);

        final YamlFile readBack = load(saved);
        assertEquals("[a, b, {k=v}]", readBack.getList("list").toString(), "no null elements");
        assertEquals("a comment", readBack.getComment("list[0]"));
        assertEquals("b side", readBack.getComment("list[1]"));
        assertEquals("k comment", readBack.getComment("list[2].k"));
        assertEquals(saved, readBack.saveToString());
    }

    @Test
    void indexCommentIsNotFromAnotherElement() throws IOException {
        final YamlFile yamlFile = load("list:\n  # c0\n  - k: a\n  - k: b\n  - k: c\n");

        assertEquals("c0", yamlFile.getComment("list[0]"));
        assertNull(yamlFile.getComment("list[2]"));
        assertNull(yamlFile.getComment("list[2].k"));
        assertNull(yamlFile.getComment("list[5]"));
        assertNull(yamlFile.getComment("list[-5]"));
    }

    @Test
    void nestedListCommentsOnce() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.options().useComments(true);
        yamlFile.set("list", Arrays.asList(Arrays.asList("a", "b"), "d"));
        yamlFile.setComment("list[0]", "outer");
        yamlFile.setComment("list[0][0]", "a");
        yamlFile.setComment("list[0][0]", "side a", CommentType.SIDE);
        yamlFile.setComment("list[0][1]", "b");
        yamlFile.setComment("list[1]", "d");

        final String saved = yamlFile.saveToString();
        for (final String comment : new String[]{"# outer\n", "# a\n", "# b\n", "# d\n"}) {
            assertEquals(2, saved.split(comment, -1).length, comment + " once in:\n" + saved);
        }

        final YamlFile readBack = load(saved);
        assertEquals("[[a, b], d]", readBack.getList("list").toString());
        assertEquals("outer", readBack.getComment("list[0]"));
        assertEquals("a", readBack.getComment("list[0][0]"));
        assertEquals("side a", readBack.getComment("list[0][0]", CommentType.SIDE));
        assertEquals("b", readBack.getComment("list[0][1]"));
        assertEquals("d", readBack.getComment("list[1]"));
        assertEquals(saved, readBack.saveToString());
    }

    @Test
    void literalBlocksInListElements() throws IOException {
        final String content = "list:\n  # k comment\n  - k: |-\n      line1\n      # not a comment\n    j: b\n  - - |-\n      nested\n      # text\n    - x\nafter: 1\n";

        final YamlFile yamlFile = load(content);
        assertEquals("line1\n# not a comment", yamlFile.get("list[0].k"));
        assertEquals("b", yamlFile.get("list[0].j"));
        assertEquals("nested\n# text", yamlFile.get("list[1][0]"));
        assertEquals("x", yamlFile.get("list[1][1]"));
        assertEquals(1, yamlFile.getInt("after"));
        assertEquals("k comment", yamlFile.getComment("list[0]"));
        assertNull(yamlFile.getComment("list[0].k"));
        assertNull(yamlFile.getComment("list[1][0]"));

        final String saved = yamlFile.saveToString();
        assertEquals(saved, load(saved).saveToString());
    }
}
