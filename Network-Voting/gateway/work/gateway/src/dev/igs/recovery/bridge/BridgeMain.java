package dev.igs.recovery.bridge;

import dev.igs.recovery.CrateStore;
import dev.igs.recovery.DeliveryWorker;
import dev.igs.recovery.Maria;
import dev.igs.recovery.VoteLedger;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermission;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import javax.net.ssl.*;

public final class BridgeMain {
    private static final Set<PosixFilePermission> OWNER_ONLY=Set.of(
            PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_WRITE);
    private BridgeMain() {}

    public static void main(String[] args) {
        boolean check=args.length==2 && "--check-config".equals(args[0]);
        if (!check && args.length!=1) { System.err.println("Usage: BridgeMain [--check-config] <private-properties-file>"); System.exit(2); }
        try {
            if(check){prepare(Path.of(args[1]));System.out.println("READY: ledger and all configured realms checked; no listener opened.");return;}
            PrivateBridge service=start(Path.of(args[0]));
            Runtime.getRuntime().addShutdownHook(new Thread(service::close,"vote-bridge-shutdown"));
            System.out.println("Vote bridge ready on its configured private address.");
            new CountDownLatch(1).await();
        } catch (Exception e) {
            System.err.println("Vote bridge could not start; verify private configuration, databases and TLS material.");
            System.exit(2);
        }
    }

    private record Prepared(InetSocketAddress bind,SSLContext tls,Map<X509Certificate,DeliveryWorker> workers){}
    static PrivateBridge start(Path config) throws Exception {
        var checked=prepare(config);
        var bridge=new PrivateBridge(checked.bind(),checked.tls(),checked.workers());
        bridge.start(); return bridge;
    }
    private static Prepared prepare(Path config) throws Exception {
        checkPrivate(config);
        var p=new Properties() {
            private static final long serialVersionUID=1L;
            @Override public synchronized Object put(Object k,Object v) {
                if (containsKey(k)) throw new IllegalArgumentException("Duplicate property");
                return super.put(k,v);
            }
        };
        try(var in=Files.newBufferedReader(config)) { p.load(in); }
        var ledger=new VoteLedger(Maria.verifiedTls(required(p,"votes.endpoint"),required(p,"votes.user"),
            required(p,"votes.password"),required(p,"votes.ca")),required(p,"votes.network"));
        ledger.verifyClaimReady();
        var realmWorkers=new HashMap<X509Certificate,DeliveryWorker>();
        var realmNames=new HashSet<String>();
        for(String key : p.stringPropertyNames()) {
            if(!key.startsWith("realm.") || !key.endsWith(".certificate")) continue;
            String world=key.substring(6,key.length()-12);
            if(!world.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}") || !realmNames.add(world)) {
                throw new IllegalArgumentException("Invalid realm name");
            }
            String prefix="realm."+world+".";
            var crates=new CrateStore(Maria.verifiedTls(required(p,prefix+"endpoint"),required(p,prefix+"user"),
                required(p,prefix+"password"),required(p,prefix+"ca")),world);
            crates.verifyReady();
            X509Certificate certificate;
            Path leaf=Path.of(required(p,key));
            checkPrivate(leaf);
            try(var in=Files.newInputStream(leaf)) {
                certificate=(X509Certificate)CertificateFactory.getInstance("X.509").generateCertificate(in);
            }
            certificate.checkValidity();
            if(realmWorkers.putIfAbsent(certificate,new DeliveryWorker(ledger,crates,world))!=null) {
                throw new IllegalArgumentException("A backend leaf may not serve multiple scopes");
            }
        }
        int port=Integer.parseInt(required(p,"bind.port"));
        if(port<1 || port>65535) throw new IllegalArgumentException("Explicit private bridge port required");
        if(realmWorkers.isEmpty()||realmWorkers.size()>128)throw new IllegalArgumentException("Enrolled realms required");
        return new Prepared(new InetSocketAddress(PrivateBridge.literal(p.getProperty("bind.host","127.0.0.1")),port),tls(p),Map.copyOf(realmWorkers));
    }

    private static SSLContext tls(Properties config) throws Exception {
        char[] password=env("IGS_BRIDGE_KEYSTORE_PASSWORD");
        char[] trustPassword=null;
        try {
            trustPassword=env("IGS_BRIDGE_TRUSTSTORE_PASSWORD");
            var key=loadStore(Path.of(required(config,"tls.keystore")),password);
            var trusted=loadStore(Path.of(required(config,"tls.truststore")),trustPassword);
            var km=KeyManagerFactory.getInstance(KeyManagerFactory.getDefaultAlgorithm());
            var tm=TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm());
            km.init(key,password); tm.init(trusted);
            var ctx=SSLContext.getInstance("TLS");
            ctx.init(km.getKeyManagers(),tm.getTrustManagers(),null);
            return ctx;
        } finally {
            Arrays.fill(password,'\0');
            if(trustPassword!=null) Arrays.fill(trustPassword,'\0');
        }
    }

    private static KeyStore loadStore(Path path,char[] pass) throws Exception {
        checkPrivate(path);
        var store=KeyStore.getInstance("PKCS12");
        try(var in=Files.newInputStream(path)) { store.load(in,pass); }
        return store;
    }
    private static char[] env(String name) throws IOException {
        String value=System.getenv(name);
        if(value==null || value.isEmpty()) throw new IOException("Keystore password absent");
        return value.toCharArray();
    }
    private static String required(Properties p,String key) {
        String value=p.getProperty(key);
        if(value==null || value.isBlank()) throw new IllegalArgumentException("Required input missing");
        return value;
    }
    private static void checkPrivate(Path input) throws IOException {
        Path p=input.toAbsolutePath().normalize();
        Path parent=p.getParent();
        if(parent==null || !parent.toRealPath().equals(parent)
                || !Files.isRegularFile(p,LinkOption.NOFOLLOW_LINKS) || Files.size(p)>4194304) {
            throw new IOException("Private regular file required");
        }
        var f=Files.getPosixFilePermissions(p,LinkOption.NOFOLLOW_LINKS);
        var d=Files.getPosixFilePermissions(parent);
        if(!OWNER_ONLY.containsAll(f) || !f.contains(PosixFilePermission.OWNER_READ)
                || d.contains(PosixFilePermission.GROUP_WRITE) || d.contains(PosixFilePermission.OTHERS_WRITE)) {
            throw new IOException("Private owner-only path required");
        }
    }
}
