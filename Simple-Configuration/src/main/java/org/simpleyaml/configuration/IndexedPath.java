package org.simpleyaml.configuration;

import org.simpleyaml.utils.StringUtils;

import java.util.*;
import java.util.regex.Matcher;

/** Writes indexed paths, resolving section indices in the same order as MemorySection.get. */
final class IndexedPath {

    private IndexedPath() {}

    /**
     * Split a path into names and integer indices before modifying any container.
     * Return false for ordinary paths (including keys with literal brackets).
     */
    static boolean set(final MemorySection root, final String path, final Object value) {
        return set(root, path, value, false);
    }

    /** Write any path, copying the default maps it goes through instead of changing them. */
    static void write(final MemorySection root, final String path, final Object value) {
        set(root, path, value, true);
    }

    private static boolean set(final MemorySection root, final String path, final Object value, final boolean ordinary) {
        final char separator = root.getRoot().options().pathSeparator();
        final Deque<Object> steps = new ArrayDeque<>();
        boolean indexed = false;
        int start = 0;
        int end;
        do {
            end = StringUtils.firstSeparatorIndex(path, separator, start);
            String name = path.substring(start, end < 0 ? path.length() : end);
            final Deque<Integer> indices = new ArrayDeque<>();
            Matcher matcher = StringUtils.LIST_INDEX.matcher(name);
            while (matcher.matches()) {
                final Integer index = StringUtils.parseListIndex(matcher.group(2));
                if (index == null) {
                    return true; // Overflow is out of bounds, even in an intermediate step.
                }
                indices.addFirst(index);
                name = matcher.group(1);
                matcher = StringUtils.LIST_INDEX.matcher(name);
            }
            if (!name.isEmpty() || indices.isEmpty()) {
                steps.add(name);
            }
            steps.addAll(indices);
            indexed |= !indices.isEmpty();
            start = end + 1;
        } while (end >= 0);

        if (indexed || ordinary) {
            write(root, steps, value);
        }
        return indexed;
    }

    /** Return true only if the write succeeded, so failed lookups never materialize defaults. */
    @SuppressWarnings("unchecked")
    private static boolean write(final Object target, final Deque<Object> steps, final Object value) {
        final Object container = MemorySection.unwrap(target);
        Object key = steps.removeFirst();
        final boolean indexed = key instanceof Integer;
        if (indexed) {
            final int index = (Integer) key;
            if (container instanceof Collection) {
                final Collection<Object> items = (Collection<Object>) container;
                if (steps.isEmpty()) {
                    return setElement(items, index, value);
                }
                return write(MemorySection.getIndexed(items, index), steps, value);
            }
            if (container instanceof ConfigurationSection) {
                key = MemorySection.getIndexed(((ConfigurationSection) container).getKeys(false), index);
            } else if (container instanceof Map) {
                key = MemorySection.getIndexed(((Map<?, ?>) container).keySet(), index);
            }
            if (key == null) {
                return false;
            }
        }

        if (container instanceof MemorySection) {
            final MemorySection section = (MemorySection) container;
            if (!steps.isEmpty()) {
                final String name = (String) key;
                if (!section.map.containsKey(name)) {
                    return writeInherited(section, name, steps, value);
                }
                // An indexed key is already resolved
                final Object child = indexed ? section.map.get(name) : section.get(name, null);
                return write(child, steps, value);
            }
            return MemorySection.put(section.map, key, value);
        }
        if (container instanceof Map) {
            final Map<?, ?> map = (Map<?, ?>) container;
            if (steps.isEmpty()) {
                return MemorySection.put(map, key, value);
            }
            final Object child = map.get(key);
            if (!indexed && value != null && steps.peek() instanceof String && !MemorySection.isSection(MemorySection.unwrap(child))) {
                // Add the missing map, as it is done with the sections
                final Map<Object, Object> created = new LinkedHashMap<>();
                return write(created, steps, value) && MemorySection.put(map, key, created);
            }
            return write(child, steps, value);
        }
        return false;
    }

    private static boolean writeInherited(final MemorySection section, final String name,
                                          final Deque<Object> steps, final Object value) {
        final Object inherited = section.getDefault(name);
        final Object child;
        if (inherited instanceof Map || inherited instanceof Collection) {
            child = copy(inherited, new IdentityHashMap<>());
        } else {
            // Resolve the first section index before creating a local section.
            // With copyDefaults disabled its initial key set would be empty.
            if (steps.peek() instanceof Integer) {
                if (!(inherited instanceof ConfigurationSection)) {
                    return false;
                }
                final Set<String> keys = ((ConfigurationSection) inherited).getKeys(false);
                final Object key = MemorySection.getIndexed(keys, (Integer) steps.remove());
                if (key == null) {
                    return false;
                }
                steps.addFirst(key);
            }
            child = new MemorySection(section, name);
        }
        if (!write(child, steps, value)) {
            return false;
        }
        section.map.put(name, child);
        return true;
    }

    // Detach nested mutable values as well, including siblings that may be edited on a later write.
    private static Object copy(final Object source, final Map<Object, Object> copies) {
        if (copies.containsKey(source)) {
            return copies.get(source);
        }
        if (source instanceof Map) {
            final Map<Object, Object> result = new LinkedHashMap<>();
            copies.put(source, result);
            ((Map<?, ?>) source).forEach((key, value) -> result.put(key, copy(value, copies)));
            return result;
        }
        if (source instanceof Collection) {
            final Collection<Object> result = source instanceof Set ? new LinkedHashSet<>() : new ArrayList<>();
            copies.put(source, result);
            for (final Object item : (Collection<?>) source) {
                result.add(copy(item, copies));
            }
            return result;
        }
        return source;
    }

    private static boolean setElement(final Collection<Object> items, final int index, final Object value) {
        if (value != null && (index == -1 || index == items.size() || (index == 0 && !(items instanceof List)))) {
            return items.add(value);
        }
        final int position = MemorySection.asListIndex(index, items.size());
        if (!(items instanceof List) || position < 0 || position >= items.size()) {
            return false;
        }
        final List<Object> list = (List<Object>) items;
        if (value == null) {
            list.remove(position);
        } else {
            list.set(position, value);
        }
        return true;
    }
}
