// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** Same portable position receipt as Skillwork Fabric/NeoForge. The ledger supplies a separate world scope. */
final class ForgeTimberCredit {
    static XpStore.Award award(String dimension,long pos,UUID owner,int xp){
        if(xp!=70&&xp!=90)throw new IllegalArgumentException("Unrecognized timber amount");
        var receipt=UUID.nameUUIDFromBytes(("skillwork:block:v1:"+dimension+":"+pos).getBytes(StandardCharsets.UTF_8));
        return new XpStore.Award(receipt,owner,XpStore.Skill.WOODCUTTING,xp);
    }
    static XpStore.Award ore(String dimension,long pos,UUID owner,GatheringCatalog.Ore ore){
        return new XpStore.Award(GatheringCatalog.anchoredBlockReceipt(dimension,pos),owner,XpStore.Skill.MINING,
                java.util.Objects.requireNonNull(ore).xp);
    }
    private ForgeTimberCredit(){}
}
