# Geneiski 0.7.0 — agentic science alpha

Geneiski is a local-first research assistant for Android and laptops. This is a complete **source snapshot**, upgraded from Elabed-Industries/Geneiski. It retains the upstream scientific assets, Kotlin engines, scripts/catalogs, browser, Room schema files, workflow tools and licenses; generated Gradle caches are deliberately excluded. It is not an APK, a trained foundation model, or an assertion that every bundled skill is an installed executable.

## Start on laptop (verified)

Requires Python 3.10+ and a browser. No pip dependencies for the registered CPython kernel.

```bash
python desktop/geneiski.py --serve
```

Open **http://127.0.0.1:8765**. Browser upload limit: 8 MiB. CLI supports registered input files up to 256 MiB, subject to the 25-second computation deadline. On Windows use `desktop/start.bat`; on macOS/Linux use `desktop/start.sh`. Close the terminal to stop the server.

```bash
python desktop/geneiski.py --prompt "/calc sqrt(9)+2**3"
python desktop/geneiski.py --file data.csv --prompt "Inspect dataset"
python -m unittest discover -s tests -v
```

The desktop runner defaults to the private `~/.geneiski` directory; override with `--workspace PATH`. Results, SQLite run history and downloadable run archives are real local files. The browser server is loopback-only and protects mutation endpoints with an unpredictable per-process token. Trusted code executes in a subprocess; POSIX workers have CPU, address-space, file-size and descriptor limits. Windows workers have the process timeout but not the POSIX resource controls. No arbitrary user or LLM code is executed.

Optional model synthesis on desktop: configure environment variables (`GENEISKI_LLM_ENDPOINT`, `GENEISKI_LLM_MODEL`, `GENEISKI_LLM_KEY`), then explicitly check the report-sending option in the UI or use `--allow-model`. The endpoint must be the full HTTPS OpenAI-compatible chat completions URL. Provider/model availability and pricing are not assumed. Do not commit the key or pass it in a URL. Local runs with this option off cost zero model API tokens.

## Android build (source implementation, NOT APK-verified)

Open the repository root in Android Studio, provision Java 21, Android SDK 37 and the Gradle wrapper 9.3.1. The app keeps its existing application ID for upgrade compatibility. The CPython worker uses Chaquopy 17.2.0, Python 3.11, arm64-v8a/x86_64. Build-machine Python matching the selected version may be required by Chaquopy. If targeting other ABIs, update the ABI configuration and test.

```bash
./gradlew :app:assembleDebug
./gradlew :app:testDebugUnitTest
```

The debug keystore supplied by Android tooling is used when the upstream custom debug keystore is absent. Install the generated APK only after successful build, lint, device tests and review. The current execution environment lacks Android SDK and cannot download Gradle; Android compilation, packaging, IPC behavior, account sign-in, memory pressure and device compatibility therefore remain pending.

### Account and model setup

- **Connections → Language model:** set the complete HTTPS chat-completions endpoint, provider model identifier, and API key; explicitly enable external synthesis. Keys are encrypted at rest and failures are not silently stored in plaintext. Only bounded analytical reports/reference context are sent through this connection; not raw dataset payloads.
- **Google:** the developer must add their own `app/google-services.json`, enable Google sign-in in Firebase Authentication, register the actual package/signing certificate SHA fingerprints and configure the OAuth web client ID. The upstream source did not contain google-services.json or an OAuth credential. Google sign-in uses native account selection and Firebase authentication. Colab handoff requires an authenticated account, but launching and running notebooks in Colab remains an explicit browser workflow.
- **Galaxy:** users register at their chosen Galaxy instance and obtain an API key. Verify the account via `/api/users/current`. The Connections panel can list workflows, submit an invocation against existing history/dataset IDs after explicit approval, and refresh invocation state. A successful invocation submission is not a completed result. Live Galaxy behavior and service-specific input schemas must be tested with the user's account. No silent raw-file transfer or automatic registration.
- Existing optional backend source/assets remain preserved. The upgraded chat path no longer sends raw data to an unverified backend or starts one automatically.

### Chat/workspace

Chat is the main screen. Attach data, ask a research question, or enter `/calc` and `/python` followed by a numeric expression. On-device data is streamed into bounded private storage and registered QC is executed in a dedicated Android process, with a deadline and a watchdog. The process is isolation for failure containment, not a general-purpose adversarial-code sandbox. Raw uploaded scripts cannot execute without a different reviewed execution environment. Android input limit: 256 MiB/file, 512 MiB staged input storage, 4 files/run, at most 2 MiB/file loaded in memory for eligible legacy engines; reserve disk space and stop on critical RAM pressure. Files remain private until deliberately shared; clear app storage to reset retained staged inputs (this also removes other local app data).

Open the drawer's **Workspace** for run status, real job/artifact lineage, local Python expression console, project manuscript drafting, and local ZIP creation. Reports contain input SHA-256, runtime version, elapsed time, method and numerical observations. The user can open/share local artifacts, or share a project ZIP through the installed mail client. Mail sending is not automatic. Existing document export UI is retained. Display equations use a bounded offline LaTeX→MathML subset with plain-text fallback for unsupported commands; older WebView versions need validation.

## Registered Python functions

| Task | Inputs | Outputs / limits |
|---|---|---|
| tabular_qc | CSV, TSV | Rows/columns, counts/missing/non-numeric, Welford mean/sample SD/min/max; 512 columns, 2M rows, no imputation |
| fasta_qc | nucleotide FASTA | Record count, total nucleotides, canonical GC%, ambiguous bases, min/max length |
| fastq_qc | strict four-line FASTQ | Reads/bases, Phred+33 mean, Q30%, GC excluding N; no trimming |
| pdb_qc | PDB | Atom/heteroatom records, chain/residue IDs, model count; not docking/MD |
| calculate | approved numeric Python expression | Explicit AST validation, common math functions, bounded numeric values; no imports, file operations, arbitrary code |

The original 810 skill metadata entries (91 families), 47 omics script specifications and corresponding references are retained. The Android skill catalog retrieves relevant reference metadata automatically. Only the implemented/validated registry and compatible existing engines can execute; 690 entries are explicitly external reference routes. Galaxy, Colab, Docker, and heavy packages (GROMACS, Vina, DESeq2, Scanpy, etc.) require actual runtime and data. No fabricated result or fake Python emulation is a substitute.

## Architecture

Natural-language request → input stage/size check → route + bounded skill retrieval → registered Python/eligible existing Kotlin engine → signed-in external workflow if explicitly approved → local artifact/lineage/SQLite → optional bounded model synthesis. An arithmetic-intent model planner emits a typed expression, never executable free text; CPython revalidates via AST. SQLite records route success/failure and observed latency, and orders independent eligible tasks by historical latency. Existing Room-backed local RAG is scoped to the active work, with bounded context. This is empirical routing memory, not neural fine-tuning. No raw data are sent through the new model gateway.

## Verification

See `docs/VALIDATION.md`, `docs/UPSTREAM-README.md`, and the unchanged upstream license files in the source tree. The Android changes need an actual device/Gradle validation gate before release. The Python kernel, desktop end-to-end CLI, report archives, SQLite run history, and HTTP chat server are exercised by local tests.
