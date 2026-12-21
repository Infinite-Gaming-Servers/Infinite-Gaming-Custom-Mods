package com.infinitegamingservers.prism;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.BiConsumer;

final class AuditJournal {
    private static final Gson JSON = new Gson();
    private final Path directory;
    private final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(8192), task -> {
            Thread thread = new Thread(task, "Infinite Prism journal");
            thread.setDaemon(true);
            return thread;
        });
    private volatile boolean gap;

    AuditJournal(Path directory) {
        this.directory = directory;
    }

    boolean healthy() {
        return !gap;
    }

    void append(List<Entry> entries) {
        if (entries.isEmpty()) return;
        try {
            worker.execute(() -> {
                try {
                    Files.createDirectories(directory);
                    StringBuilder lines = new StringBuilder();
                    for (Entry entry : entries) lines.append(JSON.toJson(entry)).append('\n');
                    Files.writeString(file(date(entries.get(0).time())), lines,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException | RuntimeException error) {
                    markGap(error);
                }
            });
        } catch (RejectedExecutionException busy) {
            markGap(busy);
        }
    }

    boolean query(Query query, BiConsumer<List<Entry>, Exception> callback) {
        try {
            worker.execute(() -> {
                List<Entry> entries;
                try {
                    entries = read(query);
                } catch (IOException | RuntimeException error) {
                    callback.accept(List.of(), error);
                    return;
                }
                callback.accept(entries, null);
            });
            return true;
        } catch (RejectedExecutionException busy) {
            return false;
        }
    }

    private List<Entry> read(Query query) throws IOException {
        ArrayDeque<Entry> entries = new ArrayDeque<>();
        LocalDate last = date(query.until());
        for (LocalDate day = date(query.since()); !day.isAfter(last); day = day.plusDays(1)) {
            Path path = file(day);
            if (Files.notExists(path)) continue;
            try (var reader = Files.newBufferedReader(path)) {
                String line;
                while (!Thread.currentThread().isInterrupted() && (line = reader.readLine()) != null) {
                    Entry entry = decode(line, path);
                    if (!query.includes(entry)) continue;
                    if (entries.size() == query.limit()) {
                        if (query.complete()) throw new IOException("Too many changes. Narrow the radius or time window.");
                        entries.removeFirst();
                    }
                    entries.addLast(entry);
                }
            }
        }
        if (Thread.currentThread().isInterrupted()) throw new IOException("Prism query interrupted");
        return new ArrayList<>(entries);
    }

    private static Entry decode(String line, Path path) throws IOException {
        try {
            // Minecraft 1.19.2's Gson cannot deserialize Java records.
            JsonObject entry = JSON.fromJson(line, JsonObject.class);
            return new Entry(entry.get("time").getAsLong(), entry.get("player").getAsString(),
                entry.get("uuid").getAsString(), entry.get("kind").getAsString(),
                entry.get("dimension").getAsString(), entry.get("x").getAsInt(), entry.get("y").getAsInt(),
                entry.get("z").getAsInt(), entry.get("before").getAsString(), entry.get("after").getAsString(),
                entry.get("claims").getAsString());
        } catch (JsonParseException | IllegalStateException | UnsupportedOperationException
                | NumberFormatException | NullPointerException invalid) {
            throw new IOException("Malformed Prism journal record in " + path.getFileName(), invalid);
        }
    }

    private void markGap(Exception error) {
        if (!gap) Prism.LOG.error("Prism missed a journal write. Audit history may be incomplete.", error);
        gap = true;
    }

    private Path file(LocalDate day) {
        return directory.resolve(day + ".jsonl");
    }

    private static LocalDate date(long time) {
        return Instant.ofEpochMilli(time).atZone(ZoneOffset.UTC).toLocalDate();
    }

    void close() {
        worker.shutdown();
        try {
            if (!worker.awaitTermination(5, TimeUnit.SECONDS)) {
                Prism.LOG.error("Prism journal did not drain before shutdown");
                worker.shutdownNow();
            }
        } catch (InterruptedException interrupted) {
            worker.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    record Entry(long time, String player, String uuid, String kind, String dimension,
                 int x, int y, int z, String before, String after, String claims) {}

    record Query(long since, long until, String dimension, int x, int y, int z, int radius,
                 String actor, int limit, boolean complete, String action, boolean matchUuid) {
        Query(long since, long until, String dimension, int x, int y, int z, int radius,
              String actor, int limit, boolean complete) {
            this(since, until, dimension, x, y, z, radius, actor, limit, complete, null, false);
        }

        boolean includes(Entry entry) {
            if (entry.time() < since || entry.time() > until || !dimension.equals(entry.dimension())
                    || action != null && !action.equals(entry.kind())
                    || actor != null && !actor.equalsIgnoreCase(matchUuid && actor.length() == 36
                        ? entry.uuid() : entry.player())) return false;
            long dx = (long) entry.x() - x;
            long dy = (long) entry.y() - y;
            long dz = (long) entry.z() - z;
            return Math.abs(dx) <= radius && Math.abs(dy) <= radius && Math.abs(dz) <= radius;
        }
    }
}
