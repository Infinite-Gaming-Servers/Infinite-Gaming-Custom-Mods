package dev.igs.crates.preview;

import java.nio.file.Path;
import java.util.Optional;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** Exactly one pending review, including a result awaiting a guarded server-thread handoff. */
final class EditorQueue implements AutoCloseable {
    enum Submitted{DENIED,BUSY,QUEUED}
    private final Executor handoff;
    private final ExecutorService worker;
    private final Path configRoot;
    private final AtomicBoolean pending=new AtomicBoolean(),closed=new AtomicBoolean();
    EditorQueue(Path configRoot,Executor handoff){
        this.configRoot=configRoot;this.handoff=handoff;
        worker=new ThreadPoolExecutor(1,1,5,TimeUnit.SECONDS,new SynchronousQueue<>(),r->{
            var t=new Thread(r,"igs-crates-readonly-review");t.setDaemon(true);return t;
        });
        ((ThreadPoolExecutor)worker).allowCoreThreadTimeOut(true);
    }
    Submitted submit(String crate,BooleanSupplier authorized,Consumer<Optional<EditorReview.Prepared>> result){
        if(closed.get()||!authorized.getAsBoolean()||!EditorReview.validId(crate))return Submitted.DENIED;
        if(!pending.compareAndSet(false,true))return Submitted.BUSY;
        try{
            worker.execute(()->{
                boolean dispatched=false;
                try{
                    var prepared=EditorReview.prepare(configRoot,crate);
                    handoff.execute(()->{
                        try{if(!closed.get()&&authorized.getAsBoolean())result.accept(prepared);}
                        finally{pending.set(false);}
                    });
                    dispatched=true;
                }finally{if(!dispatched)pending.set(false);}
            });
            return Submitted.QUEUED;
        }catch(RejectedExecutionException unavailable){
            pending.set(false);return closed.get()?Submitted.DENIED:Submitted.BUSY;
        }
    }
    @Override public void close(){closed.set(true);worker.shutdownNow();}
}
