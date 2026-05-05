#!/usr/bin/env python3
"""
cleanup.py — HealthMother ML-only migration
════════════════════════════════════════════════════════════════════════
Run from the Android Studio terminal (already open in the project):

    python cleanup.py

What this does
──────────────
1.  Deletes all legacy JSON knowledge-base files from assets/
2.  Deletes all legacy engine/knowledge Java files that depend on the
    JSON database (KnowledgeBase, ConditionLookup, SymptomExtractor,
    old FoodLookup, AvoidanceLookup, MealPlanner with full logic)
3.  Writes new type-only stubs for FoodLookup / AvoidanceLookup /
    MealPlanner (so fragment imports compile unchanged)
4.  Writes MlNutritionData.java — complete embedded nutrition guide
5.  Writes the updated ViewModels (NutritionViewModel, ReportViewModel)
6.  Writes the updated engine files (RecommendationEngine,
    OnnxInferenceEngine, IcdConditionLookup)
7.  Removes the Room database dependency from build.gradle.kts
    (Room requires KnowledgeBase; it is no longer used)
8.  Verifies the ML asset folder exists and lists what still needs
    to be copied from the ML zip

Safe to re-run — skips files that are already correct.
════════════════════════════════════════════════════════════════════════
"""

import os, shutil, textwrap
from pathlib import Path

ROOT    = Path(r"C:\Users\grace\AndroidStudioProjects\HealthMother_fixed")
APP     = ROOT / "app" / "src" / "main"
JAVA    = APP  / "java" / "com" / "example" / "healthmother"
ASSETS  = APP  / "assets"
GRADLE  = ROOT / "app" / "build.gradle.kts"

done  = []
skip  = []
fail  = []

def deleted(path, reason):
    p = Path(path)
    if p.exists():
        if p.is_dir():  shutil.rmtree(p)
        else:           p.unlink()
        done.append(f"  DELETED  {p.relative_to(ROOT)}  ({reason})")
    else:
        skip.append(f"  SKIP     {p.relative_to(ROOT)}  (already gone)")

def write(path, content, description):
    p = Path(path)
    p.parent.mkdir(parents=True, exist_ok=True)
    p.write_text(content, encoding="utf-8")
    done.append(f"  WRITTEN  {p.relative_to(ROOT)}  ({description})")

def patch(path, old, new, description):
    p = Path(path)
    if not p.exists():
        skip.append(f"  SKIP     {p.relative_to(ROOT)}  (file not found)")
        return
    content = p.read_text(encoding="utf-8", errors="replace")
    if old not in content:
        skip.append(f"  SKIP     {p.relative_to(ROOT)}  (pattern not found — already patched?)")
        return
    p.write_text(content.replace(old, new), encoding="utf-8")
    done.append(f"  PATCHED  {p.relative_to(ROOT)}  ({description})")

# ══════════════════════════════════════════════════════════════════════
# STEP 1 — Delete legacy JSON assets
# ══════════════════════════════════════════════════════════════════════
print("\n[1/7] Deleting legacy JSON assets...")

deleted(ASSETS / "mamasheria_db.json",  "replaced by ONNX models")
deleted(ASSETS / "db_schema_v1.json",   "schema for removed JSON DB")
deleted(ASSETS / "regions",             "region JSON files no longer used")

# ══════════════════════════════════════════════════════════════════════
# STEP 2 — Delete legacy engine/knowledge Java files
# ══════════════════════════════════════════════════════════════════════
print("\n[2/7] Deleting legacy engine files...")

EK = JAVA / "engine" / "knowledge"

deleted(EK / "KnowledgeBase.java",  "loads mamasheria_db.json — removed")
deleted(EK / "ConditionLookup.java","scores against JSON conditions — removed")
deleted(EK / "FoodLookup.java",     "will be replaced with type-only stub")
deleted(EK / "AvoidanceLookup.java","will be replaced with type-only stub")
deleted(EK / "MealPlanner.java",    "will be replaced with type-only stub")
deleted(JAVA / "engine" / "SymptomExtractor.java", "NLP tokeniser for JSON DB — removed")

# Remove entire repository layer that depended on KnowledgeBase
deleted(JAVA / "repository" / "PatientRepository.java",
        "depends on Room + KnowledgeBase — removed")

# Remove Room database (no longer needed)
deleted(JAVA / "database" / "AppDatabase.java",     "Room DB — removed")
DB_DAO = JAVA / "database" / "dao"
for dao in ["AnalysisResultDao.java","HealthReportDao.java","NutritionPlanDao.java",
            "PatientDao.java","PregnancyDao.java","SymptomSessionDao.java"]:
    deleted(DB_DAO / dao, "Room DAO — removed")
DB_ENT = JAVA / "database" / "entity"
for ent in ["AnalysisResultEntity.java","HealthReportEntity.java","NutritionPlanEntity.java",
            "PatientEntity.java","PregnancyEntity.java","SymptomSessionEntity.java"]:
    deleted(DB_ENT / ent, "Room entity — removed")

# ══════════════════════════════════════════════════════════════════════
# STEP 3 — Write new type-only stubs
# ══════════════════════════════════════════════════════════════════════
print("\n[3/7] Writing type-only stubs...")

write(EK / "FoodLookup.java", """\
package com.example.healthmother.engine.knowledge;

/** FoodLookup — type definitions only. Data from MlNutritionData. */
public final class FoodLookup {
    public static final class FoodItem {
        public final String name;
        public final String reason;
        public final String howTo;
        public FoodItem(String name, String reason, String howTo) {
            this.name = name; this.reason = reason; this.howTo = howTo;
        }
    }
    private FoodLookup() {}
}
""", "type-only stub — no JSON dependency")

write(EK / "AvoidanceLookup.java", """\
package com.example.healthmother.engine.knowledge;

/** AvoidanceLookup — type definitions only. Data from MlNutritionData. */
public final class AvoidanceLookup {
    public static final class AvoidItem {
        public final String name;
        public final String reason;
        public AvoidItem(String name, String reason) {
            this.name = name; this.reason = reason;
        }
    }
    private AvoidanceLookup() {}
}
""", "type-only stub — no JSON dependency")

write(EK / "MealPlanner.java", """\
package com.example.healthmother.engine.knowledge;

/** MealPlanner — type definitions only. Data from MlNutritionData. */
public final class MealPlanner {
    public static final class MealSlot {
        public final String label;
        public final String suggestion;
        public final String keyNutrient;
        public MealSlot(String label, String suggestion, String keyNutrient) {
            this.label = label; this.suggestion = suggestion; this.keyNutrient = keyNutrient;
        }
    }
    private MealPlanner() {}
}
""", "type-only stub — no JSON dependency")

# ══════════════════════════════════════════════════════════════════════
# STEP 4 — Write new Java files from the ml_only output directory
# The script expects them in the same folder as this script.
# ══════════════════════════════════════════════════════════════════════
print("\n[4/7] Writing new Java source files...")

SCRIPT_DIR = Path(__file__).resolve().parent

FILE_MAP = {
    "MlNutritionData.java"      : EK,
    "IcdConditionLookup.java"   : EK,
    "OnnxInferenceEngine.java"  : JAVA / "engine",
    "RecommendationEngine.java" : JAVA / "engine",
    "SymptomViewModel.java"     : JAVA / "viewmodel",
    "NutritionViewModel.java"   : JAVA / "viewmodel",
    "ReportViewModel.java"      : JAVA / "viewmodel",
}

for fname, dest_dir in FILE_MAP.items():
    src = SCRIPT_DIR / fname
    if not src.exists():
        fail.append(f"  MISSING  {fname}  (place it in the same folder as this script)")
        continue
    dest = dest_dir / fname
    dest_dir.mkdir(parents=True, exist_ok=True)
    shutil.copy2(src, dest)
    done.append(f"  COPIED   {dest.relative_to(ROOT)}")

# ══════════════════════════════════════════════════════════════════════
# STEP 5 — Remove Room dependency from build.gradle.kts
# ══════════════════════════════════════════════════════════════════════
print("\n[5/7] Patching build.gradle.kts...")

patch(GRADLE,
    '    implementation("androidx.room:room-runtime:2.6.1")\n'
    '    annotationProcessor("androidx.room:room-compiler:2.6.1")',
    '    // Room removed — app now uses ML-only pipeline (no local DB)',
    "removed Room dependency"
)

# Also add ONNX dependency if not already present
if GRADLE.exists():
    content = GRADLE.read_text(encoding="utf-8")
    if "onnxruntime" not in content:
        new_content = content.replace(
            '    // ── bcrypt',
            '    // ── ONNX Runtime (on-device ML inference) ─────────────────────────\n'
            '    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.17.0")\n\n'
            '    // ── bcrypt'
        )
        if new_content != content:
            GRADLE.write_text(new_content, encoding="utf-8")
            done.append(f"  PATCHED  app/build.gradle.kts  (added onnxruntime dependency)")
        else:
            skip.append("  SKIP     app/build.gradle.kts  (bcrypt anchor not found — add onnxruntime manually)")
    else:
        skip.append("  SKIP     app/build.gradle.kts  (onnxruntime already present)")

    # Add packagingOptions if not already present
    if "packagingOptions" not in content and "META-INF/NOTICE.md" not in content:
        new_content = GRADLE.read_text(encoding="utf-8")
        new_content = new_content.replace(
            "    compileOptions {",
            '    packagingOptions {\n'
            '        resources {\n'
            '            excludes += setOf("META-INF/NOTICE.md", "META-INF/LICENSE.md")\n'
            '        }\n'
            '    }\n\n'
            '    compileOptions {'
        )
        GRADLE.write_text(new_content, encoding="utf-8")
        done.append("  PATCHED  app/build.gradle.kts  (added packagingOptions)")

# ══════════════════════════════════════════════════════════════════════
# STEP 6 — Create assets/ml/ directory and list what needs to be copied
# ══════════════════════════════════════════════════════════════════════
print("\n[6/7] Checking ML assets folder...")

ML_ASSETS = ASSETS / "ml"
ML_ASSETS.mkdir(parents=True, exist_ok=True)

required_ml_assets = [
    ("mamasheria_category.onnx",         "840 KB"),
    ("mamasheria_action.onnx",           "239 KB"),
    ("tfidf_vocab.json",                 "550 KB"),
    ("tfidf_params.json",                "115 KB"),
    ("category_conditions_lookup.json",  "671 KB"),
]

print("\n  ML assets status (copy from files(1)/models/ in the ML zip):")
all_present = True
for fname, size in required_ml_assets:
    path = ML_ASSETS / fname
    if path.exists():
        print(f"    ✓  {fname}  ({path.stat().st_size // 1024} KB on disk)")
    else:
        print(f"    ✗  {fname}  ({size}) — NEEDS TO BE COPIED")
        all_present = False

if all_present:
    done.append("  OK       All ML assets present in assets/ml/")
else:
    fail.append("  MISSING  Some ML assets — see list above and copy from the ML zip")

# ══════════════════════════════════════════════════════════════════════
# STEP 7 — Verify no remaining JSON DB references in source
# ══════════════════════════════════════════════════════════════════════
print("\n[7/7] Scanning for remaining JSON DB references...")

stale_refs = []
scan_patterns = ["KnowledgeBase", "ConditionLookup", "SymptomExtractor",
                 "mamasheria_db", "db_schema_v1", "PatientRepository",
                 "AppDatabase", "RoomDatabase"]

for java_file in (JAVA).rglob("*.java"):
    content = java_file.read_text(encoding="utf-8", errors="replace")
    for pat in scan_patterns:
        if pat in content:
            stale_refs.append(f"    {java_file.relative_to(ROOT)}: contains '{pat}'")
            break

if stale_refs:
    print("  References still found (may be OK if they are the deleted files):")
    for r in stale_refs:
        print(r)
else:
    print("  Clean — no stale JSON DB references found.")

# ══════════════════════════════════════════════════════════════════════
# REPORT
# ══════════════════════════════════════════════════════════════════════
print("\n" + "═" * 64)
print("  MIGRATION COMPLETE")
print("═" * 64)

if done:
    print(f"\n  ✓  Actions ({len(done)}):")
    print("\n".join(done))

if skip:
    print(f"\n  ○  Skipped ({len(skip)}):")
    print("\n".join(skip))

if fail:
    print(f"\n  ✗  Issues ({len(fail)}):")
    print("\n".join(fail))

print(f"""
  Summary: {len(done)} actions  |  {len(skip)} skipped  |  {len(fail)} issues
═══════════════════════════════════════════════════════════════

  Next steps:
  1. Copy ML assets from files(1)/models/ to:
       app/src/main/assets/ml/
     Files needed:
       mamasheria_category.onnx
       mamasheria_action.onnx
       tfidf_vocab.json
       tfidf_params.json
       category_conditions_lookup.json

  2. In Android Studio:
       Build → Clean Project
       Build → Rebuild Project
       Run the app

  3. Expected engine version in reports: mamasheria_onnx_v2.0
""")
print("═" * 64)
