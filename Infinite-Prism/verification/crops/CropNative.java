package qa.prism;
import java.util.concurrent.atomic.AtomicLong;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.block.CropGrowEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.*;

/** Dedicated-server GameTest fixture only. No players, packets, commands that change worlds, or audit calls. */
@Mod("prism_qacheck") @GameTestHolder("prism_qacheck") @PrefixGameTestTemplate(false)
public final class CropNative {
 private static final BlockPos VETO_AT=new BlockPos(8,92,5);
 private static int denied,post;
 public CropNative() {
  NeoForge.EVENT_BUS.addListener((CropGrowEvent.Pre e)->{if(e.getPos().equals(VETO_AT)){
   e.setResult(CropGrowEvent.Pre.Result.DO_NOT_GROW);denied++;
  }});
  NeoForge.EVENT_BUS.addListener((CropGrowEvent.Post e)->{if(e.getPos().equals(VETO_AT))post++;});
 }
 @GameTest(template="empty",timeoutTicks=1200)
 public static void scheduledCrops(GameTestHelper h)throws Exception{
  var l=h.getLevel();var server=l.getServer();l.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0,server);
  String mode=System.getProperty("prism.qa.crops","valid");boolean off=mode.equals("default"),wrong=mode.equals("wrongca");
  Object live=read(Class.forName("com.infinitegamingservers.prism.CropGrowthAudit"),null,"live");
  ck("01 independently requested opt-in lifecycle",off==(live==null));
  ck("02 disposable server has no registered players",server.getPlayerList().getPlayers().isEmpty());
  ck("03 existing ClearLag command is registered",server.getCommands().getDispatcher().getRoot().getChild("clearlag")!=null);
  Object w=live==null?null:read(live.getClass(),live,"writer");
  var ack=w==null?new AtomicLong():(AtomicLong)read(w.getClass(),w,"acknowledged");var gap=w==null?new AtomicLong():(AtomicLong)read(w.getClass(),w,"gaps");
  var wheat=new BlockPos(2,92,2); var carrot=wheat.east(3);var potato=wheat.east(6);var beet=wheat.south(3);var mature=beet.east(3);
  var direct=wheat.east(32);var bone=direct.east(3);var generic=direct.east(6);
  setup(l,wheat,Blocks.WHEAT,5);setup(l,carrot,Blocks.CARROTS,4);setup(l,potato,Blocks.POTATOES,6);
  setup(l,beet,Blocks.BEETROOTS,2);setup(l,mature,Blocks.WHEAT,7);setup(l,VETO_AT,Blocks.POTATOES,3);
  setup(l,direct,Blocks.POTATOES,6);setup(l,bone,Blocks.CARROTS,0);setup(l,generic,Blocks.WHEAT,0);
  ck("04 raw plantings did not create growth",ack.get()==0&&gap.get()==0);
  h.startSequence().thenWaitUntil(()->h.assertTrue(l.getBrightness(LightLayer.BLOCK,wheat)>=11&&l.getBrightness(LightLayer.BLOCK,direct)>=11,"test light propagation"))
  .thenExecute(()->{
    boolean fed=BoneMealItem.growCrop(new ItemStack(Items.BONE_MEAL),l,bone);
    ck("05 genuine bonemeal advanced carrot without a natural selection",fed&&age(l,bone)>0);
    l.setBlockAndUpdate(generic,((CropBlock)Blocks.WHEAT).getStateForAge(7));
    ck("06 direct setter jumped wheat from zero to seven",age(l,generic)==7);
    for(int i=0;i<512&&age(l,direct)==6;i++)l.getBlockState(direct).randomTick(l,direct,l.random);
    ck("07 direct randomTick matured a potato outside server selection",age(l,direct)==7);
    ck("08 bonemeal, direct setter and direct randomTick produced no acknowledgements or gaps",ack.get()==0&&gap.get()==0);
    var c=l.getChunkAt(wheat);
    for(int i=0;i<2400&&(age(l,wheat)<7||age(l,carrot)<7||age(l,potato)<7||age(l,beet)<3||denied==0);i++)l.tickChunk(c,768);
    ck("09 selected wheat advanced from age five to seven",age(l,wheat)==7);
    ck("10 selected carrot advanced from age four to seven",age(l,carrot)==7);
    ck("11 selected potato advanced from age six to seven",age(l,potato)==7);
    ck("12 unsupported beetroot matured without widening crop scope",age(l,beet)==3);
    ck("13 initially mature wheat stayed age seven",age(l,mature)==7);
    ck("16 another native listener vetoed an actually selected potato",denied>0&&age(l,VETO_AT)==3);
    ck("17 rejected growth caused no native post event",post==0);
  }).thenWaitUntil(()->h.assertTrue(off||(wrong?gap.get()==6:ack.get()==6),"six settled native growth results"))
  .thenExecute(()->{ck("14 exactly six successful, six refused, or zero results in the selected mode",
    ack.get()==(off||wrong?0:6)&&gap.get()==(wrong?6:0));var c=l.getChunkAt(wheat);
    for(int i=0;i<100;i++)l.tickChunk(c,512);})
  .thenIdle(10).thenExecute(()->ck("15 repeatedly selected mature crops produced no duplicate",ack.get()==(off||wrong?0:6)&&gap.get()==(wrong?6:0))).thenSucceed();
 }
 private static int age(ServerLevel l,BlockPos p){return ((CropBlock)l.getBlockState(p).getBlock()).getAge(l.getBlockState(p));}
 private static void setup(ServerLevel l,BlockPos p,Block b,int age){
  l.getChunkAt(p);l.setBlockAndUpdate(p.below(),Blocks.FARMLAND.defaultBlockState().setValue(FarmBlock.MOISTURE,7));
  l.setBlockAndUpdate(p.north(),Blocks.GLOWSTONE.defaultBlockState());l.setBlockAndUpdate(p,((CropBlock)b).getStateForAge(age));
 }
 private static Object read(Class<?> c,Object o,String n)throws Exception{var f=c.getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 private static void ck(String n,boolean ok){if(!ok)throw new AssertionError(n);System.out.println("PRISM_CROP_PASS "+n);}
}
