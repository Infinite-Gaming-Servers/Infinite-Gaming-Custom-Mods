package dev.igs.crates.preview;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.tree.CommandNode;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.*;
import java.util.function.*;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import javax.sql.DataSource;



/** A bounded worker owns the optional Connector/J pool for one server lifecycle. */
final class KeyCommands<S> implements AutoCloseable {
    private static final String DRIVER = "42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4";
    private final BiPredicate<S,CratePermission> allowed;
    final Function<S,UUID> actor;
    final BiConsumer<S,String> feedback;
    private final Executor server;
    private final ThreadPoolExecutor worker;
    private volatile boolean closed;
    private URLClassLoader loader;
    private AutoCloseable pool;
    private KeyLedger ledger;

    KeyCommands(BiPredicate<S,CratePermission> allowed, Function<S,UUID> actor, BiConsumer<S,String> feedback, Executor server) {
        this.allowed = allowed;
        this.actor = actor;
        this.feedback = feedback;
        this.server = server;
        worker = new ThreadPoolExecutor(1, 1, 0, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32), task -> {
            var thread = new Thread(task, "igs-crates-keys");
            thread.setDaemon(true);
            return thread;
        }) {
            @Override protected void terminated() { release(); }
        };
    }

    static <S> void register(CommandNode<S> parent, BiPredicate<S,CratePermission> access, Supplier<KeyCommands<S>> current) {
        var keys = LiteralArgumentBuilder.<S>literal("keys").requires(source ->
            access.test(source, CratePermission.KEY_BALANCE) || access.test(source, CratePermission.KEY_GIVE)
                || access.test(source, CratePermission.KEY_TAKE));
        for (String action : new String[]{"balance", "give", "take"}) {
            int sign = action.equals("give") ? 1 : action.equals("take") ? -1 : 0;
            var key = RequiredArgumentBuilder.<S,String>argument("key", StringArgumentType.word());
            if (sign == 0) key.executes(ctx -> current.get().submit(ctx, sign));
            else key.then(RequiredArgumentBuilder.<S,Integer>argument("amount", IntegerArgumentType.integer(1, 1000000))
                .then(RequiredArgumentBuilder.<S,String>argument("request", StringArgumentType.word())
                    .executes(ctx -> current.get().submit(ctx, sign))));
            keys.then(LiteralArgumentBuilder.<S>literal(action)
                .requires(source -> access.test(source, CratePermission.keyAction(sign)))
                .then(RequiredArgumentBuilder.<S,String>argument("player", StringArgumentType.word()).then(key)));
        }
        parent.addChild(keys.build());
    }

    static UUID uuid(CommandContext<?> context, String field) {
        String text = StringArgumentType.getString(context, field);
        var id = UUID.fromString(text);
        if (!id.toString().equalsIgnoreCase(text)) throw new IllegalArgumentException();
        return id;
    }

    private int submit(CommandContext<S> context, int sign) {
        S source = context.getSource();
        if (closed || !allowed.test(source, CratePermission.keyAction(sign))) return 0;
        try {
            UUID target = uuid(context, "player");
            UUID request = sign == 0 ? null : uuid(context, "request");
            int amount = sign == 0 ? 0 : sign * IntegerArgumentType.getInteger(context, "amount");
            String key = StringArgumentType.getString(context, "key");
            if (!key.matches("[a-z][a-z0-9_-]{0,31}")) throw new IllegalArgumentException();
            UUID admin = actor.apply(source);
            worker.execute(() -> {
                if (closed) return;
                String result;
                try {
                    int balance = connect().apply(admin, target, key, amount, request);
                    result = request == null ? "Current balance: " + balance : "Balance after request " + request + ": " + balance;
                } catch (IllegalArgumentException invalid) {
                    result = "Check the configured realm, key and available balance.";
                } catch (Exception | LinkageError failure) {
                    release();
                    result = "Key service unavailable or conflicting request. Retry changes with the same request UUID.";
                }
                String message = result;
                if (!closed) server.execute(() -> {
                    if (!closed && allowed.test(source, CratePermission.keyAction(sign))) feedback.accept(source, message);
                });
            });
            return 1;
        } catch (IllegalArgumentException invalid) {
            feedback.accept(source, "Use a full player UUID, lowercase key ID and a full request UUID for changes.");
        } catch (RejectedExecutionException busy) {
            feedback.accept(source, "Key service busy. Retry shortly.");
        }
        return 0;
    }

    static final String RECEIPT = "igs.crates.claim.";

    void recover(UUID player, java.util.Set<String> tags, Consumer<String> clear) {
        var receipts = new java.util.HashMap<UUID,String>();
        for (String tag : tags) {
            if (!tag.startsWith(RECEIPT) || tag.length() != RECEIPT.length()+36) continue;
            try {
                UUID id = UUID.fromString(tag.substring(RECEIPT.length()));
                if (tag.equals(RECEIPT+id)) receipts.put(id,tag);
            } catch (IllegalArgumentException unrelated) { /* Leave unrelated tags alone. */ }
        }
        try {
            worker.execute(() -> {
                if (closed) return;
                try {
                    new OpeningLedger(connect()).recover(player,receipts.keySet());
                    server.execute(() -> {
                        if (!closed) receipts.values().forEach(clear);
                    });
                } catch (Exception | LinkageError failure) {
                    release();
                    System.getLogger("IGS Crates").log(System.Logger.Level.WARNING,
                        "Claim recovery unavailable. Receipts retained for next login.");
                }
            });
        } catch (RejectedExecutionException busy) {
            System.getLogger("IGS Crates").log(System.Logger.Level.WARNING,
                "Recovery queue full. Receipts retained for next login.");
        }
    }

    interface Operation<R> { R run(OpeningLedger ledger) throws Exception; }

    <R> int job(S source, Predicate<S> live, Operation<R> work, Consumer<R> done) {
        if (closed) return 0;
        try {
            worker.execute(() -> {
                if (closed) return;
                try {
                    R result = work.run(new OpeningLedger(connect()));
                    server.execute(() -> {
                        if (closed) return;
                        try {
                            if (live.test(source)) done.accept(result);
                        } catch (RuntimeException failure) {
                            feedback.accept(source,"Delivery uncertain. Check your inbox and contact staff before retrying.");
                        }
                    });
                } catch (Exception | LinkageError failure) {
                    boolean refused = failure instanceof IllegalArgumentException;
                    if (!refused) release();
                    server.execute(() -> {
                        if (!closed && live.test(source)) feedback.accept(source, refused
                            ? "Refused. Check your key, opening limits and request status."
                            : "Service unavailable. Check inbox and retry with the same UUID.");
                    });
                }
            });
            return 1;
        } catch (RejectedExecutionException busy) {
            if (live.test(source)) feedback.accept(source,"Busy. Check inbox and retry with the same UUID.");
            return 0;
        }
    }

    private KeyLedger connect() throws Exception {
        if (ledger != null) return ledger;
        String endpoint = System.getenv("IGS_CRATES_ENDPOINT");
        if (endpoint == null || !endpoint.matches("[A-Za-z0-9.-]+:[0-9]{1,5}/[A-Za-z0-9_]+"))
            throw new IllegalStateException("Missing MariaDB endpoint");
        Path driver = Path.of(System.getenv("IGS_CRATES_DRIVER")).toRealPath();
        if (!HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(driver))).equals(DRIVER))
            throw new IllegalStateException("Connector version mismatch");
        loader = new URLClassLoader(new java.net.URL[]{driver.toUri().toURL()}, ClassLoader.getPlatformClassLoader());
        var type = loader.loadClass("org.mariadb.jdbc.MariaDbPoolDataSource");
        pool = (AutoCloseable) type.getConstructor().newInstance();
        type.getMethod("setUser", String.class).invoke(pool, required("IGS_CRATES_USER"));
        type.getMethod("setPassword", String.class).invoke(pool, required("IGS_CRATES_PASSWORD"));
        type.getMethod("setUrl", String.class).invoke(pool, "jdbc:mariadb://" + endpoint
            + "?sslMode=verify-full&connectTimeout=2000&socketTimeout=5000&minPoolSize=0&maxPoolSize=2");
        ledger = new KeyLedger((DataSource) pool, required("IGS_CRATES_REALM"));
        return ledger;
    }

    private static String required(String key) {
        String value = System.getenv(key);
        if (value == null || value.isBlank()) throw new IllegalStateException(key);
        return value;
    }

    private void release() {
        ledger = null;
        try { if (pool != null) pool.close(); } catch (Exception ignored) { }
        try { if (loader != null) loader.close(); } catch (Exception ignored) { }
        pool = null;
        loader = null;
    }

    @Override public void close() {
        closed = true;
        worker.shutdownNow();
    }
}
