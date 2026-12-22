package qa.prism;

import java.util.concurrent.atomic.AtomicLong;
import net.fabricmc.fabric.api.gametest.v1.FabricGameTest;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/** A negative control: vanilla GameTest actions are not authenticated client gameplay.
 * Does not submit packets, create connections, or call an observer entrypoint. */
public final class ActorBoundaryTest implements FabricGameTest {
    @GameTest(template=FabricGameTest.EMPTY_STRUCTURE,timeoutTicks=400)
    public void nativeHelperActionsKeepProvenance(GameTestHelper h) throws Exception {
        var level=h.getLevel();var srv=level.getServer();
        var local=h.makeMockPlayer(GameType.SURVIVAL);
        ck("01 supported survival mock is not an online server actor",
            !(local instanceof ServerPlayer)&&srv.getPlayerList().getPlayers().isEmpty());
        String[] names={"SignAudit","InventoryOpenAudit","BlockUseAudit","BucketAudit"};
        AtomicLong[][] lanes=new AtomicLong[4][];
        for(int i=0;i<4;i++) lanes[i]=counters(names[i]);
        ck("02 all four configured audit lanes started empty",quiet(lanes));
        var signAt=new BlockPos(0,2,0);h.setBlock(signAt.below(),Blocks.STONE);h.setBlock(signAt,Blocks.OAK_SIGN);
        var sign=(SignBlockEntity)level.getBlockEntity(h.absolutePos(signAt));
        var initialBack=sign.getText(false);
        ck("03 direct FRONT edit changed only the selected side",sign.setText(sign.getText(true).setMessage(0,
            Component.literal("fixture-front")),true)&&sign.getText(false)==initialBack);
        var finalFront=sign.getText(true);
        ck("04 direct BACK edit preserved the opposite side",sign.setText(sign.getText(false).setMessage(1,
            Component.literal("fixture-back")),false)&&sign.getText(true)==finalFront);
        var chest=new BlockPos(2,2,0);h.setBlock(chest,Blocks.CHEST);var before=local.containerMenu;
        h.useBlock(chest,local);
        ck("05 direct chest use did not open an authenticated menu",local.containerMenu==before&&level.getBlockState(h.absolutePos(chest)).is(Blocks.CHEST));
        var barrel=new BlockPos(4,2,0);h.setBlock(barrel,Blocks.BARREL);h.useBlock(barrel,local);
        ck("06 direct barrel use did not open an authenticated menu",local.containerMenu==before&&level.getBlockState(h.absolutePos(barrel)).is(Blocks.BARREL));
        var door=new BlockPos(0,2,3);h.setBlock(door.below(),Blocks.STONE);var lower=Blocks.OAK_DOOR.defaultBlockState();h.setBlock(door,lower);
        h.setBlock(door.above(),lower.setValue(DoorBlock.HALF,DoubleBlockHalf.UPPER));h.useBlock(door,local);
        ck("07 vanilla helper opened both door halves",h.getBlockState(door).getValue(DoorBlock.OPEN)&&h.getBlockState(door.above()).getValue(DoorBlock.OPEN));
        h.useBlock(door.above(),local);
        ck("08 using upper door half closed both",!h.getBlockState(door).getValue(DoorBlock.OPEN)&&!h.getBlockState(door.above()).getValue(DoorBlock.OPEN));
        var trap=new BlockPos(2,2,3);h.setBlock(trap,Blocks.OAK_TRAPDOOR);h.useBlock(trap,local);
        ck("09 vanilla helper opened unpowered trapdoor",h.getBlockState(trap).getValue(BlockStateProperties.OPEN)&&!h.getBlockState(trap).getValue(BlockStateProperties.POWERED));
        h.useBlock(trap,local);ck("10 second vanilla use closed trapdoor",!h.getBlockState(trap).getValue(BlockStateProperties.OPEN));
        var water=new BlockPos(4,2,3);h.setBlock(water,Blocks.WATER);var wp=h.absolutePos(water);
        var filled=((BucketPickup)Blocks.WATER).pickupBlock(local,level,wp,h.getBlockState(water));
        ck("11 native liquid pickup removed water and returned one bucket",filled.is(Items.WATER_BUCKET)&&filled.getCount()==1&&h.getBlockState(water).isAir());
        var hit=new BlockHitResult(Vec3.atCenterOf(wp),Direction.UP,wp,false);
        boolean placed=((BucketItem)Items.WATER_BUCKET).emptyContents(local,level,wp,hit);
        ck("12 native bucket placement restored the source",placed&&h.getBlockState(water).is(Blocks.WATER)&&h.getBlockState(water).getFluidState().isSource());
        h.startSequence().thenIdle(10).thenExecute(()->{
            ck("13 no unowned action acknowledged or produced a storage gap",quiet(lanes));
            ck("14 no player was registered by the fixture",srv.getPlayerList().getPlayers().isEmpty());
        }).thenSucceed();
    }
    private static AtomicLong[] counters(String n)throws Exception{
        var c=Class.forName("com.infinitegamingservers.prism."+n);
        var live=read(c,null,"live");if(live==null)throw new AssertionError("Missing opt-in lane: "+n);
        var w=read(c,live,"writer");return new AtomicLong[]{(AtomicLong)read(w.getClass(),w,"acknowledged"),(AtomicLong)read(w.getClass(),w,"gaps")};
    }
    private static Object read(Class<?> c,Object v,String name)throws Exception{var f=c.getDeclaredField(name);f.setAccessible(true);return f.get(v);}
    private static boolean quiet(AtomicLong[][] all){for(var a:all)for(var n:a)if(n.get()!=0)return false;return true;}
    private static void ck(String id,boolean ok){if(!ok)throw new AssertionError(id);System.out.println("PRISM_ACTOR_BOUNDARY_PASS "+id);}
}
