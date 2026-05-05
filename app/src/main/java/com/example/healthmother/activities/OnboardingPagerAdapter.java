package com.example.healthmother.activities;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentActivity;
import androidx.viewpager2.adapter.FragmentStateAdapter;

import com.example.healthmother.fragments.onboarding.PersonalDetailsFragment;
import com.example.healthmother.fragments.onboarding.PregnancyDetailsFragment;
import com.example.healthmother.fragments.onboarding.SetPinFragment;
import com.example.healthmother.fragments.onboarding.WelcomeFragment;

/**
 * OnboardingPagerAdapter — 4 pages (added SetPinFragment as step 3).
 *
 * Index 0 → WelcomeFragment
 * Index 1 → PersonalDetailsFragment
 * Index 2 → PregnancyDetailsFragment
 * Index 3 → SetPinFragment
 */
public class OnboardingPagerAdapter extends FragmentStateAdapter {

    public OnboardingPagerAdapter(@NonNull FragmentActivity activity) {
        super(activity);
    }

    @NonNull
    @Override
    public Fragment createFragment(int position) {
        switch (position) {
            case 0:  return new WelcomeFragment();
            case 1:  return new PersonalDetailsFragment();
            case 2:  return new PregnancyDetailsFragment();
            case 3:  return new SetPinFragment();
            default: return new WelcomeFragment();
        }
    }

    @Override
    public int getItemCount() {
        return 4;
    }
}