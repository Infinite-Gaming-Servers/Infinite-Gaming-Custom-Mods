// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.william278.huskhomes.position.*;
import net.william278.huskhomes.teleport.TeleportationException;
import net.william278.huskhomes.user.OnlineUser;
import java.util.*;
import java.util.concurrent.CompletableFuture;

final class NeoPlayer extends OnlineUser {
    private final TrailhomeNeo host;
    private final ServerPlayer player;
    private boolean invulnerabilityOwned;
    private int invulnerabilityEpoch;
    NeoPlayer(TrailhomeNeo host, ServerPlayer player) {
        super(player.getUUID(),player.getGameProfile().getName(),host);
        this.host=host;this.player=player;
    }
    ServerPlayer player(){return player;}
    private boolean current(){return host.getOnlineUserMap().get(getUuid())==this;}
    @Override public Position getPosition(){return host.onServer(()->Position.at(player.getX(),player.getY(),player.getZ(),
        player.getYRot(),player.getXRot(),TrailhomeNeo.world(player.serverLevel()),host.getServerName()));}
    @Override public Optional<Position> getBedSpawnPosition(){return host.onServer(()->{
        var p=player.getRespawnPosition();
        var level=host.getServer().getLevel(player.getRespawnDimension());
        return p==null || level==null?Optional.empty():Optional.of(Position.at(p.getX(),p.getY(),p.getZ(),
            player.getRespawnAngle(),0,TrailhomeNeo.world(level),host.getServerName()));
    });}
    @Override public double getHealth(){return host.onServer(()->(double)player.getHealth());}
    @Override public boolean isPermissionSet(String permission){return explicitPermission(permission).isPresent();}
    private Optional<Boolean> explicitPermission(String permission) {
        if(!host.isDependencyAvailable("luckperms")) return Optional.empty();
        var manager=net.luckperms.api.LuckPermsProvider.get().getUserManager();
        var user=manager.getUser(getUuid());
        if(user==null) return Optional.empty();
        var result=user.getCachedData().getPermissionData().checkPermission(permission);
        return result==net.luckperms.api.util.Tristate.UNDEFINED?Optional.empty():Optional.of(result.asBoolean());
    }
    @Override public boolean hasPermission(String permission) {
        if(!current()) return false;
        return explicitPermission(permission).orElseGet(()->{
            if(host.isDependencyAvailable("luckperms")
                    && net.luckperms.api.LuckPermsProvider.get().getUserManager().getUser(getUuid())==null) return false;
            var requiresOp=host.getPermissionDefaults().get(permission);
            return requiresOp!=null && (!requiresOp || host.onServer(()->player.hasPermissions(3)));
        });
    }
    @Override public Map<String,Boolean> getPermissions(){
        var out=new HashMap<String,Boolean>();
        for(String p:host.getPermissionDefaults().keySet()) if(hasPermission(p))out.put(p,true);
        for(String prefix:List.of("huskhomes.max_homes.","huskhomes.max_public_homes.")) {
            for(int i=0;i<100;i++){ String p=prefix+i;
                if(explicitPermission(p).orElse(false))out.put(p,true);
            }
        }
        return Map.copyOf(out);
    }
    @Override public CompletableFuture<Void> dismount(){
        if(host.getServer().isSameThread()) {
            if(!current()) return CompletableFuture.failedFuture(new IllegalStateException("Stale player"));
            unmount();
            return CompletableFuture.completedFuture(null);
        }
        return host.getServer().submit(()->{ if(!current()) throw new IllegalStateException("Stale player");unmount(); });
    }
    private void unmount(){player.stopRiding();player.getPassengers().forEach(Entity::stopRiding);}
    @Override public void teleportLocally(Location location,boolean async) throws TeleportationException {
        if (!Double.isFinite(location.getX()) || !Double.isFinite(location.getY()) || !Double.isFinite(location.getZ()))
            throw new TeleportationException(TeleportationException.Type.ILLEGAL_TARGET_COORDINATES,host);
        var result=host.onServer(()->{
            if(!current()||!player.isAlive())return TeleportationException.Type.TELEPORTER_INVALID;
            var world=host.level(location.getWorld());
            if(world==null)return TeleportationException.Type.WORLD_NOT_FOUND;
            if(!world.getWorldBorder().isWithinBounds(location.getX(),location.getZ()))
                return TeleportationException.Type.ILLEGAL_TARGET_COORDINATES;
            unmount();
            player.fallDistance=0;
            player.teleportTo(world,location.getX(),location.getY(),location.getZ(),location.getYaw(),location.getPitch());
            return null;
        });
        if(result!=null)throw new TeleportationException(result,host);
    }
    @Override public void sendPluginMessage(byte[] message){throw new UnsupportedOperationException("Proxy mode is disabled");}
    @Override public boolean isMoving(){return host.onServer(()->player.getDeltaMovement().horizontalDistanceSqr()>0.0001);}
    @Override public boolean isVanished(){return false;}
    @Override public boolean hasInvulnerability(){return host.onServer(()->invulnerabilityOwned);}
    @Override public void handleInvulnerability(){
        var duration=20L*host.getSettings().getGeneral().getTeleportInvulnerabilityTime();
        if(duration<=0)return;
        host.onServer(()->{
            if(!current())return null;
            if(!player.isInvulnerable()) {
                player.setInvulnerable(true);
                invulnerabilityOwned=true;
            }
            if(invulnerabilityOwned) {
                int epoch=++invulnerabilityEpoch;
                host.runSyncDelayed(()->{if(epoch==invulnerabilityEpoch)removeInvulnerabilityIfPermitted();},this,duration);
            }
            return null;
        });
    }
    @Override public void removeInvulnerabilityIfPermitted(){
        host.onServer(()->{if(invulnerabilityOwned)player.setInvulnerable(false);invulnerabilityOwned=false;return null;});
    }
    @Override public boolean isValid(){return host.onServer(()->current()&&player.isAlive());}
}
