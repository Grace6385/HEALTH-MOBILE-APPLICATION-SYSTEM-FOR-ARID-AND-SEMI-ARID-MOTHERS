package com.example.healthmother.utils;

import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import android.os.Handler;
import android.os.Looper;

public final class AppExecutors {
    private static final Executor IO_EXECUTOR   = Executors.newFixedThreadPool(3);
    private static final Executor MAIN_EXECUTOR = new Handler(Looper.getMainLooper())::post;
    private AppExecutors() {}
    public static Executor io()   { return IO_EXECUTOR; }
    public static Executor main() { return MAIN_EXECUTOR; }
}