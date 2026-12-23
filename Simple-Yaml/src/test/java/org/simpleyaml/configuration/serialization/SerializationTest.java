package org.simpleyaml.configuration.serialization;

import org.hamcrest.core.IsEqual;
import org.junit.jupiter.api.Test;
import org.simpleyaml.configuration.file.YamlFile;
import org.simpleyaml.examples.Person;
import org.simpleyaml.utils.TestResources;

import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Tests regarding (de-)serialization
 */
public class SerializationTest {

    private final Person steve = new Person("943082B", "Steve", 2006);

    @Test
    void getObject_returnsCorrectSerializableObject() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("serialization.yml"));
        yamlFile.load();

        var obj = yamlFile.getObject("person", Person.class);

        assertThat("Incorrect object deserialized", steve, new IsEqual<>(obj));
    }

    @Test
    void getObject_returnsDefault() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("serialization.yml"));
        yamlFile.load();

        var obj = yamlFile.getObject("non-existing-person", Person.class, steve);

        assertThat("Specified def value was not returned by getObject()", steve, new IsEqual<>(obj));
    }

    @Test
    void getObject_disallowsNullClass() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("serialization.yml"));
        yamlFile.load();

        assertThrows(IllegalArgumentException.class, () -> yamlFile.getObject("non-existing-person", null));
    }

    //TODO should this behave like that?
    @Test
    void getObject_disallowsNullPath() throws Exception {
        final YamlFile yamlFile = new YamlFile(TestResources.getResourceURI("serialization.yml"));
        yamlFile.load();

        assertThrows(IllegalArgumentException.class, () -> yamlFile.getObject("non-existing-person", null));
    }
}
