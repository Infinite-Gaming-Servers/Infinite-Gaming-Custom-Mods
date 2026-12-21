package net.william278.huskhomes.database;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

public final class MariaPendingTransfersChecks {
    static final UUID OWNER = UUID.fromString("00000000-0000-0000-0000-000000000001");
    static final UUID OTHER = UUID.fromString("00000000-0000-0000-0000-000000000002");
    static final String URL = System.getenv("TRAILHOME_QA_JDBC");
    static final MariaPendingTransfers STORE = new MariaPendingTransfers(s -> s.replaceAll("%([a-z_]+)%", "qa_$1"));
    static int checks;

    static Connection open() throws SQLException {
        if (URL == null || !URL.matches("jdbc:mariadb://localhost:[0-9]+/trailhome_qa_[a-z0-9]+\\?[^ ]*sslMode=verify-full[^ ]*")) {
            throw new IllegalArgumentException("A dedicated localhost fixture DB with verify-full is required");
        }
        return DriverManager.getConnection(URL, System.getenv("TRAILHOME_QA_USER"), System.getenv("TRAILHOME_QA_PASSWORD"));
    }

    static int id(UUID u) throws Exception {
        return scalar("SELECT COALESCE(MAX(destination_id),0) FROM qa_teleport_data WHERE player_uuid='" + u + "'");
    }

    static int scalar(String query) throws Exception {
        try (var c = open(); var s = c.createStatement(); var r = s.executeQuery(query)) {
            if (!r.next()) throw new AssertionError(query);
            return r.getInt(1);
        }
    }

    static void sql(String query) throws SQLException {
        try (var c = open(); var s = c.createStatement()) {
            s.executeUpdate(query);
        }
    }

    static int insert(Connection c, String world) throws SQLException {
        try (var s = c.prepareStatement("""
            INSERT INTO qa_position_data(x,y,z,yaw,pitch,world_name,world_uuid,server_name)
            VALUES(1,2,3,4,5,?,'00000000-0000-0000-0000-000000000003','beta')
            """, Statement.RETURN_GENERATED_KEYS)) {
            s.setString(1, world);
            s.executeUpdate();
            try (var r = s.getGeneratedKeys()) {
                if (!r.next()) throw new SQLException("Missing key");
                return r.getInt(1);
            }
        }
    }

    static boolean write(UUID u, Integer expected, String world) throws Exception {
        try (var c = open()) {
            return STORE.write(c, u, expected, 0, world == null ? null : s -> insert(s, world));
        }
    }

    static void check(String name, boolean ok) {
        if (!ok) throw new AssertionError(name);
        System.out.println("PASS " + (++checks) + " " + name);
    }

    @FunctionalInterface interface Throwing { void call() throws Exception; }

    static void rejects(String name, Throwing test) throws Exception {
        try { test.call(); } catch (SQLException expected) { check(name, true); return; }
        throw new AssertionError(name);
    }

    public static void main(String[] args) throws Exception {
        check("empty dedicated fixture schema", scalar("SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()") == 0);
        try (var c = open(); var s = c.createStatement();
             var rs = s.executeQuery("SHOW STATUS LIKE 'Ssl_cipher'")) {
            check("actual TLS session", rs.next() && !rs.getString(2).isEmpty());
        }
        String schema = Files.readString(Path.of(args[0])).replaceAll("(?m)^#.*$", "")
                .replaceAll("%([a-z_]+)%", "qa_$1");
        for (String ddl : schema.split(";")) if (!ddl.isBlank()) sql(ddl);
        sql("INSERT INTO qa_player_data(uuid,username) VALUES('" + OWNER + "','tester'),('" + OTHER + "','other')");
        check("first atomic transfer", write(OWNER, null, "first") && id(OWNER) > 0);
        int first = id(OWNER);
        int count = scalar("SELECT COUNT(*) FROM qa_position_data");
        sql("""
           CREATE TRIGGER qa_position_fault BEFORE INSERT ON qa_position_data FOR EACH ROW
           BEGIN IF NEW.world_name='fail-position' THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='fixture insert'; END IF; END
           """);
        sql("""
           CREATE TRIGGER qa_swap_fault BEFORE UPDATE ON qa_teleport_data FOR EACH ROW
           BEGIN IF EXISTS(SELECT id FROM qa_position_data WHERE id=NEW.destination_id AND world_name='fail-swap')
           THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='fixture swap'; END IF; END
           """);
        rejects("database rejects position insertion", () -> write(OWNER,null,"fail-position"));
        check("original intent preserved after insert failure", id(OWNER)==first);
        rejects("database rejects pending row replacement", () -> write(OWNER,null,"fail-swap"));
        check("replacement failure rolls back inserted orphan", scalar("SELECT COUNT(*) FROM qa_position_data")==count);
        check("replacement failure preserves old intent", id(OWNER)==first);
        sql("UPDATE qa_player_data SET last_position="+first+" WHERE uuid='"+OTHER+"'");
        check("replacement succeeds with referenced old position", write(OWNER,null,"second"));
        int second=id(OWNER);
        check("shared position survives replacement", scalar("SELECT last_position FROM qa_player_data WHERE uuid='"+OTHER+"'")==first);
        check("stale cleanup cannot delete new intent", !write(OWNER,first,null) && id(OWNER)==second);
        check("other owner cannot clear pending target", !write(OTHER,second,null) && id(OWNER)==second);
        try (var held = open()) {
            held.setAutoCommit(false);
            try (var lock=held.createStatement(); var result=lock.executeQuery(
                    "SELECT uuid FROM qa_player_data WHERE uuid='"+OWNER+"' FOR UPDATE")) {
                if (!result.next()) throw new AssertionError("missing fixture owner");
                var waiter=CompletableFuture.supplyAsync(() -> {
                    try { return write(OWNER,second,null); }
                    catch (Exception failure) { throw new RuntimeException(failure); }
                });
                try { waiter.get(150,TimeUnit.MILLISECONDS); throw new AssertionError("owner lock bypass"); }
                catch (java.util.concurrent.TimeoutException expected) { check("concurrent owner lock blocks consumer", true); }
                held.rollback();
                check("current exact owner can settle transfer", waiter.get(5,TimeUnit.SECONDS) && id(OWNER)==0);
            }
        }
        check("successful settlement collects unreferenced target", scalar("SELECT COUNT(*) FROM qa_position_data WHERE id="+second)==0);
        try (var real=open()) {
            var reportingFailure=(Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                    new Class<?>[]{Connection.class}, (proxy, method, argv) -> {
                        try {
                            Object value=method.invoke(real,argv);
                            if ("commit".equals(method.getName())) throw new SQLException("fixture lost commit acknowledgement");
                            return value;
                        } catch (InvocationTargetException failure) { throw failure.getCause(); }
                    });
            rejects("lost commit acknowledgement never returns permission", () -> STORE.write(reportingFailure,OWNER,null,0,c->insert(c,"ack-loss")));
        }
        check("durable row remains after lost acknowledgement", id(OWNER)>0);
        try (var c=open(); var s=c.createStatement()) {
            s.executeUpdate("SET SESSION foreign_key_checks=0");
            rejects("unsafe session foreign key setting refused", () -> STORE.write(c,OWNER,null,0,null));
        }
        rejects("unknown address cannot create a transfer", () -> write(UUID.randomUUID(),null,"unknown"));
        check("successful fixture only", checks==19);
    }
}
