// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork.legacy119;
import java.util.HashMap;
import java.util.Map;

/** A bounded, per-object witness. Never serialized, never inferred from a load event. */
public final class SiteEvidence {
    public enum Species { OAK,BIRCH }
    public static final class Ticket {
        final SiteEvidence owner; final long pos; final Species species;
        private int stage; // 0 reserved, 1 entered native write, 2 returned, 3 tree+decoration confirmed
        Ticket(SiteEvidence owner,long pos,Species s){this.owner=owner;this.pos=pos;species=s;}
    }
    private static final int LIMIT=2048;
    private Map<Long,Ticket> sites;
    private boolean closed;
    private SiteEvidence transferred;
    public synchronized Ticket reserve(long pos,Species species){
        if(closed||species==null)return null;
        if(sites==null)sites=new HashMap<>();
        if(sites.containsKey(pos)){sites.remove(pos);return null;}
        if(sites.size()>=LIMIT){close();return null;}
        var t=new Ticket(this,pos,species);sites.put(pos,t);return t;
    }
    private boolean owns(Ticket t){return !closed&&t!=null&&t.owner==this&&sites!=null&&sites.get(t.pos)==t;}
    public synchronized void before(long pos,Ticket expected){
        if(transferred!=null)transferred.invalidate(pos);
        if(sites==null)return;
        if(owns(expected)&&expected.pos==pos&&expected.stage==0){expected.stage=1;return;}
        sites.remove(pos);
    }
    public synchronized void returned(Ticket t,boolean exactOldAirAndNativeState){
        if(!owns(t))return;
        if(t.stage==1&&exactOldAirAndNativeState)t.stage=2;else sites.remove(t.pos);
    }
    public synchronized void finish(Ticket t,boolean featureAndDecorationAccepted){
        if(!owns(t))return;
        if(t.stage==2&&featureAndDecorationAccepted)t.stage=3;else sites.remove(t.pos);
    }
    public synchronized void invalidate(long pos){if(sites!=null)sites.remove(pos);if(transferred!=null)transferred.invalidate(pos);}
    public synchronized void close(){closed=true;sites=null;}
    /** Moves confirmed sites exactly once to a new full chunk. A disk-created object starts empty. */
    public synchronized SiteEvidence promote(){
        var dest=new SiteEvidence();
        if(!closed&&sites!=null)for(var t:sites.values())if(t.stage==3){
            var n=dest.reserve(t.pos,t.species);if(n!=null)n.stage=3;
        }
        if(!closed)transferred=dest;
        close();return dest;
    }
    public synchronized Species inspect(long pos){
        var t=closed||sites==null?null:sites.get(pos);return t==null||t.stage!=3?null:t.species;
    }
}
