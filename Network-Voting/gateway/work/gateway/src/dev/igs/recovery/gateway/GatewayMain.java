package dev.igs.recovery.gateway;

import com.vexsoftware.votifier.model.Vote;
import com.vexsoftware.votifier.net.VotifierServerBootstrap;
import com.vexsoftware.votifier.net.VotifierSession;
import com.vexsoftware.votifier.platform.JavaUtilLogger;
import com.vexsoftware.votifier.platform.LoggingAdapter;
import com.vexsoftware.votifier.platform.VotifierPlugin;
import com.vexsoftware.votifier.platform.scheduler.ScheduledExecutorServiceVotifierScheduler;
import com.vexsoftware.votifier.platform.scheduler.VotifierScheduler;
import com.vexsoftware.votifier.util.KeyCreator;
import dev.igs.recovery.CrateKeyId;
import dev.igs.recovery.Maria;
import dev.igs.recovery.VoteLedger;

import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermission;
import java.security.Key;
import java.security.KeyPair;
import java.time.Clock;
import java.util.*;
import java.util.concurrent.*;
import java.util.logging.Logger;

/** V2 ingress into the durable ledger. No player address or token logging. */
public final class GatewayMain implements VotifierPlugin, AutoCloseable {
    private record Route(UUID player, String realm) {}
    private static final Logger LOG = Logger.getLogger("IGS.VoteGateway");
    private static final Set<PosixFilePermission> PRIVATE = Set.of(
        PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
    private final Map<String,Key> tokens;
    private final Map<String,Route> routes;
    private final String key;
    private final int amount;
    private final VoteLedger ledger;
    private final Clock clock;
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor();
    private final VotifierServerBootstrap receiver;

    private GatewayMain(Properties p) throws IOException {
        String host = required(p,"bind.host");
        int port = range(required(p,"bind.port"),1,65535);
        key = CrateKeyId.require(required(p,"reward.key"));
        amount = range(required(p,"reward.amount"),1,1000);
        clock = Clock.systemUTC();
        var auth = new HashMap<String,Key>();
        var distinctTokens = new HashSet<String>();
        var players = new HashMap<String,Route>();
        for (String name : p.stringPropertyNames()) {
            if (name.startsWith("provider.")) {
                String service = identifier(name.substring(9),64);
                String token = required(p,name);
                if (service.equalsIgnoreCase("default") || token.length()<24 || token.length()>512 || !distinctTokens.add(token)) {
                    throw new IllegalArgumentException("Invalid V2 provider configuration");
                }
                auth.put(service,KeyCreator.createKeyFrom(token));
            } else if (name.startsWith("player.")) {
                String account = account(name.substring(7));
                String[] target = required(p,name).split(",",-1);
                if (target.length != 2) throw new IllegalArgumentException("Invalid player mapping");
                if (players.putIfAbsent(account,new Route(UUID.fromString(target[0]),identifier(target[1],64)))!=null) {
                    throw new IllegalArgumentException("Duplicate player mapping");
                }
            }
        }
        if (auth.isEmpty() || auth.size()>128 || players.isEmpty() || players.size()>10000) {
            throw new IllegalArgumentException("Explicit providers and verified player mappings required");
        }
        tokens = Map.copyOf(auth);
        routes = Map.copyOf(players);
        ledger = new VoteLedger(Maria.verifiedTls(required(p,"database.endpoint"),required(p,"database.user"),
                    required(p,"database.password"),required(p,"database.ca")),identifier(required(p,"database.network"),64));
        receiver = new VotifierServerBootstrap(host,port,this,true);
    }

    public static void main(String[] args) {
        if (args.length != 1) {
            System.err.println("Usage: java ... dev.igs.recovery.gateway.GatewayMain <private-properties-file>");
            System.exit(2);
        }
        try {
            GatewayMain gateway = new GatewayMain(readConfig(Path.of(args[0])));
            Runtime.getRuntime().addShutdownHook(new Thread(gateway::close,"vote-gateway-shutdown"));
            gateway.bind();
            new CountDownLatch(1).await();
        } catch (Exception e) {
            System.err.println("Vote gateway could not start; check configuration, database and bind.");
            System.exit(2);
        }
    }

    private void bind() throws Exception {
        ledger.verifyReady();
        CompletableFuture<Void> bound = new CompletableFuture<>();
        receiver.start(error -> {
            if (error == null) bound.complete(null);
            else bound.completeExceptionally(error);
        });
        bound.get(8,TimeUnit.SECONDS);
        LOG.info("Vote gateway ready (V2 only)");
    }

    @Override public void onVoteReceived(Vote vote, VotifierSession.ProtocolVersion version, String ignored) throws Exception {
        try {
            if (version!=VotifierSession.ProtocolVersion.TWO || !tokens.containsKey(vote.getServiceName())) {
                throw new IllegalArgumentException("Unsupported provider");
            }
            String user = account(vote.getUsername());
            Route route = routes.get(user);
            if (route==null) throw new IllegalArgumentException("No verified identity mapping");
            String raw = vote.getTimeStamp();
            if (raw==null || !raw.matches("[0-9]{10}|[0-9]{13}")) throw new IllegalArgumentException("Invalid timestamp");
            long parsed = Long.parseLong(raw);
            long millis = raw.length()==10 ? Math.multiplyExact(parsed,1000) : parsed;
            if (millis < 946684800000L || millis > clock.millis()+300000L) throw new IllegalArgumentException("Invalid timestamp range");
            ledger.enqueue(vote.getServiceName(),user,millis,route.player(),route.realm(),key,amount);
        } catch (Exception e) {
            // Upstream V2 handler uses this exception's message in its response. Do not forward JDBC detail.
            throw new IOException("Vote not accepted");
        }
    }

    @Override public void onError(Throwable cause, boolean alreadyHandled, String ignored) {
        LOG.warning(alreadyHandled ? "Vote accepted but response failed." : "Vote rejected.");
    }

    @Override public Map<String,Key> getTokens() { return tokens; }
    @Override public KeyPair getProtocolV1Key() { return null; }
    @Override public LoggingAdapter getPluginLogger() { return new JavaUtilLogger(LOG); }
    @Override public VotifierScheduler getScheduler() { return new ScheduledExecutorServiceVotifierScheduler(timer); }
    @Override public void close() { try { receiver.shutdown(); } finally { timer.shutdownNow(); } }

    private static Properties readConfig(Path path) throws IOException {
        Path p = path.toAbsolutePath().normalize();
        Path parent = p.getParent();
        if (parent == null || !parent.toRealPath().equals(parent) || !Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS)
                || !PRIVATE.containsAll(Files.getPosixFilePermissions(p,LinkOption.NOFOLLOW_LINKS))
                || !Files.getPosixFilePermissions(p,LinkOption.NOFOLLOW_LINKS).contains(PosixFilePermission.OWNER_READ)
                || Files.getPosixFilePermissions(parent).contains(PosixFilePermission.GROUP_WRITE)
                || Files.getPosixFilePermissions(parent).contains(PosixFilePermission.OTHERS_WRITE)
                || Files.size(p)>2097152) {
            throw new IOException("Private regular configuration required");
        }
        var properties = new Properties() {
            private static final long serialVersionUID = 1L;
            @Override public synchronized Object put(Object key, Object value) {
                if (containsKey(key)) throw new IllegalArgumentException("Duplicate configuration");
                return super.put(key,value);
            }
        };
        try (var reader = Files.newBufferedReader(p)) { properties.load(reader); }
        return properties;
    }

    private static String required(Properties p, String n) {
        String value = p.getProperty(n);
        if (value==null || value.isBlank()) throw new IllegalArgumentException("Missing configuration");
        return value;
    }
    private static String identifier(String s,int max) {
        if (s.length()>max || !s.matches("[A-Za-z0-9][A-Za-z0-9._:-]*")) throw new IllegalArgumentException("Invalid identifier");
        return s;
    }
    private static String account(String s) {
        if (s==null || !s.matches("[A-Za-z0-9_]{1,32}")) throw new IllegalArgumentException("Invalid account");
        return s.toLowerCase(Locale.ROOT);
    }
    private static int range(String s,int lo,int hi) {
        int value = Integer.parseInt(s);
        if (value<lo || value>hi) throw new IllegalArgumentException("Invalid numeric configuration");
        return value;
    }
}
