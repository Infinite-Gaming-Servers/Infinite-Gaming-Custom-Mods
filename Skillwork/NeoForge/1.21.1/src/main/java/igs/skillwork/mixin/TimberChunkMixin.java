// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.mixin;

import igs.skillwork.TimberChunk;
import igs.skillwork.DirtTreasures;
import igs.skillwork.TimberHarvest;
import java.util.HashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.*;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(LevelChunk.class)
abstract class TimberChunkMixin implements TimberChunk {
    @Unique private boolean skillwork$newNoise, skillwork$closed;
    @Unique private HashSet<Long> skillwork$changed;
    public synchronized void skillwork$markNewNoise() { if (!skillwork$closed) skillwork$newNoise=true; }
    public synchronized void skillwork$close() { skillwork$closed=true; skillwork$changed=null; }
    public synchronized boolean skillwork$clean(long pos) {
        return skillwork$newNoise && !skillwork$closed && (skillwork$changed==null || !skillwork$changed.contains(pos));
    }
    @Inject(method="setBlockState", at=@At("HEAD"), require=1)
    private void skillwork$write(BlockPos pos, BlockState next, boolean moving, CallbackInfoReturnable<BlockState> ci) {
        if (!TimberHarvest.listening()) return;
        TimberHarvest.write((LevelChunk)(Object)this,pos,next);
        DirtTreasures.changed((LevelChunk)(Object)this,pos);
        if (!TimberHarvest.tracks(next)) return;
        synchronized (this) {
            if (skillwork$closed) return;
            if (skillwork$changed==null) skillwork$changed=new HashSet<>();
            if (skillwork$changed.size()>=4096) {skillwork$close(); return;}
            skillwork$changed.add(pos.asLong());
        }
    }
}
