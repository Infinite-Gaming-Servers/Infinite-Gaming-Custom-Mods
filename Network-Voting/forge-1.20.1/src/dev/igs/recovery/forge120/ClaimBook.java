package dev.igs.recovery.forge120;

import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;

/** All roster mutations on the game thread. Worker sees only token-local atomics, not live game state. */
final class ClaimBook<P,H> {
    static final int MAX = 4096;

    static final class Token<P,H> {
        final UUID owner;
        final P player;
        final H handler;
        private final AtomicBoolean active = new AtomicBoolean(true);
        private final AtomicBoolean running = new AtomicBoolean();
        Token(UUID owner,P player,H handler) { this.owner=owner;this.player=player;this.handler=handler; }
        boolean present(){return active.get();}
        boolean start(){return present()&&running.compareAndSet(false,true);}
        void finish(){running.set(false);}
        void retire(){active.set(false);}
    }
    record Pending<P,H>(UUID owner,P player,H handler,long at) {}
    private final Map<UUID,Token<P,H>> active=new HashMap<>();
    private final Map<UUID,Pending<P,H>> pending=new HashMap<>();

    boolean join(UUID owner,P player,H handler,long tick) {
        if(owner==null||player==null||handler==null)return false;
        if(!active.containsKey(owner)&&!pending.containsKey(owner)&&active.size()+pending.size()>=MAX)return false;
        retire(owner);
        pending.put(owner,new Pending<>(owner,player,handler,tick+2));
        return true;
    }
    boolean respawn(UUID owner,P previous,P replacement,H handler,long tick) {
        var old=current(owner,previous,handler);
        if(old==null||replacement==null||previous==replacement)return false;
        retire(owner);
        pending.put(owner,new Pending<>(owner,replacement,handler,tick+2));
        return true;
    }
    List<Pending<P,H>> due(long tick){
        var ready=new ArrayList<Pending<P,H>>();
        for(var p:pending.values())if(p.at()<=tick)ready.add(p);
        return ready;
    }
    Token<P,H> accept(Pending<P,H> candidate,boolean exact,long tick){
        if(candidate==null||candidate.at()>tick||pending.get(candidate.owner())!=candidate)return null;
        pending.remove(candidate.owner());
        if(!exact)return null;
        var token=new Token<>(candidate.owner(),candidate.player(),candidate.handler());
        active.put(token.owner,token);
        return token;
    }
    Token<P,H> current(UUID owner,P player,H handler){
        var x=active.get(owner);
        return x!=null && x.present() && x.player==player && x.handler==handler ? x : null;
    }
    void disconnect(UUID owner,H handler){
        var t=active.get(owner);var p=pending.get(owner);
        if((t!=null&&t.handler==handler)||(p!=null&&p.handler()==handler))retire(owner);
    }
    void clear(){
        for(var token:active.values())token.retire();
        active.clear();pending.clear();
    }
    private void retire(UUID owner){
        var token=active.remove(owner);
        if(token!=null)token.retire();
        pending.remove(owner);
    }
}
