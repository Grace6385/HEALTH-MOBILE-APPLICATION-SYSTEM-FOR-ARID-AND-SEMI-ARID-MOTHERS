 Health Mobile Application System for Arid and Semi Arid Mothers

Bachelor of Science in Information Technology  Final Year Project
Meru University of Science and Technology, School of Computing and Informatics
Department of Information Technology

Student:KINUTHIA GRACE WANJIKU
Registration No: CT203/109351/22



Overview

HealthMama is a fully offline Android application designed for pregnant mothers and Community Health Workers (CHWs) in Kenya's Arid and Semi-Arid Lands (ASAL). The app runs a complete on-device AI diagnostic engine — no internet connection is ever required. It analyses symptoms in plain language, recommends locally available ASAL foods, generates health reports, and tracks pregnancy progress from the first week through delivery.

The system addresses a real gap: in remote ASAL counties such as Turkana, Marsabit, Wajir and Garissa, the nearest hospital can be hours away and connectivity is unreliable. HealthMama puts clinical-grade guidance directly on a CHW's phone.



 Key Modules

 Module  Description 
Symptom Analysis   —  Free-text symptom entry analysed by an on-device ONNX model. Returns condition name, severity, what it means, and exactly what to do 
Nutrition Guide    —  ASAL-specific food recommendations for 17 clinical conditions — moringa, camel milk, baobab, omena, sorghum and more 
Health Report   —   Full patient health summary with ICD-11 condition code, recommended foods, actions, and clinical disclaimer 
Pregnancy Tracker   —   Week-by-week progress, trimester, due date countdown (days · hours · minutes · seconds) |
Due Date Alerts  —     Broadcast alert dialog at weeks 39, 40, 41+ and overdue — with live countdown and Call Linda Mama shortcut 
Onboarding & Auth    —  Strong password registration with live strength meter, BCrypt hashing, and biometric login |





Mobile App
- Java  — Android SDK 24–36
- ONNX Runtime for Android  `1.17.0` — on-device ML inference

 ML Engine (MamaSheria ONNX v2.0)
- Category model — 9-class symptom classifier 
- Action model — 3-class urgency classifier: self_care / chw_review / refer_now 
- TF-IDF vectoriser — 5,000-term vocabulary built from clinical symptom data
- ICD-11 condition lookup — keyword scoring across 2,444 real conditions



 Project Structure


HealthMama/
├── app/src/main/
│   ├── java/com/example/healthmother/
│   │   ├── activities/              # Login, Onboarding, Splash
│   │   ├── engine/
│   │   │   ├── OnnxInferenceEngine.java    # TF-IDF + dual ONNX sessions
│   │   │   ├── RecommendationEngine.java   # Full clinical pipeline
│   │   │   └── knowledge/
│   │   │       ├── IcdConditionLookup.java # 2,444 ICD-11 conditions
│   │   │       ├── MlNutritionData.java    # 17-category ASAL nutrition guide
│   │   │       ├── FoodLookup.java         # FoodItem type definition
│   │   │       ├── AvoidanceLookup.java    # AvoidItem type definition
│   │   │       └── MealPlanner.java        # MealSlot type definition
│   │   ├── fragments/
│   │   │   ├── home/               # Pregnancy card + countdown
│   │   │   ├── symptoms/           # Input + results screens
│   │   │   ├── nutrition/          # Food guide display
│   │   │   ├── report/             # Health report generation
│   │   │   ├── profile/            # Patient profile
│   │   │   └── onboarding/         # Registration + password
│   │   ├── viewmodel/              # LiveData / ViewModel layer
│   │   ├── model/                  # AnalysisResult, Severity
│   │   └── utils/                  # PrefsManager, DateUtils, AppExecutors
│   ├── res/
│   │   ├── layout/                 # All XML layouts
│   │   ├── drawable/               # Icons, backgrounds, shapes
│   │   └── values/                 # Colors, styles, strings, themes
│   └── assets/ml/
│       ├── mamasheria_category.onnx          # Category classifier (840 KB)
│       ├── mamasheria_action.onnx            # Urgency classifier (239 KB)
│       ├── tfidf_vocab.json                  # 5,000-term vocabulary (550 KB)
│       ├── tfidf_params.json                 # IDF values (115 KB)
│       └── category_conditions_lookup.json  # ICD-11 conditions (671 KB)
└── app/build.gradle.kts




Getting Started

 Prerequisites

- Android Studio Hedgehog (2023.1.1) or later
- JDK 17
- Android device or emulator running API 24+
- ML model assets (see below)

 Setup

```bash
# 1. Clone the repository
git clone https://github.com/YOUR_USERNAME/HealthMama.git
cd HealthMama
```

```bash
# 2. Copy the ML model assets into the project
# Place all 5 files inside:  app/src/main/assets/ml/
#
#   mamasheria_category.onnx
#   mamasheria_action.onnx
#   tfidf_vocab.json
#   tfidf_params.json
#   category_conditions_lookup.json
```

```bash
# 3. Open in Android Studio
# File → Open → select the HealthMama folder
# Click Sync Now when prompted
```

```bash
# 4. Build and run
# Build → Clean Project
# Build → Rebuild Project
# Run → Run 'app'
```

The app will install on your connected device or emulator. No backend server is required — everything runs locally on the device.


How the Diagnosis Works


User types:  "burning urine"
      ↓
TF-IDF vectorisation  →  float[1][5002]
      ↓
Category ONNX model   →  "infectious"  (48% confidence)
Action ONNX model     →  "chw_review"
      ↓
ICD-11 keyword lookup →  "Urinary tract infection"
      ↓
RecommendationEngine
  ├─  WHAT THIS MEANS  →  UTI-specific clinical explanation
  ├─  WHAT TO DO       →  6 UTI-specific action steps
  └─  GO TO HOSPITAL   →  infectious disease red flags
      ↓
MlNutritionData
  └─  "urinary" key    →  4 foods + avoidance + 6-slot meal plan





License

This project is submitted as an academic final year project at Meru University of Science and Technology. All rights reserved by the author.



Acknowledgements

Meru University of Science and Technology
Project supervisors MR, Mwenda Gichuru
Healthcare workers supporting maternal healt



