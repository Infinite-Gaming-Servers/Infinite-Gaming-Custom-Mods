package com.infinitecommunications.bridge.platform;

import java.nio.file.Path;
import java.util.Objects;
import java.util.function.Predicate;

public final class Platform {
    private static Services services;

    private Platform() {}

    public static void initialize(Path configDirectory, Predicate<String> modLoaded) {
        services = new Services(Objects.requireNonNull(configDirectory), Objects.requireNonNull(modLoaded));
    }

    public static Path configDirectory() {
        return services.configDirectory();
    }

    public static boolean isModLoaded(String modId) {
        return services.modLoaded().test(modId);
    }

    private record Services(Path configDirectory, Predicate<String> modLoaded) {}
}
