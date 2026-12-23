package org.simpleyaml.configuration.file;

import org.hamcrest.MatcherAssert;
import org.hamcrest.core.IsEqual;
import org.hamcrest.core.IsInstanceOf;
import org.hamcrest.core.IsNull;
import org.junit.jupiter.api.Test;
import org.llorllale.cactoos.matchers.HasValues;
import org.llorllale.cactoos.matchers.IsBlank;
import org.simpleyaml.configuration.MemoryConfiguration;
import org.simpleyaml.configuration.implementation.api.QuoteStyle;
import org.simpleyaml.utils.SectionUtils;
import org.simpleyaml.utils.TestResources;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

class YamlConfigurationTest {

    @Test
    void loadConfiguration() throws IOException {
        final YamlConfiguration configuration = resourceLoadYamlConfiguration("test.yml");

        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getInt("test.number"),
            new IsEqual<>(5)
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getString("test.string"),
            new IsEqual<>("Hello world")
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getBoolean("test.boolean"),
            new IsEqual<>(true)
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getStringList("test.list"),
            new HasValues<>(
                "Each", "word", "will", "be", "in",
                "a", "separated", "entry"
            )
        );
    }

    @Test
    void saveToString() throws IOException {
        final YamlConfiguration configuration = resourceLoadYamlConfiguration("test.yml");
        final String content = TestResources.testContent();

        MatcherAssert.assertThat(
            "Couldn't get the content of the file!",
            configuration.saveToString(),
            new IsEqual<>(content));
    }

    @Test
    void primitiveGetters() throws IOException {
        final YamlConfiguration configuration = new YamlConfiguration();
        configuration.loadFromString("b: 5\ns: 300\nf: 1.5\nc: A\nn: 65\n");

        // Values loaded from a YAML file are parsed as Integer, Long, Double or String,
        // so the getters convert them to the requested primitive type
        MatcherAssert.assertThat("Wrong byte!", configuration.getByte("b"), new IsEqual<>((byte) 5));
        MatcherAssert.assertThat("Wrong short!", configuration.getShort("s"), new IsEqual<>((short) 300));
        MatcherAssert.assertThat("Wrong float!", configuration.getFloat("f"), new IsEqual<>(1.5f));
        MatcherAssert.assertThat("Wrong char!", configuration.getCharacter("c"), new IsEqual<>('A'));
        MatcherAssert.assertThat("Wrong char from code point!", configuration.getCharacter("n"), new IsEqual<>('A'));
        MatcherAssert.assertThat("Wrong byte default!", configuration.getByte("missing", (byte) 7), new IsEqual<>((byte) 7));

        // is* checks are false for loaded values because they are not parsed with the exact primitive wrapper type
        MatcherAssert.assertThat("Loaded value is not a Byte!", configuration.isByte("b"), new IsEqual<>(false));
        MatcherAssert.assertThat("Loaded value is not a Short!", configuration.isShort("s"), new IsEqual<>(false));
        MatcherAssert.assertThat("Loaded value is not a Float!", configuration.isFloat("f"), new IsEqual<>(false));
        MatcherAssert.assertThat("Loaded value is not a Character!", configuration.isCharacter("c"), new IsEqual<>(false));

        // is* checks are true for values set programmatically with the exact primitive wrapper type
        configuration.set("mb", (byte) 5);
        configuration.set("ms", (short) 300);
        configuration.set("mf", 1.5f);
        configuration.set("mc", 'A');
        MatcherAssert.assertThat("Set value is a Byte!", configuration.isByte("mb"), new IsEqual<>(true));
        MatcherAssert.assertThat("Set value is a Short!", configuration.isShort("ms"), new IsEqual<>(true));
        MatcherAssert.assertThat("Set value is a Float!", configuration.isFloat("mf"), new IsEqual<>(true));
        MatcherAssert.assertThat("Set value is a Character!", configuration.isCharacter("mc"), new IsEqual<>(true));
    }

    @Test
    void loadFromString() throws IOException {
        final YamlConfiguration configuration = resourceLoadYamlConfiguration("test.yml");
        final String newContent = "test:\n" +
            "  number: 10\n" +
            "  string: Hello world!\n" +
            "  boolean: false\n" +
            "  list:\n" +
            "  - Eachs\n" +
            "  - words\n" +
            "  - wills\n" +
            "  - bes\n" +
            "  - ins\n" +
            "  - as\n" +
            "  - separateds\n" +
            "  - entrys\n" +
            "math:\n" +
            "  pi: 3.141592653589793\n" +
            "timestamp:\n" +
            "  canonicalDate: 2020-07-04T13:18:04.458Z\n" +
            "  formattedDate: 04/07/2020 15:18:04\n";
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getInt("test.number"),
            new IsEqual<>(5)
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getString("test.string"),
            new IsEqual<>("Hello world")
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getBoolean("test.boolean"),
            new IsEqual<>(true)
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getStringList("test.list"),
            new HasValues<>(
                "Each", "word", "will", "be", "in",
                "a", "separated", "entry"
            )
        );
        configuration.loadFromString(newContent);
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getInt("test.number"),
            new IsEqual<>(10)
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getString("test.string"),
            new IsEqual<>("Hello world!")
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getBoolean("test.boolean"),
            new IsEqual<>(false)
        );
        MatcherAssert.assertThat(
            "Couldn't load the input stream!",
            configuration.getStringList("test.list"),
            new HasValues<>(
                "Eachs", "words", "wills", "bes", "ins",
                "as", "separateds", "entrys"
            )
        );
    }

    @Test
    void buildHeader() throws IOException {
        final YamlConfiguration configuration = resourceLoadYamlConfiguration("test.yml");

        MatcherAssert.assertThat(
            "Wrong header!",
            configuration.buildHeader(),
            new IsBlank()
        );

        configuration.load(() -> TestResources.getResourceInputStream("test-comments.yml"));

        MatcherAssert.assertThat(
            "Couldn't build the header!",
            configuration.buildHeader(),
            new IsEqual<>(TestResources.testHeader())
        );

        MatcherAssert.assertThat(
            "Couldn't build the header!",
            configuration.buildHeader().trim(),
            new IsEqual<>(configuration.options().header())
        );

        final String customPrefix = "#";
        configuration.options().headerFormatter().commentPrefix(customPrefix);
        configuration.options().header("test header");

        MatcherAssert.assertThat(
                "Custom prefix is not correctly applied!",
                configuration.buildHeader(),
                new IsEqual<>(customPrefix + "test header" + "\n\n")
        );

        YamlConfiguration defaults = new YamlConfiguration();
        final String defaultHeader = "default header";
        defaults.options().header(defaultHeader);
        configuration.options().copyDefaults(true);
        configuration.setDefaults(defaults);

        MatcherAssert.assertThat(
                "Header is not default!",
                configuration.buildHeader(),
                new IsEqual<>("# " + defaultHeader + "\n\n")
        );

        configuration.options().copyHeader(false);

        MatcherAssert.assertThat(
                "Header has been copied!",
                configuration.buildHeader(),
                new IsEqual<>("")
        );
    }

    @Test
    void options() throws IOException {
        final YamlConfiguration configuration = resourceLoadYamlConfiguration("test.yml");

        MatcherAssert.assertThat(
            "Couldn't create yaml options!",
            configuration.options(),
            new IsInstanceOf(YamlConfigurationOptions.class)
        );

        final YamlConfigurationOptions defaultOptions = new YamlConfigurationOptions(configuration);

        MatcherAssert.assertThat(
            "Options are not default!",
            configuration.options(),
            new IsEqual<>(defaultOptions)
        );
    }

    @Test
    void convertMapsToSections() {
        final Map<String, Object> map = new HashMap<>();
        map.put("test", "hello");
        map.put("test-2", false);
        map.put("test-3", 123);
        final MemoryConfiguration section = new MemoryConfiguration();
        SectionUtils.convertMapsToSections(map, section);

        MatcherAssert.assertThat(
            "Couldn't load section from the map!",
            section.getString("test"),
            new IsEqual<>("hello")
        );
        MatcherAssert.assertThat(
            "Couldn't load section from the map!",
            section.getBoolean("test-2"),
            new IsEqual<>(false)
        );
        MatcherAssert.assertThat(
            "Couldn't load section from the map!",
            section.getInt("test-3"),
            new IsEqual<>(123)
        );
    }

    @Test
    void setQuoteStyle() throws IOException {
        final YamlConfiguration configuration = new YamlConfiguration();

        configuration.set("test", "test", QuoteStyle.PLAIN);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: test\n"));

        configuration.set("test", "test", QuoteStyle.DOUBLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: \"test\"\n"));

        configuration.set("test", "te\\s\"t", QuoteStyle.DOUBLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: \"te\\\\s\\\"t\"\n"));

        configuration.set("test", "te'\\st", QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: 'te''\\st'\n"));

        configuration.set("test", "test", QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: 'test'\n"));

        configuration.set("test", "test", null);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: test\n"));

        configuration.set("test", 1, QuoteStyle.PLAIN);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: 1\n"));

        configuration.set("test", 1, QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: !!int '1'\n"));

        configuration.set("test", 1, QuoteStyle.DOUBLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: !!int \"1\"\n"));

        YamlConfiguration newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.getInt("test"),
                new IsEqual<>(1));

        //noinspection UnnecessaryBoxing
        configuration.set("test", Integer.valueOf(1), QuoteStyle.DOUBLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: !!int \"1\"\n"));

        configuration.set("test", BigInteger.valueOf(1), QuoteStyle.DOUBLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: !!int \"1\"\n"));

        configuration.set("test", null, null);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test:\n"));

        configuration.set("test", null, QuoteStyle.PLAIN);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test:\n"));

        newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.get("test"),
                new IsNull<>());

        configuration.set("test", null, QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: !!null ''\n"));

        newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.get("test"),
                new IsNull<>());

        configuration.set("test", true, QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test: !!bool 'true'\n"));

        newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.getBoolean("test"),
                new IsEqual<>(true));

        final List<Integer> integerList = Arrays.asList(1, 2, 3);

        configuration.set("test.n", "0", QuoteStyle.DOUBLE);
        configuration.set("test.list", integerList, QuoteStyle.DOUBLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test:\n  n: \"0\"\n  list:\n    - !!int \"1\"\n    - !!int \"2\"\n    - !!int \"3\"\n"));

        newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.getIntegerList("test.list"),
                new IsEqual<>(integerList));

        List<String> stringList = Arrays.asList("1", "2", "3");

        configuration.set("test", stringList, QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test:\n  - '1'\n  - '2'\n  - '3'\n"));

        newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.getStringList("test"),
                new IsEqual<>(stringList));

        final Map<String, Integer> map = new HashMap<String, Integer>() {{ put("a", 1); put("b", 2); }};

        configuration.set("test", map, QuoteStyle.SINGLE);

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.saveToString(),
                new IsEqual<>("test:\n  'a': !!int '1'\n  'b': !!int '2'\n"));

        newConfig = new YamlConfiguration();
        newConfig.loadFromString(configuration.saveToString());

        MatcherAssert.assertThat(
                "Wrong value!",
                newConfig.getConfigurationSection("test").getValues(false),
                new IsEqual<>(map));
    }

    private enum Mode {
        FAST,
        VERY_SLOW,
        ON,
        lower {
            @Override
            public String toString() {
                return "custom";
            }
        }
    }

    @Test
    void getEnum() throws Exception {
        final YamlConfiguration configuration = new YamlConfiguration();
        configuration.loadFromString("exact: VERY_SLOW\ndash: very-slow\nspace: Very Slow\nlowercase: lower\n" +
                "quoted: 'on'\nboolean: on\ninvalid: nope\nsection:\n  mode: fast\nlist:\n  - fast\n");

        for (final String path : Arrays.asList("exact", "dash", "space")) {
            assertEnum(configuration, path, Mode.VERY_SLOW);
        }
        assertEnum(configuration, "lowercase", Mode.lower);
        assertEnum(configuration, "quoted", Mode.ON);
        assertEnum(configuration, "section.mode", Mode.FAST);
        assertEnum(configuration, "list[0]", Mode.FAST);
        MatcherAssert.assertThat("Wrong value within a section!",
                configuration.getSection("section").getEnum("mode", Mode.class), new IsEqual<>(Mode.FAST));

        for (final String path : Arrays.asList("boolean", "invalid", "section", "missing")) {
            assertEnum(configuration, path, null);
            MatcherAssert.assertThat("Wrong default for " + path,
                    configuration.getEnum(path, Mode.class, Mode.FAST), new IsEqual<>(Mode.FAST));
        }

        configuration.addDefault("invalid", "very slow");
        configuration.addDefault("missing", Mode.VERY_SLOW);
        assertEnum(configuration, "invalid", Mode.VERY_SLOW);
        assertEnum(configuration, "missing", Mode.VERY_SLOW);
        MatcherAssert.assertThat("The explicit default must be used!",
                configuration.getEnum("missing", Mode.class, null), new IsNull<>());
    }

    @Test
    void isEnum() throws Exception {
        final YamlConfiguration configuration = new YamlConfiguration();
        configuration.loadFromString("exact: VERY_SLOW\ndash: very-slow\nlowercase: lower\n" +
                "boolean: on\ninvalid: nope\nsection:\n  mode: fast\n");
        configuration.set("constant", Mode.FAST);

        for (final String path : Arrays.asList("exact", "dash", "lowercase", "section.mode", "constant")) {
            assertIsEnum(configuration, path, true);
        }
        for (final String path : Arrays.asList("boolean", "invalid", "section", "missing")) {
            assertIsEnum(configuration, path, false);
        }

        configuration.addDefault("missing", "very slow");
        configuration.addDefault("invalid", Mode.FAST);
        configuration.addDefault("invalidDefault", "nope");
        assertIsEnum(configuration, "missing", true);
        assertIsEnum(configuration, "invalid", false); // the value is checked, not its default
        assertIsEnum(configuration, "invalidDefault", false);
    }

    private static void assertIsEnum(final YamlConfiguration configuration, final String path, final boolean expected) {
        MatcherAssert.assertThat("Wrong isEnum for " + path,
                configuration.isEnum(path, Mode.class), new IsEqual<>(expected));
    }

    @Test
    void getEnumIgnoresLocale() {
        final Locale locale = Locale.getDefault();
        try {
            Locale.setDefault(new Locale("tr"));
            final YamlConfiguration configuration = new YamlConfiguration();
            configuration.set("style", "plain-literal");
            MatcherAssert.assertThat("Wrong value!",
                    configuration.getEnum("style", Style.class), new IsEqual<>(Style.PLAIN_LITERAL));
        } finally {
            Locale.setDefault(locale);
        }
    }

    private enum Style {
        PLAIN_LITERAL
    }

    @Test
    void saveEnum() throws Exception {
        final YamlConfiguration configuration = new YamlConfiguration();
        configuration.set("mode", Mode.VERY_SLOW);
        configuration.set("on", Mode.ON);
        configuration.set("lower", Mode.lower);
        configuration.set("quoted", Mode.FAST, QuoteStyle.DOUBLE);
        configuration.set("list", Arrays.asList(Mode.FAST, Mode.FAST));

        assertEnum(configuration, "lower", Mode.lower);

        final String saved = configuration.saveToString();
        MatcherAssert.assertThat("Enums must be saved by name!", saved, new IsEqual<>(
                "mode: VERY_SLOW\n'on': 'ON'\nlower: lower\nquoted: \"FAST\"\nlist:\n  - FAST\n  - FAST\n"));

        final YamlConfiguration loaded = new YamlConfiguration();
        loaded.loadFromString(saved);
        for (final String path : Arrays.asList("mode", "on", "lower", "quoted", "list[1]")) {
            assertEnum(loaded, path, configuration.getEnum(path, Mode.class));
        }
    }

    private static void assertEnum(final YamlConfiguration configuration, final String path, final Mode expected) {
        MatcherAssert.assertThat("Wrong value for " + path,
                configuration.getEnum(path, Mode.class), new IsEqual<>(expected));
    }

    @Test
    void isSection() throws Exception {
        final YamlConfiguration configuration = YamlConfiguration.loadConfigurationFromString("test:\n  number: 5\n");
        configuration.addDefault("default.key", 1);

        for (final String path : new String[]{"test", "default", "test.number", "default.key", "missing"}) {
            MatcherAssert.assertThat("Wrong isSection: " + path,
                    configuration.isSection(path), new IsEqual<>(path.equals("test") || path.equals("default")));
            MatcherAssert.assertThat("isSection is not an alias of isConfigurationSection: " + path,
                    configuration.isSection(path), new IsEqual<>(configuration.isConfigurationSection(path)));
        }
    }

    @Test
    void getSection() throws Exception {
        final YamlConfiguration configuration = new YamlConfiguration();
        configuration.loadFromString("test:\n  nested:\n    key: value\n  number: 1\n");

        MatcherAssert.assertThat(
                "getSection must be an alias of getConfigurationSection!",
                configuration.getSection("test.nested"),
                new IsEqual<>(configuration.getConfigurationSection("test.nested")));

        MatcherAssert.assertThat(
                "Wrong value!",
                configuration.getSection("test").getSection("nested").getString("key"),
                new IsEqual<>("value"));

        MatcherAssert.assertThat(
                "A value that is not a section must return null!",
                configuration.getSection("test.number"),
                new IsNull<>());

        MatcherAssert.assertThat(
                "A missing path must return null!",
                configuration.getSection("missing"),
                new IsNull<>());

        configuration.addDefault("defaults.key", "default");

        MatcherAssert.assertThat(
                "A missing section must return its default section!",
                configuration.getSection("defaults").getString("key"),
                new IsEqual<>("default"));
    }

    @SuppressWarnings("SameParameterValue")
    private YamlConfiguration resourceLoadYamlConfiguration(final String file) throws IOException {
        return YamlConfiguration.loadConfiguration(() -> TestResources.getResourceInputStream(file));
    }

}
