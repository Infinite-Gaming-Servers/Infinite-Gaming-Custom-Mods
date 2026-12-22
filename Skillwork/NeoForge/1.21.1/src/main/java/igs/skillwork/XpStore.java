// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.sql.*;
import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;
import java.util.Properties;
import java.util.UUID;

/** Server-owned storage. An application must not acknowledge or expose an award before APPLIED. */
public final class XpStore implements AutoCloseable {
    public enum Skill {
        MINING(1), WOODCUTTING(2), EXCAVATION(3), FISHING(4), HERBALISM(5);
        private final int id;
        Skill(int id) { this.id = id; }
    }
    public enum Outcome { APPLIED, REPLAY, CONFLICT, STALE }
    public record Award(UUID event, UUID player, Skill skill, long delta) {
        public Award {
            Objects.requireNonNull(event); Objects.requireNonNull(player); Objects.requireNonNull(skill);
            if (delta <= 0) throw new IllegalArgumentException("XP must be positive");
        }
    }
    public record Result(Outcome outcome, long revision) { }

    private final Connection connection;
    private final byte[] world;
    private final String lease;
    private boolean fenced;
    private XpStore(Connection c, UUID world) {
        this.connection = c;
        this.world = binary(world);
        this.lease = "igs-skillwork:" + world;
    }
    private static byte[] binary(UUID uuid) {
        return ByteBuffer.allocate(16).putLong(uuid.getMostSignificantBits())
                .putLong(uuid.getLeastSignificantBits()).array();
    }

    public static XpStore open(String host, int port, String schema, Path trustedCa,
                               String user, String password, UUID world) throws SQLException {
        Objects.requireNonNull(world);
        Objects.requireNonNull(trustedCa);
        if (host == null || !host.matches("[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?")
                || schema == null || !schema.matches("[A-Za-z][A-Za-z0-9_]{0,63}")
                || port < 1 || port > 65535 || user == null || user.isBlank()
                || password == null || password.isEmpty()) {
            throw new IllegalArgumentException("Invalid MariaDB settings");
        }
        var props = new Properties();
        props.setProperty("user", user);
        props.setProperty("password", password);
        props.setProperty("sslMode", "verify-full");
        props.setProperty("serverSslCert", trustedCa.toAbsolutePath().toString());
        props.setProperty("connectTimeout", "2500");
        props.setProperty("socketTimeout", "2500");
        final Driver connector;
        try {
            connector = (Driver) Class.forName("org.mariadb.jdbc.Driver", true, XpStore.class.getClassLoader())
                    .getDeclaredConstructor().newInstance();
        } catch (ReflectiveOperationException | ClassCastException e) {
            throw new SQLException("MariaDB Connector/J unavailable", "08001", e);
        }
        Connection c = connector.connect("jdbc:mariadb://" + host + ":" + port + "/" + schema, props);
        if (c == null) throw new SQLException("MariaDB Connector/J rejected the endpoint", "08001");
        var store = new XpStore(c, world);
        try {
            try (var s = c.createStatement(); var rs = s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")) {
                if (!rs.next() || rs.getString(2).isBlank()) throw new SQLException("TLS not established");
            }
            try (var s = c.createStatement(); var rs = s.executeQuery(
                    "SELECT VERSION(), @@innodb_flush_log_at_trx_commit, @@read_only")) {
                if (!rs.next() || !rs.getString(1).contains("MariaDB") || rs.getInt(2) != 1
                        || rs.getInt(3) != 0) throw new SQLException("MariaDB not a durable writable primary");
            }
            try (var s = c.createStatement(); var rs = s.executeQuery(
                    "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE()"
                    + " AND TABLE_NAME IN ('skillwork_world','skillwork_xp','skillwork_receipt')"
                    + " AND ENGINE='InnoDB'")) {
                if (!rs.next() || rs.getInt(1) != 3) throw new SQLException("InnoDB tables missing");
            }
            try (var s = c.prepareStatement("SELECT GET_LOCK(?,0)")) {
                s.setString(1, store.lease);
                try (var rs = s.executeQuery()) {
                    if (!rs.next() || rs.getInt(1) != 1) throw new SQLException("World writer unavailable");
                }
            }
            // Scopes are explicitly provisioned by the DBA, never silently created on startup.
            store.revision();
            return store;
        } catch (SQLException | RuntimeException e) {
            try { c.close(); } catch (SQLException closing) { e.addSuppressed(closing); }
            throw e;
        }
    }

    synchronized boolean availableGiga()throws SQLException{
        requireWriter();
        try(var s=connection.createStatement();var rs=s.executeQuery(
            "SELECT COUNT(*) FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME='skillwork_giga_dirt' AND ENGINE='InnoDB'")){
            if(!rs.next()||rs.getInt(1)!=1)return false;
        }
        try(var q=connection.createStatement();var rows=q.executeQuery("SHOW CREATE TABLE skillwork_giga_dirt")){
            if(!rows.next())return false;
            var sql=rows.getString(2).toLowerCase(java.util.Locale.ROOT).replaceAll("[\\s`]", "");
            return sql.contains("worldbinary(16)notnull")&&sql.contains("ownerbinary(16)notnull")
                &&sql.contains("epochbinary(16)notnull")&&sql.contains("startedbigint(20)notnull")
                &&sql.contains("active_untilbigint(20)notnull")&&sql.contains("cooldown_untilbigint(20)notnull")
                &&sql.contains("primarykey(world,owner)")&&sql.contains("foreignkey(world)referencesskillwork_world(world)")
                &&sql.contains("check(started>0)")&&sql.contains("check(active_untilbetweenstarted+3000andstarted+22000)")
                &&sql.contains("check(cooldown_until=active_until+240000)");
        }
    }

    private long databaseMillis()throws SQLException{
        try(var q=connection.createStatement();var rs=q.executeQuery("SELECT CAST(UNIX_TIMESTAMP(CURRENT_TIMESTAMP(3))*1000 AS SIGNED)")){
            if(!rs.next()||rs.getLong(1)<=0)throw new SQLException("Database clock unavailable","22000");
            return rs.getLong(1);
        }
    }

    private GigaDrill.Grant giga(Award a,GigaDrill.Request g)throws SQLException{
        if(g==null||!g.live())return GigaDrill.Grant.NONE;
        if(a.skill()!=Skill.EXCAVATION||a.delta()!=GigaDrill.BASE)
            throw new IllegalArgumentException("Wrong Giga ledger lane");
        var id=binary(a.player());var expected=binary(g.epoch());
        byte[] epoch=null;long started=0,active=0,cooldown=0;
        try(var q=connection.prepareStatement("SELECT epoch,started,active_until,cooldown_until "
              +"FROM skillwork_giga_dirt WHERE world=? AND owner=? FOR UPDATE")){
            q.setBytes(1,world);q.setBytes(2,id);
            try(var r=q.executeQuery()){
                if(r.next()){epoch=r.getBytes(1);started=r.getLong(2);active=r.getLong(3);cooldown=r.getLong(4);}
            }
        }
        if(!g.live())return GigaDrill.Grant.NONE;
        long now=databaseMillis();
        if(epoch!=null&&(epoch.length!=16||started<=0||active<started||active-started<3000||active-started>22000
          ||cooldown<active||cooldown-active!=GigaDrill.COOLDOWN_MS))
            throw new SQLException("Giga cooldown ledger corrupt","22000");
        if(!g.start()){
            return epoch!=null&&java.util.Arrays.equals(epoch,expected)&&now>=started&&now<active
                ?new GigaDrill.Grant(g.epoch(),false,0):GigaDrill.Grant.NONE;
        }
        if(epoch!=null&&(now<cooldown||java.util.Arrays.equals(epoch,expected)))return GigaDrill.Grant.NONE;
        int level=Archaeology.level(balance(a.player(),Skill.EXCAVATION));
        if(level<GigaDrill.MIN_LEVEL||!g.live())return GigaDrill.Grant.NONE;
        int duration=GigaDrill.seconds(level)*1000;
        try(var q=connection.prepareStatement(epoch==null
            ?"INSERT INTO skillwork_giga_dirt(epoch,started,active_until,cooldown_until,world,owner) VALUES(?,?,?,?,?,?)"
            :"UPDATE skillwork_giga_dirt SET epoch=?,started=?,active_until=?,cooldown_until=? WHERE world=? AND owner=? AND epoch=?")){
            q.setBytes(1,expected);q.setLong(2,now);q.setLong(3,now+duration);q.setLong(4,now+duration+GigaDrill.COOLDOWN_MS);
            q.setBytes(5,world);q.setBytes(6,id);if(epoch!=null)q.setBytes(7,epoch);
            if(q.executeUpdate()!=1)throw new SQLException("Giga activation no longer exclusive","40001");
        }
        return new GigaDrill.Grant(g.epoch(),true,duration);
    }

    public synchronized long revision() throws SQLException {
        requireWriter();
        try (var q = connection.prepareStatement("SELECT revision FROM skillwork_world WHERE world=?")) {
            q.setBytes(1, world);
            try (var r = q.executeQuery()) {
                if (!r.next()) throw new SQLException("World is not provisioned");
                return r.getLong(1);
            }
        }
    }

    public synchronized Result award(long expectedRevision,Award award)throws SQLException{
        return award(expectedRevision,award,null).state();
    }

    synchronized GigaDrill.Result award(long expectedRevision, Award award,GigaDrill.Request giga) throws SQLException {
        if (expectedRevision < 0) throw new IllegalArgumentException("Negative revision");
        Objects.requireNonNull(award);
        requireWriter();
        try {
            connection.setAutoCommit(false);
            final long current = revision();
            try (var q = connection.prepareStatement("SELECT player,skill,delta FROM skillwork_receipt"
                    + " WHERE world=? AND event=?")) {
                q.setBytes(1, world);
                q.setBytes(2, binary(award.event()));
                try (var r = q.executeQuery()) {
                    if (r.next()) {
                        var same = java.util.Arrays.equals(r.getBytes(1), binary(award.player()))
                                && r.getInt(2) == award.skill().id && r.getLong(3) == award.delta();
                        connection.rollback();
                        return new GigaDrill.Result(new Result(same ? Outcome.REPLAY : Outcome.CONFLICT,current),GigaDrill.Grant.NONE);
                    }
                }
            }
            if (expectedRevision != current) {
                connection.rollback();
                return new GigaDrill.Result(new Result(Outcome.STALE,current),GigaDrill.Grant.NONE);
            }
            final long next;
            try { next = Math.addExact(current, 1L); }
            catch (ArithmeticException e) { throw new SQLException("Revision limit reached", e); }
            try (var q = connection.prepareStatement("UPDATE skillwork_world SET revision=?"
                    + " WHERE world=? AND revision=? AND IS_USED_LOCK(?)=CONNECTION_ID()")) {
                q.setLong(1, next);
                q.setBytes(2, world);
                q.setLong(3, current);
                q.setString(4, lease);
                if (q.executeUpdate() != 1) throw new SQLException("Writer fence or revision changed");
            }
            var grant=giga(award,giga);
            long paid=grant.epoch()!=null?GigaDrill.BOOSTED:award.delta();
            try (var q = connection.prepareStatement("INSERT INTO skillwork_xp(world,player,skill,xp)"
                    + " VALUES(?,?,?,?) ON DUPLICATE KEY UPDATE xp=xp+VALUES(xp)")) {
                q.setBytes(1, world);
                q.setBytes(2, binary(award.player()));
                q.setInt(3, award.skill().id);
                q.setLong(4, paid);
                q.executeUpdate();
            }
            try (var q = connection.prepareStatement("INSERT INTO skillwork_receipt"
                    + "(world,event,player,skill,delta,applied_revision) VALUES(?,?,?,?,?,?)")) {
                q.setBytes(1, world);
                q.setBytes(2, binary(award.event()));
                q.setBytes(3, binary(award.player()));
                q.setInt(4, award.skill().id);
                q.setLong(5, paid);
                q.setLong(6, next);
                q.executeUpdate();
            }
            connection.commit();
            return new GigaDrill.Result(new Result(Outcome.APPLIED,next),grant);
        } catch (SQLException | RuntimeException | Error e) {
            fenced = true; // May include an unknown commit result. Never reconnect on an existing store.
            try { connection.rollback(); } catch (SQLException rollback) { e.addSuppressed(rollback); }
            throw e;
        } finally {
            // JDBC enabling auto-commit can implicitly commit; never do this when the outcome is uncertain.
            if (!fenced) {
                try { connection.setAutoCommit(true); }
                catch (SQLException e) { fenced = true; throw e; }
            } else {
                try { connection.close(); } catch (SQLException ignored) { /* already fenced */ }
            }
        }
    }

    public synchronized long balance(UUID player, Skill skill) throws SQLException {
        Objects.requireNonNull(player);
        Objects.requireNonNull(skill);
        requireWriter();
        try (var q = connection.prepareStatement("SELECT xp FROM skillwork_xp WHERE world=? AND player=? AND skill=?")) {
            q.setBytes(1, world);
            q.setBytes(2, binary(player));
            q.setInt(3, skill.id);
            try (var r = q.executeQuery()) { return r.next() ? r.getLong(1) : 0; }
        }
    }

    /** One committed owner/world snapshot. Optional columns and migrations are not needed. */
    synchronized Map<Skill, Long> balances(UUID player) throws SQLException {
        Objects.requireNonNull(player);
        requireWriter();
        EnumMap<Skill, Long> snapshot = new EnumMap<>(Skill.class);
        for (var skill : Skill.values()) snapshot.put(skill, 0L);
        try (var query = connection.prepareStatement("SELECT skill,xp FROM skillwork_xp"
                + " WHERE world=? AND player=? AND skill BETWEEN 1 AND 5 ORDER BY skill")) {
            query.setBytes(1, world);
            query.setBytes(2, binary(player));
            try (var rows = query.executeQuery()) {
                int last = 0;
                while (rows.next()) {
                    int id = rows.getInt(1);
                    long raw = rows.getLong(2);
                    if (rows.wasNull() || raw < 0 || id <= last || id > Skill.values().length)
                        throw new SQLException("Invalid owner progression snapshot");
                    var skill = Skill.values()[id - 1];
                    if (skill.id != id) throw new SQLException("Unexpected skill catalog mapping");
                    snapshot.put(skill, raw);
                    last = id;
                }
            }
        }
        return Map.copyOf(snapshot);
    }

    private void requireWriter() throws SQLException {
        if (fenced) throw new SQLException("World writer fenced");
        try (var q = connection.prepareStatement("SELECT IS_USED_LOCK(?)=CONNECTION_ID()")) {
            q.setString(1, lease);
            try (var r = q.executeQuery()) {
                if (r.next() && r.getBoolean(1)) return;
            }
            throw new SQLException("World writer lease lost");
        } catch (SQLException e) {
            fenced = true;
            try { connection.close(); } catch (SQLException close) { e.addSuppressed(close); }
            throw e;
        }
    }

    @Override public synchronized void close() throws SQLException {
        fenced = true;
        connection.close(); // MariaDB releases session locks on disconnect.
    }
}
