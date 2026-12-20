package app.eddy.browser.biotech

import java.util.Locale

enum class PipelineNodeCategory(val label: String) {
    INGEST("Ingest"),
    QC("Data QC"),
    ANALYSIS("Analysis"),
    REASONING("Reasoning"),
    VISUALIZE("Figure"),
    EXPORT("Export"),
}

data class PipelineNode(
    val id: String,
    val stepNumber: Int,
    val title: String,
    val subtitle: String,
    val category: PipelineNodeCategory,
    val status: String = "COMPLETED", // COMPLETED | RUNNING | PENDING | FAILED
    val col: Int,
    val row: Int,
    val durationMs: Int = 0,
    val reasoningMarkdown: String,
    val pythonCode: String,
    val rCode: String = "",
)

data class PipelineEdge(
    val fromId: String,
    val toId: String,
    val label: String = "",
)

data class PipelineGraph(
    val id: String,
    val title: String,
    val domain: String,
    val summary: String,
    val nodes: List<PipelineNode>,
    val edges: List<PipelineEdge>,
)

/**
 * Synthesizes multi-step biomedical workflow DAGs complete with step-by-step
 * scientific reasoning and runnable Python/R analysis code for every node.
 */
object WorkflowGraphBuilder {

    fun presetGraphs(): List<PipelineGraph> = listOf(
        buildEgfrKinaseGraph(),
        buildRnaSeqGraph(),
        buildSequenceQcGraph(),
    )

    fun buildEgfrKinaseGraph(): PipelineGraph = PipelineGraph(
        id = "graph_egfr_sar",
        title = "EGFR Kinase Inhibitor SAR Pipeline",
        domain = "Drug Discovery",
        summary = "End-to-end IC50/pIC50 cleaning, Welch hypothesis testing, Lipinski/ADMET reasoning, 300-DPI visualization, and reproducible export.",
        nodes = listOf(
            PipelineNode(
                id = "n_ingest",
                stepNumber = 1,
                title = "Dataset Ingest",
                subtitle = "sample_egfr_ic50.csv · 12 rows",
                category = PipelineNodeCategory.INGEST,
                col = 0,
                row = 1,
                durationMs = 110,
                reasoningMarkdown = """
                    **Why start with adaptive schema ingestion?**
                    Before computing potency statistics, we verify column types (`IC50_nM`, `pIC50`, `MW`, `cLogP`, `TPSA`) and choose an optimal memory tier (`in_memory_optimized` for small screening tables, chunked streaming or SQLite WAL spill for large HTS decks).
                """.trimIndent(),
                pythonCode = """
                    import pandas as pd
                    df = pd.read_csv('sample_egfr_ic50.csv')
                    print(df.shape)
                    print(df.head(5))
                """.trimIndent(),
                rCode = """
                    library(readr)
                    df <- read_csv("sample_egfr_ic50.csv")
                    dim(df); head(df, 5)
                """.trimIndent(),
            ),
            PipelineNode(
                id = "n_qc",
                stepNumber = 2,
                title = "Mandatory QC & Clean",
                subtitle = "Deduplicate & impute NA",
                category = PipelineNodeCategory.QC,
                col = 1,
                row = 0,
                durationMs = 180,
                reasoningMarkdown = """
                    **Detected QC issues & rationale**
                    - Duplicate `Gefitinib` row would bias reversible mean potency downward if left in.
                    - `Rociletinib` has `IC50_nM = NA`; rather than dropping a covalent lead, we retain it for `pIC50` analysis (`7.67`) or impute using `10^(9 - pIC50)`.
                    - Deduplication is performed *before* hypothesis testing to preserve valid degrees of freedom.
                """.trimIndent(),
                pythonCode = """
                    import pandas as pd
                    df = pd.read_csv('sample_egfr_ic50.csv').drop_duplicates(subset=['Compound'])
                    missing = df['IC50_nM'].isna()
                    df.loc[missing, 'IC50_nM'] = 10 ** (9 - df.loc[missing, 'pIC50'])
                    print(f"Cleaned rows: {len(df)}, imputed: {missing.sum()}")
                """.trimIndent(),
                rCode = """
                    library(dplyr)
                    df_clean <- df %>%
                      distinct(Compound, .keep_all = TRUE) %>%
                      mutate(IC50_nM = ifelse(is.na(IC50_nM), 10^(9 - pIC50), IC50_nM))
                """.trimIndent(),
            ),
            PipelineNode(
                id = "n_admet",
                stepNumber = 3,
                title = "ADMET & Ro5 Filter",
                subtitle = "Lipinski + Veber + CNS",
                category = PipelineNodeCategory.ANALYSIS,
                col = 1,
                row = 2,
                durationMs = 140,
                reasoningMarkdown = """
                    **Medicinal chemistry triage logic**
                    - **Lipinski Ro5**: `MW <= 500`, `cLogP <= 5`, `HBD <= 5`, `TPSA` check via Veber (`<= 140 Å²`).
                    - **CNS penetration hint**: `TPSA < 90 Å²` favors blood-brain barrier permeability for brain-metastatic NSCLC targets.
                    - **Covalent flag**: Acrylamide warheads (`Afatinib`, `Osimertinib`, `Lazertinib`) merit selectivity profiling vs off-target kinases.
                """.trimIndent(),
                pythonCode = """
                    # Quick potency summary in embedded emulator
                    print(mean([7.92, 9.30, 8.22, 8.77, 8.82, 7.67, 7.04]))
                    print(median([7.92, 9.30, 8.22, 8.77, 8.82, 7.67, 7.04]))
                    print(std([7.92, 9.30, 8.22, 8.77, 8.82, 7.67, 7.04]))
                """.trimIndent(),
                rCode = """
                    df_clean <- df_clean %>%
                      mutate(ro5_pass = (MW <= 500 & cLogP <= 5 & HBD <= 5),
                             cns_like = (TPSA < 90))
                """.trimIndent(),
            ),
            PipelineNode(
                id = "n_stats",
                stepNumber = 4,
                title = "Welch Class Test",
                subtitle = "Covalent vs Reversible pIC50",
                category = PipelineNodeCategory.REASONING,
                col = 2,
                row = 1,
                durationMs = 220,
                reasoningMarkdown = """
                    **Statistical test selection**
                    We select **Welch's unequal-variance t-test** instead of Student's t-test because covalent and reversible EGFR inhibitors have unequal group sizes and variance (`Vandetanib` outlier pulls reversible spread wide).
                    - Always pair raw p-value with **effect size** (mean ΔpIC50) and non-parametric sensitivity (Mann-Whitney U).
                """.trimIndent(),
                pythonCode = """
                    from scipy import stats
                    cov = [7.92, 9.30, 8.22, 8.77, 8.82, 7.67, 7.04]
                    rev = [7.48, 8.70, 7.97, 6.30]
                    t_stat, p_val = stats.ttest_ind(cov, rev, equal_var=False)
                    print(f"Welch t={t_stat:.3f}, p={p_val:.4f}")
                """.trimIndent(),
                rCode = """
                    t.test(pIC50 ~ Class, data = df_clean, var.equal = FALSE)
                """.trimIndent(),
            ),
            PipelineNode(
                id = "n_viz",
                stepNumber = 5,
                title = "300-DPI SAR Figure",
                subtitle = "Potency & TPSA scatter",
                category = PipelineNodeCategory.VISUALIZE,
                col = 3,
                row = 0,
                durationMs = 260,
                reasoningMarkdown = """
                    **Publication figure design**
                    Rank compounds by `pIC50` horizontally so labels remain readable, color-code covalent vs reversible scaffolds with high-contrast colorblind-safe hues, and annotate sub-10 nM (`pIC50 >= 8.0`) reference threshold.
                """.trimIndent(),
                pythonCode = """
                    import matplotlib.pyplot as plt
                    df_s = df.sort_values('pIC50', ascending=True)
                    plt.figure(figsize=(8, 4.5), dpi=300)
                    plt.barh(df_s['Compound'], df_s['pIC50'], color='#D97757')
                    plt.axvline(8.0, linestyle='--', color='#4ADE80', label='10 nM threshold')
                    plt.xlabel('pIC50'); plt.tight_layout()
                    plt.savefig('egfr_pic50_300dpi.png', dpi=300)
                """.trimIndent(),
                rCode = """
                    library(ggplot2)
                    ggplot(df_clean, aes(reorder(Compound, pIC50), pIC50, fill = Class)) +
                      geom_col() + coord_flip() + geom_hline(yintercept = 8.0, linetype = "dashed")
                """.trimIndent(),
            ),
            PipelineNode(
                id = "n_export",
                stepNumber = 6,
                title = "Bundle & Artifact Map",
                subtitle = ".ipynb + Docker + Manifest",
                category = PipelineNodeCategory.EXPORT,
                col = 3,
                row = 2,
                durationMs = 190,
                reasoningMarkdown = """
                    **Reproducibility guarantee**
                    Packages the cleaned dataset, `run_pipeline.py`, Colab/Kaggle `.ipynb` notebook, `Dockerfile`, and `artifact_manifest.json` lineage graph into one offline ZIP persisted in Room.
                """.trimIndent(),
                pythonCode = """
                    import json
                    manifest = {"pipeline": "egfr_sar", "steps": 6, "qc": "passed", "target": "docker_colab_kaggle"}
                    print(json.dumps(manifest, indent=2))
                """.trimIndent(),
            ),
        ),
        edges = listOf(
            PipelineEdge("n_ingest", "n_qc", "raw CSV"),
            PipelineEdge("n_ingest", "n_admet", "descriptors"),
            PipelineEdge("n_qc", "n_stats", "clean table"),
            PipelineEdge("n_admet", "n_stats", "Ro5 flags"),
            PipelineEdge("n_stats", "n_viz", "ΔpIC50, p"),
            PipelineEdge("n_stats", "n_export", "summary JSON"),
        ),
    )

    fun buildRnaSeqGraph(): PipelineGraph = PipelineGraph(
        id = "graph_rnaseq_deg",
        title = "Bulk RNA-seq Differential Expression",
        domain = "Transcriptomics",
        summary = "Housekeeping normalization check, Volcano FDR gating, apoptosis/proliferation pathway reasoning, and figure export.",
        nodes = listOf(
            PipelineNode(
                id = "r_ingest",
                stepNumber = 1,
                title = "Counts Table Load",
                subtitle = "sample_rnaseq_de.csv · 14 genes",
                category = PipelineNodeCategory.INGEST,
                col = 0,
                row = 1,
                durationMs = 95,
                reasoningMarkdown = "**Input validation**: Confirm `Control_Mean`, `Treated_Mean`, `Log2FC`, `PValue`, and `FDR` columns are numeric and finite before thresholding.",
                pythonCode = "import pandas as pd\ndf = pd.read_csv('sample_rnaseq_de.csv')\nprint(df.shape)\nprint(df.head(6))",
                rCode = "de <- read.csv('sample_rnaseq_de.csv')\nstr(de)",
            ),
            PipelineNode(
                id = "r_qc",
                stepNumber = 2,
                title = "Housekeeping Check",
                subtitle = "GAPDH & ACTB stability",
                category = PipelineNodeCategory.QC,
                col = 1,
                row = 0,
                durationMs = 130,
                reasoningMarkdown = "**Normalization sanity**: `GAPDH` (`Log2FC = 0.00`) and `ACTB` (`Log2FC = -0.01`) remain unchanged, indicating library-size normalization succeeded with no gross technical skew.",
                pythonCode = "print(mean([-0.00, -0.01]))\nprint(abs(-0.01))",
                rCode = "subset(de, Gene %in% c('GAPDH', 'ACTB'))",
            ),
            PipelineNode(
                id = "r_deg",
                stepNumber = 3,
                title = "Volcano FDR Gating",
                subtitle = "|Log2FC| >= 1.0 & FDR <= 0.05",
                category = PipelineNodeCategory.ANALYSIS,
                col = 1,
                row = 2,
                durationMs = 160,
                reasoningMarkdown = "**Biostatistical threshold**: Dual gating prevents tiny-effect statistically significant genes from dominating follow-up assays while controlling false discovery rate under Benjamini-Hochberg (`q <= 0.05`).",
                pythonCode = "sig = df[(df['Log2FC'].abs() >= 1.0) & (df['FDR'] <= 0.05)]\nprint(f'Significant DEGs: {len(sig)}')\nprint(sig.sort_values('Log2FC')[['Gene','Log2FC','FDR']])",
                rCode = "sig <- subset(de, abs(Log2FC) >= 1.0 & FDR <= 0.05)\nnrow(sig)",
            ),
            PipelineNode(
                id = "r_reason",
                stepNumber = 4,
                title = "Pathway Reasoning",
                subtitle = "TP53 axis vs Cell Cycle",
                category = PipelineNodeCategory.REASONING,
                col = 2,
                row = 1,
                durationMs = 210,
                reasoningMarkdown = """
                    **Mechanistic interpretation**
                    - **Activated**: `CDKN1A` (`+2.50`), `BAX` (`+1.55`), `CASP3` (`+1.54`), `TP53` (`+1.37`) → classic p53-mediated cell-cycle arrest & intrinsic apoptosis induction.
                    - **Suppressed**: `MKI67` (`-2.03`), `BIRC5` (`-1.92`), `EGFR` (`-1.87`), `MYC` (`-1.72`) → strong collapse in proliferation and anti-apoptotic signaling.
                """.trimIndent(),
                pythonCode = "print('Up mean Log2FC:', mean([2.50, 1.55, 1.54, 1.37]))\nprint('Down mean Log2FC:', mean([-2.03, -1.92, -1.87, -1.72]))",
                rCode = "table(ifelse(sig${'$'}Log2FC > 0, 'Up', 'Down'))",
            ),
            PipelineNode(
                id = "r_plot",
                stepNumber = 5,
                title = "Volcano Plot 300-DPI",
                subtitle = "Highlight top drivers",
                category = PipelineNodeCategory.VISUALIZE,
                col = 3,
                row = 1,
                durationMs = 240,
                reasoningMarkdown = "**Visual clarity**: Plotting `-log10(FDR)` against `Log2FC` immediately separates p53/apoptosis responders (right) from proliferation/RTK targets (left).",
                pythonCode = "import numpy as np, matplotlib.pyplot as plt\nplt.scatter(df['Log2FC'], -np.log10(df['FDR']))\nplt.axvline(1, ls='--'); plt.axvline(-1, ls='--')\nplt.axhline(-np.log10(0.05), ls='--')\nplt.savefig('volcano_300dpi.png', dpi=300)",
                rCode = "ggplot(de, aes(Log2FC, -log10(FDR))) + geom_point() + theme_minimal()",
            ),
        ),
        edges = listOf(
            PipelineEdge("r_ingest", "r_qc", "controls"),
            PipelineEdge("r_ingest", "r_deg", "DE table"),
            PipelineEdge("r_qc", "r_reason", "QC pass"),
            PipelineEdge("r_deg", "r_reason", "DEGs"),
            PipelineEdge("r_reason", "r_plot", "top genes"),
        ),
    )

    fun buildSequenceQcGraph(): PipelineGraph = PipelineGraph(
        id = "graph_fasta_qc",
        title = "BRCA1 & TP53 Sequence QC Pipeline",
        domain = "Bioinformatics",
        summary = "Multi-FASTA parsing, GC% & ORF integrity checks, variant domain reasoning, and reproducible script export.",
        nodes = listOf(
            PipelineNode(
                id = "s_ingest",
                stepNumber = 1,
                title = "FASTA Parser",
                subtitle = "sample_brca1_tp53.fasta",
                category = PipelineNodeCategory.INGEST,
                col = 0,
                row = 0,
                durationMs = 70,
                reasoningMarkdown = "**Sequence validation**: Split multi-FASTA records by `>` headers and reject non-IUPAC characters before computing composition.",
                pythonCode = "print(gc_content('ATGGATTTATCTGCTCTTCGCGTTGAAGAAGTACAAAATGTCATTAATGCT'))",
            ),
            PipelineNode(
                id = "s_gc",
                stepNumber = 2,
                title = "GC% & Reverse Comp",
                subtitle = "Coding-region composition",
                category = PipelineNodeCategory.QC,
                col = 1,
                row = 0,
                durationMs = 110,
                reasoningMarkdown = "**Expected range**: Human protein-coding exons normally sit within **40–60% GC**. Extreme drift signals contamination, adapter retention, or low-complexity repeats.",
                pythonCode = "print(gc_content('ATGGAGGAGCCGCAGTCAGATCCTAGCGTCGAGCCCCCTCTGAGTCAG'))\nprint(rev_comp('ATGGATTTATCTGCTCTTCG'))",
            ),
            PipelineNode(
                id = "s_reason",
                stepNumber = 3,
                title = "Domain & Variant Note",
                subtitle = "RING & DNA-binding domains",
                category = PipelineNodeCategory.REASONING,
                col = 2,
                row = 0,
                durationMs = 150,
                reasoningMarkdown = "**Functional hotspot mapping**: `NM_007294.4` spans BRCA1 RING/BRCT E3 ligase region; `NM_000546.6` covers TP53 DNA-binding domain where somatic missense mutations frequently impair transactivation.",
                pythonCode = "print(len('ATGGAGGAGCCGCAGTCAGATCCTAGCGTCGAGCCCCCTCTGAGTCAG'))",
            ),
        ),
        edges = listOf(
            PipelineEdge("s_ingest", "s_gc", "records"),
            PipelineEdge("s_gc", "s_reason", "GC%, rev-comp"),
        ),
    )

    /** Synthesizes a live node-based workflow graph directly from any Work prompt or message. */
    fun buildGraphFromPrompt(
        prompt: String,
        workflowSteps: List<WorkflowStepUi> = emptyList(),
        attachedFiles: List<String> = emptyList(),
    ): PipelineGraph {
        val plan = AutoWorkflowRouter.analyze(prompt, attachedFiles)
        val slugTitle = prompt.trim().take(42).ifBlank { "Custom Biomedical Workflow" }
        val datasetName = attachedFiles.firstOrNull() ?: if (plan.domainId == "transcriptomics") "sample_rnaseq_de.csv" else "sample_egfr_ic50.csv"

        if (workflowSteps.size >= 3) {
            val nodes = workflowSteps.take(6).mapIndexed { idx, step ->
                val cat = when {
                    step.title.contains("clean", true) || step.title.contains("qc", true) -> PipelineNodeCategory.QC
                    step.title.contains("plot", true) || step.title.contains("fig", true) || step.title.contains("viz", true) -> PipelineNodeCategory.VISUALIZE
                    step.title.contains("ai", true) || step.title.contains("synth", true) || step.title.contains("reason", true) -> PipelineNodeCategory.REASONING
                    step.title.contains("export", true) || step.title.contains("zip", true) -> PipelineNodeCategory.EXPORT
                    idx == 0 -> PipelineNodeCategory.INGEST
                    else -> PipelineNodeCategory.ANALYSIS
                }
                PipelineNode(
                    id = "w_${idx}_${step.id}",
                    stepNumber = step.stepNumber.coerceAtLeast(idx + 1),
                    title = step.title.take(24),
                    subtitle = step.subtitle.take(30),
                    category = cat,
                    status = step.status.uppercase(Locale.US).ifBlank { "COMPLETED" },
                    col = idx / 2,
                    row = if (idx % 2 == 0) 0 else 2,
                    durationMs = step.durationMs,
                    reasoningMarkdown = """
                        **${step.title}**
                        ${step.detail.ifBlank { step.subtitle }}

                        - **Matched Keywords**: ${plan.matchedKeywords.joinToString(", ").ifBlank { "general-qc" }}
                        - **Activated Hidden Engines**: ${plan.activatedEngines.joinToString("; ")}
                    """.trimIndent(),
                    pythonCode = NotebookAndDockerExporter.buildPythonPipelineScript(
                        title = slugTitle,
                        prompt = prompt,
                        datasetFileName = datasetName,
                        matchedKeywords = plan.matchedKeywords,
                    ).lines().take(24).joinToString("\n"),
                )
            }
            val edges = nodes.zipWithNext { a, b -> PipelineEdge(a.id, b.id, "next") }
            return PipelineGraph(
                id = "graph_work_${System.currentTimeMillis()}",
                title = slugTitle,
                domain = plan.domainId.replace('_', ' ').replaceFirstChar { it.uppercase() },
                summary = plan.summaryBanner,
                nodes = nodes,
                edges = edges,
            )
        }

        // Dynamic DAG tailored to the prompt keywords
        val nodes = listOf(
            PipelineNode(
                id = "p_ingest",
                stepNumber = 1,
                title = "Input & Auto-Route",
                subtitle = datasetName,
                category = PipelineNodeCategory.INGEST,
                col = 0,
                row = 1,
                reasoningMarkdown = "**Auto-Activated Plan**: ${plan.summaryBanner}\n\nMatched keywords: `${plan.matchedKeywords.joinToString(", ").ifBlank { "auto-qc" }}`.",
                pythonCode = "import pandas as pd\ndf = pd.read_csv('$datasetName')\nprint(df.shape)",
            ),
            PipelineNode(
                id = "p_qc",
                stepNumber = 2,
                title = "Deterministic QC",
                subtitle = "Outliers, dups & RAM tier",
                category = PipelineNodeCategory.QC,
                col = 1,
                row = 0,
                reasoningMarkdown = "**Why run local QC first?**\nCleans missing values and duplicates deterministically on-device before any statistical test or LLM call—preventing token waste and biased inference.",
                pythonCode = "import pandas as pd\ndf = pd.read_csv('$datasetName').drop_duplicates()\nprint(df.describe())",
            ),
            PipelineNode(
                id = "p_reason",
                stepNumber = 3,
                title = "Hypothesis & Reasoning",
                subtitle = plan.domainId.replace('_', ' '),
                category = PipelineNodeCategory.REASONING,
                col = 1,
                row = 2,
                reasoningMarkdown = "**Analysis Strategy for:** _\"$slugTitle\"_\n\n- Engines wired silently: ${plan.activatedEngines.joinToString(", ")}\n- Targets: ${plan.executionTargets.joinToString(", ")}",
                pythonCode = "print(mean([7.92, 8.70, 9.30, 8.22]))\nprint(median([7.92, 8.70, 9.30, 8.22]))",
            ),
            PipelineNode(
                id = "p_export",
                stepNumber = 4,
                title = "Code & Bundle Export",
                subtitle = ".py + .ipynb + Docker",
                category = PipelineNodeCategory.EXPORT,
                col = 2,
                row = 1,
                reasoningMarkdown = "**Zero-friction reproducibility**: Exports this exact node graph's Python pipeline, Colab/Kaggle `.ipynb` notebook, and Docker bundle ZIP straight into your Artifact Map.",
                pythonCode = NotebookAndDockerExporter.buildPythonPipelineScript(
                    title = slugTitle,
                    prompt = prompt,
                    datasetFileName = datasetName,
                    matchedKeywords = plan.matchedKeywords,
                ).lines().take(28).joinToString("\n"),
            ),
        )
        return PipelineGraph(
            id = "graph_prompt_${slugTitle.hashCode()}",
            title = slugTitle,
            domain = plan.domainId.replace('_', ' ').replaceFirstChar { it.uppercase() },
            summary = plan.summaryBanner,
            nodes = nodes,
            edges = listOf(
                PipelineEdge("p_ingest", "p_qc", "dataset"),
                PipelineEdge("p_ingest", "p_reason", "context"),
                PipelineEdge("p_qc", "p_export", "clean data"),
                PipelineEdge("p_reason", "p_export", "findings"),
            ),
        )
    }
}
