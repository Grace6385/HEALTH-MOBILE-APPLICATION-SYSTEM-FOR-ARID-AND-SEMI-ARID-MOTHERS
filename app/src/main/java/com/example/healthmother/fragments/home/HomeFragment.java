package com.example.healthmother.fragments.home;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.CountDownTimer;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.Navigation;

import com.example.healthmother.R;
import com.example.healthmother.utils.Constants;
import com.example.healthmother.utils.PregnancyCalculator;
import com.example.healthmother.viewmodel.HomeViewModel;

import java.util.Locale;

/**
 * HomeFragment — extended with:
 *   • Live countdown (days / hours / minutes / seconds) when week >= 39
 *   • Yellow alert banner inside the pregnancy card
 *   • Broadcast alert dialog every time the app opens at week 39+
 *   • Overdue message when today is past the due date
 */
public class HomeFragment extends Fragment {

    private HomeViewModel viewModel;

    // Standard views
    private TextView    tvGreeting, tvWeek, tvTrimester, tvDueDate, tvRemaining;
    private TextView    tvProgressNum, tvProgressLabel;
    private ProgressBar progressBar;
    private View        cardLastAnalysis;
    private TextView    tvLastCondition, tvLastSeverity, tvLastTime, tvTip;

    // Countdown views
    private View     layoutCountdown, bannerDueAlert;
    private TextView tvDueAlertMsg;
    private TextView tvCountdownDays, tvCountdownHours, tvCountdownMins, tvCountdownSecs;
    private TextView tvOverdueMsg;

    private CountDownTimer countDownTimer;

    // ─────────────────────────────────────────────────────────────────────

    @Nullable @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_home, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        viewModel = new ViewModelProvider(this).get(HomeViewModel.class);
        bindViews(view);
        setupQuickActions(view);
        observeViewModel();
    }

    @Override
    public void onResume() {
        super.onResume();
        viewModel.refresh();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        // Cancel timer to prevent memory leaks when fragment is destroyed
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }
    }

    // ═══════════════════════════════════════════════════════════════════════
    // BIND VIEWS
    // ═══════════════════════════════════════════════════════════════════════

    private void bindViews(View view) {
        tvGreeting      = view.findViewById(R.id.tv_greeting);

        // These live inside component_pregnancy_card (included in fragment_home)
        tvWeek          = view.findViewById(R.id.tv_week_number);
        tvTrimester     = view.findViewById(R.id.tv_trimester);
        tvDueDate       = view.findViewById(R.id.tv_due_date);
        tvRemaining     = view.findViewById(R.id.tv_weeks_remaining);
        tvProgressNum   = view.findViewById(R.id.tv_progress_num);
        tvProgressLabel = view.findViewById(R.id.tv_progress_label);
        progressBar     = view.findViewById(R.id.progress_bar);

        // Countdown views
        layoutCountdown  = view.findViewById(R.id.layout_countdown);
        bannerDueAlert   = view.findViewById(R.id.banner_due_alert);
        tvDueAlertMsg    = view.findViewById(R.id.tv_due_alert_msg);
        tvCountdownDays  = view.findViewById(R.id.tv_countdown_days);
        tvCountdownHours = view.findViewById(R.id.tv_countdown_hours);
        tvCountdownMins  = view.findViewById(R.id.tv_countdown_mins);
        tvCountdownSecs  = view.findViewById(R.id.tv_countdown_secs);
        tvOverdueMsg     = view.findViewById(R.id.tv_overdue_msg);

        // Last analysis card
        cardLastAnalysis = view.findViewById(R.id.card_last_analysis);
        tvLastCondition  = view.findViewById(R.id.tv_last_condition);
        tvLastSeverity   = view.findViewById(R.id.tv_last_severity);
        tvLastTime       = view.findViewById(R.id.tv_last_time);
        tvTip            = view.findViewById(R.id.tv_daily_tip);
    }

    // ═══════════════════════════════════════════════════════════════════════
    // OBSERVE VIEWMODEL
    // ═══════════════════════════════════════════════════════════════════════

    private void observeViewModel() {

        viewModel.getPatientName().observe(getViewLifecycleOwner(), name ->
                tvGreeting.setText("Welcome back, " + name));

        viewModel.getWeeksPregnant().observe(getViewLifecycleOwner(), weeks ->
                tvWeek.setText("Week " + weeks));

        viewModel.getTrimester().observe(getViewLifecycleOwner(), trim ->
                tvTrimester.setText(PregnancyCalculator.trimesterOrdinal(trim) + " Trimester"));

        viewModel.getDueDate().observe(getViewLifecycleOwner(), due ->
                tvDueDate.setText("Due  " + due));

        viewModel.getProgressPercent().observe(getViewLifecycleOwner(), pct -> {
            progressBar.setProgress(pct);
            tvProgressNum.setText(pct + "%");
            tvProgressLabel.setText("complete");
        });

        viewModel.getDailyTip().observe(getViewLifecycleOwner(), tip ->
                tvTip.setText(tip));

        viewModel.getLastCondition().observe(getViewLifecycleOwner(), condition -> {
            if (condition != null && !condition.isEmpty()) {
                cardLastAnalysis.setVisibility(View.VISIBLE);
                tvLastCondition.setText(condition);
            } else {
                cardLastAnalysis.setVisibility(View.GONE);
            }
        });

        viewModel.getLastSeverity().observe(getViewLifecycleOwner(), sev -> {
            if (tvLastSeverity != null && sev != null) tvLastSeverity.setText(sev);
        });

        viewModel.getLastAnalysisTime().observe(getViewLifecycleOwner(), time -> {
            if (tvLastTime != null && time != null) tvLastTime.setText(time);
        });

        // ── Due-date countdown ─────────────────────────────────────────────
        viewModel.getIsNearDue().observe(getViewLifecycleOwner(), nearDue -> {
            if (layoutCountdown == null || bannerDueAlert == null) return;
            layoutCountdown.setVisibility(nearDue ? View.VISIBLE : View.GONE);
            bannerDueAlert.setVisibility(nearDue  ? View.VISIBLE : View.GONE);
        });

        viewModel.getIsOverdue().observe(getViewLifecycleOwner(), overdue -> {
            if (tvOverdueMsg == null) return;
            tvOverdueMsg.setVisibility(overdue ? View.VISIBLE : View.GONE);
            // When overdue show a different remaining text
            if (overdue && tvRemaining != null) {
                tvRemaining.setText("Overdue");
            }
        });

        viewModel.getDueDateMs().observe(getViewLifecycleOwner(), dueMs -> {
            if (dueMs == null || dueMs == 0L) return;
            startCountdown(dueMs);
        });

        viewModel.getWeeksRemaining().observe(getViewLifecycleOwner(), rem -> {
            Boolean overdue = viewModel.getIsOverdue().getValue();
            if (tvRemaining != null) {
                if (overdue != null && overdue) {
                    tvRemaining.setText("Overdue");
                } else {
                    tvRemaining.setText(rem + " weeks left");
                }
            }
        });

        // ── Broadcast alert dialog ─────────────────────────────────────────
        // Shows once per app open when the mother is at week 39+
        viewModel.getAlertMessage().observe(getViewLifecycleOwner(), msg -> {
            if (msg != null && !msg.isEmpty() && isAdded()) {
                showDueAlert(msg);
            }
        });
    }

    // ═══════════════════════════════════════════════════════════════════════
    // COUNTDOWN TIMER
    // ═══════════════════════════════════════════════════════════════════════

    private void startCountdown(long dueDateMs) {
        if (countDownTimer != null) {
            countDownTimer.cancel();
            countDownTimer = null;
        }

        long nowMs = System.currentTimeMillis();

        if (nowMs >= dueDateMs) {
            // Past due date — show overdue, hide countdown numbers
            showOverdueState();
            return;
        }

        long millisUntilDue = dueDateMs - nowMs;

        // Tick every second
        countDownTimer = new CountDownTimer(millisUntilDue, 1000) {

            @Override
            public void onTick(long millisRemaining) {
                if (!isAdded()) return;

                long totalSeconds = millisRemaining / 1000;
                long days    = totalSeconds / 86400;
                long hours   = (totalSeconds % 86400) / 3600;
                long minutes = (totalSeconds % 3600)  / 60;
                long seconds = totalSeconds % 60;

                if (tvCountdownDays  != null) tvCountdownDays.setText(String.format(Locale.US, "%d",  days));
                if (tvCountdownHours != null) tvCountdownHours.setText(String.format(Locale.US, "%02d", hours));
                if (tvCountdownMins  != null) tvCountdownMins.setText(String.format(Locale.US, "%02d", minutes));
                if (tvCountdownSecs  != null) tvCountdownSecs.setText(String.format(Locale.US, "%02d", seconds));
            }

            @Override
            public void onFinish() {
                if (!isAdded()) return;
                showOverdueState();
            }
        }.start();
    }

    private void showOverdueState() {
        if (tvCountdownDays  != null) tvCountdownDays.setText("0");
        if (tvCountdownHours != null) tvCountdownHours.setText("00");
        if (tvCountdownMins  != null) tvCountdownMins.setText("00");
        if (tvCountdownSecs  != null) tvCountdownSecs.setText("00");
        if (tvOverdueMsg     != null) tvOverdueMsg.setVisibility(View.VISIBLE);
        if (tvRemaining      != null) tvRemaining.setText("Overdue");
        if (tvDueAlertMsg    != null)
            tvDueAlertMsg.setText("You are past your due date. Contact your health worker today.");
    }

    // ═══════════════════════════════════════════════════════════════════════
    // BROADCAST ALERT DIALOG
    // ═══════════════════════════════════════════════════════════════════════

    private void showDueAlert(String message) {
        if (getContext() == null || !isAdded()) return;

        new AlertDialog.Builder(requireContext())
                .setTitle("⚠ Due Date Alert")
                .setMessage(message)
                .setPositiveButton("OK", null)
                .setNeutralButton("Call Linda Mama", (d, w) -> {
                    Intent call = new Intent(Intent.ACTION_DIAL,
                            Uri.parse("tel:" + Constants.LINDA_MAMA_NUMBER));
                    startActivity(call);
                })
                .setCancelable(true)
                .show();
    }

    // ═══════════════════════════════════════════════════════════════════════
    // QUICK ACTIONS
    // ═══════════════════════════════════════════════════════════════════════

    private void setupQuickActions(View view) {
        setActionCard(view, R.id.action_symptoms,
                "Check Symptoms", "Describe how you feel",
                R.drawable.ic_symptoms,
                v -> Navigation.findNavController(v).navigate(R.id.symptomInputFragment));

        setActionCard(view, R.id.action_nutrition,
                "Nutrition Guide", "Foods for your health",
                R.drawable.ic_nutrition,
                v -> Navigation.findNavController(v).navigate(R.id.nutritionFragment));

        setActionCard(view, R.id.action_report,
                "Generate Report", "Full health summary",
                R.drawable.ic_report,
                v -> Navigation.findNavController(v).navigate(R.id.reportFragment));

        setActionCard(view, R.id.action_call_chw,
                "Call CHW", "Linda Mama · 0800 720 022",
                R.drawable.ic_phone,
                v -> startActivity(new Intent(Intent.ACTION_DIAL,
                        Uri.parse("tel:" + Constants.LINDA_MAMA_NUMBER))));
    }

    private void setActionCard(View root, int cardId, String title, String sub,
                               int iconRes, View.OnClickListener click) {
        View card = root.findViewById(cardId);
        if (card == null) return;
        ((TextView)  card.findViewById(R.id.tv_action_title)).setText(title);
        ((TextView)  card.findViewById(R.id.tv_action_sub)).setText(sub);
        ((ImageView) card.findViewById(R.id.iv_action_icon)).setImageResource(iconRes);
        card.setOnClickListener(click);
    }
}