import java.lang.instrument.Instrumentation;
import java.net.InetAddress;
import java.security.Permission;

/** Test launcher guard only; cannot load as a Minecraft mod. */
@SuppressWarnings("removal")
public final class LocalOnlyGuard {
    public static void premain(String ignored,Instrumentation instrumentation) {
        System.setSecurityManager(new SecurityManager() {
            @Override public void checkPermission(Permission permission) {}
            @Override public void checkConnect(String host,int port) {
                if (!host.equals("localhost") && !host.equals("127.0.0.1") && !host.equals("::1") && !host.equals("0:0:0:0:0:0:0:1")) {
                    throw new SecurityException("External fixture network prohibited");
                }
            }
            @Override public void checkListen(int port) {
                if (port!=0) throw new SecurityException("Fixture may only open a dynamic local port");
            }
            @Override public void checkAccept(String host,int port) {
                checkConnect(host,port);
            }
            @Override public void checkMulticast(InetAddress host) {
                throw new SecurityException("Fixture multicast prohibited");
            }
        });
    }
}
