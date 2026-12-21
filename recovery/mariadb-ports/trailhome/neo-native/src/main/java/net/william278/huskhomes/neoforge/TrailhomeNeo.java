// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;

import com.mojang.logging.LogUtils;
import lombok.Getter;
import lombok.Setter;
import net.kyori.adventure.platform.AudienceProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.william278.desertwell.util.Version;
import net.william278.huskhomes.HuskHomes;
import net.william278.huskhomes.command.Command;
import net.william278.huskhomes.command.NeoForgeCommonCommandAdapter;
import net.william278.huskhomes.config.*;
import net.william278.huskhomes.database.Database;
import net.william278.huskhomes.hook.Hook;
import net.william278.huskhomes.listener.EventListener;
import net.william278.huskhomes.manager.Manager;
import net.william278.huskhomes.network.Broker;
import net.william278.huskhomes.position.*;
import net.william278.huskhomes.random.RandomTeleportEngine;
import net.william278.huskhomes.user.*;
import net.william278.huskhomes.util.*;
import net.william278.toilet.Toilet;

import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.stream.StreamSupport;

@Getter
@Mod(value="trailhome", dist=Dist.DEDICATED_SERVER)
public final class TrailhomeNeo implements HuskHomes, NeoEvents {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();
    private static volatile TrailhomeNeo instance;
    private final Map<UUID,OnlineUser> onlineUserMap = new ConcurrentHashMap<>();
    private final Map<String,List<User>> globalUserList = new ConcurrentHashMap<>();
    private final Set<SavedUser> savedUsers = ConcurrentHashMap.newKeySet();
    private final Set<UUID> currentlyOnWarmup = ConcurrentHashMap.newKeySet();
    private final Set<UUID> warmupDamagedUsers = ConcurrentHashMap.newKeySet();
    private final Map<String,Boolean> permissionDefaults = new ConcurrentHashMap<>();
    private final List<Command> commands = new ArrayList<>();
    private final NeoTasks tasks = new NeoTasks(this);
    private volatile MinecraftServer server;
    private volatile boolean ready;
    @Setter private Settings settings;
    @Setter private Locales locales;
    @Setter private Database database;
    @Setter private Manager manager;
    @Setter private RandomTeleportEngine randomTeleportEngine;
    @Setter private Set<Hook> hooks = new HashSet<>();
    @Setter private UnsafeBlocks unsafeBlocks;
    @Setter private Server serverName;
    @Setter private Spawn serverSpawn;
    private NeoAudiences audiences;

    public TrailhomeNeo() {
        instance = this;
        load();
        loadCommands();
        NeoForge.EVENT_BUS.addListener(this::commands);
        NeoForge.EVENT_BUS.addListener(this::starting);
        NeoForge.EVENT_BUS.addListener(this::stopping);
        NeoForge.EVENT_BUS.addListener(this::tick);
        createListener().register();
    }
    public static TrailhomeNeo instance() { return Objects.requireNonNull(instance); }
    private void commands(RegisterCommandsEvent event) {
        new NeoForgeCommonCommandAdapter(this::resolve).register(event,List.copyOf(commands));
    }
    private void starting(ServerStartingEvent event) {
        this.server=event.getServer();
        validateConfiguration();
        this.audiences = new NeoAudiences(this);
        // Listener is registered once in the mod constructor, not per world.
        enable();
        ready=true;
    }
    private void stopping(ServerStoppingEvent event) {
        if (server != event.getServer()) return;
        ready=false;
        cancelTasks();
        shutdown();
        if(audiences!=null) audiences.close();
        onlineUserMap.clear();
        savedUsers.clear();
        currentlyOnWarmup.clear();
        warmupDamagedUsers.clear();
        server=null;
    }
    private void tick(ServerTickEvent.Post event) {
        if (event.getServer()==server && ready) tasks.tick();
    }

    private void validateConfiguration() {
        if(settings.getDatabase().getType()!=Database.Type.MARIADB)
            throw new IllegalStateException("Trailhome NeoForge requires an explicit MariaDB configuration; no fallback");
        if(settings.getCrossServer().isEnabled() || settings.getEconomy().isEnabled())
            throw new IllegalStateException("This candidate cannot safely run cross-server routing or a paid economy");
        var parameters=settings.getDatabase().getCredentials().getParameters();
        if (parameters==null || !parameters.startsWith("?")) throw new IllegalStateException("MariaDB requires sslMode=verify-full");
        Map<String,String> parsed=new HashMap<>();
        for(String p:parameters.substring(1).split("&",-1)) {
            var parts=p.split("=",2);
            if(parts.length!=2) throw new IllegalStateException("Malformed MariaDB parameter");
            var key=URLDecoder.decode(parts[0],StandardCharsets.UTF_8).toLowerCase(Locale.ROOT);
            var value=URLDecoder.decode(parts[1],StandardCharsets.UTF_8);
            if(!Set.of("sslmode","serversslcert","connecttimeout","sockettimeout").contains(key)
                    || parsed.put(key,value)!=null) throw new IllegalStateException("Unsupported or repeated MariaDB parameter");
        }
        if (!"verify-full".equals(parsed.get("sslmode")))
            throw new IllegalStateException("MariaDB requires sslMode=verify-full");
    }

    private CommandUser resolve(CommandSourceStack source) {
        if(!ready || source.getServer()!=server) return null;
        if(source.getPlayer()!=null) {
            var user=onlineUserMap.get(source.getPlayer().getUUID());
            return user instanceof NeoPlayer neo && neo.player()==source.getPlayer() ? neo : null;
        }
        // Only the actual console resolves to the unrestricted common console user.
        return source.getEntity()==null && source.hasPermission(4) && source.getTextName().equals("Server")
                ? getConsole() : null;
    }
    public NeoPlayer wrap(net.minecraft.server.level.ServerPlayer player) { return new NeoPlayer(this,player); }

    @Override public void registerCommands(List<Command> list) {
        commands.addAll(list);
        for (Command c:list) {
            permissionDefaults.put(c.getPermission(),c.isOperatorCommand());
            permissionDefaults.putAll(c.getAdditionalPermissions());
        }
    }
    @Override public void disablePlugin() { ready=false; throw new IllegalStateException("Trailhome failed to start safely; see earlier diagnostic"); }
    @Override public void loadAPI() { NeoTrailhomeAPI.initialize(this); }
    @Override public void loadMetrics() { }
    @Override public void loadListeners() { }
    @Override public EventListener createListener() { return new NeoListener(this); }
    @Override public Optional<Broker> getBroker() { return Optional.empty(); }
    @Override public void setBroker(Broker value) { if (value!=null) throw new UnsupportedOperationException("Network broker not implemented"); }
    @Override public void setupPluginMessagingChannels() { throw new UnsupportedOperationException("Network broker not implemented"); }
    @Override public void closeBroker() { }
    @Override public void closeDatabase() { if(database!=null) database.close(); }
    @Override public Optional<Spawn> getServerSpawn() {return Optional.ofNullable(serverSpawn);}
    @Override public String getServerName() {return serverName==null ? "server" : serverName.getName();}
    @Override public TrailhomeNeo getPlugin() {return this;}
    @Override public ConsoleUser getConsole(){return new ConsoleUser(getAudiences().console());}
    @Override public OnlineUser getOnlineUser(UUID uuid){return Optional.ofNullable(onlineUserMap.get(uuid)).orElseThrow(()->new IllegalArgumentException("Player is not online"));}
    @Override public void checkForUpdates(){ }
    @Override public AudienceProvider getAudiences() {return Objects.requireNonNull(audiences);}
    @Override public void loadSettings() {
        var file=getConfigDirectory().resolve("config.yml");
        var noLinks=java.nio.file.LinkOption.NOFOLLOW_LINKS;
        if(!java.nio.file.Files.isRegularFile(file,noLinks))
            throw new IllegalStateException("Provision a regular config/huskhomes/config.yml before starting Trailhome");
        try(var in=java.nio.file.Files.newInputStream(file,noLinks)) {
            setSettings(de.exlll.configlib.YamlConfigurations.read(in,Settings.class,
                builder->builder.charset(StandardCharsets.UTF_8).setNameFormatter(de.exlll.configlib.NameFormatters.LOWER_UNDERSCORE)));
            Home.setDelimiter(getSettings().getGeneral().getHomeDelimiter());
        } catch(java.io.IOException e) { throw new IllegalStateException("Cannot read Trailhome configuration safely",e); }
    }
    @Override public Path getConfigDirectory() {return FMLPaths.CONFIGDIR.get().resolve("huskhomes");}
    @Override public InputStream getResource(String name) {return getClass().getClassLoader().getResourceAsStream(name);}
    @Override public Version getPluginVersion() {return Version.fromString("4.11.2-neo-recovery");}
    @Override public Version getMinecraftVersion() {return Version.fromString("1.21.1");}
    @Override public String getServerType() {return "NeoForge 21.1.250";}
    @Override public boolean isDependencyAvailable(String name) {return name.equalsIgnoreCase("luckperms")&&ModList.get().isLoaded("luckperms");}
    @Override public Toilet getToilet() {throw new UnsupportedOperationException("External support dumps are disabled");}
    @Override public String createDump(CommandUser user) {throw new UnsupportedOperationException("External support dumps are disabled");}
    @Override public void log(Level level,String message,Throwable... failures) {
        var log=level.intValue()>=Level.SEVERE.intValue()?LOG.atError():level.intValue()>=Level.WARNING.intValue()?LOG.atWarn():LOG.atInfo();
        if(failures.length>0) log.setCause(failures[0]);
        log.log(message);
    }
    @Override public List<World> getWorlds() {
        return onServer(()->StreamSupport.stream(server.getAllLevels().spliterator(),false).map(TrailhomeNeo::world).toList());
    }
    public static World world(ServerLevel level) {
        var name=level.dimension().location().toShortLanguageKey();
        return World.from(name,UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)),World.Environment.match(name));
    }
    public ServerLevel level(World world) {
        var id=ResourceLocation.tryParse(world.getName());
        return id==null ? null : server.getLevel(ResourceKey.create(Registries.DIMENSION,id));
    }
    @Override public void setWorldSpawn(Position pos) {
        onServer(()->{var level=level(pos.getWorld());
            if(level==null) throw new IllegalArgumentException("Unknown configured spawn dimension");
            level.setDefaultSpawnPos(BlockPos.containing(pos.getX(),pos.getY(),pos.getZ()),pos.getYaw());
            return null;
        });
    }
    public <T>T onServer(Supplier<T> op) {
        var running=Objects.requireNonNull(server,"No active Trailhome server");
        if(running.isSameThread()) return op.get();
        return running.submit(op).join();
    }
    @Override public CompletableFuture<Optional<Location>> findSafeGroundLocation(Location origin) {
        return server.submit(()->{
            var level=level(origin.getWorld());
            if(level==null) return Optional.empty();
            var base=BlockPos.containing(origin.getX(),origin.getY(),origin.getZ());
            for(int dy=0;dy<=4;dy++) for(int sign:new int[]{1,-1}) {
                var p=base.offset(0,sign*dy,0);
                if(p.getY()<=level.getMinBuildHeight() || p.getY()+1>=level.getMaxBuildHeight()
                   || !level.getWorldBorder().isWithinBounds(p) || !level.hasChunkAt(p)) continue;
                if(level.getBlockState(p.below()).isSolidRender(level,p.below())
                   && level.getBlockState(p).isAir() && level.getBlockState(p.above()).isAir()
                   && level.getFluidState(p).isEmpty() && level.getFluidState(p.above()).isEmpty()
                   && isBlockSafeForStanding(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(level.getBlockState(p.below()).getBlock()).toString()))
                    return Optional.of(Location.at(p.getX()+.5,p.getY(),p.getZ()+.5,origin.getWorld()));
            }
            return Optional.empty();
        });
    }
    @Override public Task.Sync getSyncTask(Runnable runnable, OnlineUser user,long delayTicks) { return tasks.sync(runnable,user,delayTicks); }
    @Override public Task.Async getAsyncTask(Runnable runnable,long delayTicks) { return tasks.async(runnable,delayTicks); }
    @Override public Task.Repeating getRepeatingTask(Runnable runnable,long repeatingTicks) { return tasks.repeating(runnable,repeatingTicks); }
    @Override public void cancelTasks() { tasks.close(); }
}
