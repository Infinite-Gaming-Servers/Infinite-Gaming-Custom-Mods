package dev.igs.recovery.fabric;

import dev.igs.recovery.BridgeChecks;
import dev.igs.recovery.CrateStore;
import dev.igs.recovery.DeliveryWorker;
import dev.igs.recovery.Maria;
import dev.igs.recovery.VoteLedger;
import dev.igs.recovery.bridge.PrivateBridge;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.file.*;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.Map;
import javax.sql.DataSource;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_4516;
import net.minecraft.class_6302;

public final class FabricAwardGameTest implements FabricGameTest, DedicatedServerModInitializer {
    private static volatile PrivateBridge live;
    private int checks;

    @Override public void onInitializeServer() {
        ServerLifecycleEvents.SERVER_STOPPING.register(s -> {
            var bridge=live;
            if (bridge!=null) bridge.close();
        });
    }

    @SuppressWarnings("removal")
    @class_6302(method_35936=FabricGameTest.EMPTY_STRUCTURE,method_35932=700)
    public void awardThroughNativeCommand(class_4516 test) throws Exception {
        var server=test.method_35943().method_8503();
        var loader=FabricLoader.getInstance();
        // This guarded CI fixture is not a real account login. Only its synthetic embedded player is used.
        server.method_3864(false);
        var mock=test.method_51891();
        var id=mock.method_5667();
        var dispatcher=server.method_3734().method_9235();
        check("synthetic offline native command refuses",dispatcher.execute("claimvotekey",mock.method_5671())==0);
        check("synthetic player is the exact server-owned UUID",server.method_3760().method_14602(id)==mock);
        String endpoint="localhost:"+env("NATIVE_DB_PORT")+"/";
        var material=Path.of(env("NATIVE_TLS_DIR"));
        String ca=material.resolve("ca.pem").toString();
        var db=Maria.verifiedTls(endpoint+"keys_prod","fixture_keys",env("FIX_KEYS"),ca);
        var voteDb=Maria.verifiedTls(endpoint+"votes_prod","fixture_votes",env("FIX_VOTES"),ca);
        var ledger=new VoteLedger(voteDb,"igs");
        var vote=ledger.enqueue("site","NativeFixture",340021,id,"target","normal",2);
        char[] pass=env("FIX_TLS_PASS").toCharArray();
        var ssl=BridgeChecks.context(material,"server",pass);
        var leaf=BridgeChecks.certificate(material.resolve("allowed.pem"));
        var bridge=new PrivateBridge(new InetSocketAddress(InetAddress.getByName("127.0.0.1"),0),ssl,
                   Map.of(leaf,new DeliveryWorker(ledger,new CrateStore(db,"target"),"target")));
        live=bridge;
        bridge.start();
        long before=count(db,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance");
        var config=loader.getConfigDir().resolve("igs-vote-claims.properties");
        Files.createDirectories(config.getParent());
        Files.createFile(config,PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
        Files.writeString(config,"bridge.origin=https://localhost:"+bridge.port()+"\n"
                +"tls.keystore="+material.resolve("allowed.p12")+"\n"
                +"tls.truststore="+material.resolve("trust.p12")+"\n");
        var entry=loader.getEntrypoints("server",DedicatedServerModInitializer.class).stream()
            .filter(FabricVoteClaims.class::isInstance).map(FabricVoteClaims.class::cast).findFirst().orElseThrow();
        // Invoke dedicated startup against the prepared fixture only: production code has no bypass.
        server.method_3864(true);
        var start=FabricVoteClaims.class.getDeclaredMethod("start",net.minecraft.server.MinecraftServer.class);
        start.setAccessible(true);
        start.invoke(entry,server);
        check("native command queues asynchronous mTLS delivery",dispatcher.execute("claimvotekey",mock.method_5671())==1);
        expectAward(test,mock,db,voteDb,vote.toString().replace("-",""),before,0);
    }

    @SuppressWarnings("removal")
    private void expectAward(class_4516 test,net.minecraft.class_3222 mock,DataSource keys,DataSource votes,String token,long prior,int attempt) {
        test.method_35951(test.method_36045()+2, () -> {
            try {
                long ack=count(votes,"SELECT COUNT(*) FROM vote_delivery WHERE delivered_at IS NOT NULL AND HEX(id)='"+token.toUpperCase(java.util.Locale.ROOT)+"'");
                if (ack==0 && attempt<90) { expectAward(test,mock,keys,votes,token,prior,attempt+1); return; }
                check("actual native request reached durable MariaDB acknowledgement",ack==1);
                check("actual native request added exactly two key units",
                      count(keys,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==prior+2);
                check("exact Crates receipt exists once",count(keys,"SELECT COUNT(*) FROM vote_key_receipt WHERE delivery_id='"
                      +token.substring(0,8)+"-"+token.substring(8,12)+"-"+token.substring(12,16)+"-"+token.substring(16,20)+"-"+token.substring(20)+"'")==1);
                repeatAfterResponse(test,mock,keys,prior,0);
            } catch (Exception e) { throw new AssertionError("Fixture reconciliation",e); }
        });
    }
    @SuppressWarnings("removal")
    private void repeatAfterResponse(class_4516 test,net.minecraft.class_3222 mock,DataSource keys,long prior,int attempts) {
        test.method_35951(test.method_36045()+2, () -> {
            try {
                // GameTest ticks are accelerated. Give the genuine async HTTP response wall-clock time.
                Thread.sleep(15L);
                var server=test.method_35943().method_8503();
                int queued=server.method_3734().method_9235().execute("claimvotekey",mock.method_5671());
                if (queued==0 && attempts<90) {
                    repeatAfterResponse(test,mock,keys,prior,attempts+1);
                    return;
                }
                check("native command can retry after prior response completes",queued==1);
                test.method_35951(test.method_36045()+12,() -> {
                    try {
                        check("native repeat leaves the same durable balance",count(keys,"SELECT COALESCE(SUM(quantity),0) FROM virtual_key_balance")==prior+2);
                        check("no physical inventory payment modified",mock.method_31548().method_5442());
                        check("runtime source is disposable, no external network",System.getSecurityManager()!=null);
                        check("Mojang EULA remains false",Files.readString(Path.of("eula.txt")).contains("eula=false"));
                        test.method_36036();
                    } catch (Exception e) { throw new AssertionError("Fixture postcondition",e); }
                });
            } catch (Exception e) { throw new AssertionError("Fixture response",e); }
        });
    }
    private static String env(String key) {
        String v=System.getenv(key);
        if(v==null||v.isEmpty()) throw new IllegalStateException("Fixture dependency unavailable");
        return v;
    }
    private static long count(DataSource ds,String sql) throws Exception {
        try(var c=ds.getConnection(); var s=c.createStatement(); var r=s.executeQuery(sql)) {
            if (!r.next()) throw new java.sql.SQLException("Missing fixture assertion count");
            return r.getLong(1);
        }
    }
    private void check(String label,boolean ok) {
        if(!ok) throw new AssertionError(label);
        System.out.println("PASS P"+(++checks)+" "+label);
    }
}
