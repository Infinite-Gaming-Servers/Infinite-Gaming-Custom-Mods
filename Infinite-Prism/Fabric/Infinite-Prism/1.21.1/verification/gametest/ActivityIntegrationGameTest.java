package igs.runtimeproof;

import java.nio.file.*;
import java.security.MessageDigest;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.biome.*;
import net.minecraft.world.level.block.*;

public final class ActivityIntegrationGameTest implements FabricGameTest {
 record Count(AtomicLong ack, AtomicLong gaps) {long a(){return ack.get();}long g(){return gaps.get();}}
 @GameTest(template=FabricGameTest.EMPTY_STRUCTURE,timeoutTicks=120000)
 public void audienceIsolation(GameTestHelper h) throws Exception {
   var l=h.getLevel();var srv=l.getServer();boolean partial="selective".equals(System.getProperty("prism.qa.negative"));
   var origins=FabricLoader.getInstance().getModContainer("infinite_prism").orElseThrow().getOrigin().getPaths();
   ck("01 exact combined observer artifact and no players",origins.size()==1&&hash(origins.getFirst()).equals(System.getProperty("prism.expectedJarSha256"))&&srv.getPlayerList().getPlayers().isEmpty());
   var snow=counts("SnowFormAudit");var fade=counts("SnowFadeAudit");var ice=counts("IceFormAudit");var crop=counts("CropGrowthAudit");
   ck("02 each lane independently registered and optional melt disabled only when instructed",snow!=null&&crop!=null&&ice!=null&&(partial==(fade==null)));
   boolean filesOnly="filesonly".equals(System.getProperty("prism.qa.negative"));
   String[] names={"SignAudit","InventoryOpenAudit","BlockUseAudit","BucketAudit"};
   for(String name:names)ck("A-"+name+" follows its own verified-TLS opt-in regardless of file presence", (counts(name)!=null)!=filesOnly);
   var unowned=new BlockPos(104,90,3);
   l.setBlockAndUpdate(unowned.below(),Blocks.STONE.defaultBlockState());
   l.setBlockAndUpdate(unowned,Blocks.OAK_SIGN.defaultBlockState());
   ck("B raw sign placement is not an audited player edit", l.getBlockEntity(unowned) instanceof net.minecraft.world.level.block.entity.SignBlockEntity);
   l.setBlockAndUpdate(unowned.east(),Blocks.BARREL.defaultBlockState()); l.setBlockAndUpdate(unowned.east(2),Blocks.CHEST.defaultBlockState());
   ck("C stock containers exist without an observed player menu",l.getBlockEntity(unowned.east()) instanceof net.minecraft.world.level.block.entity.BarrelBlockEntity && l.getBlockEntity(unowned.east(2)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity);
   l.setBlockAndUpdate(unowned.south().below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(unowned.south(),Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN,true));
   ck("D programmatic trapdoor toggle is not attributed to a player",l.getBlockState(unowned.south()).getValue(TrapDoorBlock.OPEN));
   l.setBlockAndUpdate(unowned.south(2),Blocks.WATER.defaultBlockState());l.setBlockAndUpdate(unowned.south(2),Blocks.AIR.defaultBlockState());
   ck("E directly changed water is distinct from a bucket action",l.getBlockState(unowned.south(2)).isAir());
   l.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0,srv);l.getGameRules().getRule(GameRules.RULE_SNOW_ACCUMULATION_HEIGHT).set(1,srv);
   l.setDayTime(6000); l.setWeatherParameters(100000,0,false,false);l.setRainLevel(0F);
   var freeze=new BlockPos(3,90,3);var precip=freeze.east(32);var field=freeze.east(64);var melt=field.east(4);var other=field.south(3);
   var cold=l.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.SNOWY_PLAINS);
   var warm=l.registryAccess().registryOrThrow(Registries.BIOME).getHolderOrThrow(Biomes.PLAINS);
   for(var p:List.of(freeze,precip))l.getChunkAt(p).fillBiomesFromNoise((x,y,z,s)->y>=20&&y<=25?cold:warm,Climate.empty());
   l.getChunkAt(field).fillBiomesFromNoise((x,y,z,s)->warm,Climate.empty());
   l.setBlockAndUpdate(freeze.below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(freeze,Blocks.WATER.defaultBlockState());
   l.setBlockAndUpdate(precip.below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(precip,Blocks.AIR.defaultBlockState());
   l.setBlockAndUpdate(field.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));l.setBlockAndUpdate(field,Blocks.WHEAT.defaultBlockState().setValue(CropBlock.AGE,6));
   l.setBlockAndUpdate(melt.below(),Blocks.STONE.defaultBlockState());l.setBlockAndUpdate(melt.north(),Blocks.GLOWSTONE.defaultBlockState());l.setBlockAndUpdate(melt,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4));
   l.setBlockAndUpdate(other.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));l.setBlockAndUpdate(other,Blocks.BEETROOTS.defaultBlockState().setValue(BeetrootBlock.AGE,2));
   ck("03 bootstrap emits zero across all four observers",snow.a()==0&&ice.a()==0&&crop.a()==0&&(fade==null||fade.a()==0));
   h.startSequence().thenWaitUntil(()->h.assertTrue(l.getBrightness(LightLayer.BLOCK,melt)>11&&l.getRawBrightness(field,0)>=9,"native light engine caught up"))
    .thenExecute(()->{
      drive(l,freeze);ck("04 dry scheduler freezes while other lanes remain unchanged",l.getBlockState(freeze).is(Blocks.ICE)&&l.getBlockState(precip).isAir()&&crop.a()==0&&snow.a()==0);
      l.setWeatherParameters(0,100000,true,false);l.setRainLevel(1F);drive(l,precip);
      ck("05 separate rainy column deposits first snow without touching crop or melt",l.getBlockState(precip).is(Blocks.SNOW)&&l.getBlockState(melt).getValue(SnowLayerBlock.LAYERS)==4&&l.getBlockState(field).getValue(CropBlock.AGE)==6);
      l.setWeatherParameters(100000,0,false,false);l.setRainLevel(0F);drive(l,field);
      ck("06 shared random-tick injection matures wheat and melts four snow layers in the same chunk",l.getBlockState(field).getValue(CropBlock.AGE)==7&&l.getBlockState(melt).isAir());
      ck("07 unsupported beetroot matures alongside wheat without entering its crop sink",l.getBlockState(other).getValue(BeetrootBlock.AGE)==3);
    })
    .thenWaitUntil(()->h.assertTrue(snow.a()==1&&crop.a()==1&&(partial?ice.g()==1:ice.a()==1)&&(fade==null||fade.a()==1),"separate writer observations"))
    .thenExecute(()->{
      ck("08 mixed trust isolates wrong-CA ice from healthy snowfall and growth",ice.a()==(partial?0:1)&&ice.g()==(partial?1:0)&&snow.g()==0&&crop.g()==0);
      ck("09 observed melt is independent of TRUST and enabled state of the ice sink",partial?fade==null:(fade.g()==0&&fade.a()==1));
      for(int i=0;i<2;i++){drive(l,freeze);drive(l,field);}
      ck("10 extra warm or dry scheduler passes cannot duplicate already-realized transitions",snow.a()==1&&crop.a()==1&&(fade==null||fade.a()==1)&&ice.a()==(partial?0:1));
      ck("11 no snow-mask bleed between different cold chunks",l.getBlockState(freeze).is(Blocks.ICE)&&l.getBlockState(freeze.above()).isAir()&&l.getBlockState(precip).getValue(SnowLayerBlock.LAYERS)==1);
      for(String name:names){try{var cnt=counts(name);ck("F-"+name+" unowned native changes generated neither a queue acknowledgement nor a storage gap",cnt==null||(cnt.a()==0&&cnt.g()==0));}catch(Exception e){throw new AssertionError(e);}}
      ck("12 existing ClearLag command survives both native lifecycles",srv.getCommands().getDispatcher().getRoot().getChild("clearlag")!=null);
    }).thenSucceed();
 }
 private static void drive(ServerLevel l,BlockPos p){var c=l.getChunkAt(p);for(int n=0;n<360;n++)l.tickChunk(c,512);}
 private static Count counts(String n)throws Exception{var c=Class.forName("com.infinitegamingservers.prism."+n);Object a=field(c,null,"live");if(a==null)return null;Object w=field(c,a,"writer");return new Count((AtomicLong)field(w.getClass(),w,"acknowledged"),(AtomicLong)field(w.getClass(),w,"gaps"));}
 private static Object field(Class<?> c,Object o,String n)throws Exception{var f=c.getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 private static void ck(String label,boolean ok){if(!ok)throw new AssertionError(label);System.out.println("PRISM_INTEGRATED_PASS "+label);}
 private static String hash(Path p)throws Exception{return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(p)));}
}
