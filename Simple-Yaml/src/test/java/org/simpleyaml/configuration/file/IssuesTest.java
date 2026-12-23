package org.simpleyaml.configuration.file;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.simpleyaml.configuration.Configuration;
import org.simpleyaml.configuration.ConfigurationSection;
import org.simpleyaml.configuration.MemoryConfiguration;
import org.simpleyaml.configuration.comments.CommentType;
import org.simpleyaml.configuration.comments.format.YamlCommentFormat;
import org.simpleyaml.configuration.comments.format.YamlCommentFormatter;
import org.simpleyaml.configuration.comments.format.YamlCommentFormatterConfiguration;
import org.simpleyaml.configuration.implementation.SimpleYamlImplementation;
import org.simpleyaml.configuration.implementation.api.QuoteStyle;
import org.simpleyaml.configuration.implementation.api.QuoteValue;
import org.simpleyaml.configuration.implementation.snakeyaml.SnakeYamlImplementation;
import org.simpleyaml.exceptions.InvalidConfigurationException;
import org.simpleyaml.utils.StringUtils;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Regression cases from the 1.8 series, using the reporters' examples where possible.
 */
class IssuesTest {

    @TempDir
    Path dir;

    private static YamlFile load(final String content) throws IOException {
        return YamlFile.loadConfigurationFromString(content, true);
    }

    private static String read(final File file) throws IOException {
        return new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
    }

    @Test
    void issue42HashInValueAndSideComment() throws IOException {
        String content = "test-comment: 'value' # comment\n" +
                "test-comment1: 'test# value2' # comment\n" +
                "test-comment2: \"test # value3\" # comment #2\n";

        for (int round = 0; round < 3; round++) {
            final YamlFile file = load(content);
            assertEquals("comment", file.getComment("test-comment", CommentType.SIDE));
            assertEquals("test# value2", file.getString("test-comment1"));
            assertEquals("comment", file.getComment("test-comment1", CommentType.SIDE));
            assertEquals("test # value3", file.getString("test-comment2"));
            assertEquals("comment #2", file.getComment("test-comment2", CommentType.SIDE));
            content = file.saveToString();
        }
    }

    @Test
    void issue50QuoteStringsAndListsWithoutQuotingKeys() throws IOException {
        final YamlFile file = new YamlFile();
        file.options().quoteStyleDefaults().setQuoteStyle(String.class, QuoteStyle.DOUBLE);
        file.options().quoteStyleDefaults().setQuoteStyle(List.class, QuoteStyle.DOUBLE);
        file.set("language", "EN");
        file.set("string-list", Arrays.asList("Hello", "World"));
        file.set("override", "text", QuoteStyle.SINGLE);
        file.set("update-notification", true);

        assertEquals("language: \"EN\"\nstring-list:\n  - \"Hello\"\n  - \"World\"\n" +
                "override: 'text'\nupdate-notification: true\n", file.saveToString());
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void issues53And60HeaderDoesNotBecomeFirstKeyComment(final boolean withComment) throws IOException {
        final String header = "######################\n##  HEADER COMMENT  ##\n######################";
        final String content = header + "\n\n" + (withComment ? "# check update\n" : "") + "check_update: true\n";
        String saved = content;
        for (int round = 0; round < 2; round++) {
            final YamlFile file = load(saved);
            assertEquals(header, file.getHeader());
            assertEquals(withComment ? "check update" : null, file.getComment("check_update"));
            saved = file.saveToString();
            assertEquals(content, saved);
        }
    }

    @Test
    void issue56IndentEveryLineOfNestedComment() throws IOException {
        final YamlFile file = new YamlFile();
        final String comment = "Synchronize config.yml\nThis overrides the storage setting";
        file.path("sync").comment("File synchronization")
                .path("sync-config").set(true).comment(comment, YamlCommentFormat.BLANK_LINE);

        final String saved = file.saveToString();
        assertTrue(saved.endsWith("\n  # Synchronize config.yml\n" +
                "  # This overrides the storage setting\n  sync-config: true\n"), saved);
        assertEquals(comment, load(saved).getComment("sync.sync-config"));
    }

    @Test
    void issue63NumericStringsAndMultilineListElement() throws IOException {
        final List<String> values = Arrays.asList("749", "1912", "11180 snowballs 25/1\n7 each, 942 candy block", "890");
        final YamlFile file = new YamlFile();
        file.set("months.1", values);

        final YamlFile saved = load(file.saveToString());
        assertEquals(values, saved.getList("months.1"));
        assertEquals(values, load(saved.saveToString()).getList("months.1"));
    }

    @Test
    void issue64SaveOnlyDefaultsAfterCreateOrLoad() throws IOException {
        final File target = this.dir.resolve("defaults.yml").toFile();
        final YamlFile file = new YamlFile(target);
        file.createOrLoad();
        file.addDefault("default", "test");
        file.save();

        final String saved = read(target);
        assertEquals("default: test\n", saved);
        assertEquals("test", load(saved).getString("default"));
    }

    @Test
    void issue65QuotedDefault() throws IOException {
        final YamlFile file = new YamlFile();
        file.addDefault("default", new QuoteValue<>("test", QuoteStyle.DOUBLE));
        assertEquals("default: \"test\"\n", file.saveToString());
    }

    @Test
    void issue75NestedDefaultsPreserveConfiguredValues() throws IOException {
        final YamlFile file = load("Database:\n  Type: Postgres\n");
        file.addDefault("Database.Type", "H2");
        file.addDefault("Database.Address", "127.0.0.1");

        final YamlFile saved = load(file.saveToString());
        assertEquals("Postgres", saved.getString("Database.Type"));
        assertEquals("127.0.0.1", saved.getString("Database.Address"));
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
    void issue78WrappedQuotedListInSectionDefaults() throws IOException {
        // A trailing space forces SnakeYAML to quote the element even when it wraps.
        final List<String> lore = Arrays.asList(WEB_LORE.get(0) + " ", WEB_LORE.get(1));
        final YamlFile file = new YamlFile();
        file.createSection("rank1").addDefault("WebLore", lore);
        file.setComment("rank1.WebLore", "WebLore");

        final YamlFile saved = load(file.saveToString());
        assertEquals(lore, saved.getStringList("rank1.WebLore"));
        assertEquals("WebLore", saved.getComment("rank1.WebLore"));
        assertEquals(lore, load(saved.saveToString()).getStringList("rank1.WebLore"));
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

    @ParameterizedTest
    @EnumSource(YamlCommentFormat.class)
    void commentFormatsAreThreadSafe(final YamlCommentFormat format) throws Exception {
        final Callable<String> save = () -> {
            final YamlFile yamlFile = new YamlFile();
            yamlFile.setCommentFormat(format);
            for (int i = 0; i < 20; i++) {
                yamlFile.set("key" + i + ".child", i);
                yamlFile.setComment("key" + i, "block");
                yamlFile.setComment("key" + i + ".child", "side", CommentType.SIDE);
                // The formatter used for a single comment is shared by all the files
                yamlFile.setComment("key" + i + ".child", "child", format);
                yamlFile.set("other" + i, i);
                yamlFile.setComment("other" + i, "block", format);
                yamlFile.setComment("other" + i, "side", CommentType.SIDE, format);
            }
            return yamlFile.saveToString();
        };
        final String expected = save.call();

        final ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            for (final Future<String> saved : executor.invokeAll(Collections.nCopies(400, save))) {
                assertEquals(expected, saved.get());
            }
        } finally {
            executor.shutdownNow();
        }
        assertEquals(expected, save.call(), "The format changed after using it");
    }

    @Test
    void commentFormatterIsNotSharedBetweenFiles() throws IOException {
        for (final YamlCommentFormat format : YamlCommentFormat.values()) {
            final YamlFile custom = new YamlFile();
            final YamlFile other = new YamlFile();
            if (format != YamlCommentFormat.DEFAULT) {
                custom.setCommentFormat(format);
                other.setCommentFormat(format);
            }
            assertEquals(format.commentFormatter(), custom.options().commentFormatter());
            assertSame(custom.options().commentFormatter(), custom.options().commentFormatter());
            assertNotSame(format.commentFormatter(), custom.options().commentFormatter());

            custom.options().commentFormatter().stripPrefix(false).trim(false);
            custom.options().commentFormatter().blockFormatter().prefix("## ").suffix("\n##");
            custom.options().commentFormatter().sideFormatter().prefix("  ## ");

            for (final YamlFile yamlFile : new YamlFile[]{custom, other}) {
                yamlFile.set("key", 1);
                yamlFile.setComment("key", "block");
                yamlFile.setComment("key", "side", CommentType.SIDE);
            }
            assertTrue(custom.saveToString().startsWith("## block\n##\nkey: 1"), custom.saveToString());
            assertFalse(other.saveToString().contains("##"), other.saveToString());
        }
    }

    @Test
    void changesToASharedFormatApplyToNewFiles() throws IOException {
        try {
            YamlCommentFormat.DEFAULT.commentFormatter().blockFormatter().prefix("#~ ").suffix("\n#~");

            final YamlFile yamlFile = new YamlFile();
            yamlFile.set("key", 1);
            yamlFile.setComment("key", "comment");
            assertEquals("#~ comment\n#~\nkey: 1\n", yamlFile.saveToString());
        } finally {
            YamlCommentFormat.reset();
        }

        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("key", 1);
        yamlFile.setComment("key", "comment");
        assertEquals("# comment\nkey: 1\n", yamlFile.saveToString());
    }

    @ParameterizedTest
    @CsvSource({"false,false", "false,true", "true,false", "true,true"})
    void loadRemovesPreviousValues(final boolean snakeYaml, final boolean withComments) throws IOException {
        final File file = this.dir.resolve("reload.yml").toFile();
        final String content = "# Comment\nkept: 1\nsection:\n  a: 1\n";
        Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));

        final YamlFile yamlFile = snakeYaml ? new YamlFile(new SnakeYamlImplementation()) : new YamlFile();
        yamlFile.setConfigurationFile(file);
        yamlFile.options().useComments(withComments).indent(4);
        yamlFile.addDefault("default", true);
        yamlFile.load();

        yamlFile.set("kept", 2);
        yamlFile.set("added", 1);
        yamlFile.set("section.b", 1);
        yamlFile.set("new.section", 1);
        yamlFile.load();

        assertEquals(1, yamlFile.getInt("kept"));
        assertFalse(yamlFile.contains("added"));
        assertFalse(yamlFile.contains("section.b"));
        assertFalse(yamlFile.contains("new"));

        // Settings and defaults are kept
        assertTrue(yamlFile.getBoolean("default"));
        assertEquals(4, yamlFile.options().indent());
        assertEquals("default: true\n" + (withComments ? "# Comment\n" : "") + "kept: 1\nsection:\n    a: 1\n", yamlFile.saveToString());

        yamlFile.loadFromString("");
        assertTrue(yamlFile.isEmpty());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void failedLoadKeepsPreviousValues(final boolean snakeYaml) throws IOException {
        final YamlFile yamlFile = snakeYaml ? new YamlFile(new SnakeYamlImplementation()) : new YamlFile();
        yamlFile.loadFromString("section:\n  a: 1\nlist: [1, 2]\n");
        yamlFile.set("added", 1);

        for (final String invalid : new String[]{"section: {a: 2", "- not\n- a map\n", "scalar", "new: 1\ninvalid: !!java.util.UUID x\n"}) {
            assertThrows(InvalidConfigurationException.class, () -> yamlFile.loadFromString(invalid), invalid);
            assertEquals("section:\n  a: 1\nlist:\n  - 1\n  - 2\nadded: 1\n", yamlFile.dump(), invalid);
        }
        assertThrows(IOException.class, () -> yamlFile.load(new File(this.dir.toFile(), "missing.yml")));
        assertEquals(1, yamlFile.getInt("section.a"));
    }

    @Test
    void readingDefaultsDoesNotCreateSections() throws IOException {
        final YamlFile yamlFile = load("key: 1\n");
        yamlFile.addDefault("a.b.c", 2);
        yamlFile.addDefault("a.list", Arrays.asList("x", "y"));
        yamlFile.options().copyDefaults(false);

        assertEquals(2, yamlFile.getInt("a.b.c"));
        assertEquals(3, yamlFile.getInt("a.b.other", 3));
        assertEquals(4, yamlFile.get("a.b.c", 4));
        assertEquals("y", yamlFile.getString("a.list[1]"));
        assertEquals(Arrays.asList("x", "y"), yamlFile.getStringList("a.list"));
        assertTrue(yamlFile.contains("a.b.c"));
        assertTrue(yamlFile.isConfigurationSection("a.b"));
        assertFalse(yamlFile.isSet("a.b.c"));
        assertFalse(yamlFile.isSet("a"));

        assertEquals(Collections.singleton("key"), yamlFile.getKeys(true));
        assertEquals("key: 1\n", yamlFile.saveToString());

        // Writing still creates the sections
        yamlFile.set("a.b.d", 5);
        assertEquals(2, yamlFile.getInt("a.b.c"));
        assertEquals(5, yamlFile.getInt("a.b.d"));
        assertEquals("key: 1\na:\n  b:\n    d: 5\n", yamlFile.saveToString());

        yamlFile.createSection("a.section").set("e", 6);
        yamlFile.getConfigurationSection("a.b").set("f", 7);
        assertEquals("key: 1\na:\n  b:\n    d: 5\n    f: 7\n  section:\n    e: 6\n", yamlFile.saveToString());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void writingInsideDefaultMapsKeepsTheDefaults(final boolean copyDefaults) throws IOException {
        for (final String path : new String[]{"map", "section.map"}) {
            final Map<String, Object> inner = new LinkedHashMap<>(Collections.singletonMap("a", 1));
            final Map<String, Object> map = new LinkedHashMap<>();
            map.put("x", 1);
            map.put("inner", inner);

            final YamlFile yamlFile = new YamlFile();
            yamlFile.addDefault(path, map);
            yamlFile.options().copyDefaults(copyDefaults);

            yamlFile.set(path + ".missing", null);
            yamlFile.set(path + ".missing.key", null);
            assertTrue(yamlFile.isEmpty());

            yamlFile.set(path + ".y", 2);
            yamlFile.set(path + ".inner.b", 3);
            yamlFile.set(path + ".new.key", 4);
            yamlFile.set(path + ".x", null);

            assertEquals("{x=1, inner={a=1}}", map.toString());
            assertEquals("{inner={a=1, b=3}, y=2, new={key=4}}", yamlFile.get(path).toString());

            final YamlFile saved = load(yamlFile.saveToString());
            assertFalse(saved.contains(path + ".x"));
            assertEquals(1, saved.getInt(path + ".inner.a"));
            assertEquals(3, saved.getInt(path + ".inner.b"));
            assertEquals(2, saved.getInt(path + ".y"));
            assertEquals(4, saved.getInt(path + ".new.key"));
        }
    }

    @Test
    void removingADefaultMapKeyDoesNotChangeTheDefaults() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.addDefault("section.map", new LinkedHashMap<>(Collections.singletonMap("x", 1)));
        yamlFile.addDefault("section.map.y", 2);
        yamlFile.options().copyDefaults(false);

        yamlFile.set("section.map.x", null);

        assertEquals("section:\n  map:\n    y: 2\n", yamlFile.saveToString());
        assertEquals("{x=1, y=2}", yamlFile.getDefaults().get("section.map").toString());
    }

    @Test
    void newKeysInsideMaps() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("map", new LinkedHashMap<>(Collections.singletonMap("x", 1)));
        yamlFile.set("list", new ArrayList<>(Collections.singletonList(new LinkedHashMap<>(Collections.singletonMap("x", 1)))));

        yamlFile.set("map.a.b.c", 2);
        yamlFile.set("list[0].a.b.c", 3);
        yamlFile.set("list[1].a.b", 4); // out of bounds
        yamlFile.set("map.missing.key", null);
        yamlFile.set("list[0].missing.key", null);

        assertEquals("{x=1, a={b={c=2}}}", yamlFile.get("map").toString());
        assertEquals("[{x=1, a={b={c=3}}}]", yamlFile.getList("list").toString());
        assertEquals(2, load(yamlFile.saveToString()).getInt("map.a.b.c"));
    }

    @Test
    void removingAMissingKeyDoesNotCreateSections() throws IOException {
        final YamlFile yamlFile = load("key: 1\nsection:\n  a: 1\n");
        yamlFile.addDefault("default.a.b", 1);
        yamlFile.options().copyDefaults(false);

        for (final String path : new String[]{"missing", "missing.a", "missing.a.b", "section.b.c", "key.a", "default.a.b", "default.c.d"}) {
            yamlFile.set(path, null);
            assertEquals("key: 1\nsection:\n  a: 1\n", yamlFile.saveToString(), path);
        }
    }

    @Test
    void readQuotedValuesFromSections() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("section.text", "a", QuoteStyle.DOUBLE);
        yamlFile.set("section.number", 5, QuoteStyle.DOUBLE);
        yamlFile.set("section.list", new ArrayList<>(Arrays.asList("a", "b")), QuoteStyle.SINGLE);
        yamlFile.options().quoteStyleDefaults().setQuoteStyle(String.class, QuoteStyle.DOUBLE);
        yamlFile.set("section.inner.text", "b");

        final ConfigurationSection section = yamlFile.getSection("section");
        assertEquals("a", section.getString("text"));
        assertEquals("a", section.get("text"));
        assertTrue(section.isString("text"));
        assertEquals("a", section.getObject("text", String.class));
        assertEquals(5, section.getInt("number"));
        assertTrue(section.isInt("number"));
        assertEquals("b", section.getString("inner.text"));
        assertEquals("b", section.getSection("inner").getString("text"));
        assertEquals(Arrays.asList("a", "b"), section.getStringList("list"));
        assertEquals("b", section.getString("list[1]"));
        assertEquals("b", yamlFile.getString("section.list[1]"));
        assertEquals("a", section.getMapValues(false).get("text"));
        assertEquals(Collections.singletonMap("text", "b"), section.getMapValues(false).get("inner"));

        yamlFile.set("section.list[0]", "c", QuoteStyle.SINGLE);
        assertEquals("section:\n  text: \"a\"\n  number: !!int \"5\"\n  list:\n    - 'c'\n    - 'b'\n  inner:\n    text: \"b\"\n", yamlFile.saveToString());
    }

    @ParameterizedTest
    @ValueSource(strings = {"key", "section.key"})
    void readQuotedDefaultValues(final String path) throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.addDefault(path, new QuoteValue<>("a", QuoteStyle.DOUBLE));
        yamlFile.addDefault(path + "-number", new QuoteValue<>(5, QuoteStyle.DOUBLE));
        yamlFile.addDefault(path + "-list", new QuoteValue<>(Arrays.asList("a", "b"), QuoteStyle.DOUBLE));

        assertEquals("a", yamlFile.getString(path));
        assertEquals("a", yamlFile.getObject(path, String.class));
        assertEquals(5, yamlFile.getInt(path + "-number"));
        assertEquals(Arrays.asList("a", "b"), yamlFile.getStringList(path + "-list"));
        assertEquals("b", yamlFile.getString(path + "-list[1]"));
        if (path.startsWith("section.")) {
            assertEquals("a", yamlFile.getSection("section").getString("key"));
        }
        assertTrue(yamlFile.saveToString().contains("key: \"a\"\n"), yamlFile.saveToString());
    }

    @Test
    void readQuotedListElements() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("list", new ArrayList<>(Arrays.asList("a", "b")));
        yamlFile.set("list[0]", "c", QuoteStyle.DOUBLE);
        yamlFile.set("numbers", new ArrayList<>(Arrays.asList(1, 2)));
        yamlFile.set("numbers[-1]", 3, QuoteStyle.DOUBLE);
        yamlFile.set("map", new LinkedHashMap<>(Collections.singletonMap("list", new QuoteValue<>(Arrays.asList("x", "y"), QuoteStyle.DOUBLE))));

        assertEquals(Arrays.asList("c", "b"), yamlFile.getStringList("list"));
        assertEquals(Arrays.asList(1, 2, 3), yamlFile.getIntegerList("numbers"));
        assertEquals(Arrays.asList(1L, 2L, 3L), yamlFile.getLongList("numbers"));
        assertEquals("y", yamlFile.getString("map.list[1]"));
        assertEquals("list:\n  - \"c\"\n  - b\nnumbers:\n  - 1\n  - 2\n  - !!int \"3\"\nmap:\n  list:\n    - \"x\"\n    - \"y\"\n", yamlFile.saveToString());

        // The list is not copied, so it can still be changed
        assertSame(yamlFile.getList("list"), yamlFile.getList("list"));
    }

    @Test
    void quotedValuesKeepTheirStyleAndNulls() throws IOException {
        for (final Configuration source : new Configuration[]{new MemoryConfiguration(), new YamlConfiguration()}) {
            source.set("a", new QuoteValue<>("text", QuoteStyle.DOUBLE));
            source.set("section.b", new QuoteValue<>("text", QuoteStyle.SINGLE));
            source.set("section.empty", new QuoteValue<>(null, QuoteStyle.PLAIN));

            final YamlFile yamlFile = new YamlFile();
            yamlFile.addDefaults(source);
            assertEquals("a: \"text\"\nsection:\n  b: 'text'\n  empty:\n", yamlFile.saveToString().replace("empty: \n", "empty:\n"));

            final Map<String, Object> section = new LinkedHashMap<>();
            section.put("b", "text");
            section.put("empty", null);
            final Map<String, Object> values = new LinkedHashMap<>();
            values.put("a", "text");
            values.put("section", section);
            assertEquals(values, yamlFile.getMapValues(false));
            assertEquals(values.toString(), yamlFile.getMapValues(false).toString(), "The order of the keys is not kept");
        }
    }
}
