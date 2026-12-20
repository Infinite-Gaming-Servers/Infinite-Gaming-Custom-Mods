package @package@.config;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.electronwill.nightconfig.core.CommentedConfig;
import com.electronwill.nightconfig.core.io.ParsingMode;
import com.electronwill.nightconfig.toml.TomlFormat;
import com.electronwill.nightconfig.toml.TomlParser;
import com.electronwill.nightconfig.toml.TomlWriter;

public final class ConfigSpec {
    private final Map<String, ConfigValue<?>> entries;
    private final Map<String, String> sectionComments;
    private CommentedConfig config;
    private Path file;

    private ConfigSpec(Map<String, ConfigValue<?>> entries, Map<String, String> sectionComments) {
        this.entries = entries;
        this.sectionComments = sectionComments;
        entries.values().forEach(entry -> entry.spec = this);
    }

    public synchronized void load(Path path) {
        file = path;
        try {
            config = CommentedConfig.of(LinkedHashMap::new, TomlFormat.instance());
            if (Files.exists(path)) {
                try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                    new TomlParser().parse(reader, config, ParsingMode.REPLACE);
                }
            }
            entries.values().forEach(entry -> entry.read(config));
            save();
        } catch (IOException e) {
            throw new IllegalStateException("Could not load configuration " + path, e);
        }
    }

    public synchronized void save() {
        if (file == null) {
            return;
        }
        entries.forEach((path, entry) -> {
            config.set(path, entry.get());
            if (!entry.comment.isBlank()) {
                config.setComment(path, entry.comment);
            }
        });
        sectionComments.forEach(config::setComment);
        try {
            Files.createDirectories(file.getParent());
            Path temporary = Files.createTempFile(file.getParent(), file.getFileName().toString(), ".tmp");
            try {
                try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8)) {
                    new TomlWriter().write(config, writer);
                }
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING);
            } finally {
                Files.deleteIfExists(temporary);
            }
        } catch (IOException e) {
            throw new IllegalStateException("Could not save configuration " + file, e);
        }
    }

    public static class ConfigValue<T> {
        private final String path;
        private final String comment;
        private final T fallback;
        private final Predicate<Object> validator;
        private volatile T value;
        private ConfigSpec spec;

        private ConfigValue(String path, String comment, T fallback, Predicate<Object> validator) {
            this.path = path;
            this.comment = comment;
            this.fallback = fallback;
            this.validator = validator;
            this.value = fallback;
        }

        @SuppressWarnings("unchecked")
        private void read(CommentedConfig config) {
            Object stored = config.get(path);
            value = validator.test(stored) ? (T) stored : fallback;
        }

        public T get() {
            return value;
        }

        public void set(T value) {
            if (!validator.test(value)) {
                throw new IllegalArgumentException("Invalid config value for " + path);
            }
            this.value = value;
        }

        public void save() {
            spec.save();
        }
    }

    public static final class BooleanValue extends ConfigValue<Boolean> {
        private BooleanValue(String path, String comment, boolean fallback) {
            super(path, comment, fallback, value -> value instanceof Boolean);
        }
    }

    public static final class IntValue extends ConfigValue<Integer> {
        private IntValue(String path, String comment, int fallback, int min, int max) {
            super(path, comment, fallback, value -> value instanceof Integer i && i >= min && i <= max);
        }
    }

    public static final class Builder {
        private final Map<String, ConfigValue<?>> entries = new LinkedHashMap<>();
        private final Map<String, String> sectionComments = new LinkedHashMap<>();
        private final List<String> sections = new ArrayList<>();
        private String comment = "";

        public void push(String section, String description) {
            sections.add(section);
            sectionComments.put(String.join(".", sections), description);
        }

        public void pop() {
            sections.removeLast();
        }

        public Builder comment(String... lines) {
            comment = String.join("\n", lines);
            return this;
        }

        private String path(String key) {
            return String.join(".", sections) + "." + key;
        }

        private <T extends ConfigValue<?>> T add(String key, T entry) {
            entries.put(path(key), entry);
            comment = "";
            return entry;
        }

        public <T> ConfigValue<T> define(String key, T fallback) {
            return define(key, fallback, fallback.getClass()::isInstance);
        }

        public <T> ConfigValue<T> define(String key, T fallback, Predicate<Object> validator) {
            return add(key, new ConfigValue<>(path(key), comment, fallback,
                    value -> fallback.getClass().isInstance(value) && validator.test(value)));
        }

        public BooleanValue define(String key, boolean fallback) {
            return add(key, new BooleanValue(path(key), comment, fallback));
        }

        public IntValue defineInRange(String key, int fallback, int min, int max) {
            return add(key, new IntValue(path(key), comment, fallback, min, max));
        }

        public <T> ConfigValue<List<? extends T>> defineListAllowEmpty(String key, List<? extends T> fallback,
                                                                       Supplier<T> unused, Predicate<Object> validator) {
            return add(key, new ConfigValue<>(path(key), comment, fallback,
                    value -> value instanceof List<?> list && list.stream().allMatch(validator)));
        }

        public ConfigSpec build() {
            return new ConfigSpec(new LinkedHashMap<>(entries), new LinkedHashMap<>(sectionComments));
        }
    }
}
