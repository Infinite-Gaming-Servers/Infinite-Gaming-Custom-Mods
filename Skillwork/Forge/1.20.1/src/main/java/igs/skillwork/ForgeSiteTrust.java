// SPDX-License-Identifier: GPL-3.0-only
package igs.skillwork;

import java.util.HashSet;

/** A witness belongs to a single full chunk object, not a reusable coordinate or save-file flag. */
public final class ForgeSiteTrust {
    private static final int CAP=4096;
    private boolean fresh,closed;
    private HashSet<Long> changed;
    public synchronized void loaded(boolean newChunk, boolean stockNoise) {
        if(!closed && newChunk && stockNoise)fresh=true; else close();
    }
    public synchronized void close() {closed=true; fresh=false; changed=null;}
    public synchronized boolean clean(long pos) {return fresh&&!closed&&(changed==null||!changed.contains(pos));}
    public synchronized void replacing(long pos) {
        if(closed)return;
        if(changed==null)changed=new HashSet<>();
        if(changed.contains(pos))return;
        if(changed.size()>=CAP){close();return;}
        changed.add(pos);
    }
}
