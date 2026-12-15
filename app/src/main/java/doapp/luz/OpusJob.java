package doapp.luz;

import android.app.job.*;
import android.content.*;
import android.os.*;
import java.io.File;
import java.util.concurrent.TimeUnit;
import java.util.HashMap;

public final class OpusJob extends JobService {
    private static final int DOWNLOAD=3030, CLEAN=3031;
    private static Recent store;
    private static SavedStore library;
    private final HashMap<Integer,Thread> workers=new HashMap<>();

    static synchronized SavedStore saved(Context context) {
        if(library==null)library=new SavedStore(context.getDir("lecturas",Context.MODE_PRIVATE));
        return library;
    }
    static synchronized Recent collection(Context context) {
        if(store==null)store=new Recent(new File(context.getFilesDir(),"opus-recent"),saved(context));
        return store;
    }
    static void maintain(Context context){
        saved(context).maintain(System.currentTimeMillis());
        collection(context).cleanDuplicates();
    }
    static void schedule(Context context){
        JobScheduler jobs=(JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if(jobs==null)return;
        boolean download=false,clean=false;
        for(JobInfo job:jobs.getAllPendingJobs()){
            if(job.getId()==DOWNLOAD)download=true;
            if(job.getId()==CLEAN)clean=true;
        }
        ComponentName service=new ComponentName(context,OpusJob.class);
        long day=TimeUnit.DAYS.toMillis(1);
        if(!download)jobs.schedule(new JobInfo.Builder(DOWNLOAD,service)
                .setPeriodic(day).setPersisted(true)
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED).build());
        if(!clean)jobs.schedule(new JobInfo.Builder(CLEAN,service)
                .setPeriodic(day).setPersisted(true).build());
    }
    @Override public boolean onStartJob(JobParameters params){
        Handler main=new Handler(Looper.getMainLooper());
        int id=params.getJobId();
        Thread worker=new Thread(()->{
            Thread task=Thread.currentThread();
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND);
            try {
                if(id==CLEAN)maintain(this);
                else collection(this).download(url->new OpusPage(this).read(url));
            } finally {
                main.post(()->{
                    if(workers.get(id)==task){
                        workers.remove(id);
                        jobFinished(params,false);
                    }
                });
            }
        },"Luz-"+id);
        workers.put(id,worker);
        worker.start();
        return true;
    }
    @Override public boolean onStopJob(JobParameters params){
        Thread worker=workers.remove(params.getJobId());
        if(worker!=null)worker.interrupt();
        return true;
    }
}
