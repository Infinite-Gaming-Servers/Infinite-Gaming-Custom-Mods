// SPDX-License-Identifier: Apache-2.0
package net.william278.huskhomes.neoforge;
import net.william278.huskhomes.user.OnlineUser;
import net.william278.huskhomes.util.Task;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

final class NeoTasks {
    private static final int MAX_QUEUED=1024;
    private final TrailhomeNeo host;
    private final ScheduledThreadPoolExecutor worker=new ScheduledThreadPoolExecutor(1, r->{
        var t=new Thread(r,"trailhome-db"); t.setDaemon(true);return t;
    });
    private final java.util.PriorityQueue<Tick> ticks=new java.util.PriorityQueue<>();
    private long clock, order;
    private boolean closed;
    private record Tick(long tick,long order,Runnable runnable) implements Comparable<Tick> {
        public int compareTo(Tick b) {int c=Long.compare(tick,b.tick); return c==0 ? Long.compare(order,b.order) : c;}
    }
    NeoTasks(TrailhomeNeo host) {
        this.host=host; worker.setRemoveOnCancelPolicy(true);
        worker.setExecuteExistingDelayedTasksAfterShutdownPolicy(false);
    }
    private synchronized void schedule(Runnable r,long delay) {
        if(closed) return;
        if(ticks.size()>=MAX_QUEUED) throw new RejectedExecutionException("Trailhome tick queue full");
        ticks.add(new Tick(clock+Math.max(1,delay),order++,r));
    }
    void tick() {
        var run=new java.util.ArrayList<Runnable>();
        synchronized(this) {
            clock++;
            while(!ticks.isEmpty() && ticks.peek().tick<=clock) run.add(ticks.remove().runnable);
        }
        for(var r:run) guarded(r);
    }
    private void guarded(Runnable r) {
        try {r.run();} catch(RuntimeException e) {host.log(java.util.logging.Level.SEVERE,"Trailhome scheduled action failed",e);}
    }
    Task.Sync sync(Runnable r,OnlineUser owner,long delay) {
        return new Task.Sync(host,r,delay) {
            private final AtomicBoolean stopped=new AtomicBoolean();
            @Override public void cancel(){stopped.set(true);}
            @Override public void run(){schedule(()->{
                if(!stopped.get() && (owner==null || host.getOnlineUserMap().get(owner.getUuid())==owner)) r.run();
            },delay);}
        };
    }
    Task.Async async(Runnable r,long delay) {
        return new Task.Async(host,r,delay) {
            private final AtomicBoolean stopped=new AtomicBoolean();
            private volatile Future<?> handle;
            @Override public void cancel(){stopped.set(true); if(handle!=null)handle.cancel(false);}
            @Override public void run(){synchronized(NeoTasks.this){
                if(closed) throw new RejectedExecutionException("Trailhome is stopping");
                if(worker.getQueue().size()>=MAX_QUEUED) throw new RejectedExecutionException("Trailhome DB queue full");
                handle=worker.schedule(()->{if(!stopped.get())guarded(r);},Math.max(0,delay)*50L,TimeUnit.MILLISECONDS);
            }}
        };
    }
    Task.Repeating repeating(Runnable r,long delay) {
        return new Task.Repeating(host,r,delay) {
            private final AtomicBoolean stopped=new AtomicBoolean();
            @Override public void cancel(){stopped.set(true);}
            @Override public void run(){schedule(()->{
                if(!stopped.get()) {
                    r.run();
                    run();
                }
            },delay);}
        };
    }
    synchronized void close(){closed=true;ticks.clear();worker.shutdownNow();}
}
