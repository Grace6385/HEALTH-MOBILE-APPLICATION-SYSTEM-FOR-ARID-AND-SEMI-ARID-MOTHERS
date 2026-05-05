package com.example.healthmother;

import android.os.Bundle;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.ContextCompat;
import androidx.core.view.GestureDetectorCompat;
import androidx.navigation.NavController;
import androidx.navigation.NavDestination;
import androidx.navigation.NavOptions;
import androidx.navigation.fragment.NavHostFragment;


/**
 * MainActivity — single-Activity host for the 5-tab bottom-nav flow.
 *
 * Bottom nav redesign:
 *   Custom LinearLayout (5 tabs) replaces BottomNavigationView.
 *   Each tab: 22dp icon + 10sp label + 4dp green dot (active only).
 *   Active: green icon + green bold label + dot visible.
 *   Inactive: gray icon + gray label + dot invisible.
 *
 * Theme: forced to light mode by MamaSheriaApp.onCreate().

 */
public class MainActivity extends AppCompatActivity {

    private static final float SWIPE_MIN_DISTANCE = 120f;
    private static final float SWIPE_VELOCITY_MIN = 400f;
    private static final float SWIPE_H_TO_V_RATIO = 2.0f;

    private static final int[] TAB_IDS = {
            R.id.homeFragment, R.id.symptomInputFragment,
            R.id.nutritionFragment, R.id.reportFragment, R.id.profileFragment
    };
    private static final int[] TAB_LAYOUTS = {
            R.id.tab_home, R.id.tab_symptoms,
            R.id.tab_nutrition, R.id.tab_report, R.id.tab_profile
    };
    private static final int[] TAB_ICONS = {
            R.id.tab_home_icon, R.id.tab_symptoms_icon,
            R.id.tab_nutrition_icon, R.id.tab_report_icon, R.id.tab_profile_icon
    };
    private static final int[] TAB_LABELS = {
            R.id.tab_home_label, R.id.tab_symptoms_label,
            R.id.tab_nutrition_label, R.id.tab_report_label, R.id.tab_profile_label
    };
    private static final int[] TAB_DOTS = {
            R.id.tab_home_dot, R.id.tab_symptoms_dot,
            R.id.tab_nutrition_dot, R.id.tab_report_dot, R.id.tab_profile_dot
    };

    private NavController         navController;
    private GestureDetectorCompat gestureDetector;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Theme is forced to light in MamaSheriaApp.onCreate() — nothing to do here.
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        NavHostFragment navHostFragment = (NavHostFragment) getSupportFragmentManager()
                .findFragmentById(R.id.nav_host_fragment);
        if (navHostFragment == null) throw new IllegalStateException("NavHostFragment not found.");
        navController = navHostFragment.getNavController();

        // Wire tab clicks
        for (int i = 0; i < TAB_LAYOUTS.length; i++) {
            final int idx = i;
            findViewById(TAB_LAYOUTS[i]).setOnClickListener(v -> navigateToTab(idx));
        }

        // Sync indicator with destination changes
        navController.addOnDestinationChangedListener((ctrl, dest, args) -> {
            int id = dest.getId();
            int active = tabIndexOf(id);
            if (id == R.id.symptomResultFragment) active = 1; // sub-screen of Symptoms
            updateNavIndicator(active);
        });

        gestureDetector = new GestureDetectorCompat(this, new SwipeFlingListener());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() {
                NavDestination cur = navController.getCurrentDestination();
                if (cur == null) { setEnabled(false); getOnBackPressedDispatcher().onBackPressed(); return; }
                int id = cur.getId();
                if (id == R.id.symptomResultFragment) { navController.navigateUp(); return; }
                if (id != R.id.homeFragment) { navigateToTab(0); return; }
                setEnabled(false); getOnBackPressedDispatcher().onBackPressed();
            }
        });

        updateNavIndicator(0);
    }

    // ── Custom nav indicator ──────────────────────────────────────────────

    private void updateNavIndicator(int activeIndex) {
        int on  = ContextCompat.getColor(this, R.color.bottom_nav_active);
        int off = ContextCompat.getColor(this, R.color.bottom_nav_inactive);

        for (int i = 0; i < TAB_LAYOUTS.length; i++) {
            boolean active = (i == activeIndex);

            ImageView icon = findViewById(TAB_ICONS[i]);
            if (icon != null) icon.setColorFilter(active ? on : off);

            TextView label = findViewById(TAB_LABELS[i]);
            if (label != null) {
                label.setTextColor(active ? on : off);
                label.setTypeface(null,
                        active ? android.graphics.Typeface.BOLD
                                : android.graphics.Typeface.NORMAL);
            }

            View dot = findViewById(TAB_DOTS[i]);
            if (dot != null) dot.setVisibility(active ? View.VISIBLE : View.INVISIBLE);
        }
    }

    // ── Navigation ────────────────────────────────────────────────────────

    private void navigateToTab(int index) {
        navController.navigate(TAB_IDS[index], null,
                new NavOptions.Builder()
                        .setLaunchSingleTop(true)
                        .setPopUpTo(R.id.homeFragment, false)
                        .build());
    }

    private void navigateToTabAnimated(int index, boolean forward) {
        navController.navigate(TAB_IDS[index], null,
                new NavOptions.Builder()
                        .setLaunchSingleTop(true)
                        .setPopUpTo(R.id.homeFragment, false)
                        .setEnterAnim  (forward ? R.anim.slide_in_right  : R.anim.slide_in_left)
                        .setExitAnim   (forward ? R.anim.slide_out_left  : R.anim.slide_out_right)
                        .setPopEnterAnim(forward ? R.anim.slide_in_left  : R.anim.slide_in_right)
                        .setPopExitAnim (forward ? R.anim.slide_out_right : R.anim.slide_out_left)
                        .build());
    }

    private int tabIndexOf(int destinationId) {
        for (int i = 0; i < TAB_IDS.length; i++) if (TAB_IDS[i] == destinationId) return i;
        return -1;
    }

    @Override public boolean dispatchTouchEvent(MotionEvent ev) {
        gestureDetector.onTouchEvent(ev); return super.dispatchTouchEvent(ev);
    }
    @Override public boolean onSupportNavigateUp() {
        return navController.navigateUp() || super.onSupportNavigateUp();
    }

    private void handleSwipe(boolean forward) {
        NavDestination cur = navController.getCurrentDestination();
        if (cur == null || cur.getId() == R.id.symptomResultFragment) return;
        int idx = tabIndexOf(cur.getId());
        if (idx < 0) return;
        int next = forward ? (idx + 1) % TAB_IDS.length : (idx - 1 + TAB_IDS.length) % TAB_IDS.length;
        navigateToTabAnimated(next, forward);
    }

    private class SwipeFlingListener extends GestureDetector.SimpleOnGestureListener {
        @Override public boolean onFling(MotionEvent e1, MotionEvent e2, float vx, float vy) {
            if (e1 == null || e2 == null) return false;
            float dx = e2.getX() - e1.getX(), dy = e2.getY() - e1.getY();
            if (Math.abs(dx) < Math.abs(dy) * SWIPE_H_TO_V_RATIO) return false;
            if (Math.abs(dx) < SWIPE_MIN_DISTANCE || Math.abs(vx) < SWIPE_VELOCITY_MIN) return false;
            handleSwipe(dx < 0); return true;
        }
    }
}