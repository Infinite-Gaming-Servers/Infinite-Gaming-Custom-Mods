package dev.igs.recovery;

import java.sql.*;
import java.util.Properties;
import java.util.logging.Logger;
import java.io.PrintWriter;
import javax.sql.DataSource;

/** Caller configures a single verified-TLS driver target; no backend fallback. */
public final class Maria {
    private Maria() {}
    public static DataSource verifiedTls(String authorityAndDatabase, String username, String password, String caFile) {
        if (authorityAndDatabase == null || !authorityAndDatabase.matches("[A-Za-z0-9.-]+:[0-9]{1,5}/[A-Za-z0-9_]+")
                || username == null || username.isBlank() || password == null || password.isBlank()
                || caFile == null || caFile.isBlank()) throw new IllegalArgumentException("Explicit MariaDB endpoint, credential and CA required");
        String url = "jdbc:mariadb://" + authorityAndDatabase;
        Properties p = new Properties();
        p.setProperty("user", username);
        p.setProperty("password", password);
        p.setProperty("sslMode", "verify-full");
        p.setProperty("serverSslCert", caFile);
        p.setProperty("connectTimeout", "2000");
        p.setProperty("socketTimeout", "5000");
        return new DataSource() {
            @Override public Connection getConnection() throws SQLException { return DriverManager.getConnection(url, p); }
            @Override public Connection getConnection(String u, String pw) throws SQLException { throw new SQLFeatureNotSupportedException(); }
            @Override public PrintWriter getLogWriter() { return null; }
            @Override public void setLogWriter(PrintWriter w) throws SQLException { throw new SQLFeatureNotSupportedException(); }
            @Override public void setLoginTimeout(int n) throws SQLException { throw new SQLFeatureNotSupportedException(); }
            @Override public int getLoginTimeout() { return 2; }
            @Override public Logger getParentLogger() throws SQLFeatureNotSupportedException { throw new SQLFeatureNotSupportedException(); }
            @Override public boolean isWrapperFor(Class<?> t) { return t.isInstance(this); }
            @Override public <T> T unwrap(Class<T> t) throws SQLException { if (t.isInstance(this)) return t.cast(this); throw new SQLException("Not a wrapper"); }
        };
    }

    static Connection open(DataSource ds, String... requiredTables) throws SQLException {
        Connection c = ds.getConnection();
        try {
            if (!c.getAutoCommit() || !c.getMetaData().getDatabaseProductName().contains("MariaDB")) {
                throw new SQLException("Expected a fresh MariaDB connection");
            }
            try (Statement s = c.createStatement(); ResultSet r = s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")) {
                if (!r.next() || r.getString(2).isBlank()) throw new SQLException("TLS required");
            }
            try (Statement s = c.createStatement(); ResultSet r = s.executeQuery(
                    "SELECT @@GLOBAL.innodb_flush_log_at_trx_commit")) {
                if (!r.next() || r.getInt(1) != 1) throw new SQLException("Durable InnoDB commits required");
            }
            try (PreparedStatement q = c.prepareStatement(
                    "SELECT ENGINE FROM information_schema.TABLES WHERE TABLE_SCHEMA=DATABASE() AND TABLE_NAME=?")) {
                for (String table : requiredTables) {
                    q.setString(1, table);
                    try (ResultSet r = q.executeQuery()) {
                        if (!r.next() || !"InnoDB".equals(r.getString(1))) {
                            throw new SQLException("Missing or nontransactional table: " + table);
                        }
                    }
                }
            }
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            return c;
        } catch (SQLException | RuntimeException e) {
            try { c.close(); } catch (SQLException close) { e.addSuppressed(close); }
            throw e;
        }
    }

    static void rollback(Connection c, Throwable e) {
        try { c.rollback(); } catch (SQLException rollback) { e.addSuppressed(rollback); }
    }
}
