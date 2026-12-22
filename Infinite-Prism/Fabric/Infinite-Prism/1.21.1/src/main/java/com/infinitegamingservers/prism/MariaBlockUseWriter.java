package com.infinitegamingservers.prism;

import java.io.IOException;
import java.net.URLClassLoader;
import java.nio.channels.Channels;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.PosixFilePermission;
import java.security.MessageDigest;
import java.sql.Driver;
import java.util.HexFormat;
import java.util.Properties;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/** Separate INSERT-only sink. This lane is not an inverse source and has no local queue or retry. */
final class MariaBlockUseWriter implements AutoCloseable {
    private static final String PIN="42604178b9e57ec08ee0035079961516f086e455d0141f0b22c6eff29fb2fff4";
    private static final String DRIVER="/META-INF/prism-catalog/mariadb-java-client-3.5.11.jar";
    private static final String CONFIG="infiniteprism.blockUse.file";
    private static final Set<String> KEYS=Set.of("host","port","database","user","password","caFile","scope");
    private final Path tmp;
    private final URLClassLoader classes;
    private final Driver driver;
    private final String url,scope;
    private final Properties login;
    private final AtomicLong acknowledged=new AtomicLong(),gaps=new AtomicLong();
    private final ThreadPoolExecutor worker=new ThreadPoolExecutor(1,1,0,TimeUnit.SECONDS,
        new ArrayBlockingQueue<>(64),task->{
            var thread=new Thread(task,"Infinite Prism block-use metadata INSERT only");
            thread.setDaemon(true);return thread;
        });

    private MariaBlockUseWriter(Path tmp,URLClassLoader classes,Driver driver,String url,String scope,Properties login){
        this.tmp=tmp;this.classes=classes;this.driver=driver;this.url=url;this.scope=scope;this.login=login;
    }

    static MariaBlockUseWriter configured() {
        if(!"verified-tls".equals(System.getProperty("infiniteprism.blockUse.mode")))return null;
        String provided=System.getProperty(CONFIG);
        if(provided==null||provided.isBlank())return null; // default off with no storage/network activity
        Path tmp=null;
        URLClassLoader loader=null;
        try{
            Path f=Path.of(provided);
            if(!f.isAbsolute()||!Files.isRegularFile(f,LinkOption.NOFOLLOW_LINKS)||Files.size(f)>4096
                ||!Set.of(PosixFilePermission.OWNER_READ,PosixFilePermission.OWNER_WRITE)
                    .containsAll(Files.getPosixFilePermissions(f,LinkOption.NOFOLLOW_LINKS))) throw invalid();
            var cfg=new Properties();
            try(var ch=Files.newByteChannel(f,Set.of(StandardOpenOption.READ,LinkOption.NOFOLLOW_LINKS));
                var in=Channels.newInputStream(ch)){cfg.load(in);}
            if(!cfg.stringPropertyNames().equals(KEYS))throw invalid();
            String host=cfg.getProperty("host"),db=cfg.getProperty("database"),user=cfg.getProperty("user");
            String pass=cfg.getProperty("password"),scope=cfg.getProperty("scope");
            if(!host.matches("[A-Za-z0-9](?:[A-Za-z0-9.-]{0,251}[A-Za-z0-9])?")
                ||!db.matches("[A-Za-z][A-Za-z0-9_]{0,62}")||!user.matches("[A-Za-z][A-Za-z0-9_]{0,62}")
                ||pass.isEmpty()||pass.length()>256||!UUID.fromString(scope).toString().equals(scope))throw invalid();
            int port=Integer.parseInt(cfg.getProperty("port"));
            if(port<1||port>65535)throw invalid();
            Path ca=Path.of(cfg.getProperty("caFile"));
            if(!ca.isAbsolute()||!Files.isRegularFile(ca,LinkOption.NOFOLLOW_LINKS)||Files.size(ca)>65536L)throw invalid();

            var p=new Properties();
            p.setProperty("user",user);p.setProperty("password",pass);
            p.setProperty("sslMode","verify-full");p.setProperty("serverSslCert",ca.toString());
            p.setProperty("connectTimeout","1800");p.setProperty("socketTimeout","2200");
            p.setProperty("allowPublicKeyRetrieval","false");p.setProperty("allowLocalInfile","false");p.setProperty("allowMultiQueries","false");
            tmp=Files.createTempDirectory("prism-block-use-audit-");
            if(!Files.getPosixFilePermissions(tmp).equals(Set.of(PosixFilePermission.OWNER_READ,
                    PosixFilePermission.OWNER_WRITE,PosixFilePermission.OWNER_EXECUTE)))throw invalid();
            Path jar=tmp.resolve("driver.jar");
            try(var in=MariaBlockUseWriter.class.getResourceAsStream(DRIVER)){if(in==null)throw invalid();Files.copy(in,jar);}
            if(!PIN.equals(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(jar)))))throw invalid();
            loader=new URLClassLoader(new java.net.URL[]{jar.toUri().toURL()},ClassLoader.getPlatformClassLoader());
            Class<?> c=Class.forName("org.mariadb.jdbc.Driver",true,loader);
            if(c.getClassLoader()!=loader||!c.getProtectionDomain().getCodeSource().getLocation().equals(jar.toUri().toURL()))throw invalid();
            Driver d=(Driver)c.getConstructor().newInstance();
            return new MariaBlockUseWriter(tmp,loader,d,"jdbc:mariadb://"+host+":"+port+"/"+db,scope,p);
        }catch(Exception|LinkageError noConfig){
            dispose(tmp,loader);
            Prism.LOG.warn("Prism block-use observation held: verified MariaDB writer is not configured.");
            return null;
        }
    }

    void observe(Event e) {
        if(e==null||e.actor()==null||e.kind()==null||e.part()==null||e.dimension()==null||e.dimension().length()>128
            ||!e.dimension().matches("[a-z0-9_.-]+:[a-z0-9_./-]+")){recordGap();return;}
        var id=UUID.randomUUID().toString();
        try{worker.execute(()->append(id,e));}catch(RejectedExecutionException busy){recordGap();}
    }

    private void append(String id,Event e) {
        final String sql="INSERT INTO prism_block_use_v1 (observation_id,scope_id,event_ms,dimension,x,y,z,actor_uuid,block_kind,hit_part,opened) VALUES (?,?,?,?,?,?,?,?,?,?,?)";
        try(var c=driver.connect(url,(Properties)login.clone())){
            if(c==null){recordGap();return;}
            c.setAutoCommit(true);if(!c.getAutoCommit()){recordGap();return;}
            try(var s=c.createStatement()){
                s.setQueryTimeout(2);
                try(var tls=s.executeQuery("SHOW SESSION STATUS WHERE Variable_name='Ssl_cipher'")){
                    if(!tls.next()||tls.getString(2)==null||tls.getString(2).isBlank()){recordGap();return;}
                }
            }
            try(var q=c.prepareStatement(sql)){
                q.setQueryTimeout(2);
                q.setString(1,id);q.setString(2,scope);q.setLong(3,e.eventTime());q.setString(4,e.dimension());
                q.setInt(5,e.x());q.setInt(6,e.y());q.setInt(7,e.z());q.setString(8,e.actor().toString());
                q.setString(9,e.kind().name());q.setString(10,e.part().name());q.setBoolean(11,e.opened());
                if(q.executeUpdate()==1)acknowledged.incrementAndGet();else recordGap();
            }
        }catch(Exception|LinkageError unavailable){recordGap();}
    }

    void recordGap(){
        if(gaps.incrementAndGet()==1)Prism.LOG.warn("Prism block-use observation incomplete: one or more metadata writes were not acknowledged; no fallback or replay.");
    }

    @Override public void close(){
        worker.shutdown();
        try{if(!worker.awaitTermination(4,TimeUnit.SECONDS))worker.shutdownNow();}
        catch(InterruptedException e){worker.shutdownNow();Thread.currentThread().interrupt();}
        finally{dispose(tmp,classes);}
    }
    private static IOException invalid(){return new IOException("MariaDB block-use writer unavailable");}
    private static void dispose(Path tmp,URLClassLoader classes){
        if(classes!=null)try{classes.close();}catch(IOException ignored){}
        if(tmp!=null)try{Files.deleteIfExists(tmp.resolve("driver.jar"));Files.deleteIfExists(tmp);}catch(IOException ignored){}
    }
    enum Kind{OAK_DOOR,OAK_TRAPDOOR}
    enum Part{LOWER,UPPER,SINGLE}
    record Event(long eventTime,UUID actor,String dimension,int x,int y,int z,Kind kind,Part part,boolean opened){}
}
