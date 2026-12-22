// SPDX-License-Identifier: GPL-3.0-only
import igs.skillwork.XpStore;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.UUID;
/** Isolated interoperability test for released class APIs, not a game or a production migrator. */
public class CrossReceipt {
    static final UUID oak=id("skillwork:block:v1:minecraft:overworld:"+encode(101,64,-202));
    static final UUID birch=id("skillwork:block:v1:minecraft:overworld:"+encode(-101,87,202));
    static final UUID owner=id("testfirst"),other=id("testother");
    static UUID id(String name){return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));}
    static long encode(int x,int y,int z){return ((long)x&0x3ffffffL)<<38|((long)z&0x3ffffffL)<<12|((long)y&0xfff);}
    static void ck(String n,boolean v){if(!v)throw new AssertionError(n);System.out.println("PASS INTEROP "+n);}
    static String e(String k){return System.getenv("SK_FIXTURE_"+k);}
    static XpStore store()throws Exception{return XpStore.open("127.0.0.1",Integer.parseInt(e("PORT")),e("SCHEMA"),Path.of(e("CA")),e("USER"),e("PASSWORD"),UUID.fromString(e("WORLD")));}
    public static void main(String[] args)throws Exception{
        if(!e("SCHEMA").startsWith("skillwork_fixture_"))throw new AssertionError("not fixture");
        var w=XpStore.Skill.WOODCUTTING;var a=new XpStore.Award(oak,owner,w,70);var b=new XpStore.Award(birch,other,w,90);
        try(var s=store()){
            switch(args[0]){
                case "fabric-first" ->{
                    ck("Fabric sees new world revision zero",s.revision()==0);
                    ck("Fabric writes first ordinary oak receipt",s.award(0,a).outcome()==XpStore.Outcome.APPLIED);
                }
                case "neo-next" ->{
                    ck("NeoForge reads exact Fabric owner amount and revision",s.revision()==1&&s.balance(owner,w)==70);
                    ck("NeoForge recovers same Fabric oak receipt, no revision change",s.award(0,a).outcome()==XpStore.Outcome.REPLAY&&s.revision()==1);
                    ck("NeoForge denies different owner same coordinate",s.award(1,new XpStore.Award(oak,other,w,70)).outcome()==XpStore.Outcome.CONFLICT);
                    ck("NeoForge denies different species delta same coordinate",s.award(1,new XpStore.Award(oak,owner,w,90)).outcome()==XpStore.Outcome.CONFLICT);
                    ck("NeoForge denies stale new site",s.award(0,b).outcome()==XpStore.Outcome.STALE);
                    ck("NeoForge writes new birch once",s.award(1,b).outcome()==XpStore.Outcome.APPLIED);
                }
                case "fabric-last" ->{
                    ck("After database reboot Fabric sees NeoForge birch revision and balance",s.revision()==2&&s.balance(other,w)==90);
                    ck("Fabric replays NeoForge receipt without additional XP",s.award(0,b).outcome()==XpStore.Outcome.REPLAY);
                    ck("Fabric does not reassign NeoForge site",s.award(2,new XpStore.Award(birch,owner,w,90)).outcome()==XpStore.Outcome.CONFLICT);
                    ck("Fabric cannot reuse NeoForge site as another skill",s.award(2,new XpStore.Award(birch,other,XpStore.Skill.EXCAVATION,90)).outcome()==XpStore.Outcome.CONFLICT);
                    ck("Both owner balances, other skill and revision unchanged",s.balance(owner,w)==70&&s.balance(other,w)==90&&s.balance(other,XpStore.Skill.EXCAVATION)==0&&s.revision()==2);
                }
                default->throw new IllegalArgumentException();
            }
        }
    }
}
