# Validation and release gates

## Provenance
- Repository: https://github.com/Elabed-Industries/Geneiski
- Source tree: 787487e87899866e95a4c4da26b65758f23e4396 (main tree retrieved 2026-12-20).
- 620 original tracked blobs, 609 source blobs retrieved and individually verified with Git blob SHA. The 11 omitted blobs are machine-specific .gradle cache files, not application source. Upstream history is not included in this source archive.
- 810 skill catalog entries, 91 families. Routes: 690 external, 65 integrated, 18 statistics, 11 assistant, 9 reference, 7 qc, 5 lab, 5 studio. These counts are metadata, not claims of executability.

## Verified locally
- 11 Python unit/integration tests passed: numeric calculation, code rejection, malformed CSV and FASTQ rejection, tabular mean/SD/missing count, FASTA QC, Phred+33 metrics, PDB inventory, desktop run history, report ZIP and route stats.
- Desktop end-to-end CLI: sqrt(9) + 2**3 = 11.0, real CPython 3.12.16 on validation host.
- Desktop HTTP integration: loopback HTML, authenticated POST, synthetic CSV upload, correct mean, ZIP signature/download, unauthenticated mutation rejected.
- ZIP archive verified against packaged entries; source is not a signed release.
- Synthetic fixtures are test data only and are not experimental measurements.

## Not verified / release blockers
- Android SDK 37 absent here and Gradle wrapper distribution download was blocked (network unreachable). No APK build, Kotlin compilation, emulator/device test, benchmark or production security audit was completed.
- Google account auth, Galaxy listing and invocation, configurable LLM gateway, embedded Android CPython IPC and WebView MathML are source-level implementations requiring configured credentials and device/integration tests.
- Android RAM and disk handling are bounded safeguards, not a guarantee of no process termination on memory-constrained devices.
- No automatic Colab runtime launch or automated email delivery; explicit user handoff only.
- Existing Kotlin scientific engines need dataset-specific scientific validation, including controls, experimental design, statistical assumptions and biological applicability.
- The registered kernel is intentionally not a general arbitrary-script engine; untrusted generated code does not run. Laptop/Docker/remote scientific environments with installed packages and a separately reviewed policy are needed for advanced analyses.
- No token savings percentage claimed. The architecture reduces payload size and bypasses model calls for deterministic tasks; costs and savings must be benchmarked by selected provider.

## Release gate checklist
1. Build Android using SDK 37, JDK 21 and Gradle 9.3.1. Compile Kotlin, run lint and tests; resolve any upstream dependency or resource mismatch.
2. Verify worker cancellation, process death, timeout, malformed files, attachment size limits, RAM telemetry, process relaunch and persisted job status on low-RAM ARM64 devices.
3. Configure Google project OAuth and verify account sign-in/out, Galaxy sandbox account and provider API with non-sensitive fixtures.
4. Test scientific workflows on known validation datasets, compare against trusted software. Record accession, version, provenance, parameters, controls and uncertainty.
5. Review project archive contents and use chooser/email sharing intentionally. Confirm no cross-project leakage.
6. Audit legacy browser/terminal code and dependencies before distributing the APK.

## Official implementation references
- Chaquopy Gradle and supported versions: https://chaquo.com/chaquopy/doc/current/android.html and https://chaquo.com/chaquopy/doc/current/versions.html
- Firebase Google authentication: https://firebase.google.com/docs/auth/android/google-signin
- Galaxy account/API: https://bioblend.readthedocs.io/en/latest/api_docs/galaxy/docs.html
