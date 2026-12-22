package dev.igs.recovery.fabric;

import java.util.*;

public final class ModelProof {
    private static final UUID A=UUID.randomUUID();
    private static final UUID B=UUID.randomUUID();
    private static void p(String label,boolean match){if(!match)throw new AssertionError(label);System.out.println("PASS M "+label);}
    public static void main(String[] args){
        var q=new ClaimBook<Object,Object>();var old=new Object();var next=new Object();var handler=new Object();var other=new Object();
        p("unjoined or detached fixture has no claim token",q.current(A,old,handler)==null&&!q.respawn(A,old,next,handler,0));
        p("stock-hook staged join remains inert throughout one full tick",q.join(A,old,handler,0)&&q.due(1).isEmpty());
        var pending=q.due(2).getFirst();
        p("staged owner cannot claim before native binding acceptance",q.current(A,old,handler)==null&&q.accept(pending,true,1)==null);
        p("failed exact binding consumes candidate without retry or claim",q.accept(pending,false,2)==null&&q.due(3).isEmpty());
        p("a later valid read-only model token requires its own new admission",q.join(A,old,handler,2)&&q.accept(pending,true,4)==null);
        var acquired=q.accept(q.due(4).getFirst(),true,4);
        p("only exact player identity and handler obtain the accepted token",
            acquired!=null&&q.current(A,old,handler)==acquired&&q.current(A,next,handler)==null&&q.current(A,old,other)==null);
        p("exact owner incarnation reserves at most one active worker",acquired.start()&&!acquired.start());
        p("unexpected respawn handler cannot replace a known owner",!q.respawn(A,old,next,other,4)&&acquired.present());
        p("intended replacement immediately retires in-flight predecessor",q.respawn(A,old,next,handler,4)&&!acquired.present()&&!acquired.start());
        acquired.finish();
        p("late predecessor completion cannot revive a retired token",!acquired.present()&&q.current(A,old,handler)==null);
        p("stock respawn callback cannot grant before deferred canonical adoption",q.due(5).isEmpty()&&q.current(A,next,handler)==null);
        var replacement=q.accept(q.due(6).getFirst(),true,6);
        p("replacement can bind once only to original handler after deferred model acceptance",
            replacement!=null&&q.current(A,next,handler)==replacement&&q.current(A,old,handler)==null&&q.due(7).isEmpty());
        q.disconnect(A,other);
        p("late unrelated handler disconnect does not retire replacement",replacement.present());
        p("separately admitted second owner has an independent bounded token slot",q.join(B,new Object(),other,6));
        q.disconnect(A,handler);
        p("exact disconnect suppresses callback of current incarnation",!replacement.present()&&q.current(A,next,handler)==null);
        q.disconnect(B,other);
        p("disconnect before adoption invalidates pending second owner",q.due(12).isEmpty());
        p("same UUID may enter with real later connection without predecessor authority",q.join(A,old,other,10));
        q.disconnect(A,handler);
        var reused=q.accept(q.due(12).getFirst(),true,12);
        p("old connection's later disconnect cannot evict UUID-reused unconnected replacement",reused!=null&&reused.present());
        q.clear();
        p("stop retires all prior generation claims and worker tokens",!reused.present()&&q.due(30).isEmpty());
        for(int i=0;i<ClaimBook.MAX;i++)if(!q.join(new UUID(28,i),new Object(),other,0))throw new AssertionError("Early full");
        p("bounded admitted plus pending roster cannot grow past 4096",!q.join(new UUID(29,0),old,handler,0));
    }
}
