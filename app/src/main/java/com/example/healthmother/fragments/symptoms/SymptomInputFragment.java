package com.example.healthmother.fragments.symptoms;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.healthmother.R;
import com.example.healthmother.viewmodel.SymptomViewModel;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.android.material.textfield.TextInputLayout;

import java.util.List;

/**
 * SymptomInputFragment
 * ─────────────────────────────────────────────────────────────────────
 * "Refine symptoms" update
 * ─────────────────────────────────────────────────────────────────────
 * Two changes from the original:
 *
 * 1. STATE RESTORATION — onViewCreated() now reads symptomText and
 *    selectedTags from the Activity-scoped ViewModel and restores them
 *    into the EditText and chip group. This means when the user comes
 *    back from the result screen via "Refine symptoms", they see their
 *    previous input exactly as they left it, ready to edit.
 *
 * 2. NAVIGATION GUARD — the result observer now checks that the result
 *    is non-null AND that we are currently on the symptomInputFragment
 *    destination before navigating. This prevents the fragment from
 *    auto-navigating back to the result screen the moment the user
 *    returns here (since SymptomViewModel.clearResult() sets the result
 *    to null before navigating back, this guard is a safety net).
 */
public class SymptomInputFragment extends Fragment {

    private SymptomViewModel  viewModel;
    private TextInputEditText editSymptoms;
    private ChipGroup         chipGroup;
    private MaterialButton    btnAnalyse;
    private TextView          tvError;

    // Must match the order in fragment_symptom_input.xml chip group
    private static final String[] TAGS = {
            "Fatigue", "Headache", "Nausea", "Leg swelling",
            "Dizziness", "Fever", "Chest pain", "Bleeding",
            "Back pain", "Blurred vision", "Breathlessness", "Abdominal pain"
    };

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_symptom_input, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);

        // Scoped to Activity — shared with NutritionFragment + ReportFragment
        viewModel    = new ViewModelProvider(requireActivity()).get(SymptomViewModel.class);
        editSymptoms  = view.findViewById(R.id.edit_symptoms);
        // Wire clear icon — clears text + deselects all chips + resets ViewModel
        // TextInputLayout's built-in clear_text icon handles EditText.setText("")
        // automatically; we add a listener to also clear chips and ViewModel tags.
        TextInputLayout til = view.findViewById(R.id.layout_symptoms);
        if (til != null) {
            til.setEndIconOnClickListener(v2 -> {
                editSymptoms.setText("");
                viewModel.setSymptomText("");
                viewModel.clearTags();
                for (int i = 0; i < chipGroup.getChildCount(); i++) {
                    View child = chipGroup.getChildAt(i);
                    if (child instanceof com.google.android.material.chip.Chip)
                        ((com.google.android.material.chip.Chip) child).setChecked(false);
                }
            });
        }
        chipGroup    = view.findViewById(R.id.chip_group);
        btnAnalyse   = view.findViewById(R.id.btn_analyse);
        tvError      = view.findViewById(R.id.tv_input_error);

        // Build chips first so we can mark the saved ones as checked
        buildChips();

        // ── Restore saved state from ViewModel ────────────────────────────
        // This runs every time the view is (re)created — including when the
        // user navigates back here from the result screen.
        restoreState();

        observeViewModel();

        // TextWatcher updates ViewModel as the user types
        editSymptoms.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {
                viewModel.setSymptomText(s.toString());
                tvError.setVisibility(View.GONE);
            }
        });

        btnAnalyse.setOnClickListener(v -> viewModel.analyse());
    }

    // ═══════════════════════════════════════════════════════════════════════
    // STATE RESTORATION
    // ═══════════════════════════════════════════════════════════════════════

    /**
     * Restores symptom text and selected chips from the ViewModel.
     *
     * Called after buildChips() so the chip views already exist in the
     * ChipGroup and can have their checked state set programmatically.
     *
     * The TextWatcher is NOT yet attached when this runs, so setting
     * editSymptoms.setText() here does NOT call viewModel.setSymptomText()
     * again — avoiding a redundant ViewModel write.
     */
    private void restoreState() {
        // Restore free-text field
        String savedText = viewModel.getSymptomText().getValue();
        if (savedText != null && !savedText.isEmpty()) {
            // Suppress the TextWatcher by removing it temporarily is complex —
            // instead we simply set the text. The TextWatcher will fire and
            // call setSymptomText() with the same value — harmless no-op.
            editSymptoms.setText(savedText);
            // Place cursor at the end so the user can continue typing
            editSymptoms.setSelection(savedText.length());
        }

        // Restore chip checked state
        List<String> savedTags = viewModel.getSelectedTags().getValue();
        if (savedTags == null || savedTags.isEmpty()) return;

        for (int i = 0; i < chipGroup.getChildCount(); i++) {
            View child = chipGroup.getChildAt(i);
            if (child instanceof Chip) {
                Chip chip = (Chip) child;
                String tag = chip.getText().toString();
                boolean shouldBeChecked = savedTags.contains(tag);
                // Only update if state differs to avoid triggering the
                // OnCheckedChangeListener unnecessarily
                if (chip.isChecked() != shouldBeChecked) {
                    chip.setChecked(shouldBeChecked);
                }
            }
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // CHIP BUILDING
    // ═══════════════════════════════════════════════════════════════════════

    private void buildChips() {
        chipGroup.removeAllViews();
        for (String tag : TAGS) {
            Chip chip = new Chip(requireContext());
            chip.setText(tag);
            chip.setCheckable(true);
            chip.setChipStrokeColorResource(R.color.green_primary);
            chip.setChipStrokeWidth(1.5f);
            chip.setChipBackgroundColorResource(R.color.white);
            chip.setTextColor(getResources().getColor(R.color.text_secondary, null));
            chip.setOnCheckedChangeListener((btn, checked) -> {
                chip.setChipBackgroundColorResource(
                        checked ? R.color.green_light : R.color.white);
                chip.setTextColor(getResources().getColor(
                        checked ? R.color.green_primary : R.color.text_secondary, null));
                viewModel.toggleTag(tag);
            });
            chipGroup.addView(chip);
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // OBSERVERS
    // ═══════════════════════════════════════════════════════════════════════

    private void observeViewModel() {
        viewModel.getIsAnalysing().observe(getViewLifecycleOwner(), analysing -> {
            btnAnalyse.setEnabled(!analysing);
            btnAnalyse.setText(analysing ? "Analysing symptoms..." : "Analyse My Symptoms");
        });

        viewModel.getErrorMsg().observe(getViewLifecycleOwner(), err -> {
            if (err != null && !err.isEmpty()) {
                tvError.setText(err);
                tvError.setVisibility(View.VISIBLE);
            } else {
                tvError.setVisibility(View.GONE);
            }
        });

        viewModel.getResult().observe(getViewLifecycleOwner(), result -> {
            // Only navigate to the result screen if:
            // (a) there is an actual result, AND
            // (b) we are currently the active destination
            //     (guards against navigating when returning from result screen
            //      before clearResult() posts its null update)
            if (result == null) return;

            androidx.navigation.NavController nav =
                    Navigation.findNavController(requireView());

            // Extra safety: only fire the navigate() call if we are actually
            // on symptomInputFragment right now. If we're already on the
            // result screen this observer is still alive (Activity scope)
            // but we must not double-navigate.
            if (nav.getCurrentDestination() != null
                    && nav.getCurrentDestination().getId() == R.id.symptomInputFragment) {
                nav.navigate(R.id.action_symptomInput_to_result);
            }
        });
    }
}