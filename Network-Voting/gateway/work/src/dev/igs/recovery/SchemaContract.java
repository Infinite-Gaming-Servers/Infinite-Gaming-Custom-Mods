// SPDX-License-Identifier: GPL-3.0-only
package dev.igs.recovery;

import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.*;

/** Exact known voting-table definitions from a qualified MariaDB rendering. Not a schema repair tool. */
final class SchemaContract {
    enum Kind {
        LEDGER(List.of("vote_scope","vote_delivery"),"vote_key_hold","network","upgrade-key-holds.sql"),
        REALM(List.of("crate_realm","virtual_key_catalog","virtual_key_balance","vote_key_receipt"),
              "vote_missing_key_fence","realm","upgrade-realm-key-fence.sql");
        final List<String> base; final String extension,scope,upgrade;
        Kind(List<String> base,String ext,String scope,String upgrade){this.base=base;extension=ext;this.scope=scope;this.upgrade=upgrade;}
    }
    enum State { CURRENT, PRIOR }
    static final class Refused extends SQLException {
        private static final long serialVersionUID=1L;
        Refused(String safeMessage){super(safeMessage);}
    }
    private SchemaContract() {}
    static String resource(String name) throws SQLException {
        try(var stream=SchemaContract.class.getResourceAsStream("/"+name)) {
            if(stream==null) throw new SQLException("Bundled schema resource missing.");
            return new String(stream.readAllBytes(),StandardCharsets.UTF_8);
        } catch(java.io.IOException e) {throw new SQLException("Cannot read bundled schema contract.",e);}
    }
    private static Map<String,String> expected() throws SQLException {
        var definitions=new HashMap<String,String>();
        String key=null;var value=new StringBuilder();
        for(String line:resource("mariadb-11.8-layouts.txt").lines().toList()) {
            int cut=line.indexOf('\t');
            if(cut>=0) {
                if(key!=null) definitions.put(key,value.toString());
                key=line.substring(0,cut);value.setLength(0);value.append(line.substring(cut+1));
            } else value.append('\n').append(line);
        }
        if(key!=null) definitions.put(key,value.toString());
        if(definitions.size()!=8) throw new SQLException("Incomplete bundled schema contract.");
        return definitions;
    }
    private static String normalized(String ddl) {
        // Only the table-wide charset/collation suffix is ignored. Binary widths, explicit column
        // collations, indexes, checks, column defaults and foreign-key target schemas remain exact.
        return ddl.replaceFirst(" DEFAULT CHARSET=[a-zA-Z0-9_]+(?: COLLATE=[a-zA-Z0-9_]+)?$","");
    }
    static State inspect(Connection c,Kind kind,String expectedScope) throws SQLException {
        CrateStore.requireToken(expectedScope,64);
        var layouts=expected();
        try(var st=c.createStatement()) {
            try(var checks=st.executeQuery("SELECT @@SESSION.foreign_key_checks,@@SESSION.check_constraint_checks")) {
                if(!checks.next()||checks.getInt(1)!=1||checks.getInt(2)!=1) throw new Refused("Database constraint enforcement is not enabled.");
            }
            st.execute("SET SESSION sql_quote_show_create=1");
            for(String table:kind.base) verify(st,table,layouts.get(table),false);
            try(var rs=st.executeQuery("SELECT "+kind.scope+" FROM "+kind.base.get(0)+" WHERE singleton=1")) {
                if(!rs.next() || !expectedScope.equals(rs.getString(1)) || rs.next()) throw new Refused("The expected network or realm does not match.");
            }
            return verify(st,kind.extension,layouts.get(kind.extension),true) ? State.CURRENT : State.PRIOR;
        }
    }
    private static boolean verify(Statement st,String table,String expected,boolean allowAbsent) throws SQLException {
        if(expected==null) throw new SQLException("Bundled table layout missing.");
        try(var rows=st.executeQuery("SHOW CREATE TABLE `"+table+"`")) {
            if(!rows.next() || !normalized(expected).equals(normalized(rows.getString(2)))) throw new Refused("Unexpected table layout: "+table);
            return true;
        } catch(SQLException e) {
            if(e.getErrorCode()==1146 && "42S02".equals(e.getSQLState())) {
                if(allowAbsent)return false;
                throw new Refused("Required previous table is missing: "+table);
            }
            throw e;
        }
    }
    static void requireCurrent(Connection c,Kind kind,String expectedScope) throws SQLException {
        if(inspect(c,kind,expectedScope)!=State.CURRENT) throw new Refused("Missing "+kind.extension+" migration.");
    }
}
