# STARK BioGen (Android)

Native Kotlin & Jetpack Compose bioinformatics, biomedical literature, and scientific synthesis platform.

## Key Capabilities

- **On-Device Science Engine (`OnDeviceScienceEngine`)**:
  - Deterministic tabular CSV/TSV cleaning, deduplication, median/mode imputation, zero-variance column filtering, 1.5× IQR outlier audit, descriptive statistics, and Welch's t-test via Apache Commons Math.
  - Quantitative bio-image quality & morphology metrics (Laplacian focus variance, intensity quantiles, Otsu thresholding, connected-component cell counting, Sobel edge density, and modality classification).
  - High-resolution (1800×1200) PNG chart export via zero-permission `MediaStore` and internal `FileProvider` project ZIP packaging (`01_cleaned_data/`, `02_hd_figures/`, `03_manuscript_report/`, `04_analysis_summary/`).
- **Firebase AI Logic Synthesis**:
  - Integrated with Firebase AI Logic (`Firebase.ai`) and App Check for structured scientific synthesis, manuscript generation, and interactive terminal assistance with automatic model failover.
- **Live Biomedical APIs (`BioApis`)**:
  - Real-time queries to Europe PMC, ClinicalTrials.gov v2, PubChem, Ensembl, UniProt, STRING, and OpenTargets.
- **Adaptive Material 3 UI & Integrated Web/Terminal Workbench**:
  - Project drawer, guided pipeline modes, artifact inspection cards, manuscript studio, ZIP exporter, and an embedded research browser/terminal workspace.

## Build & Configuration

- **Framework**: Android (Kotlin, Jetpack Compose, Material 3, Gradle Kotlin DSL)
- **Package / Application ID**: `com.aistudio.starkbiogen.kxmprq`
- **Firebase Configuration**: `app/google-services.json` and `app/src/main/res/values/firebase_applet_config.xml`
- **Optional Environment Overrides**: Copy `.env.example` keys into AI Studio Secrets if connecting an external ADMET/Docker backend or SMTP relay.