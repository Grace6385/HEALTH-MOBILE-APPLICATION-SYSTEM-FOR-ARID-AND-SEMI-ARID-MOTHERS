package com.example.healthmother.fragments.onboarding;

import android.content.Intent;
import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.example.healthmother.R;
import com.example.healthmother.activities.LoginActivity;
import com.example.healthmother.activities.OnboardingActivity;

public class WelcomeFragment extends Fragment {

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_welcome, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Populate feature rows
        String[][] features = {
                {"1", "Register",         "Validated registration with LMP auto-calculation"},
                {"2", "Healthcare guide", "AI-powered personalised health guidance"},
                {"3", "Nutrition plan",   "ASAL foods matched to your diagnosis"},
                {"4", "Generate report",  "Full health summary for you and your CHW"},
                {"5", "Works offline",    "No internet needed — works anywhere in ASAL"},
        };
        int[] rowIds = {
                R.id.feat_register, R.id.feat_healthcare, R.id.feat_nutrition,
                R.id.feat_report,   R.id.feat_offline
        };
        for (int i = 0; i < rowIds.length; i++) {
            View row = view.findViewById(rowIds[i]);
            if (row == null) continue;
            ((TextView) row.findViewById(R.id.tv_feature_number)).setText(features[i][0]);
            ((TextView) row.findViewById(R.id.tv_feature_title)).setText(features[i][1]);
            ((TextView) row.findViewById(R.id.tv_feature_desc)).setText(features[i][2]);
        }

        // Get Started → onboarding Step 1
        view.findViewById(R.id.btn_get_started).setOnClickListener(v -> {
            if (getActivity() instanceof OnboardingActivity) {
                ((OnboardingActivity) getActivity()).goToStep1();
            }
        });

        // Sign in to your account → LoginActivity
        view.findViewById(R.id.btn_go_login).setOnClickListener(v -> {
            startActivity(new Intent(requireContext(), LoginActivity.class));
            requireActivity().finish();
        });
    }
}