package qa.prism;
import java.util.concurrent.atomic.AtomicLong;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.gametest.framework.*;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
@Mod("prism_qacheck") @GameTestHolder("prism_qacheck") @PrefixGameTestTemplate(false)
public final class SnowFadeNative {
 @GameTest(template="empty",timeoutTicks=60000)
 public static void naturalMelt(GameTestHelper h)throws Exception {
  var l=h.getLevel();var srv=l.getServer();l.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0,srv);
  var live=field(Class.forName("com.infinitegamingservers.prism.SnowFadeAudit"),null,"live");
  String mode=System.getProperty("prism.qa.mode","valid");
  boolean off=mode.equals("default"), wrong=mode.equals("wrongca");
  ck("01 correct independent lifecycle for requested mode",off==(live==null));var w=live==null?null:field(live.getClass(),live,"writer");
  var ack=w==null?new AtomicLong():(AtomicLong)field(w.getClass(),w,"acknowledged");var gap=w==null?new AtomicLong():(AtomicLong)field(w.getClass(),w,"gaps");
  ck("02 scratch game has no players",srv.getPlayerList().getPlayers().isEmpty());
  ck("03 ClearLag still registered",srv.getCommands().getDispatcher().getRoot().getChild("clearlag")!=null);
  var a=new BlockPos(3,90,3);var b=a.east(4);var direct=a.south(4);var dark=a.east(32);var generic=dark.east(2);
  for(var p:new BlockPos[]{a,b,direct,dark,generic}){l.getChunkAt(p);l.setBlockAndUpdate(p.below(),Blocks.STONE.defaultBlockState());}
  l.setBlockAndUpdate(a,Blocks.SNOW.defaultBlockState());l.setBlockAndUpdate(b,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,7));
  l.setBlockAndUpdate(direct,Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS,4));l.setBlockAndUpdate(dark,Blocks.SNOW.defaultBlockState());
  l.setBlockAndUpdate(generic,Blocks.SNOW.defaultBlockState());l.setBlockAndUpdate(generic,Blocks.AIR.defaultBlockState());
  for(var p:new BlockPos[]{a,b,direct})l.setBlockAndUpdate(p.north(),Blocks.GLOWSTONE.defaultBlockState());
  h.startSequence().thenWaitUntil(()->h.assertTrue(l.getBrightness(LightLayer.BLOCK,direct)>11&&l.getBrightness(LightLayer.BLOCK,a)>11&&l.getBrightness(LightLayer.BLOCK,b)>11,"real light"))
   .thenExecute(()->{ck("04 stock sunlight alone does not qualify dark control",l.getBrightness(LightLayer.BLOCK,dark)<=11);
     l.getBlockState(direct).randomTick(l,direct,l.random); ck("05 direct vanilla tick melts but is not a natural selection",l.getBlockState(direct).isAir()&&ack.get()==0);
     ck("06 raw placement and generic melt had no writes",ack.get()==0&&gap.get()==0);
     drive(l,a);drive(l,dark);ck("07 genuine scheduler cleared thin snow",l.getBlockState(a).isAir());
     ck("08 genuine scheduler cleared seven thick layers",l.getBlockState(b).isAir());ck("09 dark snow remained under repeated selection",l.getBlockState(dark).is(Blocks.SNOW));})
   .thenWaitUntil(()->h.assertTrue(off||(wrong?gap.get()==2:ack.get()==2),"settled queue"))
   .thenExecute(()->{ck("10 scoped TLS outcomes match the requested mode",ack.get()==(off||wrong?0:2)&&gap.get()==(wrong?2:0));drive(l,a);ck("11 empty columns do not produce new observations",ack.get()==(off||wrong?0:2));}).thenSucceed();
 }
 private static void drive(ServerLevel l,BlockPos p){var c=l.getChunkAt(p);for(int i=0;i<220;i++)l.tickChunk(c,512);}
 private static Object field(Class<?> c,Object o,String n)throws Exception{var f=c.getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 private static void ck(String n,boolean ok){if(!ok)throw new AssertionError(n);System.out.println("PRISM_NEO_PASS "+n);}
}
