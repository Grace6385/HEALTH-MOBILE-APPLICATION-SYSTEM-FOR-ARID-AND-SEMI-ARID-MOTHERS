package com.example.healthmother.utils;

import android.content.ContentValues;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.pdf.PdfDocument;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.Log;

import com.example.healthmother.engine.knowledge.AvoidanceLookup;
import com.example.healthmother.engine.knowledge.FoodLookup;
import com.example.healthmother.engine.knowledge.MealPlanner;
import com.example.healthmother.viewmodel.ReportViewModel;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * ReportExporter
 * ─────────────────────────────────────────────────────────────────────
 * Converts a ReportViewModel.Report into a multi-page PDF and saves it
 * to the device Downloads folder.
 *
 * Uses Android's built-in PdfDocument API (available since API 19).
 * No external libraries required — works fully offline.
 *
 * On API 29+: saves via MediaStore (no WRITE_EXTERNAL_STORAGE needed).
 * On API 24–28: saves to Environment.DIRECTORY_DOWNLOADS.
 *
 * Usage:
 *   ReportExporter.ExportResult result =
 *       ReportExporter.export(context, report);
 *   if (result.success) {
 *       // show success: result.fileName
 *   } else {
 *       // show error: result.errorMessage
 *   }
 *
 * Must be called from a background thread (AppExecutors.io()).
 * ─────────────────────────────────────────────────────────────────────
 */
public final class ReportExporter {

    private static final String TAG = "ReportExporter";

    // Page dimensions — A4 at 72 dpi
    private static final int PAGE_WIDTH  = 595;
    private static final int PAGE_HEIGHT = 842;
    private static final int MARGIN      = 48;
    private static final int CONTENT_WIDTH = PAGE_WIDTH - MARGIN * 2;

    // Brand green
    private static final int COLOR_GREEN   = Color.rgb(26, 107, 58);   // #1A6B3A
    private static final int COLOR_RED     = Color.rgb(192, 57, 43);   // #C0392B
    private static final int COLOR_TEXT    = Color.rgb(26, 26, 26);    // #1A1A1A
    private static final int COLOR_MUTED   = Color.rgb(85, 85, 85);    // #555555
    private static final int COLOR_DIVIDER = Color.rgb(200, 230, 208); // #C8E6D0
    private static final int COLOR_BG_CARD = Color.rgb(247, 251, 248); // #F7FBF8

    // ── Result ────────────────────────────────────────────────────────

    public static class ExportResult {
        public final boolean success;
        public final String  fileName;
        public final String  errorMessage;

        ExportResult(boolean success, String fileName, String errorMessage) {
            this.success      = success;
            this.fileName     = fileName;
            this.errorMessage = errorMessage;
        }
    }

    // ── Main entry point ──────────────────────────────────────────────

    public static ExportResult export(Context context, ReportViewModel.Report report) {
        if (report == null) {
            return new ExportResult(false, null, "No report data available.");
        }

        String fileName = buildFileName(report);
        PdfDocument document = new PdfDocument();

        try {
            // Build the document
            Renderer renderer = new Renderer(document);
            renderer.render(report);
            renderer.finish();

            // Save to Downloads
            return saveDocument(context, document, fileName);

        } catch (Exception e) {
            Log.e(TAG, "PDF generation failed", e);
            return new ExportResult(false, null, "Failed to create PDF: " + e.getMessage());
        } finally {
            document.close();
        }
    }

    // ── File saving ───────────────────────────────────────────────────

    private static ExportResult saveDocument(Context context,
                                             PdfDocument document,
                                             String fileName) {
        try {
            OutputStream out;

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // API 29+ — use MediaStore, no storage permission needed
                ContentValues values = new ContentValues();
                values.put(MediaStore.Downloads.DISPLAY_NAME, fileName);
                values.put(MediaStore.Downloads.MIME_TYPE, "application/pdf");
                values.put(MediaStore.Downloads.RELATIVE_PATH,
                        Environment.DIRECTORY_DOWNLOADS);

                Uri uri = context.getContentResolver()
                        .insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
                if (uri == null) {
                    return new ExportResult(false, null,
                            "Could not create file in Downloads.");
                }
                out = context.getContentResolver().openOutputStream(uri);

            } else {
                // API 24–28 — direct file write
                File dir = Environment.getExternalStoragePublicDirectory(
                        Environment.DIRECTORY_DOWNLOADS);
                if (!dir.exists()) dir.mkdirs();
                File file = new File(dir, fileName);
                out = new FileOutputStream(file);
            }

            if (out == null) {
                return new ExportResult(false, null, "Could not open output stream.");
            }

            document.writeTo(out);
            out.close();

            Log.i(TAG, "PDF saved: " + fileName);
            return new ExportResult(true, fileName, null);

        } catch (IOException e) {
            Log.e(TAG, "Failed to write PDF", e);
            return new ExportResult(false, null,
                    "Could not save file: " + e.getMessage());
        }
    }

    // ── File name ─────────────────────────────────────────────────────

    private static String buildFileName(ReportViewModel.Report report) {
        String date = new SimpleDateFormat("yyyyMMdd_HHmm", Locale.US)
                .format(new Date());
        String patient = report.patientName.isEmpty()
                ? "report"
                : report.patientName.replaceAll("[^a-zA-Z0-9]", "_").toLowerCase();
        return "MamaSheria_" + patient + "_" + date + ".pdf";
    }

    // ═════════════════════════════════════════════════════════════════
    // RENDERER — draws the report onto PDF pages
    // ═════════════════════════════════════════════════════════════════

    private static final class Renderer {

        private final PdfDocument document;
        private PdfDocument.Page  currentPage;
        private Canvas            canvas;
        private float             y;
        private int               pageNumber = 0;

        // Reusable paint objects
        private final Paint paintTitle     = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintBody      = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintSmall     = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintSection   = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintLabel     = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintValue     = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintDivider   = new Paint();
        private final Paint paintHeaderBg  = new Paint();
        private final Paint paintCardBg    = new Paint();
        private final Paint paintGreen     = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint paintRed       = new Paint(Paint.ANTI_ALIAS_FLAG);

        Renderer(PdfDocument document) {
            this.document = document;

            paintTitle.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paintTitle.setTextSize(20);
            paintTitle.setColor(Color.WHITE);

            paintBody.setTextSize(10);
            paintBody.setColor(COLOR_TEXT);

            paintSmall.setTextSize(8);
            paintSmall.setColor(COLOR_MUTED);

            paintSection.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paintSection.setTextSize(8);
            paintSection.setColor(COLOR_GREEN);
            paintSection.setLetterSpacing(0.1f);

            paintLabel.setTextSize(9);
            paintLabel.setColor(COLOR_MUTED);

            paintValue.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            paintValue.setTextSize(9);
            paintValue.setColor(COLOR_TEXT);

            paintDivider.setColor(COLOR_DIVIDER);
            paintDivider.setStrokeWidth(0.5f);

            paintHeaderBg.setColor(COLOR_GREEN);
            paintCardBg.setColor(COLOR_BG_CARD);

            paintGreen.setTextSize(10);
            paintGreen.setColor(COLOR_GREEN);
            paintGreen.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

            paintRed.setTextSize(9);
            paintRed.setColor(COLOR_RED);
        }

        void render(ReportViewModel.Report r) {
            startNewPage();
            drawHeader(r);

            // Patient summary
            sectionHeader("PATIENT SUMMARY");
            labelValue("Patient",   r.patientName.isEmpty() ? "Not recorded" : r.patientName);
            labelValue("Region",    r.region.isEmpty() ? "Kenya" : r.region);
            labelValue("Date",      r.reportDate);
            if (r.weeksPregnant > 0) {
                labelValue("Gestation", r.weeksPregnant + " weeks ("
                        + r.trimesterOrdinal() + " trimester)");
            }
            if (!"Not set".equals(r.dueDate)) {
                labelValue("Due date", r.dueDate);
            }
            divider();

            // Diagnosis
            sectionHeader("DIAGNOSIS SUMMARY");
            bigText(r.conditionName);
            labelValue("Severity",   r.severity.display());
            if (r.icd11Code != null && !r.icd11Code.isEmpty())
                labelValue("ICD-11", r.icd11Code);
            if (r.category != null && !r.category.isEmpty())
                labelValue("Category", r.category.replace("_", " "));
            labelValue("Confidence", r.confidencePercent + "%");
            divider();

            // Explanation
            if (r.explanation != null && !r.explanation.isEmpty()) {
                sectionHeader("CLINICAL EXPLANATION");
                bodyText(r.explanation);
                divider();
            }

            // Actions
            if (r.actions != null && !r.actions.isEmpty()) {
                sectionHeader("RECOMMENDED ACTIONS");
                for (int i = 0; i < r.actions.size(); i++) {
                    numberedItem(i + 1, r.actions.get(i));
                }
                divider();
            }

            // Alerts
            if (r.alerts != null && !r.alerts.isEmpty()) {
                sectionHeader("WARNING SIGNS — SEEK CARE IF");
                for (String alert : r.alerts) bulletItem(alert, true);
                divider();
            }

            // Prognosis
            if (r.prognosis != null && !r.prognosis.isEmpty()) {
                sectionHeader("PROGNOSIS");
                bodyText(r.prognosis);
                divider();
            }

            // Nutrition
            if (r.nutritionRationale != null && !r.nutritionRationale.isEmpty()) {
                sectionHeader("NUTRITIONAL GUIDANCE");
                bodyText(r.nutritionRationale);
                divider();
            }

            // Recommended foods
            if (r.recommendedFoods != null && !r.recommendedFoods.isEmpty()) {
                sectionHeader("RECOMMENDED FOODS (ASAL-AVAILABLE)");
                for (FoodLookup.FoodItem food : r.recommendedFoods) {
                    ensureSpace(32);
                    boldText(food.name);
                    greenText(food.reason);
                    smallText(food.howTo);
                    y += 4;
                }
                divider();
            }

            // Foods to avoid
            if (r.foodsToAvoid != null && !r.foodsToAvoid.isEmpty()) {
                sectionHeader("FOODS TO AVOID");
                for (AvoidanceLookup.AvoidItem item : r.foodsToAvoid) {
                    ensureSpace(24);
                    redBulletItem(item.name);
                    if (item.reason != null && !item.reason.isEmpty()) {
                        smallText("  " + item.reason);
                    }
                    y += 3;
                }
                divider();
            }

            // Meal plan
            if (r.mealPlan != null && !r.mealPlan.isEmpty()) {
                sectionHeader("DAILY MEAL PLAN");
                for (MealPlanner.MealSlot slot : r.mealPlan) {
                    ensureSpace(28);
                    boldGreenText(slot.label + "  —  " + slot.keyNutrient);
                    bodyText(slot.suggestion);
                    y += 4;
                }
                divider();
            }

            // Disclaimer
            if (r.disclaimer != null && !r.disclaimer.isEmpty()) {
                sectionHeader("DISCLAIMER");
                smallText(r.disclaimer);
            }

            // Footer on last page
            drawFooter(r);
        }

        void finish() {
            if (currentPage != null) {
                document.finishPage(currentPage);
                currentPage = null;
            }
        }

        // ── Page management ───────────────────────────────────────────

        private void startNewPage() {
            if (currentPage != null) {
                document.finishPage(currentPage);
            }
            pageNumber++;
            PdfDocument.PageInfo pageInfo = new PdfDocument.PageInfo.Builder(
                    PAGE_WIDTH, PAGE_HEIGHT, pageNumber).create();
            currentPage = document.startPage(pageInfo);
            canvas = currentPage.getCanvas();
            y = MARGIN;
        }

        private void ensureSpace(float needed) {
            if (y + needed > PAGE_HEIGHT - MARGIN - 20) {
                startNewPage();
            }
        }

        // ── Header (green banner on first page) ───────────────────────

        private void drawHeader(ReportViewModel.Report r) {
            canvas.drawRect(0, 0, PAGE_WIDTH, 80, paintHeaderBg);
            canvas.drawText("MamaSheria Health Report", MARGIN, 30, paintTitle);
            Paint sub = new Paint(Paint.ANTI_ALIAS_FLAG);
            sub.setTextSize(9);
            sub.setColor(Color.argb(200, 255, 255, 255));
            canvas.drawText(r.patientName + "  ·  " + r.reportDate
                    + "  ·  " + r.conditionName, MARGIN, 48, sub);
            Paint eng = new Paint(Paint.ANTI_ALIAS_FLAG);
            eng.setTextSize(7);
            eng.setColor(Color.argb(160, 255, 255, 255));
            canvas.drawText("Engine: " + r.engineVersion, MARGIN, 64, eng);
            y = 96;
        }

        // ── Footer ────────────────────────────────────────────────────

        private void drawFooter(ReportViewModel.Report r) {
            ensureSpace(24);
            float fy = PAGE_HEIGHT - 28;
            Paint fp = new Paint(Paint.ANTI_ALIAS_FLAG);
            fp.setTextSize(7);
            fp.setColor(COLOR_MUTED);
            canvas.drawLine(MARGIN, fy - 6, PAGE_WIDTH - MARGIN, fy - 6, paintDivider);
            canvas.drawText("MamaSheria · " + r.reportDate
                            + "  |  For CHW use — not a substitute for clinical judgement",
                    MARGIN, fy + 6, fp);
        }

        // ── Drawing primitives ────────────────────────────────────────

        private void sectionHeader(String title) {
            ensureSpace(22);
            y += 10;
            canvas.drawText(title, MARGIN, y, paintSection);
            y += 4;
            canvas.drawLine(MARGIN, y, PAGE_WIDTH - MARGIN, y, paintDivider);
            y += 8;
        }

        private void labelValue(String label, String value) {
            ensureSpace(16);
            canvas.drawText(label, MARGIN, y, paintLabel);
            canvas.drawText(value, MARGIN + 110, y, paintValue);
            y += 14;
        }

        private void bigText(String text) {
            ensureSpace(22);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextSize(14);
            p.setColor(COLOR_TEXT);
            canvas.drawText(text, MARGIN, y, p);
            y += 18;
        }

        private void boldText(String text) {
            ensureSpace(14);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            p.setTextSize(10);
            p.setColor(COLOR_TEXT);
            canvas.drawText(text, MARGIN, y, p);
            y += 13;
        }

        private void boldGreenText(String text) {
            ensureSpace(14);
            canvas.drawText(text, MARGIN, y, paintGreen);
            y += 13;
        }

        private void greenText(String text) {
            ensureSpace(12);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextSize(9);
            p.setColor(COLOR_GREEN);
            canvas.drawText(text, MARGIN, y, p);
            y += 12;
        }

        private void smallText(String text) {
            if (text == null || text.isEmpty()) return;
            List<String> lines = wrapText(text, paintSmall, CONTENT_WIDTH);
            for (String line : lines) {
                ensureSpace(11);
                canvas.drawText(line, MARGIN, y, paintSmall);
                y += 11;
            }
        }

        private void bodyText(String text) {
            if (text == null || text.isEmpty()) return;
            List<String> lines = wrapText(text, paintBody, CONTENT_WIDTH);
            for (String line : lines) {
                ensureSpace(13);
                canvas.drawText(line, MARGIN, y, paintBody);
                y += 13;
            }
        }

        private void numberedItem(int n, String text) {
            ensureSpace(13);
            Paint num = new Paint(Paint.ANTI_ALIAS_FLAG);
            num.setTextSize(9);
            num.setColor(Color.WHITE);
            num.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            // Draw circle
            Paint circle = new Paint(Paint.ANTI_ALIAS_FLAG);
            circle.setColor(COLOR_GREEN);
            canvas.drawCircle(MARGIN + 7, y - 5, 7, circle);
            canvas.drawText(String.valueOf(n), MARGIN + 4, y - 1, num);

            List<String> lines = wrapText(text, paintBody, CONTENT_WIDTH - 20);
            canvas.drawText(lines.get(0), MARGIN + 20, y, paintBody);
            y += 13;
            for (int i = 1; i < lines.size(); i++) {
                ensureSpace(12);
                canvas.drawText(lines.get(i), MARGIN + 20, y, paintBody);
                y += 12;
            }
        }

        private void bulletItem(String text, boolean red) {
            ensureSpace(12);
            Paint bp = red ? paintRed : paintBody;
            canvas.drawText("•  " + text, MARGIN, y, bp);
            y += 12;
        }

        private void redBulletItem(String text) {
            ensureSpace(12);
            Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
            p.setTextSize(9);
            p.setColor(COLOR_RED);
            p.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
            canvas.drawText("✕  " + text, MARGIN, y, p);
            y += 12;
        }

        private void divider() {
            y += 4;
        }

        // ── Text wrapping ─────────────────────────────────────────────

        private List<String> wrapText(String text, Paint paint, float maxWidth) {
            java.util.List<String> lines = new java.util.ArrayList<>();
            if (text == null || text.isEmpty()) return lines;

            String[] words = text.split("\\s+");
            StringBuilder current = new StringBuilder();

            for (String word : words) {
                String test = current.length() == 0 ? word : current + " " + word;
                if (paint.measureText(test) <= maxWidth) {
                    current = new StringBuilder(test);
                } else {
                    if (current.length() > 0) lines.add(current.toString());
                    current = new StringBuilder(word);
                }
            }
            if (current.length() > 0) lines.add(current.toString());
            if (lines.isEmpty()) lines.add("");
            return lines;
        }
    }

    private ReportExporter() {}
}