package org.simpleyaml.configuration.comments;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.simpleyaml.configuration.file.YamlFile;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.events.Event;
import org.yaml.snakeyaml.events.ScalarEvent;

import java.io.IOException;
import java.io.StringReader;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Random data dumped by SnakeYAML in several styles, with random comment lines and side comments inserted.
 * <p>Loading and saving with comments must keep the data (as loading and saving without comments does),
 * keep every comment and be stable when saved again.
 * A comment inserted within a scalar (a quoted scalar in several lines or a block scalar) is content of the scalar:
 * it must be kept as content and not be read as a comment.</p>
 * <p>The seeds are deterministic: the first seeds, and the seeds that found bugs and regressions while fixing the comments of 1.8.6.</p>
 */
class YamlCommentFuzzTest {

    /**
     * Seeds that failed with 1.8.5 or with versions of 1.8.6 (bugs and regressions of the comment parser and dumper),
     * besides the first {@link #FIRST_SEEDS} seeds.
     */
    private static final long[] REGRESSION_SEEDS = {
            302L, 304L, 309L, 312L, 313L, 319L, 320L, 326L, 330L, 337L, 343L, 344L,
            351L, 369L, 371L, 378L, 382L, 388L, 390L, 391L, 395L, 400L, 402L, 403L,
            407L, 409L, 410L, 415L, 417L, 418L, 419L, 420L, 430L, 435L, 444L, 448L,
            465L, 466L, 468L, 472L, 475L, 483L, 484L, 485L, 488L, 491L, 494L, 497L,
            509L, 510L, 512L, 523L, 527L, 529L, 532L, 534L, 558L, 570L, 573L, 577L,
            585L, 594L, 595L, 596L, 611L, 614L, 616L, 620L, 625L, 637L, 647L, 652L,
            672L, 688L, 695L, 700L, 702L, 713L, 718L, 721L, 725L, 730L, 731L, 733L,
            742L, 744L, 751L, 753L, 758L, 759L, 763L, 778L, 784L, 793L, 795L, 837L,
            853L, 925L, 965L, 973L, 990L, 1000L, 1028L, 1135L, 1140L, 1225L, 1227L, 1256L,
            1272L, 1294L, 1295L, 1322L, 1356L, 1375L, 1394L, 1413L, 1437L, 1457L, 1474L, 1498L,
            1508L, 1517L, 1529L, 1550L, 1630L, 1668L, 1712L, 1764L, 1806L, 1820L, 1821L, 1825L,
            1881L, 1972L, 1987L, 2018L, 2066L, 2141L, 2171L, 2252L, 2265L, 2351L, 2381L, 2383L,
            2434L, 2478L, 2494L, 2518L, 2543L, 2629L, 2642L, 2676L, 2705L, 2717L, 2719L, 2872L,
            2917L, 2948L, 3074L, 3288L, 3465L, 3506L, 4018L, 4054L, 4095L, 5711L, 5749L, 5931L,
            5953L, 6192L, 6200L, 6280L, 6984L, 8789L, 8854L, 8934L, 9047L, 9060L, 9196L, 9408L,
            9464L, 9603L, 9773L, 9779L, 10095L, 10200L, 10201L, 12314L, 12431L, 12455L, 13150L, 13547L,
            13668L, 14258L, 14422L, 14498L, 14824L, 15085L, 15301L, 15570L, 15963L, 16104L, 16154L, 16160L,
            16210L, 16271L, 16490L, 16644L, 16810L, 18476L, 18558L, 18747L, 18763L, 19417L, 19516L, 19752L,
            19932L, 20134L, 20406L, 20558L, 20566L, 21001L, 21103L, 21260L, 21274L, 21361L, 21489L, 21608L,
            21895L, 21929L, 21951L, 21954L, 22133L, 22433L, 22597L, 22603L, 22659L, 22959L, 23118L, 23133L,
            23171L, 23251L, 23436L, 23448L, 23484L, 23514L, 23656L, 23694L, 23800L, 23822L, 24030L, 24152L,
            24202L, 24511L, 24512L, 24618L, 24636L, 24670L, 24784L, 24785L, 25110L, 25548L, 25644L, 25891L,
            26012L, 26475L, 26659L, 26945L, 26947L, 27072L, 27103L, 27272L, 27572L, 27991L, 27993L, 28082L,
            28116L, 28190L, 28317L, 28328L, 28358L, 28746L, 28959L, 29007L, 29028L, 29134L, 29190L, 29255L,
            29277L, 29319L, 29350L, 29592L, 29719L, 29939L, 29965L, 30008L, 30281L, 30486L, 30545L, 31900L,
            31930L, 31978L, 32347L, 32420L, 32466L, 32472L, 32540L, 32621L, 32626L, 32875L, 32902L, 33094L,
            33243L, 33252L, 33460L, 33530L, 33532L, 33557L, 33593L, 33606L, 33699L, 33988L, 34529L, 34621L,
            34868L, 34925L, 36241L, 59779L, 91769L, 92233L
    };

    private static final int FIRST_SEEDS = 300;

    static LongStream seeds() {
        return LongStream.concat(LongStream.rangeClosed(1, FIRST_SEEDS).filter(seed -> generate(seed) != null), Arrays.stream(REGRESSION_SEEDS));
    }

    @ParameterizedTest(name = "seed {0}")
    @MethodSource("seeds")
    void loadAndSaveWithComments(final long seed) throws IOException {
        final Case c = generate(seed);
        assertNotNull(c, "seed " + seed + " does not generate a valid YAML");
        c.check();
    }

    /**
     * Comments inserted within a block scalar (<code>|</code>, <code>&gt;</code>) or a quoted scalar in several lines,
     * which were read as comments in 1.8.5.
     */
    @ParameterizedTest(name = "seed {0}")
    @ValueSource(longs = {6280, 13547, 15301, 16160, 18747, 19516, 19932, 20406, 20566, 21361, 22433, 22959, 23822, 26945, 29007, 29350, 29719, 30545, 34621})
    void commentWithinScalarIsContent(final long seed) throws IOException {
        final Case c = generate(seed);
        assertNotNull(c, "seed " + seed + " does not generate a valid YAML");
        assertFalse(c.content.isEmpty(), "seed " + seed + " has no comments within a scalar:\n" + c.yaml);
        c.check();
    }

    // ------------------------------------------------------------------------------------------------ Generator

    private static final String[] STRINGS = {
            "a", "b c", "key", "value", "#", "a # b", "# c", "a #b", "x: y", "- z", "-", "?", "? q", ":", "a:b", "'", "\"", "it's", "say \"hi\"",
            "", " ", "  lead", "trail  ", "multi\nline", "multi\nline\n", "\nlead", "a\n\nb", "tab\there", "{", "[x]", "&anchor", "*alias", "!tag",
            "|", ">", "| x", "%", "@", "`", "true", "null", "~", "1", "1.5", "0x10", "yes", "long value that will be wrapped by the dumper when the width is small enough to split it",
            "ünïcödé", "e\u0301", "a\\b", "back\\slash"
    };

    private static final class Generator {
        private final Random random;

        Generator(final long seed) {
            this.random = new Random(seed);
        }

        String string() {
            return STRINGS[this.random.nextInt(STRINGS.length)];
        }

        Object scalar() {
            switch (this.random.nextInt(8)) {
                case 0: return this.random.nextInt(100);
                case 1: return this.random.nextBoolean();
                case 2: return null;
                case 3: return this.random.nextInt(1000) / 10.0;
                default: return this.string();
            }
        }

        Object value(final int depth) {
            final int r = this.random.nextInt(10);
            if (depth <= 0 || r < 5) {
                return this.scalar();
            }
            if (r < 7) {
                return this.list(depth - 1);
            }
            return this.map(depth - 1);
        }

        List<Object> list(final int depth) {
            final int n = this.random.nextInt(4);
            final List<Object> list = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                list.add(this.value(depth));
            }
            return list;
        }

        Map<String, Object> map(final int depth) {
            final int n = this.random.nextInt(4);
            final Map<String, Object> map = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                String key = this.random.nextInt(3) == 0 ? this.string() : "k" + this.random.nextInt(20);
                if (key.trim().isEmpty() || key.contains(".")) {
                    key = "k" + this.random.nextInt(20); // empty keys are not supported, . is the path separator
                }
                final Object value = this.value(depth);
                map.put(key, value == null ? "v" : value); // a null value removes the key
            }
            return map;
        }

        DumperOptions dumperOptions() {
            final DumperOptions options = new DumperOptions();
            options.setIndent(2 + this.random.nextInt(3));
            options.setIndicatorIndent(this.random.nextInt(Math.max(1, options.getIndent() - 1)));
            options.setIndentWithIndicator(this.random.nextBoolean());
            options.setWidth(this.random.nextBoolean() ? 80 : 20 + this.random.nextInt(40));
            options.setSplitLines(this.random.nextInt(4) != 0);
            final DumperOptions.ScalarStyle[] styles = DumperOptions.ScalarStyle.values();
            options.setDefaultScalarStyle(this.random.nextInt(3) == 0 ? styles[this.random.nextInt(styles.length)] : DumperOptions.ScalarStyle.PLAIN);
            options.setDefaultFlowStyle(DumperOptions.FlowStyle.BLOCK);
            return options;
        }

        /**
         * Insert comment lines above random lines, indented like the line, and side comments after random lines.
         */
        String insertComments(final String yaml, final List<String> comments) {
            final String[] lines = yaml.split("\n", -1);
            final StringBuilder builder = new StringBuilder();
            int c = 0;
            for (int i = 0; i < lines.length; i++) {
                if (i < lines.length - 1 && this.random.nextInt(3) == 0) {
                    int indent = 0;
                    while (indent < lines[i].length() && lines[i].charAt(indent) == ' ') {
                        indent++;
                    }
                    final String comment = "comment" + (c++);
                    comments.add(comment);
                    builder.append(String.join("", Collections.nCopies(indent, " "))).append("# ").append(comment).append('\n');
                }
                builder.append(lines[i]);
                if (this.random.nextInt(4) == 0 && !lines[i].trim().isEmpty()) {
                    final String comment = "side" + (c++);
                    comments.add(comment);
                    builder.append(" # ").append(comment);
                }
                if (i < lines.length - 1) {
                    builder.append('\n');
                }
            }
            return builder.toString();
        }
    }

    /**
     * Generate the YAML with comments of a seed.
     *
     * @return the case, or null if the YAML is not valid or it is not supported without comments either
     */
    static Case generate(final long seed) {
        final Generator generator = new Generator(seed);
        final Map<String, Object> data = generator.map(4);
        if (data.isEmpty()) {
            return null;
        }
        final String dump = new Yaml(generator.dumperOptions()).dump(data);
        final List<String> comments = new ArrayList<>();
        final String yaml = generator.insertComments(dump, comments);
        try {
            new Yaml(new LoaderOptions()).load(yaml);
            final String withoutComments = YamlFile.loadConfigurationFromString(yaml, false).saveToString();
            return new Case(seed, yaml, comments, withoutComments);
        } catch (final Exception e) {
            return null;
        }
    }

    static final class Case {
        final long seed;
        final String yaml;
        final List<String> comments;
        final String withoutComments;

        /**
         * The comments inserted within a scalar, which are content.
         */
        final List<String> content = new ArrayList<>();

        Case(final long seed, final String yaml, final List<String> comments, final String withoutComments) {
            this.seed = seed;
            this.yaml = yaml;
            this.comments = comments;
            this.withoutComments = withoutComments;
            final List<int[]> scalars = scalarRanges(yaml);
            for (final String comment : comments) {
                if (occurrences(yaml, scalars, comment)[1]) {
                    this.content.add(comment);
                }
            }
        }

        void check() throws IOException {
            final Yaml yaml = new Yaml(new LoaderOptions());

            final String saved = YamlFile.loadConfigurationFromString(this.yaml, true).saveToString();
            final String message = "seed " + this.seed + "\n--- input\n" + this.yaml + "\n--- saved\n" + saved;

            final Object data;
            try {
                data = yaml.load(saved);
            } catch (final Exception e) {
                fail("Invalid YAML: " + e.getMessage() + "\n" + message);
                return;
            }
            assertEquals(yaml.load(this.withoutComments), data, "Data changed\n" + message);

            assertEquals(saved, YamlFile.loadConfigurationFromString(saved, true).saveToString(), "Not stable\n" + message);

            // Values that are not kept even without comments (e.g. an invalid !!bool) remove their keys with their comments
            final boolean dataKept = Objects.equals(data, yaml.load(this.yaml));

            final List<int[]> scalars = scalarRanges(saved);
            for (final String comment : this.comments) {
                final boolean asComment = occurrences(saved, scalars, comment)[0];
                if (this.content.contains(comment)) {
                    assertFalse(asComment, comment + " is content, not a comment\n" + message);
                } else if (dataKept) {
                    assertTrue(asComment, comment + " lost\n" + message);
                }
            }
        }
    }

    /**
     * Get the ranges [start, end) of the YAML that are the content of a scalar, a key or a value.
     */
    static List<int[]> scalarRanges(final String yaml) {
        final List<int[]> ranges = new ArrayList<>();
        for (final Event event : new Yaml(new LoaderOptions()).parse(new StringReader(yaml))) {
            if (event instanceof ScalarEvent) {
                final ScalarEvent scalar = (ScalarEvent) event;
                int start = scalar.getStartMark().getIndex();
                final int end = scalar.getEndMark().getIndex();
                if (scalar.getScalarStyle() == DumperOptions.ScalarStyle.LITERAL || scalar.getScalarStyle() == DumperOptions.ScalarStyle.FOLDED) {
                    // The header line of a block scalar may have a comment, its content starts in the next line
                    final int lineEnd = yaml.indexOf('\n', start);
                    start = lineEnd < 0 ? end : lineEnd + 1;
                }
                if (start < end) {
                    ranges.add(new int[]{start, end});
                }
            }
        }
        return ranges;
    }

    /**
     * Find where a comment is written.
     *
     * @return if it is written as a comment (outside the scalars), and if it is written as content of a scalar
     */
    static boolean[] occurrences(final String yaml, final List<int[]> scalars, final String comment) {
        boolean asComment = false;
        boolean asContent = false;
        final Matcher matcher = Pattern.compile("#\\s*" + comment + "(?![0-9])").matcher(yaml);
        while (matcher.find()) {
            boolean inScalar = false;
            for (final int[] range : scalars) {
                if (matcher.start() >= range[0] && matcher.start() < range[1]) {
                    inScalar = true;
                    break;
                }
            }
            if (inScalar) {
                asContent = true;
            } else {
                asComment = true;
            }
        }
        return new boolean[]{asComment, asContent};
    }
}
