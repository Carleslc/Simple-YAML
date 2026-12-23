package org.simpleyaml.utils;

import org.simpleyaml.configuration.ConfigurationSection;

import java.lang.reflect.Array;
import java.util.Map;

public final class SectionUtils {

    public static void convertMapsToSections(final Map<?, ?> values, final ConfigurationSection section) {
        if (values == null) {
            return;
        }
        for (final Map.Entry<?, ?> entry : values.entrySet()) {
            Object keyObject = entry.getKey();
            String key;
            if (keyObject == null) {
                key = "";
            } else {
                key = keyObject.toString();
            }
            final Object value = entry.getValue();

            if (value instanceof Map) {
                convertMapsToSections((Map<?, ?>) value, section.createSection(key));
            } else {
                section.set(key, value);
            }
        }
    }

    /**
     * Casts a value to a class without converting it.
     *
     * @param value the value to cast
     * @param clazz the class, a primitive class is the same as its wrapper
     * @param <T>   the type of the class
     * @return the value, or null if it is not an instance of the class
     */
    @SuppressWarnings("unchecked")
    public static <T> T cast(final Object value, final Class<T> clazz) {
        Validate.notNull(clazz, "Class cannot be null");
        // The elements of a primitive array are read as their wrapper
        final Class<?> type = clazz.isPrimitive() && clazz != void.class ? Array.get(Array.newInstance(clazz, 1), 0).getClass() : clazz;
        return type.isInstance(value) ? (T) value : null;
    }

}
