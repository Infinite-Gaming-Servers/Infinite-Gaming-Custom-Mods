// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;
import net.kyori.adventure.audience.*;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.platform.AudienceProvider;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.flattener.ComponentFlattener;
import net.kyori.adventure.text.serializer.gson.GsonComponentSerializer;
import net.kyori.adventure.title.TitlePart;
import net.minecraft.network.protocol.game.*;
import java.util.*;
import java.util.function.Predicate;
final class NeoAudiences implements AudienceProvider {
    private final TrailhomeNeo host;
    private volatile boolean closed;
    NeoAudiences(TrailhomeNeo host){this.host=host;}
    private net.minecraft.network.chat.Component toNative(Component message) {
        return net.minecraft.network.chat.Component.Serializer.fromJson(
            GsonComponentSerializer.gson().serialize(message),host.getServer().registryAccess());
    }
    private void post(Runnable send){
        var server=host.getServer();
        if(closed||server==null)return;
        if(server.isSameThread())send.run();
        else server.execute(()->{if(!closed && host.getServer()==server)send.run();});
    }
    @Override public Audience console(){return new Audience(){
        @Override public void sendMessage(Component message){post(()->host.getServer().sendSystemMessage(toNative(message)));}
    };}
    @Override public Audience player(UUID id){
        var captured=host.getOnlineUserMap().get(id);
        if(!(captured instanceof NeoPlayer neo))return Audience.empty();
        return new Audience(){
            private void send(java.util.function.Consumer<net.minecraft.server.level.ServerPlayer> c){
                post(()->{ if(host.getOnlineUserMap().get(id)==neo) c.accept(neo.player()); });
            }
            @Override public void sendMessage(Component message){send(p->p.sendSystemMessage(toNative(message)));}
            @Override public void sendActionBar(Component message){send(p->p.displayClientMessage(toNative(message),true));}
            @Override public <T>void sendTitlePart(TitlePart<T> part,T value){
                if(part==TitlePart.TITLE)send(p->p.connection.send(new ClientboundSetTitleTextPacket(toNative((Component)value))));
                else if(part==TitlePart.SUBTITLE)send(p->p.connection.send(new ClientboundSetSubtitleTextPacket(toNative((Component)value))));
                else if(part==TitlePart.TIMES) {
                    var t=(net.kyori.adventure.title.Title.Times)value;
                    send(p->p.connection.send(new ClientboundSetTitlesAnimationPacket(
                        (int)(t.fadeIn().toMillis()/50),(int)(t.stay().toMillis()/50),(int)(t.fadeOut().toMillis()/50))));
                }
            }
            @Override public void playSound(net.kyori.adventure.sound.Sound sound,net.kyori.adventure.sound.Sound.Emitter emitter) {
                send(p->{
                    var idSound=net.minecraft.resources.ResourceLocation.tryParse(sound.name().asString());
                    if(idSound==null)return;
                    var vanilla=net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.get(idSound);
                    if(vanilla==null)return;
                    var ref=net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT.wrapAsHolder(vanilla);
                    var source=net.minecraft.sounds.SoundSource.valueOf(switch(sound.source()) {
                        case PLAYER -> "PLAYERS";case RECORD -> "RECORDS";case BLOCK -> "BLOCKS";
                        default -> sound.source().name();
                    });
                    p.connection.send(new ClientboundSoundPacket(ref,source,p.getX(),p.getY(),p.getZ(),sound.volume(),sound.pitch(),0L));
                });
            }
        };
    }
    private Audience select(Predicate<NeoPlayer> filter){
        return Audience.audience(host.getOnlineUserMap().values().stream().filter(NeoPlayer.class::isInstance)
            .map(NeoPlayer.class::cast).filter(filter).map(p->player(p.getUuid())).toList());
    }
    @Override public Audience players(){return select(p->true);}
    @Override public Audience all(){return Audience.audience(console(),players());}
    @Override public Audience permission(String permission){return select(p->p.hasPermission(permission));}
    @Override public Audience world(Key key){return select(p->host.onServer(()->p.player().serverLevel().dimension().location().toString().equals(key.asString())));}
    @Override public Audience server(String name){return host.getServerName().equals(name)?all():Audience.empty();}
    @Override public ComponentFlattener flattener(){return ComponentFlattener.basic();}
    @Override public void close(){closed=true;}
}
