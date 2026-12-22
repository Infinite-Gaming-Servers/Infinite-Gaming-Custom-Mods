// SPDX-License-Identifier: GPL-3.0-only
import java.security.Permission;

/** Fixture process only: allow its disposable loopback database and refuse external destinations. */
@SuppressWarnings("removal")
public final class LocalOnly {
    public static void premain(String ignored) {
        System.setSecurityManager(new SecurityManager() {
            @Override public void checkPermission(Permission p) {}
            @Override public void checkConnect(String host,int port) { if (!loopback(host)) throw new SecurityException("Fixture external network is disabled"); }
            @Override public void checkConnect(String host,int port,Object context) { checkConnect(host,port); }
            @Override public void checkAccept(String host,int port) { if (!loopback(host)) throw new SecurityException("Fixture accepts only loopback"); }
            private boolean loopback(String host) {
                return "localhost".equals(host) || "127.0.0.1".equals(host) || "::1".equals(host) || "0:0:0:0:0:0:0:1".equals(host);
            }
        });
    }
}
