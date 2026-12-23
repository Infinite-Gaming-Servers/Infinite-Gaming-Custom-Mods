package dev.igs.crates.preview;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.suggestion.*;
import com.mojang.brigadier.tree.LiteralCommandNode;
import java.util.concurrent.CompletableFuture;
import java.io.IOException;
import java.util.function.*;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.neoforged.fml.loading.FMLPaths;
import dev.igs.crates.admission.NeoStartup;
import net.minecraft.server.MinecraftServer;

public final class NeoPreview {
    private record ViewState(MinecraftServer server,UpstreamCatalogue table){}
    private ViewState current;
    private CatalogueReader reader;
    private KeyCommands<CommandSourceStack> keys;
    public void start(MinecraftServer s){
        if (reader != null) reader.close();
        reader = new CatalogueReader();
        if (keys != null) keys.close();
        keys = new KeyCommands<>(this::allowed,
            source -> source.getPlayer().getUUID(), NeoPreview::feedback, s::execute);
        UpstreamCatalogue view=UpstreamCatalogue.empty();
        try {
            view=UpstreamCatalogue.read(FMLPaths.CONFIGDIR.get().resolve("igs-excellentcrates-preview-copy"),s.registryAccess());
        } catch(IOException|RuntimeException refused){/* Whole isolated copy refused; do not read any alternative path. */}
        current=new ViewState(s,view);
    }
    public void stop(MinecraftServer s){if(current!=null&&current.server()==s){reader.close();keys.close();current=null;}}
    private UpstreamCatalogue catalogue(){return current==null?UpstreamCatalogue.empty():current.table();}
    public void registerCurrent(CommandDispatcher<CommandSourceStack> d){
        if (!register(d,this::permit,s -> allowed(s, CratePermission.STATUS),this::catalogue,(source,row)->present(source,row,PreviewMenu.View.REWARDS),
            (source,row)->present(source,row,PreviewMenu.View.MILESTONES))) return;
        var browse = d.getRoot().getChild("igscrates").getChild("browse");
        if ("enabled".equals(System.getenv("IGS_CRATES_PLAY"))) {
            new PlayCommands<CommandSourceStack>(() -> keys, this::catalogue, this::playerAccess,
                this::heldKey, source -> source.getPlayer().getMainHandItem().shrink(1), this::deliver)
                .register(d.getRoot().getChild("igscrates"));
        }
        KeyCommands.register(browse, this::allowed, () -> keys);
        browse.addChild(literal("reload").requires(s -> allowed(s, CratePermission.RELOAD))
            .executes(ctx -> refresh(ctx.getSource(), CratePermission.RELOAD)).build());
        browse.addChild(literal("validate").requires(s -> allowed(s, CratePermission.VALIDATE))
            .executes(ctx -> refresh(ctx.getSource(), CratePermission.VALIDATE)).build());
    }

    private static void feedback(CommandSourceStack source, String message) {
        source.sendSuccess(() -> Component.literal(message), false);
    }

    private int refresh(CommandSourceStack source, CratePermission permission) {
        if (!allowed(source, permission)) return 0;
        var view = current;
        var player = source.getPlayer();
        var connection = player.connection;
        var folder = FMLPaths.CONFIGDIR.get().resolve("igs-excellentcrates-preview-copy");
        boolean queued = reader.submit(folder, view.server()::execute, result -> {
            if (current != view || !sameSession(player, player, connection, allowed(source, permission))) return;
            if (result.isEmpty()) {
                feedback(source, "Could not read the copied crate configuration. Previous catalogue retained.");
                return;
            }
            var input = result.get();
            UpstreamCatalogue next;
            try {
                next = UpstreamCatalogue.parse(input.configuration(), input.keys(), input.crates(), view.server().registryAccess());
            } catch (RuntimeException invalid) {
                feedback(source, "Invalid crate configuration. Previous catalogue retained.");
                return;
            }
            boolean reload = permission == CratePermission.RELOAD;
            if (reload) current = new ViewState(view.server(), next);
            feedback(source, (reload ? "Loaded " : "Validated ") + next.ids().size() + " crate previews.");
        });
        if (!queued) feedback(source, "A catalogue check is already running.");
        return queued ? 1 : 0;
    }
    private boolean permitted(ServerPlayer p){
        return current!=null&&NeoStartup.currentDisplayViewer(current.server(),p);
    }
    private boolean permit(CommandSourceStack s){return current!=null&&s.getServer()==current.server()&&permitted(s.getPlayer());}
    private boolean playerAccess(CommandSourceStack s) {
        return allowed(s, CratePermission.PLAY);
    }

    private String heldKey(CommandSourceStack source) {
        var stack = source.getPlayer().getMainHandItem();
        if (stack.getCount() != 1 || stack.getItem() != net.minecraft.world.item.Items.TRIPWIRE_HOOK) return "";
        return stack.getHoverName().getString();
    }

    public void recover(ServerPlayer player) {
        if (!"enabled".equals(System.getenv("IGS_CRATES_PLAY")) || !permitted(player)) return;
        keys.recover(player.getUUID(),player.getTags(),tag -> {
            if (permitted(player)) player.removeTag(tag);
        });
    }

    private boolean deliver(CommandSourceStack source, String outcome, String receipt) {
        var inventory = source.getPlayer().getInventory();
        var player = source.getPlayer();
        if (player.getTags().size() >= 1024 || player.getTags().contains(receipt)) return false;
        boolean delivered = grant(inventory, outcome, current.server().registryAccess());
        if (delivered && !player.addTag(receipt))
            throw new IllegalStateException("Could not record inventory receipt");
        return delivered;
    }

    static boolean grant(net.minecraft.world.entity.player.Inventory inventory, String outcome, net.minecraft.core.HolderLookup.Provider registry) {
        var stacks = new java.util.ArrayList<net.minecraft.world.item.ItemStack>();
        if (outcome.startsWith("voucher/")) {
            var fields = outcome.split("/");
            if (fields.length != 3 || !fields[1].matches("[a-z][a-z0-9_-]{0,31}")) return false;
            String name = "IGS Key " + fields[1] + " " + java.util.UUID.fromString(fields[2]);
            var hook = new UpstreamCatalogue.Picture("minecraft:tripwire_hook",1).nativeStack(registry);
            hook.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,Component.literal(name));
            stacks.add(hook);
        } else {
            for (String part : outcome.split(",",-1)) {
                var fields = part.split("/",-1);
                if (fields.length != 2 || !fields[0].matches("minecraft:[a-z0-9_]+")) return false;
                int count = Integer.parseInt(fields[1]);
                if (count < 1 || count > 64) return false;
                stacks.add(new UpstreamCatalogue.Picture(fields[0],count).nativeStack(registry));
            }
        }
        if (stacks.isEmpty() || stacks.size() > 36) return false;
        int[] slots = new int[stacks.size()];
        int found = 0;
        for (int i = 0; i < 36 && found < slots.length; i++)
            if (inventory.getItem(i).isEmpty()) slots[found++] = i;
        if (found < stacks.size()) return false;
        for (int i = 0; i < slots.length; i++) inventory.setItem(slots[i],stacks.get(i));
        inventory.setChanged();
        return true;
    }

    private boolean allowed(CommandSourceStack s, CratePermission permission){
        var player = s.getPlayer();
        if (player == null || !permit(s) || s.withSource(player) != s) return false;
        return permission.allows(player.getUUID(), s.hasPermission(2) && player.hasPermissions(2),
            net.neoforged.fml.ModList.get().isLoaded("luckperms"));
    }
    static boolean sameSession(ServerPlayer owner,Player viewer,ServerGamePacketListenerImpl connection,boolean trustedCurrent){
        return trustedCurrent&&owner!=null&&owner==viewer&&connection!=null&&owner.connection==connection
            &&connection.player==owner;
    }
    static boolean retained(UpstreamCatalogue snapshot,UpstreamCatalogue.Crate row){
        return snapshot!=null&&row!=null&&snapshot.crate(row.id()).orElse(null)==row;
    }
    private int present(CommandSourceStack source,UpstreamCatalogue.Crate row,PreviewMenu.View view){
        var p=source.getPlayer();
        if(!permit(source)||p==null||!retained(catalogue(),row)||view==PreviewMenu.View.MILESTONES&&!row.milestones().visible())return 0;
        var connection=p.connection;
        Predicate<Player> guard=viewer->sameSession(p,viewer,connection,permitted(p))&&retained(catalogue(),row);
        return p.openMenu(new SimpleMenuProvider((id,inv,who)->guard.test(who)?
            new PreviewMenu(id,inv,p,guard,row,current.server().registryAccess(),view):null,
            Component.literal(row.name()+" - configured view"))).isPresent()?1:0;
    }
    static LiteralArgumentBuilder<CommandSourceStack> literal(String name){
        return new LiteralArgumentBuilder<CommandSourceStack>(name){
            @Override public LiteralCommandNode<CommandSourceStack> build(){
                var n=super.build();
                // Brigadier raw completion can invoke child.listSuggestions directly without the parse predicate.
                var guarded=new LiteralCommandNode<CommandSourceStack>(n.getLiteral(),n.getCommand(),n.getRequirement(),n.getRedirect(),n.getRedirectModifier(),n.isFork()){
                    @Override public CompletableFuture<Suggestions> listSuggestions(CommandContext<CommandSourceStack> x,SuggestionsBuilder b) {
                        return canUse(x.getSource())?super.listSuggestions(x,b):Suggestions.empty();
                    }
                };
                n.getChildren().forEach(guarded::addChild);return guarded;
            }
        };
    }
    private static boolean published(UpstreamCatalogue c,String id,PreviewMenu.View view){
        return c.crate(id).filter(row->view==PreviewMenu.View.REWARDS||row.milestones().visible()).isPresent();
    }
    private static LiteralArgumentBuilder<CommandSourceStack> category(String name,Predicate<CommandSourceStack> access,
                Supplier<UpstreamCatalogue> current,ToIntBiFunction<CommandSourceStack,UpstreamCatalogue.Crate> show,PreviewMenu.View view){
        return literal(name).requires(access)
            .then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<CommandSourceStack,String>argument("crate",StringArgumentType.word())
                .requires(access).suggests((ctx,builder)->{
                    if(access.test(ctx.getSource())){
                        var snapshot=current.get();
                        for(String id:snapshot.ids())if(id.startsWith(builder.getRemaining())&&published(snapshot,id,view))builder.suggest(id);
                    }
                    return builder.buildFuture();
                }).executes(x->{
                    if(!access.test(x.getSource()))return 0;
                    String id=StringArgumentType.getString(x,"crate");
                    var c=current.get();if(!published(c,id,view))return 0;
                    return show.applyAsInt(x.getSource(),c.crate(id).orElseThrow());
                }));
    }
    static String status(UpstreamCatalogue catalogue){
        long milestones=catalogue.ids().stream().filter(id->published(catalogue,id,PreviewMenu.View.MILESTONES)).count();
        return "Approved crate previews: "+catalogue.ids().size()+". Configured milestone views: "+milestones+(". " + ("enabled".equals(System.getenv("IGS_CRATES_PLAY"))
            ? "Ledger play enabled. Use /igscrates play inbox." : "Openings disabled."));
    }
    static boolean register(CommandDispatcher<CommandSourceStack> dispatcher,Predicate<CommandSourceStack> access,Predicate<CommandSourceStack> currentStaff,
                          Supplier<UpstreamCatalogue> current,ToIntBiFunction<CommandSourceStack,UpstreamCatalogue.Crate> show,
                          ToIntBiFunction<CommandSourceStack,UpstreamCatalogue.Crate> milestones){
        var root=dispatcher.getRoot().getChild("igscrates");
        if(root!=null)return false; // Never extend or replace a root owned by another registration.
        Predicate<CommandSourceStack> scope=access;
        // Native command role snapshot alone is insufficient; demand fresh player permission as well.
        Predicate<CommandSourceStack> staff=source->scope.test(source)&&currentStaff.test(source);
        var b=literal("browse").requires(scope).executes(x->{
            if(!scope.test(x.getSource()))return 0;
            x.getSource().sendSuccess(()->Component.literal("/igscrates browse list, preview <crate>, or milestones <crate>"),false);return 1;
        }).then(literal("list").requires(scope).executes(x->{
            if(!scope.test(x.getSource()))return 0;
            var keys=current.get().ids();
            x.getSource().sendSuccess(()->Component.literal(keys.isEmpty()?"No approved crate previews.":String.join(", ",keys)),false);
            return 1;
        })).then(category("preview",scope,current,show,PreviewMenu.View.REWARDS))
         .then(category("milestones",scope,current,milestones,PreviewMenu.View.MILESTONES))
         .then(literal("status").requires(staff).executes(x->{
            if(!staff.test(x.getSource()))return 0;
            String text=status(current.get());
            x.getSource().sendSuccess(()->Component.literal(text),false);return 1;
        }));
        dispatcher.register(literal("igscrates").requires(scope).then(b));
        return true;
    }
}
