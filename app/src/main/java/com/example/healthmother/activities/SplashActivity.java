package com.example.healthmother.activities;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;

import androidx.appcompat.app.AppCompatActivity;

import com.example.healthmother.MainActivity;
import com.example.healthmother.R;
import com.example.healthmother.utils.PrefsManager;

/**
 * SplashActivity — routing screen, 1.5s delay then navigates.
 * Theme is handled entirely by MamaSheriaApp.onCreate() before
 * this Activity starts. No theme code here.
 */
public class SplashActivity extends AppCompatActivity {

    private static final int SPLASH_DELAY_MS = 1500;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        new Handler(Looper.getMainLooper()).postDelayed(this::navigate, SPLASH_DELAY_MS);
    }

    private void navigate() {
        PrefsManager prefs = new PrefsManager(this);
        Intent intent;
        if (!prefs.isOnboardingComplete()) {
            intent = new Intent(this, OnboardingActivity.class);
        } else if (prefs.isPinSet()) {
            intent = new Intent(this, LoginActivity.class);
        } else {
            intent = new Intent(this, MainActivity.class);
        }
        startActivity(intent);
        finish();
    }
}