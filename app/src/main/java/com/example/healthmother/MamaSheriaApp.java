package com.example.healthmother;

import android.app.Application;

import androidx.appcompat.app.AppCompatDelegate;

/**
 * MamaSheriaApp — Application class.
 *
 * Forces the app to light mode permanently.
 *
 * android:forceDarkAllowed="false" in themes.xml and AndroidManifest.xml
 * blocks the OS-level Force Dark inversion.
 * MODE_NIGHT_NO here blocks AppCompat from applying night resources.
 * Both are needed because they operate at different layers.
 */
public class MamaSheriaApp extends Application {

    @Override
    public void onCreate() {
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        super.onCreate();
    }
}
