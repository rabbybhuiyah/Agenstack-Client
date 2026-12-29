package com.webry.agentstack.Gateway;

import android.content.Context;

import androidx.annotation.NonNull;
import androidx.work.BackoffPolicy;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.ExistingWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.OneTimeWorkRequest;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import java.util.concurrent.TimeUnit;

/** Tries again when there was no internet, and looks in once an hour in case a push message was lost. */
public final class GatewayWorker extends Worker {

    private static final String SOON = "gateway-soon";
    private static final String HOURLY = "gateway-hourly";

    public GatewayWorker(@NonNull Context context, @NonNull WorkerParameters parameters) {
        super(context, parameters);
    }

    @NonNull
    @Override
    public Result doWork() {
        return Gateway.work(getApplicationContext(), true) ? Result.success() : Result.retry();
    }

    /** As soon as there is internet, then less and less often until it works. */
    public static void soon(Context context) {
        WorkManager.getInstance(context).enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE,
                new OneTimeWorkRequest.Builder(GatewayWorker.class).setConstraints(online())
                        .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS).build());
    }

    static void hourly(Context context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(HOURLY, ExistingPeriodicWorkPolicy.KEEP,
                new PeriodicWorkRequest.Builder(GatewayWorker.class, 1, TimeUnit.HOURS).setConstraints(online()).build());
    }

    static void stop(Context context) {
        WorkManager.getInstance(context).cancelUniqueWork(SOON);
        WorkManager.getInstance(context).cancelUniqueWork(HOURLY);
    }

    private static Constraints online() {
        return new Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build();
    }
}
