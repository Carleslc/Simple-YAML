package org.simpleyaml.configuration;

/**
 * A value that is stored with additional data, like the quote style to write it.
 * <p>
 * The getters of {@link MemorySection} return the wrapped value.
 *
 * @param <T> the type of the wrapped value
 */
public interface ValueWrapper<T> {

    /**
     * Gets the wrapped value.
     *
     * @return the value without the additional data
     */
    T getValue();

}
