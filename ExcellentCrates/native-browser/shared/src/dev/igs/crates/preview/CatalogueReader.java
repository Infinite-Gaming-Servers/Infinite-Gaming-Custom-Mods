package dev.igs.crates.preview;

import java.io.IOException;
import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Server-thread submissions, with one read in flight per running server. */
final class CatalogueReader implements AutoCloseable {
    private final ExecutorService worker = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "igs-crates-config-reader");
        thread.setDaemon(true);
        return thread;
    });
    private boolean pending;

    boolean submit(Path folder, Executor server, Consumer<Optional<UpstreamCatalogue.Copy>> callback) {
        if (pending || worker.isShutdown()) return false;
        pending = true;
        worker.execute(() -> {
            var copy = read(folder);
            if (worker.isShutdown()) return;
            server.execute(() -> {
                pending = false;
                if (!worker.isShutdown()) callback.accept(copy);
            });
        });
        return true;
    }

    private static Optional<UpstreamCatalogue.Copy> read(Path folder) {
        try {
            return Optional.of(UpstreamCatalogue.copy(folder));
        } catch (IOException | RuntimeException refused) {
            return Optional.empty();
        }
    }

    @Override public void close() {
        worker.shutdownNow();
    }
}
