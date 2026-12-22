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
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.*;
import dev.igs.crates.admission.FabricStart;
import net.minecraft.server.MinecraftServer;

public final class FabricPreview {
    private record ViewState(MinecraftServer server,UpstreamCatalogue table,EditorQueue reviews){}
    private ViewState current;
    public void start(MinecraftServer s){
        UpstreamCatalogue view=UpstreamCatalogue.empty();
        try {
            view=UpstreamCatalogue.read(FabricLoader.getInstance().getConfigDir().resolve("igs-excellentcrates-preview-copy"),s.method_30611());
        } catch(IOException|RuntimeException refused){/* Whole isolated copy refused; do not read any alternative path. */}
        if(current!=null)current.reviews().close();
        current=new ViewState(s,view,new EditorQueue(FabricLoader.getInstance().getConfigDir(),s::execute));
    }
    public void stop(MinecraftServer s){
        if(current!=null&&current.server()==s){var previous=current;current=null;previous.reviews().close();}
    }
    private UpstreamCatalogue catalogue(){return current==null?UpstreamCatalogue.empty():current.table();}
    public void registerCurrent(CommandDispatcher<class_2168> d){
        register(d,this::permit,this::currentStaff,this::catalogue,(source,row)->present(source,row,PreviewMenu.View.REWARDS),
            (source,row)->present(source,row,PreviewMenu.View.MILESTONES),this::review);
    }
    private boolean permitted(class_3222 p){
        return current!=null&&FabricStart.currentDisplayViewer(current.server(),p);
    }
    private boolean permit(class_2168 s){return current!=null&&s.method_9211()==current.server()&&permitted(s.method_44023());}
    private boolean currentStaff(class_2168 s){
        var p=s.method_44023();return p!=null&&permit(s)&&p.method_5687(2);
    }
    // Exact 1.21.1 with-output semantics return the original object if and only if the endpoint was already this player.
    static boolean directReviewSource(class_2168 s) {
        if(s==null||s.getClass()!=class_2168.class)return false;
        var p=s.method_44023();
        return p!=null&&s.method_36321(p)==s;
    }
    private int review(class_2168 source,String id){
        var view=current;
        if(view==null||!source.method_9259(2)||!currentStaff(source)||!directReviewSource(source))return 0;
        var p=source.method_44023();var connection=p.field_13987;
        BooleanSupplier stillOwned=()->current==view&&currentStaff(source)&&source.method_9259(2)
            &&directReviewSource(source)&&sameSession(p,p,connection,true);
        var code=view.reviews().submit(id,stillOwned,result->{
            var check=result.map(r->r.verify(view.server().method_30611())).orElse(EditorReview.Verdict.REFUSED);
            if(stillOwned.getAsBoolean())source.method_9226(()->class_2561.method_43470(
                check.message+" Nothing was changed. Openings are disabled."),false);
        });
        if(code==EditorQueue.Submitted.BUSY&&stillOwned.getAsBoolean())
            source.method_9226(()->class_2561.method_43470("A copied-crate review is already in progress."),false);
        return code==EditorQueue.Submitted.QUEUED?1:0;
    }
    static boolean sameSession(class_3222 owner,class_1657 viewer,class_3244 connection,boolean trustedCurrent){
        return trustedCurrent&&owner!=null&&owner==viewer&&connection!=null&&owner.field_13987==connection
            &&connection.field_14140==owner;
    }
    static boolean retained(UpstreamCatalogue snapshot,UpstreamCatalogue.Crate row){
        return snapshot!=null&&row!=null&&snapshot.crate(row.id()).orElse(null)==row;
    }
    private int present(class_2168 source,UpstreamCatalogue.Crate row,PreviewMenu.View view){
        var p=source.method_44023();
        if(!permit(source)||p==null||!retained(catalogue(),row)||view==PreviewMenu.View.MILESTONES&&!row.milestones().visible())return 0;
        var connection=p.field_13987;
        Predicate<class_1657> guard=viewer->sameSession(p,viewer,connection,permitted(p))&&retained(catalogue(),row);
        return p.method_17355(new class_747((id,inv,who)->guard.test(who)?
            new PreviewMenu(id,inv,p,guard,row,current.server().method_30611(),view):null,
            class_2561.method_43470(row.name()+" - configured view"))).isPresent()?1:0;
    }
    static LiteralArgumentBuilder<class_2168> literal(String name){
        return new LiteralArgumentBuilder<class_2168>(name){
            @Override public LiteralCommandNode<class_2168> build(){
                var n=super.build();
                // Brigadier raw completion can invoke child.listSuggestions directly without the parse predicate.
                var guarded=new LiteralCommandNode<class_2168>(n.getLiteral(),n.getCommand(),n.getRequirement(),n.getRedirect(),n.getRedirectModifier(),n.isFork()){
                    @Override public CompletableFuture<Suggestions> listSuggestions(CommandContext<class_2168> x,SuggestionsBuilder b) {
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
    private static LiteralArgumentBuilder<class_2168> category(String name,Predicate<class_2168> access,
                Supplier<UpstreamCatalogue> current,ToIntBiFunction<class_2168,UpstreamCatalogue.Crate> show,PreviewMenu.View view){
        return literal(name).requires(access)
            .then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<class_2168,String>argument("crate",StringArgumentType.word())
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
        return "Approved crate previews: "+catalogue.ids().size()+". Configured milestone views: "+milestones+". Openings disabled.";
    }
    static boolean register(CommandDispatcher<class_2168> dispatcher,Predicate<class_2168> access,Predicate<class_2168> currentStaff,
                          Supplier<UpstreamCatalogue> current,ToIntBiFunction<class_2168,UpstreamCatalogue.Crate> show,
                          ToIntBiFunction<class_2168,UpstreamCatalogue.Crate> milestones){
        return register(dispatcher,access,currentStaff,current,show,milestones,null);
    }
    static boolean register(CommandDispatcher<class_2168> dispatcher,Predicate<class_2168> access,Predicate<class_2168> currentStaff,
                          Supplier<UpstreamCatalogue> current,ToIntBiFunction<class_2168,UpstreamCatalogue.Crate> show,
                          ToIntBiFunction<class_2168,UpstreamCatalogue.Crate> milestones,ToIntBiFunction<class_2168,String> review){
        var root=dispatcher.getRoot().getChild("igscrates");
        if(root!=null)return false; // Never extend or replace a root owned by another registration.
        Predicate<class_2168> scope=access;
        // Native command role snapshot alone is insufficient; demand fresh player permission as well.
        Predicate<class_2168> staff=source->scope.test(source)&&source.method_9259(2)&&currentStaff.test(source);
        var b=literal("browse").requires(scope).executes(x->{
            if(!scope.test(x.getSource()))return 0;
            x.getSource().method_9226(()->class_2561.method_43470("/igscrates browse list, preview <crate>, or milestones <crate>"),false);return 1;
        }).then(literal("list").requires(scope).executes(x->{
            if(!scope.test(x.getSource()))return 0;
            var keys=current.get().ids();
            x.getSource().method_9226(()->class_2561.method_43470(keys.isEmpty()?"No approved crate previews.":String.join(", ",keys)),false);
            return 1;
        })).then(category("preview",scope,current,show,PreviewMenu.View.REWARDS))
         .then(category("milestones",scope,current,milestones,PreviewMenu.View.MILESTONES))
         .then(literal("status").requires(staff).executes(x->{
            if(!staff.test(x.getSource()))return 0;
            String text=status(current.get());
            x.getSource().method_9226(()->class_2561.method_43470(text),false);return 1;
        }));
        if(review!=null){
            Predicate<class_2168> operator=s->staff.test(s)&&directReviewSource(s);
            b.then(literal("validate").requires(operator)
                .then(com.mojang.brigadier.builder.RequiredArgumentBuilder.<class_2168,String>argument("crate",StringArgumentType.word())
                    .requires(operator).executes(x->{
                        if(!operator.test(x.getSource()))return 0;
                        String id=StringArgumentType.getString(x,"crate");
                        return EditorReview.validId(id)?review.applyAsInt(x.getSource(),id):0;
                    })));
        }
        dispatcher.register(literal("igscrates").requires(scope).then(b));
        return true;
    }
}
