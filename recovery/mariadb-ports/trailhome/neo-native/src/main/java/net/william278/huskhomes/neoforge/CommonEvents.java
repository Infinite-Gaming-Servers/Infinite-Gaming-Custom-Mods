// Apache-2.0; adapted from HuskHomes Fabric event callbacks by William278 and contributors.
package net.william278.huskhomes.neoforge;

import net.william278.huskhomes.event.*;
import java.util.List;
import java.util.function.BiFunction;
import java.util.function.Function;
import net.william278.huskhomes.position.Home;
import net.william278.huskhomes.position.Position;
import net.william278.huskhomes.position.Warp;
import net.william278.huskhomes.teleport.Teleport;
import net.william278.huskhomes.teleport.TeleportRequest;
import net.william278.huskhomes.teleport.TimedTeleport;
import net.william278.huskhomes.user.CommandUser;
import net.william278.huskhomes.user.OnlineUser;
import net.william278.huskhomes.user.User;
import net.william278.huskhomes.util.QuadFunction;
import org.apache.commons.lang3.function.TriFunction;
import org.jetbrains.annotations.NotNull;
import static net.william278.huskhomes.event.ITeleportWarmupCancelledEvent.CancelReason;

final class CommonEvents {
    static BiFunction<User, CommandUser, IDeleteAllHomesEvent> DeleteAllHomes = (owner, deleter) ->
            new IDeleteAllHomesEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public User getHomeOwner() {
                    return owner;
                }

                @Override
                @NotNull
                public CommandUser getDeleter() {
                    return deleter;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }
            };

    static Function<CommandUser, IDeleteAllWarpsEvent> DeleteAllWarps = (deleter) ->
            new IDeleteAllWarpsEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public CommandUser getDeleter() {
                    return deleter;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }
            };

    static QuadFunction<User, String, Position, CommandUser, IHomeCreateEvent> HomeCreate = (user, name, position, creator) ->
            new IHomeCreateEvent() {
                private boolean cancelled = false;
                private String homeName = name;

                @Override
                @NotNull
                public User getOwner() {
                    return user;
                }

                @Override
                @NotNull
                public String getName() {
                    return homeName;
                }

                @Override
                public void setName(@NotNull String name) {
                    this.homeName = name;
                }

                @Override
                @NotNull
                public Position getPosition() {
                    return position;
                }

                @Override
                public void setPosition(@NotNull Position position) {
                }

                @Override
                public @NotNull CommandUser getCreator() {
                    return creator;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }
            };

    static BiFunction<Home, CommandUser, IHomeDeleteEvent> HomeDelete = (home, deleter) ->
            new IHomeDeleteEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public Home getHome() {
                    return home;
                }

                @Override
                @NotNull
                public CommandUser getDeleter() {
                    return deleter;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static TriFunction<Home, Home, CommandUser, IHomeEditEvent> HomeEdit = (home, original, editor) ->
            new IHomeEditEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public Home getHome() {
                    return home;
                }

                @NotNull
                @Override
                public Home getOriginalHome() {
                    return original;
                }

                @Override
                @NotNull
                public CommandUser getEditor() {
                    return editor;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static TriFunction<List<Home>, CommandUser, Boolean, IHomeListEvent> HomeList = (homes, viewer, publicHomes) ->
            new IHomeListEvent() {
                private boolean cancelled = false;
                private List<Home> listHomes = homes;

                @Override
                @NotNull
                public List<Home> getHomes() {
                    return listHomes;
                }

                @Override
                public void setHomes(@NotNull List<Home> homes) {
                    this.listHomes = homes;
                }

                @Override
                @NotNull
                public CommandUser getListViewer() {
                    return viewer;
                }

                @Override
                public boolean getIsPublicHomeList() {
                    return publicHomes;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static Function<Teleport, IRandomTeleportEvent> RandomTeleport = (teleport) ->
            new IRandomTeleportEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public Position getPosition() {
                    return (Position) getTeleport().getTarget();
                }

                @Override
                @NotNull
                public Teleport getTeleport() {
                    return teleport;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static BiFunction<OnlineUser, TeleportRequest, IReceiveTeleportRequestEvent> ReceiveTeleportRequest = (recipient, request) ->
            new IReceiveTeleportRequestEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public OnlineUser getRecipient() {
                    return recipient;
                }

                @Override
                @NotNull
                public TeleportRequest getRequest() {
                    return request;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static BiFunction<OnlineUser, TeleportRequest, IReplyTeleportRequestEvent> ReplyTeleportRequest = (recipient, request) ->
            new IReplyTeleportRequestEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public OnlineUser getRecipient() {
                    return recipient;
                }

                @Override
                @NotNull
                public TeleportRequest getRequest() {
                    return request;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static BiFunction<OnlineUser, TeleportRequest, ISendTeleportRequestEvent> SendTeleportRequest = (sender, request) ->
            new ISendTeleportRequestEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public OnlineUser getSender() {
                    return sender;
                }

                @Override
                @NotNull
                public TeleportRequest getRequest() {
                    return request;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static Function<Teleport, ITeleportEvent> Teleport = (teleport) ->
            new ITeleportEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public Teleport getTeleport() {
                    return teleport;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static BiFunction<TimedTeleport, Integer, ITeleportWarmupEvent> TeleportWarmup = (timedTeleport, duration) ->
            new ITeleportWarmupEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public TimedTeleport getTimedTeleport() {
                    return timedTeleport;
                }

                @Override
                public int getWarmupDuration() {
                    return duration;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static QuadFunction<TimedTeleport, Integer, Integer, CancelReason, ITeleportWarmupCancelledEvent> TeleportWarmupCancelled =
            (timedTeleport, duration, cancelledAfter, cancelReason) ->
            new ITeleportWarmupCancelledEvent() {

                @Override
                @NotNull
                public TimedTeleport getTimedTeleport() {
                    return timedTeleport;
                }

                @Override
                public int getWarmupDuration() {
                    return duration;
                }

                @Override
                public int cancelledAfter() {
                    return cancelledAfter;
                }

                @Override
                public @NotNull ITeleportWarmupCancelledEvent.CancelReason getCancelReason() {
                    return cancelReason;
                }

            };

    static TriFunction<String, Position, CommandUser, IWarpCreateEvent> WarpCreate = (name, position, creator) ->
            new IWarpCreateEvent() {
                private boolean cancelled = false;
                private String homeName = name;

                @Override
                @NotNull
                public String getName() {
                    return homeName;
                }

                @Override
                public void setName(@NotNull String name) {
                    this.homeName = name;
                }

                @Override
                @NotNull
                public Position getPosition() {
                    return position;
                }

                @Override
                public void setPosition(@NotNull Position position) {
                }

                @Override
                @NotNull
                public CommandUser getCreator() {
                    return creator;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static BiFunction<Warp, CommandUser, IWarpDeleteEvent> WarpDelete = (warp, deleter) ->
            new IWarpDeleteEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public Warp getWarp() {
                    return warp;
                }

                @Override
                @NotNull
                public CommandUser getDeleter() {
                    return deleter;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static TriFunction<Warp, Warp, CommandUser, IWarpEditEvent> WarpEdit = (warp, original, editor) ->
            new IWarpEditEvent() {
                private boolean cancelled = false;

                @Override
                @NotNull
                public Warp getWarp() {
                    return warp;
                }

                @NotNull
                @Override
                public Warp getOriginalWarp() {
                    return original;
                }

                @Override
                @NotNull
                public CommandUser getEditor() {
                    return editor;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };

    static BiFunction<List<Warp>, CommandUser, IWarpListEvent> WarpList = (warps, viewer) ->
            new IWarpListEvent() {
                private boolean cancelled = false;
                private List<Warp> listWarps = warps;

                @Override
                @NotNull
                public List<Warp> getWarps() {
                    return listWarps;
                }

                @Override
                public void setWarps(@NotNull List<Warp> homes) {
                    this.listWarps = homes;
                }

                @Override
                @NotNull
                public CommandUser getListViewer() {
                    return viewer;
                }

                @Override
                public void setCancelled(boolean cancelled) {
                    this.cancelled = cancelled;
                }

                @Override
                public boolean isCancelled() {
                    return cancelled;
                }

            };
}
