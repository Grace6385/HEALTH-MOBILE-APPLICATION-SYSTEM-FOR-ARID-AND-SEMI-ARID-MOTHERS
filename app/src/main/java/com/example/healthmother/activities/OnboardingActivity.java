package com.example.healthmother.activities;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.lifecycle.ViewModelProvider;
import androidx.viewpager2.widget.ViewPager2;

import com.example.healthmother.R;
import com.example.healthmother.viewmodel.OnboardingViewModel;

/**
 * OnboardingActivity
 * ─────────────────────────────────────────────────────────────
 * Hosts the 4-step onboarding flow inside a ViewPager2.
 *
 * Step 0 — WelcomeFragment        (feature overview)
 * Step 1 — PersonalDetailsFragment (name, phone, region, language)
 * Step 2 — PregnancyDetailsFragment (LMP picker + live preview)
 * Step 3 — SetPinFragment          (create 4-digit PIN)
 *
 * After PIN is saved, finishOnboarding() routes to LoginActivity
 * so the user verifies their new PIN before entering the app.
 */
public class OnboardingActivity extends AppCompatActivity {

    private ViewPager2 viewPager;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_onboarding);

        new ViewModelProvider(this).get(OnboardingViewModel.class);
        viewPager = findViewById(R.id.onboarding_pager);
        viewPager.setUserInputEnabled(false); // button-driven only
        viewPager.setAdapter(new OnboardingPagerAdapter(this));
    }

    /** WelcomeFragment "Get Started" → Step 1 */
    public void goToStep1() {
        viewPager.setCurrentItem(1, true);
    }

    /** PersonalDetailsFragment "Continue" → Step 2 */
    public void goToStep2() {
        viewPager.setCurrentItem(2, true);
    }

    /** PregnancyDetailsFragment "Complete Registration" → Step 3 (PIN setup) */
    public void goToStep3() {
        viewPager.setCurrentItem(3, true);
    }

    /**
     * Called by SetPinFragment after PIN is saved.
     * Routes to LoginActivity so the user must verify their new PIN
     * before accessing the app for the first time.
     */
    public void finishOnboarding() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}