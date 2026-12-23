package org.simpleyaml.configuration.serialization;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.simpleyaml.configuration.file.YamlFile;
import org.simpleyaml.examples.Person;
import org.simpleyaml.utils.TestResources;

import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Tests regarding (de-)serialization
 */
class SerializationTest {

    private final Person steve = new Person("943082B", "Steve", 2006);
    private final Person alex = new Person("112233C", "Alex", 2009);

    private YamlFile yamlFile;

    @BeforeAll
    static void registerClasses() {
        ConfigurationSerialization.registerClass(Person.class);
    }

    @BeforeEach
    void load() throws Exception {
        this.yamlFile = new YamlFile(TestResources.getResourceURI("serialization.yml"));
        this.yamlFile.load();
    }

    @Test
    void getObject_returnsCorrectSerializableObject() {
        this.yamlFile.set("section.person", this.steve);
        this.yamlFile.set("list", Collections.singletonList(this.steve));

        assertEquals(this.steve, this.yamlFile.getObject("person", Person.class));
        assertEquals(this.steve, this.yamlFile.getObject("person", Person.class, this.alex));
        assertEquals(this.steve, this.yamlFile.getObject("person", ConfigurationSerializable.class));
        assertEquals(this.steve, this.yamlFile.getObject("section.person", Person.class));
        assertEquals(this.steve, this.yamlFile.getSection("section").getObject("person", Person.class));
        assertEquals(this.steve, this.yamlFile.getObject("list[0]", Person.class));
        assertEquals(Collections.singletonList(this.steve), this.yamlFile.getObject("list", List.class));
    }

    @Test
    void getObject_returnsDefault() {
        assertNull(this.yamlFile.getObject("non-existing-person", Person.class));
        assertEquals(this.steve, this.yamlFile.getObject("non-existing-person", Person.class, this.steve));

        this.yamlFile.addDefault("non-existing-person", this.alex);

        assertEquals(this.alex, this.yamlFile.getObject("non-existing-person", Person.class));
        assertEquals(this.steve, this.yamlFile.getObject("non-existing-person", Person.class, this.steve));
        assertNull(this.yamlFile.getObject("non-existing-person", Person.class, null));
    }

    @Test
    void getObject_returnsDefaultForOtherTypes() {
        this.yamlFile.set("person", "Steve");

        assertNull(this.yamlFile.getObject("person", Person.class));
        assertEquals(this.steve, this.yamlFile.getObject("person", Person.class, this.steve));

        this.yamlFile.addDefault("person", this.alex);
        assertEquals(this.alex, this.yamlFile.getObject("person", Person.class));

        this.yamlFile.addDefault("person", "Alex");
        assertNull(this.yamlFile.getObject("person", Person.class));
    }

    @Test
    void getObject_doesNotConvertNumbers() {
        this.yamlFile.set("port", 8080);

        assertEquals(8080, this.yamlFile.getObject("port", Integer.class));
        assertEquals(8080, this.yamlFile.getObject("port", Number.class));
        assertNull(this.yamlFile.getObject("port", Long.class));
        assertNull(this.yamlFile.getObject("port", String.class));
        assertEquals(1L, this.yamlFile.getObject("port", Long.class, 1L));
    }

    @Test
    void getObject_allowsPrimitiveClasses() {
        this.yamlFile.set("port", 8080);
        this.yamlFile.set("enabled", true);
        this.yamlFile.addDefault("ratio", 0.5);

        final int port = this.yamlFile.getObject("port", int.class);
        final boolean enabled = this.yamlFile.getObject("enabled", boolean.class);
        final double ratio = this.yamlFile.getObject("ratio", double.class);

        assertEquals(8080, port);
        assertTrue(enabled);
        assertEquals(0.5, ratio);
        assertNull(this.yamlFile.getObject("port", long.class));
        assertEquals(1, this.yamlFile.getObject("missing", int.class, 1));
        assertNull(this.yamlFile.getObject("port", void.class));
    }

    @Test
    void getObject_disallowsNullClass() {
        assertThrows(IllegalArgumentException.class, () -> this.yamlFile.getObject("person", null));
        assertThrows(IllegalArgumentException.class, () -> this.yamlFile.getObject("person", null, this.steve));
    }

    @Test
    void getObject_disallowsNullPath() {
        assertThrows(IllegalArgumentException.class, () -> this.yamlFile.getObject(null, Person.class));
        assertThrows(IllegalArgumentException.class, () -> this.yamlFile.getObject(null, Person.class, this.steve));
    }
}
