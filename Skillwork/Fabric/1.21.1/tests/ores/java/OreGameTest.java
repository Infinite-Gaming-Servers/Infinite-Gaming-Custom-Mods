// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;
import java.util.*;
import java.nio.file.*;
import net.minecraft.*;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;

/** In-process GameTest actors; no login, generation, acceptance or origin checks are overridden. */
public final class OreGameTest implements FabricGameTest {
    private static final UUID OWNER=new UUID(0,221), OTHER=new UUID(0,222);
    private static final Path SITES=Path.of("proof","ore-sites");
    private static final Map<UUID,String> replies=new HashMap<>();
    private static final Map<Object,Map<class_2338,List<String>>> drops=new IdentityHashMap<>();
    private static class_2338 refuse,alter;
    private static final List<String> NEG=List.of("copper_ore","deepslate_diamond_ore","deepslate_redstone_ore","iron_ore","redstone_ore","deepslate_copper_ore");
    private static final Map<String,List<class_2338>> extras=new HashMap<>();
    private static String id(class_2680 state){return class_7923.field_41175.method_10221(state.method_26204()).toString().substring(10);}
    private static String itemid(class_1799 stack){return class_7923.field_41178.method_10221(stack.method_7909()).toString().substring(10);}
    private static class_1799 stack(String id){return new class_1799(class_7923.field_41178.method_10223(class_2960.method_60654("minecraft:"+id)));}
    private static class_2680 state(String id){return class_7923.field_41175.method_10223(class_2960.method_60654("minecraft:"+id)).method_9564();}
    private static void ck(String label,boolean ok){if(!ok)throw new AssertionError(label);System.out.println("PASS FABRIC-ORE "+label);}
    public static boolean refuse(class_1297 e){
        if(e instanceof class_1542 i){
            if(i.method_24515().equals(refuse))return true;
            if(i.method_24515().equals(alter)){var s=i.method_6983();s.method_7939(s.method_7947()==2?3:2);}
        }
        return false;
    }
    public static void accepted(class_1297 e){
        if(e instanceof class_1542 i && i.method_37908() instanceof class_3218 w && ServerItemWitness.registered(w,i)){
            var s=i.method_6983();drops.computeIfAbsent(w,k->new HashMap<>()).computeIfAbsent(i.method_24515(),k->new ArrayList<>()).add(itemid(s)+":"+s.method_7947());
        }
    }
    public static void reply(class_3222 p,String text){if(text.startsWith("Skillwork mining XP: ")&&p.method_51469().method_8503().method_18854())replies.put(p.method_5667(),text);}
    private static boolean nether(String id){return id.startsWith("nether_")||id.equals("ancient_debris");}
    private static void near(class_3222 p,class_3218 w,class_2338 a){
        double x=a.method_10263()+.5,y=a.method_10264()+1.05,z=a.method_10260()+.5;
        if(p.method_51469()!=w)p.method_14251(w,x,y,z,0,90);else p.method_5808(x,y,z,0,90);
        p.method_24830(true);
    }
    private static class_3222 actor(class_3218 l,UUID id,String name){
        var s=l.method_8503();var g=new GameProfile(id,name);var cookie=class_8792.method_53824(g,false);
        var p=new class_3222(s,l,g,cookie.comp_1961());var connection=new class_2535(class_2598.field_11941);
        new EmbeddedChannel(connection);s.method_3760().method_14570(connection,p,cookie);p.method_7336(class_1934.field_9215);p.method_5875(true);return p;
    }
    private static boolean dig(class_3222 p,class_3218 w,class_2338 x,String tool){
        near(p,w,x);p.method_6122(class_1268.field_5808,stack(tool));return p.field_13974.method_14266(x)&&w.method_8320(x).method_26215();
    }
    private static class_2818 load(class_3218 w,class_2338 p){int x=p.method_10263()>>4,z=p.method_10260()>>4;w.method_17988(x,z,true);return w.method_8497(x,z);}
    private static boolean fresh(class_3218 w,class_2338 p){return ((FreshChunk)load(w,p)).skillwork$eligible(p.method_10063());}
    private static String pick(String key){return switch(key){case "coal_ore"->"wooden_pickaxe";case "nether_quartz_ore"->"golden_pickaxe";case "copper_ore","deepslate_iron_ore"->"stone_pickaxe";case "redstone_ore","deepslate_emerald_ore"->"iron_pickaxe";case "ancient_debris"->"netherite_pickaxe";default->"diamond_pickaxe";};}
    private static void scan(class_3218 level,int[][] anchors,Map<String,class_2338> sites){
        for(var pair:anchors){
            var c=load(level,new class_2338(pair[0],0,pair[1]));
            c.method_51525(s->GatheringCatalog.Ore.BY_ID.containsKey("minecraft:"+id(s)),(p,s)->{
                if(!((FreshChunk)c).skillwork$eligible(p.method_10063()))return;var k=id(s);
                var x=p.method_10062();var orig=sites.putIfAbsent(k,x);
                if(orig!=null&&!orig.equals(x)&&NEG.contains(k)){var a=extras.computeIfAbsent(k,ignored->new ArrayList<>());if(a.size()<2&&!a.contains(x))a.add(x);}
            });
        }
    }
    private static int amount(class_3218 w,class_2338 p,String item){
        var a=drops.getOrDefault(w,Map.of()).getOrDefault(p,List.of());if(a.size()!=1)return a.isEmpty()?0:-1;
        String[] v=a.getFirst().split(":");return v[0].equals(item)?Integer.parseInt(v[1]):-1;
    }
    @SuppressWarnings("removal") @class_6302(method_35936=FabricGameTest.EMPTY_STRUCTURE,method_35932=4000)
    public void nativeOreHarvest(class_4516 h)throws Exception{
        var w=h.method_35943();var server=w.method_8503();var n=Objects.requireNonNull(server.method_3847(class_1937.field_25180));int phase=Integer.parseInt(System.getenv("SK_FIXTURE_PHASE"));
        for(int i=0;i<180&&!MiningFabric.ready(server);i++)Thread.sleep(10);
        ck("TLS MariaDB writer ready, phase "+phase,MiningFabric.ready(server));
        w.method_8450().method_20746(class_1928.field_19392).method_20758(true,server);
        var p=actor(w,OWNER,"OreMiner");var q=actor(w,OTHER,"OreGuest");
        var sites=new LinkedHashMap<String,class_2338>();
        if(phase==0){
            scan(w,new int[][]{{1861,2242},{1870,2268},{1394,2638},{-2068,-577}},sites);
            scan(n,new int[][]{{1138,-918},{1121,-939},{1122,-917}},sites);
            ck("all 19 vanilla stock deposits located by Fabric across both dimensions",sites.size()==19);
            for(String k:NEG)ck("reserve "+k+" is a different fresh block",extras.containsKey(k)&&!extras.get(k).getFirst().equals(sites.get(k)));
            var out=new ArrayList<String>();for(var e:sites.entrySet())out.add(e.getKey()+" "+e.getValue().method_10063());
            out.add("reserve "+extras.get("deepslate_copper_ore").getFirst().method_10063());Files.write(SITES,out,StandardOpenOption.CREATE_NEW);
        }else{
            for(String l:Files.readAllLines(SITES)){var s=l.split(" ");sites.put(s[0],class_2338.method_10092(Long.parseLong(s[1])));}
        }
        if(phase==1){
            var x=sites.get("reserve");
            ck("genuine unmined ore in a previously saved chunk has no fresh witness",!fresh(w,x)&&id(w.method_8320(x)).equals("deepslate_copper_ore"));
            ck("old-world reserve ore still mines normally",dig(q,w,x,"iron_pickaxe")&&amount(w,x,"raw_copper")>=2);
        }else{
            for(var row:GatheringCatalog.Ore.values()){
                String key=row.id().substring(10);var target=sites.get(key);var level=nether(key)?n:w;
                ck("phase "+phase+" genuine natural "+key,fresh(level,target)&&id(level.method_8320(target)).equals(key));near(p,level,target);
                if(key.endsWith("redstone_ore")){
                    level.method_8320(target).method_26179(level,target,p);
                    ck("phase "+phase+" normal redstone light preserves origin "+key,level.method_8320(target).method_11654(class_2741.field_12548)&&fresh(level,target));
                }
                boolean ok=dig(p,level,target,pick(key));int count=amount(level,target,row.drop);
                ck("phase "+phase+" "+key+" ordinary harvest, unmodified loot and pick wear",ok&&count>=row.min&&count<=row.max&&p.method_6047().method_7919()==1);
            }
            if(phase==0){
                var weak=extras.get("deepslate_diamond_ore").getFirst();ck("wrong harvest tier gives no diamond",dig(q,w,weak,"stone_pickaxe")&&amount(w,weak,"diamond")==0);
                alter=extras.get("copper_ore").getFirst();ck("modified within-range native copper stack remains vanilla-modified",dig(q,w,alter,"iron_pickaxe")&&amount(w,alter,"raw_copper")>=2);alter=null;
                refuse=extras.get("iron_ore").getFirst();ck("refused native entity insertion produces no raw iron",dig(q,w,refuse,"iron_pickaxe")&&amount(w,refuse,"raw_iron")==0);refuse=null;
                var replaced=extras.get("deepslate_redstone_ore").getFirst();w.method_8652(replaced,state("air"),3);w.method_8652(replaced,state("deepslate_redstone_ore"),3);
                w.method_8320(replaced).method_26179(w,replaced,q);ck("replaced redstone cannot regain fresh origin by lighting up",!fresh(w,replaced)&&dig(q,w,replaced,"iron_pickaxe"));
                var named=extras.get("redstone_ore").getFirst();near(q,w,named);var tool=stack("iron_pickaxe");tool.method_57379(class_9334.field_49631,class_2561.method_43470("Named test pick"));q.method_6122(class_1268.field_5808,tool);
                ck("altered pick mines normally without a receipt",q.field_13974.method_14266(named)&&amount(w,named,"redstone")>=4);
                var cow=Objects.requireNonNull(class_1299.field_6085.method_5883(w));cow.method_5977(true);cow.method_5808(q.method_23317(),q.method_23318(),q.method_23321()+.5,0,0);
                ck("synthetic cow spawns normally",w.method_8649(cow));float hp=cow.method_6032();q.method_6122(class_1268.field_5808,stack("wooden_sword"));q.method_7324(cow);ck("ordinary melee still damages the cow, without a skill award",cow.method_6032()<hp);
            }
        }
        for(var player:List.of(p,q))ck("queued native owner-only Mining balance "+player.method_5477().getString(),server.method_3734().method_9235().execute("skillwork mining",player.method_5671())==1);
        h.method_36035(()->{if(replies.size()!=2)return;ck("phase "+phase+" ordered owner/denial balances are exactly 29527/0","Skillwork mining XP: 29527".equals(replies.get(OWNER))&&"Skillwork mining XP: 0".equals(replies.get(OTHER)));h.method_36036();});
    }
}
