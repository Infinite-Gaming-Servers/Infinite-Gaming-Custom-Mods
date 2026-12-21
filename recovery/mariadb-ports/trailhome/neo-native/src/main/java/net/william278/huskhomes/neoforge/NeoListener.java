// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.william278.huskhomes.listener.EventListener;

final class NeoListener extends EventListener {
    private final TrailhomeNeo host;
    NeoListener(TrailhomeNeo host){super(host);this.host=host;}
    @Override public void register(){
        NeoForge.EVENT_BUS.addListener(this::join);
        NeoForge.EVENT_BUS.addListener(this::quit);
        NeoForge.EVENT_BUS.addListener(this::respawn);
        NeoForge.EVENT_BUS.addListener(this::death);
        NeoForge.EVENT_BUS.addListener(this::damage);
    }
    private void join(PlayerEvent.PlayerLoggedInEvent e) {
        if(!host.isReady()||!(e.getEntity() instanceof ServerPlayer p))return;
        var user=host.wrap(p);
        host.getOnlineUserMap().put(p.getUUID(),user);
        handlePlayerJoin(user);
    }
    private void quit(PlayerEvent.PlayerLoggedOutEvent e) {
        if(!host.isReady()||!(e.getEntity() instanceof ServerPlayer p))return;
        var user=host.getOnlineUserMap().get(p.getUUID());
        if(user instanceof NeoPlayer neo&&neo.player()==p) handlePlayerLeave(neo);
    }
    private void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if(!host.isReady()||!(e.getEntity() instanceof ServerPlayer p))return;
        var user=host.wrap(p);
        host.getOnlineUserMap().put(p.getUUID(),user);
        handlePlayerRespawn(user);
    }
    private void death(LivingDeathEvent e) {
        if(!host.isReady()||!(e.getEntity() instanceof ServerPlayer p))return;
        var user=host.getOnlineUserMap().get(p.getUUID());
        if(user instanceof NeoPlayer neo&&neo.player()==p) handlePlayerDeath(neo);
    }
    private void damage(LivingDamageEvent.Post e) {
        if(host.isReady()&&e.getEntity() instanceof ServerPlayer p
                && e.getOriginalDamage()>0&&host.isWarmingUp(p.getUUID()))
            host.getWarmupDamagedUsers().add(p.getUUID());
    }
}
