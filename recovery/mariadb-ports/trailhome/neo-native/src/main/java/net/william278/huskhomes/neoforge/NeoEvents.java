// Apache-2.0; adapted from HuskHomes Fabric event callbacks by William278 and contributors.
package net.william278.huskhomes.neoforge;

import net.william278.huskhomes.event.*;
import net.william278.huskhomes.position.Home;
import net.william278.huskhomes.position.Position;
import net.william278.huskhomes.position.Warp;
import net.william278.huskhomes.teleport.Teleport;
import net.william278.huskhomes.teleport.TeleportRequest;
import net.william278.huskhomes.teleport.TimedTeleport;
import net.william278.huskhomes.user.CommandUser;
import net.william278.huskhomes.user.OnlineUser;
import net.william278.huskhomes.user.User;
import org.jetbrains.annotations.NotNull;
import java.util.List;
import static net.william278.huskhomes.event.ITeleportWarmupCancelledEvent.CancelReason;

public interface NeoEvents extends EventDispatcher {
    final class CommonHook extends net.neoforged.bus.api.Event implements net.neoforged.bus.api.ICancellableEvent {
        private final Event event;
        CommonHook(Event event) { this.event = event; }
        public Event event() { return event; }
    }
    @Override default <T extends Event> boolean fireIsCancelled(T event) {
        CommonHook hook = new CommonHook(event);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(hook);
        return hook.isCanceled() || event instanceof Cancellable cancellable && cancellable.isCancelled();
    }
    @Override
    @NotNull
    default ITeleportEvent getTeleportEvent(@NotNull Teleport teleport) {
        return CommonEvents.Teleport.apply(teleport);
    }

    @Override
    default @NotNull ITeleportWarmupEvent getTeleportWarmupEvent(@NotNull TimedTeleport teleport, int duration) {
        return CommonEvents.TeleportWarmup.apply(teleport, duration);
    }

    @Override
    @NotNull
    default ITeleportWarmupCancelledEvent getTeleportWarmupCancelledEvent(@NotNull TimedTeleport teleport,
                                                                                   int duration,
                                                                                   int cancelledAfter,
                                                                                   @NotNull CancelReason cancelReason) {
        return CommonEvents.TeleportWarmupCancelled.apply(teleport, duration, cancelledAfter, cancelReason);
    }

    @Override
    default @NotNull ISendTeleportRequestEvent getSendTeleportRequestEvent(@NotNull OnlineUser sender,
                                                                           @NotNull TeleportRequest request) {
        return CommonEvents.SendTeleportRequest.apply(sender, request);
    }

    @Override
    default @NotNull IReceiveTeleportRequestEvent getReceiveTeleportRequestEvent(@NotNull OnlineUser recipient,
                                                                                 @NotNull TeleportRequest request) {
        return CommonEvents.ReceiveTeleportRequest.apply(recipient, request);
    }

    @Override
    default @NotNull IReplyTeleportRequestEvent getReplyTeleportRequestEvent(@NotNull OnlineUser recipient,
                                                                             @NotNull TeleportRequest request) {
        return CommonEvents.ReplyTeleportRequest.apply(recipient, request);
    }

    @Override
    default @NotNull IHomeCreateEvent getHomeCreateEvent(@NotNull User owner, @NotNull String name,
                                                         @NotNull Position position, @NotNull CommandUser creator) {
        return CommonEvents.HomeCreate.apply(owner, name, position, creator);
    }

    @Override
    default @NotNull IHomeEditEvent getHomeEditEvent(@NotNull Home home, @NotNull Home original,
                                                     @NotNull CommandUser editor) {
        return CommonEvents.HomeEdit.apply(home, original, editor);
    }

    @Override
    default @NotNull IHomeDeleteEvent getHomeDeleteEvent(@NotNull Home home, @NotNull CommandUser deleter) {
        return CommonEvents.HomeDelete.apply(home, deleter);
    }

    @Override
    default @NotNull IWarpCreateEvent getWarpCreateEvent(@NotNull String name, @NotNull Position position,
                                                         @NotNull CommandUser creator) {
        return CommonEvents.WarpCreate.apply(name, position, creator);
    }

    @Override
    default @NotNull IWarpEditEvent getWarpEditEvent(@NotNull Warp warp, @NotNull Warp original,
                                                     @NotNull CommandUser editor) {
        return CommonEvents.WarpEdit.apply(warp, original, editor);
    }

    @Override
    default @NotNull IWarpDeleteEvent getWarpDeleteEvent(@NotNull Warp warp, @NotNull CommandUser deleter) {
        return CommonEvents.WarpDelete.apply(warp, deleter);
    }

    @Override
    default @NotNull IHomeListEvent getViewHomeListEvent(@NotNull List<Home> homes, @NotNull CommandUser listViewer,
                                                         boolean publicHomeList) {
        return CommonEvents.HomeList.apply(homes, listViewer, publicHomeList);
    }

    @Override
    default @NotNull IWarpListEvent getViewWarpListEvent(@NotNull List<Warp> homes, @NotNull CommandUser listViewer) {
        return CommonEvents.WarpList.apply(homes, listViewer);
    }

    @Override
    default @NotNull IDeleteAllHomesEvent getDeleteAllHomesEvent(@NotNull User user, @NotNull CommandUser deleter) {
        return CommonEvents.DeleteAllHomes.apply(user, deleter);
    }

    @Override
    default @NotNull IDeleteAllWarpsEvent getDeleteAllWarpsEvent(@NotNull CommandUser deleter) {
        return CommonEvents.DeleteAllWarps.apply(deleter);
    }

    default IRandomTeleportEvent getRandomTeleportEvent(Teleport teleport) {
        return CommonEvents.RandomTeleport.apply(teleport);
    }
}
