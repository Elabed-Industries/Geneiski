# Geneiski v3.1 — Guided Analysis

This corrects the start of the v3 desktop flow: the user does not have to know the
file type within supported CSV/TSV tables or choose an inferential test up front.

## Launch
Unzip this patch and your Geneiski 0.7.0 archive. It also applies above the
previous v1, v2 or v3 patch. In this patch directory execute:
    python apply_patch.py "PATH/TO/Geneiski" --check
    python apply_patch.py "PATH/TO/Geneiski"
In the Geneiski directory:
    python desktop/geneiski.py --serve
Open http://127.0.0.1:8765/analysis-guide (or the link on the chat homepage).
Upload the included synthetic matrix.csv. Use Inspect, review the suggested
plan and click Approve and run locally. The equivalent chat command is /inspect.

## What changed
- Local content-based recognition of a potential feature-by-sample matrix, a
  two-group table, or an unclassified table. Structural labels are candidates,
  not confirmation of RNA-seq, proteomics, metabolomics, raw counts, or normalization.
- Inspection alone never runs inference. Suggests compatible workflows and shows
  missing design questions. For simple two-group data it can prefill column names
  and labels, but independent versus paired is still an explicit user choice.
- Optional separate Mistral planning button asks permission and sends only a
  redacted table fingerprint: shape, structural category and allowed actions.
  It never sends cell data, column names, filenames or previous messages for planning.
  The provider may select a compatible plan or request clarification, not provide
  executable code. Review and run remain separate. Provider errors fall back locally.
- Exploratory matrix QC computes per-measurement totals, means, SDs and zero
  fractions. Keeps prior descriptive table analysis, declared Welch or paired
  tests, SVG, manuscript draft, JSON output, design.json for reproduction, ZIP and
  a local email draft. No email or external workflow is executed.
- Trusted registered Python only. Arbitrary model-generated code and production
  omics inference are not enabled. This does not run DESeq2, identify sequencing
  assays from raw files, determine pairings, or certify scientific assumptions.

Run local tests with:
    python -m unittest -v test_guide.py test_v3.py
Process execution and archive output were tested locally. Android, Docker runtime,
and live Mistral are not verified. To enable the provider configure
MISTRAL_API_KEY or the existing Geneiski provider variables. External synthesis
is optional and separate from planning. This is a desktop patch, not an APK.

Methods references:
- https://www.bioconductor.org/packages/release/bioc/vignettes/DESeq2/inst/doc/DESeq2.html
- https://docs.mistral.ai/inference/conversations/structured-output
