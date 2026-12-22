package org.simpleyaml.configuration.file;

import org.hamcrest.MatcherAssert;
import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsNot;
import org.hamcrest.core.IsNull;
import org.hamcrest.core.IsSame;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.simpleyaml.configuration.MemoryConfiguration;
import org.llorllale.cactoos.matchers.IsTrue;
import org.simpleyaml.configuration.comments.CommentType;
import org.simpleyaml.configuration.comments.KeyTree;
import org.simpleyaml.configuration.comments.format.YamlCommentFormat;
import org.simpleyaml.configuration.comments.format.YamlCommentFormatter;
import org.simpleyaml.configuration.comments.format.YamlCommentFormatterConfiguration;
import org.simpleyaml.configuration.comments.format.YamlHeaderFormatter;
import org.simpleyaml.configuration.implementation.api.QuoteStyle;
import org.simpleyaml.configuration.serialization.ConfigurationSerialization;
import org.simpleyaml.examples.Person;
import org.simpleyaml.utils.StringUtils;
import org.simpleyaml.utils.TestResources;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.StringWriter;
import java.net.URISyntaxException;
import java.util.*;

class YamlFileTest {

    @Test
    @SuppressWarnings("deprecation")
    void load() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test.yml"));
        final String content = TestResources.testContent();
        yamlFile.load();
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile.load(new File(TestResources.getResourceURI("test.yml")));
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile.load(TestResources.getResourceURL("test.yml").openStream());
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile.load(() -> TestResources.getResourceURL("test.yml").openStream());
        MatcherAssert.assertThat(
                "Couldn't load the file!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
    }
    
    @Test
    void loadWithFolderSpaces() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("folder with space/test.yml"));
        final String content = TestResources.testContent();
        yamlFile.load();
        MatcherAssert.assertThat(
                "Couldn't load the file!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
    }

    @Test
    @SuppressWarnings("deprecation")
    void loadConfiguration() throws Exception {
        YamlFile yamlFile = YamlFile.loadConfiguration(new File(TestResources.getResourceURI("test.yml")));
        final String content = TestResources.testContent();
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile = YamlFile.loadConfiguration(TestResources.getResourceInputStream("test.yml"));
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile = YamlFile.loadConfiguration(() -> TestResources.getResourceInputStream("test.yml"));
        MatcherAssert.assertThat(
                "Couldn't load the file!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
        yamlFile = YamlFile.loadConfigurationFromString(content);
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
    }

    @Test
    void loadWithComments() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.loadWithComments();
        MatcherAssert.assertThat(
            "Couldn't load the file with comments!",
            yamlFile.saveToString(),
            new IsEqual<>(TestResources.testComments())
        );
    }

    @Test
    @SuppressWarnings("deprecation")
    void loadConfigurationWithComments() throws Exception {
        YamlFile yamlFile = YamlFile.loadConfiguration(new File(TestResources.getResourceURI("test-comments.yml")), true);
        final String content = TestResources.testComments();
        MatcherAssert.assertThat(
            "Couldn't load the file with comments!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile = YamlFile.loadConfiguration(TestResources.getResourceInputStream("test-comments.yml"), true);
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
        yamlFile = YamlFile.loadConfiguration(() -> TestResources.getResourceInputStream("test-comments.yml"), true);
        MatcherAssert.assertThat(
                "Couldn't load the file!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
        yamlFile = YamlFile.loadConfigurationFromString(content, true);
        MatcherAssert.assertThat(
            "Couldn't load the file!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
    }

    @Test
    void createOrLoad() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        final String content = TestResources.testWithHeader();
        yamlFile.createOrLoad();
        MatcherAssert.assertThat(
            "Couldn't load the file with comments!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
    }

    @Test
    void createOrLoadWithComments() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        final String content = TestResources.testComments();
        yamlFile.createOrLoadWithComments();
        MatcherAssert.assertThat(
            "Couldn't load the file with comments!",
            yamlFile.saveToString(),
            new IsEqual<>(content)
        );
    }

    @Test
    void save() throws Exception {
        final File temp = TestResources.tempFile();
        //noinspection ResultOfMethodCallIgnored
        temp.delete();

        final YamlFile yamlFile = new YamlFile(temp);

        MatcherAssert.assertThat(
            "File already exists!",
            yamlFile.exists(),
            new IsNot<>(new IsTrue())
        );

        final String content = "number: 5\n";
        yamlFile.set("number", 5);

        yamlFile.save();
        yamlFile.save(temp);
        yamlFile.save(temp.getAbsolutePath());

        MatcherAssert.assertThat(
            "File has not being correctly saved!",
            TestResources.fileToStringUnix(yamlFile),
            new IsEqual<>(content)
        );
    }

    @Test
    void saveWithComments() throws Exception {
        final File temp = TestResources.tempFile();
        //noinspection ResultOfMethodCallIgnored
        temp.delete();

        final YamlFile yamlFile = new YamlFile(temp);

        MatcherAssert.assertThat(
            "File already exists!",
            yamlFile.exists(),
            new IsNot<>(new IsTrue())
        );

        final String content = "# Test\n" +
            "number: 5 # Side\n";

        yamlFile.set("number", 5);
        yamlFile.setComment("number", "Test");
        yamlFile.setComment("number", "Side", CommentType.SIDE);

        yamlFile.save();

        MatcherAssert.assertThat(
            "File has not being correctly saved with comments!",
            TestResources.fileToStringUnix(yamlFile),
            new IsEqual<>(content)
        );
    }

    @Test
    void saveDefaults() throws Exception {
        final File temp = TestResources.tempFile();
        //noinspection ResultOfMethodCallIgnored
        temp.delete();

        final YamlFile yamlFile = new YamlFile(temp);

        MatcherAssert.assertThat(
                "File already exists!",
                yamlFile.exists(),
                new IsNot<>(new IsTrue())
        );

        final String content = "number: 5\n";
        yamlFile.addDefault("number", 5);

        yamlFile.save();

        MatcherAssert.assertThat(
                "Defaults have not being correctly saved!",
                TestResources.fileToStringUnix(yamlFile),
                new IsEqual<>(content)
        );
    }

    @Test
    void fileToString() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test.yml"));
        final String content = TestResources.testContent();

        MatcherAssert.assertThat(
            "Couldn't get the content of the file (fileToString)!",
            TestResources.fileToStringUnix(yamlFile),
            new IsEqual<>(content)
        );

        yamlFile.load();
        yamlFile.set("test.number", 10);

        MatcherAssert.assertThat(
            "fileToString must not change until save!",
            TestResources.fileToStringUnix(yamlFile),
            new IsEqual<>(content)
        );

        final String newContent = "test:\n" +
            "  number: 10\n" +
            "  string: Hello world\n" +
            "  boolean: true\n" +
            "  list:\n" +
            "    - Each\n" +
            "    - word\n" +
            "    - will\n" +
            "    - be\n" +
            "    - in\n" +
            "    - a\n" +
            "    - separated\n" +
            "    - entry\n" +
            "math:\n" +
            "  pi: 3.141592653589793\n" +
            "timestamp:\n" +
            "  canonicalDate: 2020-07-04T13:18:04.458Z\n" +
            "  formattedDate: 04/07/2020 15:18:04\n";

        yamlFile.setConfigurationFile(TestResources.tempFile());
        yamlFile.save();

        MatcherAssert.assertThat(
            "Couldn't get the content of the file after save (fileToString)!",
            TestResources.fileToStringUnix(yamlFile),
            new IsEqual<>(newContent)
        );
    }

    @Test
    void saveToString() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test.yml"));
        yamlFile.load();
        final String content = TestResources.testContent();

        MatcherAssert.assertThat(
            "Couldn't get the content of the file (saveToString)!",
            yamlFile.saveToString(),
            new IsEqual<>(content));

        MatcherAssert.assertThat(
            "Couldn't get the content of the file (toString)!",
            yamlFile.toString(),
            new IsEqual<>(content));
    }

    @Test
    void saveToStringWithComments() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.loadWithComments();

        final String content = TestResources.testComments();

        MatcherAssert.assertThat(
            "Couldn't get the content of the file (saveToString)!",
            yamlFile.saveToString(),
            new IsEqual<>(content));
    }

    @Test
    void saveToStringWithComments2() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments2.yml"));
        yamlFile.loadWithComments();

        final String content = TestResources.fileToStringUnix(yamlFile);

        MatcherAssert.assertThat(
            "Couldn't get the content of the file (saveToString)!",
            yamlFile.saveToString(),
            new IsEqual<>(content));
    }

    @Test
    void saveToStringWithComments3() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments3.yml"));
        yamlFile.loadWithComments();

        final String content = TestResources.fileToStringUnix(yamlFile);

        MatcherAssert.assertThat(
            "Couldn't get the content of the file (saveToString)!",
            yamlFile.saveToString(),
            new IsEqual<>(content));
    }

    @Test
    void saveToStringWithComments4() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments4.yml"));
        yamlFile.loadWithComments();

        final String content = TestResources.testCommentsSpecial();

        MatcherAssert.assertThat(
                "Couldn't get the content of the file (saveToString)!",
                yamlFile.saveToString(),
                new IsEqual<>(content));
    }

    @Test
    void getComment() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
            "Couldn't parse the comments correctly!",
            yamlFile.getComment("test.string"),
            new IsEqual<>("Hello!")
        );

        MatcherAssert.assertThat(
                "Couldn't parse comments correctly!",
                yamlFile.getComment("test.list.entry"),
                new IsEqual<>("Comment on a list item")
        );

        MatcherAssert.assertThat(
            "Couldn't parse the side comments correctly!",
            yamlFile.getComment("test.list.entry", CommentType.SIDE),
            new IsEqual<>(":)")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("test.wrap"),
                new IsEqual<>("This is a\nmultiline comment")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the side comments correctly!",
                yamlFile.getComment("test.wrap", CommentType.SIDE),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("math", YamlCommentFormat.RAW),
                new IsEqual<>("\n# Wonderful numbers")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the side comments below correctly!",
                yamlFile.getComment("math.pi", CommentType.SIDE),
                new IsEqual<>("Side comment below")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the side comments below correctly!",
                yamlFile.getComment("math.pi", CommentType.SIDE, YamlCommentFormat.RAW),
                new IsEqual<>("\n# Side comment below")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("timestamp"),
                new IsEqual<>("Some timestamps")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("timestamp", YamlCommentFormat.RAW),
                new IsEqual<>("\n# Some timestamps")
        );
    }

    @Test
    void getCommentEdgeCases() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments4.yml"));
        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("test. wrap "),
                new IsEqual<>("Block #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("test. wrap ", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the values correctly!",
                yamlFile.getString("test. wrap "),
                new IsEqual<>(" # not a comment ")
        );

        yamlFile.getConfigurationSection("test").getKeys(false)
                .forEach((key) ->
                        MatcherAssert.assertThat(
                                "Side comment mismatch (test." + key + ")",
                                yamlFile.getComment("test." + key, CommentType.SIDE),
                                new IsEqual<>("Side #comment with # character")));

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("blank.empty", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character\nMultiple line side comment")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile.getComment("test.entries.entry'#''", CommentType.SIDE),
                new IsEqual<>(":)\ndangling comment")
        );

        final YamlFile yamlFile2 = new YamlFile();

        yamlFile2.path("wrap")
                .set(" # not a comment", QuoteStyle.PLAIN)
                .commentSide("Side #comment with # character");

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.getComment("wrap", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the values correctly!",
                yamlFile2.getString("wrap"),
                new IsEqual<>(" # not a comment")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.saveToString(),
                new IsEqual<>("wrap: ' # not a comment' # Side #comment with # character\n"));

        yamlFile2.remove("wrap");

        yamlFile2.path("null")
                .commentSide("# Side #comment with # character")
                .set(null, QuoteStyle.SINGLE);

        String tagContents = "'null': !!null '' # Side #comment with # character\n";

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.getComment("null", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the values correctly!",
                yamlFile2.getString("null"),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.saveToString(),
                new IsEqual<>(tagContents));

        yamlFile2.loadFromString(tagContents);

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.getComment("null", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the values correctly!",
                yamlFile2.getString("null"),
                new IsNull<>()
        );

        yamlFile2.remove("null");

        yamlFile2.options().quoteStyleDefaults().setQuoteStyle(Integer.class, QuoteStyle.SINGLE);

        yamlFile2.path("i").set(1).commentSide("Side #comment with # character");

        tagContents = "i: !!int '1' # Side #comment with # character\n";

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.getComment("i", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the values correctly!",
                yamlFile2.getInt("i"),
                new IsEqual<>(1)
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.saveToString(),
                new IsEqual<>(tagContents));

        yamlFile2.loadFromString(tagContents);

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.getComment("i", CommentType.SIDE),
                new IsEqual<>("Side #comment with # character")
        );

        MatcherAssert.assertThat(
                "Couldn't parse the values correctly!",
                yamlFile2.getInt("i"),
                new IsEqual<>(1)
        );

        MatcherAssert.assertThat(
                "Couldn't parse the comments correctly!",
                yamlFile2.saveToString(),
                new IsEqual<>(tagContents));
    }

    @Test
    void loadWithTag() throws IOException {
        final YamlFile configuration = new YamlFile();
        configuration.loadFromString("tag: !!str ' # not a comment'\n");

        MatcherAssert.assertThat(
                "Comments are wrong!",
                configuration.getComment("tag", CommentType.SIDE),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Value is wrong!",
                configuration.get("tag"),
                new IsEqual<>(" # not a comment")
        );
    }

    @Test
    void setComment() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.loadWithComments();

        yamlFile.setComment("test.string", "Edited hello comment!");
        yamlFile.setComment("test.string", "Edited hello side comment!", CommentType.SIDE);

        MatcherAssert.assertThat(
            "Couldn't parse the comments correctly!",
            yamlFile.getComment("test.string"),
            new IsEqual<>("Edited hello comment!")
        );

        MatcherAssert.assertThat(
            "Couldn't parse the comments correctly!",
            yamlFile.getComment("test.string", CommentType.SIDE),
            new IsEqual<>("Edited hello side comment!")
        );
    }

    @Test
    void setCommentFormat() throws IOException {
        final YamlFile yamlFile = new YamlFile();

        MatcherAssert.assertThat(
                "Couldn't get the default comment formatter correctly!",
                yamlFile.options().commentFormatter(),
                new IsEqual<>(YamlCommentFormat.DEFAULT.commentFormatter())
        );

        yamlFile.path("first").set(1).comment("1");
        yamlFile.path("second").set(2).comment("2").commentSide("side");

        String contents = "# 1\nfirst: 1\n# 2\nsecond: 2 # side\n";

        MatcherAssert.assertThat(
                "Couldn't format the contents correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );

        MatcherAssert.assertThat(
                "Couldn't get the comment correctly!",
                yamlFile.getComment("first"),
                new IsEqual<>("1")
        );

        final YamlCommentFormatter customFormatter = new YamlCommentFormatter(new YamlCommentFormatterConfiguration("## "));
        yamlFile.setCommentFormat(customFormatter);

        MatcherAssert.assertThat(
                "Couldn't get the comment formatter correctly!",
                yamlFile.options().commentFormatter(),
                new IsSame<>(customFormatter)
        );

        yamlFile.path("first").set(1).comment("1");
        yamlFile.path("second").set(2).comment("2").commentSide("side");

        contents = "## 1\nfirst: 1\n## 2\nsecond: 2 # side\n";

        MatcherAssert.assertThat(
                "Couldn't format the contents correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );

        MatcherAssert.assertThat(
                "Couldn't get the comment correctly!",
                yamlFile.getComment("first"),
                new IsEqual<>("1")
        );

        yamlFile.setCommentFormat(YamlCommentFormat.RAW);

        yamlFile.path("first").set(1).comment("#1");
        yamlFile.path("second").set(2).comment("\n#2").commentSide("#side");

        contents = "#1\nfirst: 1\n\n#2\nsecond: 2 #side\n";

        MatcherAssert.assertThat(
                "Couldn't format the contents correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );

        MatcherAssert.assertThat(
                "Couldn't get the comment correctly!",
                yamlFile.getComment("second"),
                new IsEqual<>("\n#2")
        );

        yamlFile.setCommentFormat(YamlCommentFormat.PRETTY);

        yamlFile.path("first").set(1).comment("1");
        yamlFile.path("second").set(2).comment("2").commentSide("side");

        contents = "# 1\nfirst: 1\n\n# 2\nsecond: 2 # side\n";

        MatcherAssert.assertThat(
                "Couldn't format the contents correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );

        MatcherAssert.assertThat(
                "Couldn't get the comment correctly!",
                yamlFile.getComment("second"),
                new IsEqual<>("2")
        );

        yamlFile.setCommentFormat(YamlCommentFormat.BLANK_LINE);

        yamlFile.path("first").set(1).comment("1");
        yamlFile.path("second").set(2).comment("2").commentSide("side");

        contents = "\n# 1\nfirst: 1\n\n# 2\nsecond: 2\n# side\n";

        MatcherAssert.assertThat(
                "Couldn't format the contents correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );

        MatcherAssert.assertThat(
                "Couldn't get the comment correctly!",
                yamlFile.getComment("second"),
                new IsEqual<>("\n2")
        );

        MatcherAssert.assertThat(
                "Couldn't get the comment correctly!",
                yamlFile.getComment("second", CommentType.SIDE),
                new IsEqual<>("\nside")
        );
    }

    @Test
    void setGetComment() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.loadWithComments();

        final String content = TestResources.fileToStringUnix(yamlFile);

        yamlFile.setCommentFormat(YamlCommentFormat.RAW);

        yamlFile.setComment("test", yamlFile.getComment("test"));
        yamlFile.setComment("math", yamlFile.getComment("math"));
        yamlFile.setComment("test.comment", yamlFile.getComment("test.comment"));
        yamlFile.setComment("test.comment", yamlFile.getComment("test.comment", CommentType.SIDE), CommentType.SIDE);
        yamlFile.setComment("test.list.entry", yamlFile.getComment("test.list.entry"));
        yamlFile.setComment("test.list.entry", yamlFile.getComment("test.list.entry", CommentType.SIDE), CommentType.SIDE);

        MatcherAssert.assertThat(
                "Couldn't set the comments correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(content)
        );
    }

    @Test
    void header() throws Exception {
        YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.load();

        MatcherAssert.assertThat(
                "Couldn't build the header correctly!",
                yamlFile.buildHeader(),
                new IsEqual<>(TestResources.testHeader())
        );

        // header without stripping # prefix and without the last blank line
        final String headerWithPrefix = TestResources.testHeader().trim();

        MatcherAssert.assertThat(
                "Couldn't get the options header correctly!",
                yamlFile.options().header(),
                new IsEqual<>(headerWithPrefix)
        );

        MatcherAssert.assertThat(
                "Couldn't get the header correctly!",
                yamlFile.getHeader(),
                new IsEqual<>(headerWithPrefix)
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly (loaded without comments)!",
                yamlFile.getComment("test"),
                new IsNull<>()
        );

        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Couldn't build the header correctly!",
                yamlFile.buildHeader(),
                new IsEqual<>(TestResources.testHeader())
        );

        MatcherAssert.assertThat(
                "Couldn't get the options header correctly!",
                yamlFile.options().header(),
                new IsEqual<>(headerWithPrefix)
        );

        MatcherAssert.assertThat(
                "Couldn't get the header correctly!",
                yamlFile.getHeader(),
                new IsEqual<>(headerWithPrefix)
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly!",
                yamlFile.getComment("test"),
                new IsEqual<>("Test comments")
        );

        final String headerSeparator = StringUtils.padding(20, '#');
        yamlFile.options().headerFormatter()
                .prefixFirst(headerSeparator).commentPrefix("##\t").commentSuffix("\t##").suffixLast(headerSeparator);

        final String newHeader = "New header\nSecond line";
        yamlFile.setHeader(newHeader);

        MatcherAssert.assertThat(
                "Couldn't get the options new header correctly!",
                yamlFile.options().header(),
                new IsEqual<>(newHeader)
        );

        MatcherAssert.assertThat(
                "Couldn't get the new header correctly!",
                yamlFile.getHeader(),
                new IsEqual<>(headerSeparator + "\n##\tNew header\t##\n##\tSecond line\t##\n" + headerSeparator)
        );

        yamlFile.options().headerFormatter(new YamlHeaderFormatter().stripPrefix(true));

        MatcherAssert.assertThat(
                "Couldn't get the options new header correctly!",
                yamlFile.options().header(),
                new IsEqual<>(newHeader)
        );

        MatcherAssert.assertThat(
                "Couldn't get the new header correctly!",
                yamlFile.getHeader(),
                new IsEqual<>(newHeader)
        );

        yamlFile.loadWithComments();

        // header stripping # prefix and without the last blank line
        final String headerStrip = "#####################\n" +
                "#  HEADER COMMENT  ##\n" +
                "#####################";

        MatcherAssert.assertThat(
                "Couldn't build the header correctly!",
                yamlFile.buildHeader(),
                new IsEqual<>(TestResources.testHeader())
        );

        MatcherAssert.assertThat(
                "Couldn't get the stripped header correctly!",
                yamlFile.getHeader(),
                new IsEqual<>(headerStrip)
        );

        MatcherAssert.assertThat(
                "Couldn't get the options header correctly!",
                yamlFile.options().header(),
                new IsEqual<>(headerWithPrefix)
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly!",
                yamlFile.getComment("test"),
                new IsEqual<>("Test comments")
        );
    }

    @Test
    void footer() throws Exception {
        YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Couldn't get the footer correctly!",
                yamlFile.getFooter(),
                new IsEqual<>("End")
        );

        yamlFile.setCommentFormat(YamlCommentFormat.RAW);

        MatcherAssert.assertThat(
                "Couldn't get the footer correctly!",
                yamlFile.getFooter(),
                new IsEqual<>("\n# End")
        );

        yamlFile.setConfigurationFile(TestResources.getResourceURI("test-comments4.yml"));
        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Couldn't get the footer correctly!",
                yamlFile.getFooter(),
                new IsEqual<>("\n" +
                        "# Multiline\n" +
                        "# footer with blank lines")
        );
    }

    @Test
    void headerEmptyRootComment() throws Exception {
        final String contents = TestResources.testHeader() +
                "root: This is a root key\n";

        YamlFile yamlFile = new YamlFile(TestResources.tempFile(contents));

        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Couldn't write to temporal file!",
                TestResources.fileToStringUnix(yamlFile),
                new IsEqual<>(contents)
        );

        MatcherAssert.assertThat(
                "Couldn't get the options header correctly!",
                yamlFile.options().header(),
                new IsEqual<>(TestResources.testHeader().trim())
        );

        MatcherAssert.assertThat(
                "Couldn't get the header correctly!",
                yamlFile.getHeader(),
                new IsEqual<>(TestResources.testHeader().trim())
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly!",
                yamlFile.getComment("root", YamlCommentFormat.RAW),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly!",
                yamlFile.getComment("[0]", YamlCommentFormat.RAW),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Couldn't save the header correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );

        yamlFile.setComment("root", ""); // empty comment (blank line)

        yamlFile.save();

        final String contentsEmptyComment = TestResources.testHeader() +
                "\nroot: This is a root key\n";

        yamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Couldn't get the options header correctly after save!",
                yamlFile.options().header(),
                new IsEqual<>(TestResources.testHeader().trim())
        );

        MatcherAssert.assertThat(
                "Couldn't get the header correctly after save!",
                yamlFile.getHeader(),
                new IsEqual<>(TestResources.testHeader().trim())
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly!",
                yamlFile.getComment("root", YamlCommentFormat.RAW),
                new IsEqual<>("")
        );

        MatcherAssert.assertThat(
                "Couldn't get the first key comment correctly!",
                yamlFile.getComment("[0]", YamlCommentFormat.RAW),
                new IsEqual<>("")
        );

        MatcherAssert.assertThat(
                "Couldn't save the header correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contentsEmptyComment)
        );
    }

    @Test
    void path() throws IOException {
        YamlFile yamlFile = new YamlFile();

        yamlFile.path("default").addDefault("default");
        yamlFile.path("test")
                .comment("Test comment", YamlCommentFormat.BLANK_LINE).commentSide("Side comment")
                .path("children")
                .blankLine()
                .path("child1")
                .addDefault(1).comment("Child comment").blankLine()
                .parent()
                .addDefault("child2", 2)
                .setChild("child3", 3);

        final String contents =
                "default: default\n" +
                "\n" +
                "# Test comment\n" +
                "test: # Side comment\n" +
                "  \n" +
                "  children:\n" +
                "    \n" +
                "    # Child comment\n" +
                "    child1: 1\n" +
                "    child2: 2\n" +
                "    child3: 3\n";

        MatcherAssert.assertThat(
                "Wrong current path!",
                yamlFile.path("test.children").getCurrentPath(),
                new IsEqual<>("test.children")
        );

        final YamlFileWrapper parent = yamlFile.path("test.children").parent();

        MatcherAssert.assertThat(
                "Wrong parent path!",
                parent,
                new IsNot<>(new IsNull<>())
        );

        MatcherAssert.assertThat(
                "Wrong parent path!",
                parent.getCurrentPath(),
                new IsEqual<>("test")
        );

        MatcherAssert.assertThat(
                "Couldn't save the contents correctly!",
                yamlFile.saveToString(),
                new IsEqual<>(contents)
        );
    }

    @Test
    void exists() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.tempFile());

        MatcherAssert.assertThat(
            "The file couldn't be found!",
            yamlFile.exists(),
            new IsTrue()
        );

        yamlFile.deleteFile();

        MatcherAssert.assertThat(
            "The file still exists!",
            yamlFile.exists(),
            new IsNot<>(new IsTrue())
        );
    }

    @Test
    void createNewFile() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.tempFile());

        yamlFile.deleteFile();

        MatcherAssert.assertThat(
            "The file already exists!",
            yamlFile.exists(),
            new IsNot<>(new IsTrue())
        );

        yamlFile.createNewFile(false);

        MatcherAssert.assertThat(
            "The file couldn't be found!",
            yamlFile.exists(),
            new IsTrue()
        );
    }

    @Test
    void deleteFile() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.tempFile());
        yamlFile.createOrLoad();

        MatcherAssert.assertThat(
            "The file does not exists!",
            yamlFile.exists(),
            new IsTrue()
        );

        yamlFile.deleteFile();

        MatcherAssert.assertThat(
            "The file has not being deleted!",
            yamlFile.exists(),
            new IsNot<>(new IsTrue())
        );
    }

    @Test
    void getSize() throws URISyntaxException {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        final String content = TestResources.testComments();

        MatcherAssert.assertThat(
          "The file size is not correct!",
          yamlFile.getSize(),
          new IsEqual<>(((long) content.getBytes().length))
        );
    }

    @Test
    void getFilePath() throws URISyntaxException {
        final File file = new File(TestResources.getResourceURI("test.yml"));
        final YamlFile yamlFile = new YamlFile(file);

        MatcherAssert.assertThat(
            "Configuration file path is not the same!",
            yamlFile.getFilePath(),
            new IsEqual<>(file.getAbsolutePath()));
    }

    @Test
    void getConfigurationFile() throws URISyntaxException {
        final File file = new File(TestResources.getResourceURI("test.yml"));
        final YamlFile yamlFile = new YamlFile(file);

        MatcherAssert.assertThat(
            "Configuration file is not the same!",
            yamlFile.getConfigurationFile(),
            new IsSame<>(file));
    }

    @Test
    void setConfigurationFile() throws URISyntaxException {
        final File file = new File(TestResources.getResourceURI("test.yml"));
        final YamlFile yamlFile = new YamlFile();

        yamlFile.setConfigurationFile(file);

        MatcherAssert.assertThat(
            "Configuration file has not changed!",
            yamlFile.getConfigurationFile(),
            new IsSame<>(file));
    }

    @Test
    void copyTo() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-comments.yml"));
        final File copy = TestResources.tempFile();
        yamlFile.copyTo(copy);

        final YamlFile copied = new YamlFile(copy);
        copied.loadWithComments();
        final String content = TestResources.testComments();
        MatcherAssert.assertThat(
            "Couldn't copy the file!",
            copied.toString(),
            new IsEqual<>(content)
        );
    }

    @Test
    void testMapListSerialization() throws Exception {
        ConfigurationSerialization.registerClass(Person.class);

        final YamlFile mapListYamlFile = new YamlFile(TestResources.getResourceURI("test-map-list.yml"));
        final String expected = TestResources.fileToStringUnix(mapListYamlFile);

        mapListYamlFile.loadWithComments();

        MatcherAssert.assertThat(
                "Could not load/save map list elements!",
                mapListYamlFile.saveToString(),
                new IsEqual<>(expected));

        MatcherAssert.assertThat(
                "Could not load map list comments!",
                mapListYamlFile.getComment("people[-1].id"),
                new IsEqual<>("Comment on list map element"));

        final Person p1 = new Person("12345678A", "John", 1990);
        final Person p2 = new Person("12345678B", "Maria", 1990);

        final List<Integer> testList = Arrays.asList(1, 2, 3, 2, 3);
        final List<Person> peopleList = Arrays.asList(p1, p2); // Serializable

        // Set -> Comment

        YamlFile yamlFile = new YamlFile();

        yamlFile.set("test", testList);
        yamlFile.set("people", peopleList);

        yamlFile.setComment("test[-1]", "last");
        yamlFile.setComment("test.2", "repeated");
        yamlFile.setComment("test[0]", "first");
        yamlFile.setComment("people[1].id", "Comment on list map element");

        final String output = yamlFile.saveToString();

        MatcherAssert.assertThat(
                "Could not save map list elements!",
                output,
                new IsEqual<>(expected));

        yamlFile.loadFromString(output);

        MatcherAssert.assertThat(
                "Could not parse list elements!",
                yamlFile.getIntegerList("test"),
                new IsEqual<>(testList));

        MatcherAssert.assertThat(
                "Could not parse map list elements!",
                yamlFile.getList("people"),
                new IsEqual<>(peopleList));

        MatcherAssert.assertThat(
                "Could not load/save map list elements!",
                yamlFile.saveToString(),
                new IsEqual<>(expected));

        // Comment -> Set

        yamlFile = new YamlFile();

        yamlFile.setComment("test[0]", "first");
        yamlFile.setComment("test.2", "repeated");
        yamlFile.setComment("test[-1]", "last");
        yamlFile.setComment("people[1].id", "Comment on list map element");

        yamlFile.set("test", testList);
        yamlFile.set("people", peopleList);

        MatcherAssert.assertThat(
                "Could not save map list elements!",
                yamlFile.saveToString(),
                new IsEqual<>(expected));

        // Comment (different order) -> Set

        yamlFile = new YamlFile();

        yamlFile.setComment("people[1].id", "Comment on list map element");
        yamlFile.setComment("test[-1]", "last");
        yamlFile.setComment("test[0]", "first");
        yamlFile.setComment("test.2", "repeated");

        yamlFile.set("test", testList);
        yamlFile.set("people", peopleList);

        MatcherAssert.assertThat(
                "Could not save map list elements!",
                yamlFile.saveToString(),
                new IsEqual<>(expected));
    }

    @Test
    void getListMap() throws Exception {
        ConfigurationSerialization.registerClass(Person.class);

        final Person p1 = new Person("12345678A", "John", 1990);
        final Person p2 = new Person("12345678B", "Maria", 1990);

        YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("test-map-list.yml"));
        yamlFile.loadWithComments();

        final KeyTree tree = yamlFile.getCommentMapper().getKeyTree();

        MatcherAssert.assertThat(
                "List map node must be a list!",
                tree.get("people").isList(),
                new IsTrue()
        );

        MatcherAssert.assertThat(
                "Could not get list map keys!",
                tree.get("people[1].id"),
                new IsNot<>(new IsNull<>())
        );

        MatcherAssert.assertThat(
                "Could not get list map keys!",
                tree.get("people[1].id").getName(),
                new IsEqual<>("id")
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.get("people[0]"),
                new IsEqual<>(p1)
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.get("people[1]"),
                new IsEqual<>(p2)
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.getString("people[0].name"),
                new IsEqual<>(p1.getName())
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.getString("people[-1].id"),
                new IsEqual<>(p2.getId())
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.getInt("test[-3]"),
                new IsEqual<>(3)
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.get("test[-6]"),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.get("test[5]"),
                new IsNull<>()
        );

        yamlFile.set("test[-1]", 4);

        MatcherAssert.assertThat(
                "Could not set list map values!",
                yamlFile.getInt("test[5]"),
                new IsEqual<>(4)
        );

        Map<String, Integer> innerMap = new LinkedHashMap<>();
        innerMap.put("one", 1);
        innerMap.put("two", 2);

        Map<String, Collection<Map<String, Integer>>> deepMap = new LinkedHashMap<>();

        List<Map<String, Integer>> listMap = new ArrayList<>(Collections.singletonList(innerMap));
        Set<Map<String, Integer>> setMap = new LinkedHashSet<>(Collections.singleton(innerMap));

        deepMap.put("list", listMap);
        deepMap.put("set", setMap);

        yamlFile.createSection("section").set("deep", deepMap);

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.getMapList("section.deep.list"),
                new IsEqual<>(listMap)
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.get("section.deep.list[0]"),
                new IsEqual<>(listMap.get(0))
        );

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.getInt("section.deep.list[0].one"),
                new IsEqual<>(listMap.get(0).get("one"))
        );

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.get("section.deep.set"),
                new IsEqual<>(setMap)
        );

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.get("section.deep.set[0]"),
                new IsEqual<>(listMap.get(0))
        );

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.getInt("section.deep.list[0].one"),
                new IsEqual<>(listMap.get(0).get("one"))
        );

        yamlFile.set("section.deep.list[0].three", 3);

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.getInt("section.deep.list[0].three"),
                new IsEqual<>(3)
        );

        Map<String, String> innerMap2 = new LinkedHashMap<>();
        innerMap2.put("a", "a");
        innerMap2.put("b", "b");

        yamlFile.set("section.deep.list[-1]", innerMap2);
        yamlFile.set("section.deep.set[-1]", innerMap2);

        MatcherAssert.assertThat(
                "Could not set list map values!",
                yamlFile.get("section.deep.list[1]"),
                new IsEqual<>(innerMap2)
        );

        MatcherAssert.assertThat(
                "Could not set set map values!",
                yamlFile.get("section.deep.set[-1]"),
                new IsEqual<>(innerMap2)
        );

        yamlFile.set("section.deep.list[-1]", null);
        yamlFile.set("section.deep.set", null);

        MatcherAssert.assertThat(
                "Could not get list map values!",
                yamlFile.get("section.deep.list[1]"),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.get("section.deep.set"),
                new IsNull<>()
        );

        yamlFile = new YamlFile();

        yamlFile.set("section.deep", deepMap);

        yamlFile.setComment("section.deep.list[0]", "[0]");
        yamlFile.setComment("section.deep.list[0].one", "[0].one");
        yamlFile.setComment("section.deep.list[0].one", "ONE", CommentType.SIDE);

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.getComment("section.deep.list[0]"),
                new IsEqual<>("[0]")
        );

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.getComment("section.deep.list[0].one"),
                new IsEqual<>("[0].one")
        );

        MatcherAssert.assertThat(
                "Could not get set map values!",
                yamlFile.getComment("section.deep.list[0].one", CommentType.SIDE),
                new IsEqual<>("ONE")
        );

        final String output = "section:\n" +
                "  deep:\n" +
                "    list:\n" +
                "      # [0]\n" +
                "        # [0].one\n" +
                "      - one: 1 # ONE\n" +
                "        two: 2\n" +
                "        three: 3\n";

        MatcherAssert.assertThat(
                "Could not save list map comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );
    }

    @Test
    void getSetIndexOutOfIntRange() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("list", new ArrayList<>(Arrays.asList(1, 2, 3)));

        // An index that overflows the int range cannot address any element,
        // so it must be treated as out of bounds instead of throwing NumberFormatException.
        MatcherAssert.assertThat(
                "An out-of-int-range index should be out of bounds, not throw!",
                yamlFile.get("list[99999999999999]"),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "An out-of-int-range index should return the default value!",
                yamlFile.get("list[99999999999999]", "default"),
                new IsEqual<>("default")
        );

        MatcherAssert.assertThat(
                "A negative out-of-int-range index should be out of bounds, not throw!",
                yamlFile.get("list[-99999999999999]"),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "An out-of-int-range index on a section path should be out of bounds, not throw!",
                yamlFile.get("list[99999999999999].child"),
                new IsNull<>()
        );

        // Setting at an out-of-int-range index must be a no-op, not throw.
        yamlFile.set("list[99999999999999]", 4);

        MatcherAssert.assertThat(
                "Setting at an out-of-int-range index must leave the list unchanged!",
                yamlFile.get("list"),
                new IsEqual<>(Arrays.asList(1, 2, 3))
        );

        // Comments at an out-of-int-range index must be ignored, not throw.
        yamlFile.setComment("list[99999999999999]", "Out of bounds comment");
        yamlFile.setComment("list[-99999999999999]", "Out of bounds comment", CommentType.SIDE);

        MatcherAssert.assertThat(
                "A comment at an out-of-int-range index should be null, not throw!",
                yamlFile.getComment("list[99999999999999]"),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "A side comment at a negative out-of-int-range index should be null, not throw!",
                yamlFile.getComment("list[-99999999999999]", CommentType.SIDE),
                new IsNull<>()
        );

        MatcherAssert.assertThat(
                "Comments at an out-of-int-range index must not be dumped!",
                yamlFile.saveToString(),
                new IsEqual<>("list:\n  - 1\n  - 2\n  - 3\n")
        );
    }

    @Test
    void getSetIndexInMap() {
        final Map<String, Object> map = new LinkedHashMap<>();
        map.put("list", new ArrayList<>(Arrays.asList(new ArrayList<>(Arrays.asList("a", "b")), "c")));

        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("map", map); // map value, not a section

        MatcherAssert.assertThat(yamlFile.get("map.list[0][1]"), new IsEqual<>("b"));
        MatcherAssert.assertThat(yamlFile.get("map.list[0][-2]"), new IsEqual<>("a"));
        MatcherAssert.assertThat(yamlFile.get("map.list[0][2]"), new IsNull<>());
        MatcherAssert.assertThat(yamlFile.isList("map.list[0]"), new IsTrue());

        yamlFile.set("map.list[0][1]", "B");

        MatcherAssert.assertThat(yamlFile.get("map.list[0]"), new IsEqual<>(Arrays.asList("a", "B")));
    }

    @Test
    void commentListIndex() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("list", Arrays.asList("a", "b"));

        yamlFile.setComment("list[0]", "first");
        yamlFile.setComment("list[-1]", "last");
        yamlFile.setComment("list[1]", "side", CommentType.SIDE); // same element as list[-1]

        MatcherAssert.assertThat(yamlFile.getComment("list[1]"), new IsEqual<>("last"));
        MatcherAssert.assertThat(yamlFile.getComment("list[-1]", CommentType.SIDE), new IsEqual<>("side"));
        MatcherAssert.assertThat(yamlFile.getComment("list[-2]"), new IsEqual<>("first"));

        // Out of bounds
        MatcherAssert.assertThat(yamlFile.getComment("list[2]"), new IsNull<>());
        MatcherAssert.assertThat(yamlFile.getComment("list[5]"), new IsNull<>());
        MatcherAssert.assertThat(yamlFile.getComment("list[-3]"), new IsNull<>());

        final String content = "list:\n" +
                "  # first\n" +
                "  - a\n" +
                "  # last\n" +
                "  - b # side\n";

        MatcherAssert.assertThat(yamlFile.saveToString(), new IsEqual<>(content));

        final YamlFile loaded = new YamlFile();
        loaded.options().useComments(true);
        loaded.loadFromString(content);

        MatcherAssert.assertThat(loaded.getComment("list[-1]"), new IsEqual<>("last"));
        MatcherAssert.assertThat(loaded.getComment("list[1]", CommentType.SIDE), new IsEqual<>("side"));
        MatcherAssert.assertThat(loaded.getComment("list[-2]"), new IsEqual<>("first"));
        MatcherAssert.assertThat(loaded.getComment("list[2]"), new IsNull<>());
        MatcherAssert.assertThat(loaded.getComment("list[-3]"), new IsNull<>());

        loaded.setComment("list[-1]", "last element");

        MatcherAssert.assertThat(loaded.saveToString(), new IsEqual<>(content.replace("# last", "# last element")));
    }

    @Test
    void getSetSectionIndex() throws IOException {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.set("a.sec.x", 1);
        yamlFile.set("a.sec.y", 2);
        yamlFile.set("a.other", 3);

        MatcherAssert.assertThat(
                "Wrong value for the first key of a section!",
                yamlFile.get("a.sec[0]"),
                new IsEqual<>(1)
        );

        MatcherAssert.assertThat(
                "Wrong value for the last key of a section!",
                yamlFile.get("a.sec[-1]"),
                new IsEqual<>(2)
        );

        // Setting by index must set the key at that position of the indexed section, not of its parent section
        yamlFile.set("a.sec[0]", 10);
        yamlFile.set("a.sec[-1]", 20);

        MatcherAssert.assertThat(
                "Setting by index must change the keys of the indexed section!",
                yamlFile.saveToString(),
                new IsEqual<>("a:\n  sec:\n    x: 10\n    y: 20\n  other: 3\n")
        );

        // Out of bounds index must be a no-op
        yamlFile.set("a.sec[2]", 30);

        // Setting null by index removes the key
        yamlFile.set("a.sec[0]", null);

        MatcherAssert.assertThat(
                "Setting null by index must remove the key of the indexed section!",
                yamlFile.saveToString(),
                new IsEqual<>("a:\n  sec:\n    y: 20\n  other: 3\n")
        );

        // Index without iterable node refers to the section itself
        yamlFile.set("a.[-1]", 30);

        MatcherAssert.assertThat(
                "Index without iterable node must index the section itself!",
                yamlFile.saveToString(),
                new IsEqual<>("a:\n  sec:\n    y: 20\n  other: 30\n")
        );

        final YamlFile root = new YamlFile();
        root.set("a", 1);
        root.set("b", 2);
        root.set("[1]", 20);

        MatcherAssert.assertThat(
                "Index without iterable node must index the root section!",
                root.saveToString(),
                new IsEqual<>("a: 1\nb: 20\n")
        );
    }

    @Test
    void invalidIntermediateIndexDoesNotCreateSections() {
        final YamlFile file = new YamlFile();
        file.set("list", Arrays.asList(1, 2));
        file.set("list[99999999999999].name", 4);
        file.set("list[-3].name", 4);
        file.set("missing.path[99999999999999][0].name", 4);
        file.set("missing.path[0].name", 4);
        MatcherAssert.assertThat(file.getValues(true), new IsEqual<>(Collections.singletonMap("list", Arrays.asList(1, 2))));
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void indexedWritesIsolateNestedDefaults(final boolean copyDefaults) {
        final MemoryConfiguration defaults = new MemoryConfiguration();
        defaults.set("def.section.x", 1);
        defaults.set("def.section.y", 2);
        defaults.set("def.matrix", Arrays.asList(Arrays.asList(1, 2), Arrays.asList(3, 4)));
        defaults.set("items", Collections.singletonList(Collections.singletonMap("x", 1)));
        defaults.set("map", Collections.singletonMap("list", Collections.singletonList(1)));
        final MemoryConfiguration first = new MemoryConfiguration(defaults);
        final MemoryConfiguration second = new MemoryConfiguration(defaults);
        first.options().copyDefaults(copyDefaults);
        first.set("def.matrix[0][9]", 10);
        first.set("items[1].x", 10);
        MatcherAssert.assertThat(first.isEmpty(), new IsTrue());

        first.set("def.section[-1]", 20);
        MatcherAssert.assertThat(first.get("def.section.y"), new IsEqual<>(20));
        MatcherAssert.assertThat(second.get("def.section.y"), new IsEqual<>(2));
        first.set("def.matrix[0][1]", 42);
        first.set("def.matrix[1][-1]", 5);
        first.set("items[-1].x", 2);
        first.set("map.list[0]", 3);
        MatcherAssert.assertThat(first.get("def.matrix"), new IsEqual<>(Arrays.asList(Arrays.asList(1, 42), Arrays.asList(3, 4, 5))));
        MatcherAssert.assertThat(first.get("items[0].x"), new IsEqual<>(2));
        MatcherAssert.assertThat(first.get("map.list[0]"), new IsEqual<>(3));
        MatcherAssert.assertThat(second.get("def.matrix"), new IsEqual<>(Arrays.asList(Arrays.asList(1, 2), Arrays.asList(3, 4))));
        MatcherAssert.assertThat(second.get("items[0].x"), new IsEqual<>(1));
        MatcherAssert.assertThat(second.get("map.list[0]"), new IsEqual<>(1));
    }

    @Test
    void indexedWriteUsesUnwrappedList() {
        final YamlFile file = new YamlFile();
        file.set("list", Arrays.asList("a", "b"), QuoteStyle.SINGLE);
        file.set("list[1]", "c");
        MatcherAssert.assertThat(file.get("list"), new IsEqual<>(Arrays.asList("a", "c")));
    }

    @Test
    void sectionIndexFollowsVisibleKeyOrder() {
        final YamlFile file = new YamlFile();
        file.addDefault("sec.x", 1);
        file.addDefault("sec.y", 2);
        file.set("sec[1]", 20);
        file.set("sec[0]", 10);
        MatcherAssert.assertThat(file.get("sec.x"), new IsEqual<>(10));
        MatcherAssert.assertThat(file.get("sec.y"), new IsEqual<>(20));
        file.options().copyDefaults(false);
        file.set("sec[0]", 30);
        MatcherAssert.assertThat(file.get("sec[0]"), new IsEqual<>(30));
        MatcherAssert.assertThat(file.get("sec.y"), new IsEqual<>(30));
    }

    @Test
    void setIndexDefaults() {
        final YamlFile yamlFile = new YamlFile();
        yamlFile.addDefault("def.sec.x", 1);
        yamlFile.addDefault("def.sec.y", 2);
        yamlFile.addDefault("def.list", new ArrayList<>(Arrays.asList(1, 2)));
        yamlFile.addDefault("def.other", new ArrayList<>(Arrays.asList(1, 2)));
        yamlFile.addDefault("def.set", new LinkedHashSet<>(Arrays.asList(1, 2)));

        yamlFile.set("def.list[0]", 10);
        yamlFile.set("def.list[-1]", 3);

        MatcherAssert.assertThat(
                "Setting by index a list from the defaults must set the value!",
                yamlFile.get("def.list"),
                new IsEqual<>(Arrays.asList(10, 2, 3))
        );

        MatcherAssert.assertThat(
                "Setting by index a list from the defaults must not modify the defaults!",
                yamlFile.getDefaults().get("def.list"),
                new IsEqual<>(Arrays.asList(1, 2))
        );

        // Out of bounds index must not copy the list from the defaults
        yamlFile.set("def.other[5]", 5);

        MatcherAssert.assertThat(
                "Out of bounds index must not copy the list from the defaults!",
                yamlFile.get("def.other", null),
                new IsNull<>()
        );

        yamlFile.set("def.set[-1]", 3);

        MatcherAssert.assertThat(
                "Adding by index to a collection from the defaults must add the value!",
                yamlFile.get("def.set"),
                new IsEqual<>(new LinkedHashSet<>(Arrays.asList(1, 2, 3)))
        );

        MatcherAssert.assertThat(
                "Adding by index to a collection from the defaults must not modify the defaults!",
                yamlFile.getDefaults().get("def.set"),
                new IsEqual<>(new LinkedHashSet<>(Arrays.asList(1, 2)))
        );

        // Out of bounds index must not create the section from the defaults
        yamlFile.set("def.sec[5]", 50);

        MatcherAssert.assertThat(
                "Out of bounds index must not create the section from the defaults!",
                yamlFile.get("def.sec", null),
                new IsNull<>()
        );

        yamlFile.set("def.sec[1]", 20);

        MatcherAssert.assertThat(
                "Setting by index a section from the defaults must set the value!",
                yamlFile.get("def.sec.y"),
                new IsEqual<>(20)
        );

        MatcherAssert.assertThat(
                "Setting by index a section from the defaults must not modify the defaults!",
                yamlFile.getDefaults().get("def.sec.y"),
                new IsEqual<>(2)
        );

        MatcherAssert.assertThat(
                "Wrong default value!",
                yamlFile.get("def.sec.x"),
                new IsEqual<>(1)
        );
    }

    @Test
    void indentListFormat() throws Exception {
        final List<String> list = Arrays.asList("entry 1", "entry 2");

        YamlFile yamlFile = new YamlFile();

        yamlFile.set("test.list", list);
        yamlFile.setComment("test.list.entry 1", "Comment on a list item");
        yamlFile.setComment("test.list.entry 2", ":)", CommentType.SIDE);

        String output = "test:\n" +
                "  list:\n" +
                "    # Comment on a list item\n" +
                "    - entry 1\n" +
                "    - entry 2 # :)\n";

        MatcherAssert.assertThat(
                "Could not save list comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );

        yamlFile = new YamlFile();

        yamlFile.set("test.list", list);
        yamlFile.setComment("test.list.entry 2", "Comment on a list item");
        yamlFile.setComment("test.list.entry 2", ":)", CommentType.SIDE);

        output = "test:\n" +
                "  list:\n" +
                "    - entry 1\n" +
                "    # Comment on a list item\n" +
                "    - entry 2 # :)\n";

        MatcherAssert.assertThat(
                "Could not save list comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );

        yamlFile = new YamlFile();

        yamlFile.options().indentList(0);

        yamlFile.set("test.list", list);
        yamlFile.setComment("test.list.entry 2", "Comment on a list item");
        yamlFile.setComment("test.list.entry 2", ":)", CommentType.SIDE);

        output = "test:\n" +
                "  list:\n" +
                "  - entry 1\n" +
                "  # Comment on a list item\n" +
                "  - entry 2 # :)\n";

        MatcherAssert.assertThat(
                "Could not save list comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );

        yamlFile = new YamlFile();

        yamlFile.options().indentList(1);

        yamlFile.set("test.list", list);
        yamlFile.setComment("test.list.entry 2", "Comment on a list item");
        yamlFile.setComment("test.list.entry 2", ":)", CommentType.SIDE);

        output = "test:\n" +
                "  list:\n" +
                "   - entry 1\n" +
                "   # Comment on a list item\n" +
                "   - entry 2 # :)\n";

        MatcherAssert.assertThat(
                "Could not save list comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );

        yamlFile = new YamlFile();

        yamlFile.set("test.list", Arrays.asList(list, list));
        yamlFile.setComment("test.list[0].entry 1", "Comment on a list item 1");
        yamlFile.setComment("test.list[0].entry 1", ":)", CommentType.SIDE);
        yamlFile.setComment("test.list[0].entry 2", "Comment on a list item 2");
        yamlFile.setComment("test.list[0].entry 2", ":)", CommentType.SIDE);

        output = "test:\n" +
                "  list:\n" +
                "    - &id001\n" +
                "        # Comment on a list item 1\n" +
                "        - entry 1 # :)\n" +
                "        # Comment on a list item 2\n" +
                "        - entry 2 # :)\n" +
                "    - *id001\n";

        MatcherAssert.assertThat(
                "Could not save list comments!",
                yamlFile.saveToString(),
                new IsEqual<>(output)
        );
    }

}
