package net.william278.huskhomes.teleport;

import java.util.List;
import java.util.UUID;
import java.sql.DriverManager;
import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.class_4516;
import net.minecraft.class_6302;
import net.william278.huskhomes.FabricHuskHomes;
import net.william278.huskhomes.HuskHomes;
import net.william278.huskhomes.database.Database;
import net.william278.huskhomes.database.MySqlDatabase;
import net.william278.huskhomes.position.Position;
import net.william278.huskhomes.position.World;
import net.william278.huskhomes.user.User;

public final class NativeMariaGameTest implements FabricGameTest {
    private static final UUID OWNER=UUID.fromString("00000000-0000-0000-0000-000000000001");
    private static final UUID OTHER=UUID.fromString("00000000-0000-0000-0000-000000000002");
    private static final UUID WORLD=UUID.fromString("00000000-0000-0000-0000-000000000003");
    private int checks;
    static final class Intent extends Teleport {
        Intent(HuskHomes h, String world) {
            super(null,null,Position.at(1.25,2.5,3.75,4,5,World.from(world,WORLD),"beta"),Type.TELEPORT,false,List.of(),h);
        }
    }
    private void ok(String message, boolean passed) {
        if (!passed) throw new AssertionError(message);
        System.out.println("NATIVE PASS "+(++checks)+" "+message);
    }
    @class_6302(method_35936=FabricGameTest.EMPTY_STRUCTURE,method_35932=100)
    public void mariaTransfer(class_4516 context) throws Exception {
        var h=FabricLoader.getInstance().getEntrypoints("server",DedicatedServerModInitializer.class).stream()
                .filter(FabricHuskHomes.class::isInstance).map(FabricHuskHomes.class::cast).findFirst().orElseThrow();
        ok("real Fabric entrypoint and registered Minecraft server", h.getMinecraftServer()!=null);
        ok("configured actual database selection is MariaDB", h.getSettings().getDatabase().getType()==Database.Type.MARIADB);
        ok("loaded native common database", h.getDatabase() instanceof MySqlDatabase && h.getDatabase().isLoaded());
        var db=h.getDatabase();
        var owner=User.of(OWNER,"fixture");
        var other=User.of(OTHER,"other");
        if (Boolean.getBoolean("trailhome.qa.restart")) {
            ok("existing stock schema opens without falling back", db.getUser(OWNER).isPresent() && db.getUser(OTHER).isPresent());
            ok("previous stock last-position opens after restart", db.getLastPosition(other)
                    .filter(p -> p.getX() == 1.25 && p.getY() == 2.5 && p.getZ() == 3.75).isPresent());
            ok("application can make a new confirmed transfer after restart", db.recordOutgoingTeleport(owner,new Intent(h,"restart")));
            context.method_36036();
            return;
        }
        db.ensureUser(owner);
        db.ensureUser(other);
        ok("real MariaDB users registered by application", db.getUser(OWNER).isPresent() && db.getUser(OTHER).isPresent());
        ok("application accepts a confirmed MariaDB transfer", db.recordOutgoingTeleport(owner,new Intent(h,"first")));
        String url=System.getenv("TRAILHOME_QA_JDBC");
        if(url==null || !url.matches("jdbc:mariadb://localhost:[0-9]+/trailhome_qa_[a-z0-9]+\\?[^ ]*sslMode=verify-full[^ ]*")) {
            throw new AssertionError("Only isolated localhost MariaDB fixture is permitted");
        }
        try (var c=DriverManager.getConnection(url,System.getenv("TRAILHOME_QA_USER"), System.getenv("TRAILHOME_QA_PASSWORD"));
             var s=c.createStatement()) {
            try(var rs=s.executeQuery("SHOW SESSION STATUS LIKE 'Ssl_cipher'")) {
                ok("verification connection negotiated TLS",rs.next()&&!rs.getString(2).isEmpty());
            }
            try(var rs=s.executeQuery("SELECT VERSION()")) {
                ok("fixture actually uses MariaDB 11.8.9",rs.next()&&rs.getString(1).contains("11.8.9-MariaDB"));
            }
            int first;
            try(var rs=s.executeQuery("SELECT destination_id, x, y, z FROM huskhomes_teleports t JOIN huskhomes_position_data p ON p.id=t.destination_id WHERE player_uuid='"+OWNER+"'")) {
                ok("exact coordinates survive the confirmed write",rs.next()&&rs.getDouble("x")==1.25&&rs.getDouble("y")==2.5&&rs.getDouble("z")==3.75);
                first=rs.getInt("destination_id");
            }
            s.executeUpdate("""
                CREATE TRIGGER qa_swap_fault BEFORE UPDATE ON huskhomes_teleports FOR EACH ROW
                BEGIN IF EXISTS(SELECT id FROM huskhomes_position_data WHERE id=NEW.destination_id AND world_name='fail-swap')
                THEN SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT='fixture swap'; END IF; END
                """);
            ok("application withholds broker permission after rejected swap", !db.recordOutgoingTeleport(owner,new Intent(h,"fail-swap")));
            try(var rs=s.executeQuery("SELECT destination_id FROM huskhomes_teleports WHERE player_uuid='"+OWNER+"'")) {
                ok("rejected replacement preserves first exact owner intent",rs.next()&&rs.getInt(1)==first);
            }
            try(var rs=s.executeQuery("SELECT COUNT(*) FROM huskhomes_position_data WHERE world_name='fail-swap'")) {
                ok("application transaction rolls back rejected destination",rs.next()&&rs.getInt(1)==0);
            }
            s.executeUpdate("UPDATE huskhomes_users SET last_position="+first+" WHERE uuid='"+OTHER+"'");
            ok("second healthy replacement commits",db.recordOutgoingTeleport(owner,new Intent(h,"healthy")));
            try(var rs=s.executeQuery("SELECT last_position FROM huskhomes_users WHERE uuid='"+OTHER+"'")) {
                ok("reference owned by another player stays intact",rs.next()&&rs.getInt(1)==first);
            }
            db.clearCurrentTeleport(owner);
            try(var rs=s.executeQuery("SELECT COUNT(*) FROM huskhomes_teleports WHERE player_uuid='"+OWNER+"'")) {
                ok("application clear removes the current row",rs.next()&&rs.getInt(1)==0);
            }
        }
        context.method_36036();
    }
}
