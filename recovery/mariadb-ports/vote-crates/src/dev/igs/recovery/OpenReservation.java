package dev.igs.recovery;

import java.sql.*;
import java.util.Arrays;
import java.util.Objects;
import java.util.UUID;
import javax.sql.DataSource;

/** Development reservation only. No caller from a game, no award, finalization, or automatic reset. */
public final class OpenReservation {
    public enum Outcome { RESERVED, REPLAY, CONFLICT, UNFUNDED }
    public record Plan(Outcome outcome,String item,int count) {}
    private final DataSource db;
    private final String world;
    private final String epoch;

    public OpenReservation(DataSource db,String world,String epoch) {
        this.db=Objects.requireNonNull(db);
        this.world=CrateStore.requireToken(world,64);
        this.epoch=CrateStore.requireToken(epoch,96);
        if(this.epoch.length()<16) throw new IllegalArgumentException("Explicit isolated world epoch required");
    }

    public Plan reserve(UUID attempt,UUID player,String crate) throws SQLException {
        byte[] id=CrateStore.uuid(attempt), owner=CrateStore.uuid(player);
        CrateStore.requireToken(crate,64);
        try (var c=Maria.open(db,"crate_realm","crate_world_epoch","virtual_key_balance","virtual_open_catalog","virtual_open_attempt")) {
            c.setAutoCommit(false);
            try {
                require(c,"SELECT realm FROM crate_realm WHERE singleton=1 FOR UPDATE",world);
                require(c,"SELECT epoch FROM crate_world_epoch WHERE singleton=1 FOR UPDATE",epoch);
                try(var p=c.prepareStatement("SELECT player,epoch,crate_id,reward_item,reward_count FROM virtual_open_attempt WHERE attempt_id=?")) {
                    p.setBytes(1,id);
                    try(var row=p.executeQuery()) {
                        if (row.next()) {
                            boolean same=Arrays.equals(owner,row.getBytes(1)) && epoch.equals(row.getString(2)) && crate.equals(row.getString(3));
                            var result=same ? new Plan(Outcome.REPLAY,row.getString(4),row.getInt(5)) : new Plan(Outcome.CONFLICT,null,0);
                            c.rollback();
                            return result;
                        }
                    }
                }
                String key,item;
                int amount;
                try(var p=c.prepareStatement("SELECT key_id,reward_item,reward_count FROM virtual_open_catalog WHERE crate_id=?")) {
                    p.setString(1,crate);
                    try(var row=p.executeQuery()) {
                        if(!row.next()) throw new SQLException("Unknown free virtual crate");
                        key=row.getString(1); item=row.getString(2); amount=row.getInt(3);
                    }
                }
                if(!item.matches("[a-z0-9_.-]{1,64}:[a-z0-9_./-]{1,128}") || amount<1 || amount>64) {
                    throw new SQLException("Invalid reward definition");
                }
                long balance=0,debits;
                try(var p=c.prepareStatement("SELECT quantity FROM virtual_key_balance WHERE player=? AND key_id=? FOR UPDATE")) {
                    p.setBytes(1,owner); p.setString(2,key);
                    try(var row=p.executeQuery()) { if(row.next()) balance=row.getLong(1); }
                }
                try(var p=c.prepareStatement("SELECT COUNT(*) FROM virtual_open_attempt WHERE player=? AND key_id=?")) {
                    p.setBytes(1,owner); p.setString(2,key);
                    try(var row=p.executeQuery()) { row.next(); debits=row.getLong(1); }
                }
                if(balance<=debits) {
                    c.rollback();
                    return new Plan(Outcome.UNFUNDED,null,0);
                }
                try(var p=c.prepareStatement(
                        "INSERT INTO virtual_open_attempt(attempt_id,player,epoch,crate_id,key_id,reward_item,reward_count) VALUES(?,?,?,?,?,?,?)")) {
                    p.setBytes(1,id); p.setBytes(2,owner); p.setString(3,epoch); p.setString(4,crate);
                    p.setString(5,key); p.setString(6,item); p.setInt(7,amount);
                    if(p.executeUpdate()!=1) throw new SQLException("Virtual reservation not recorded");
                }
                c.commit();
                return new Plan(Outcome.RESERVED,item,amount);
            } catch(SQLException | RuntimeException e) {
                Maria.rollback(c,e);
                throw e;
            }
        }
    }

    private static void require(Connection c,String statement,String expected) throws SQLException {
        try(var p=c.prepareStatement(statement);var row=p.executeQuery()) {
            if(!row.next() || !expected.equals(row.getString(1))) throw new SQLException("Wrong or unprovisioned world scope");
        }
    }
}
