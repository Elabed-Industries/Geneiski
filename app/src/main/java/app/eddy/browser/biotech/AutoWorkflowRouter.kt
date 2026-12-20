package app.eddy.browser.biotech

import java.util.Locale

data class AutoWorkflowPlan(
    val matchedKeywords: List<String>,
    val activatedEngines: List<String>,
    val executionTargets: List<String>, // local_autotask | python_emulator | notebook | docker | colab | kaggle | backend_sse
    val domainId: String,
    val shouldGenerateNotebook: Boolean,
    val shouldGenerateDockerBundle: Boolean,
    val shouldGeneratePythonScript: Boolean,
    val shouldQueueBackgroundTask: Boolean,
    val shouldBuildArtifactMap: Boolean,
    val summaryBanner: String,
    val suggestedJobTitle: String,
)

/**
 * Automatically inspects every prompt and attached filename for scientific or
 * execution keywords, keeping all engines/connectors hidden behind the backend
 * orchestration layer and activating the full matching workflow on demand.
 */
object AutoWorkflowRouter {

    private data class Rule(
        val id: String,
        val engineLabel: String,
        val targetTag: String?,
        val domainId: String?,
        val keywords: List<String>,
    )

    private val rules: List<Rule> = listOf(
        Rule(
            id = "omics",
            engineLabel = "Multi-Omics & Differential Expression Engine",
            targetTag = null,
            domainId = "transcriptomics",
            keywords = listOf(
                "omics", "rna", "rnaseq", "rna-seq", "deseq", "deg", "degs", "volcano",
                "gene", "expression", "log2fc", "fdr", "pathway", "gsea", "enrichment",
                "fasta", "fastq", "brca", "tp53", "egfr", "erbb2", "genomics", "variant",
                "vcf", "bam", "alignment", "proteomics", "metabolomics", "lc-ms", "lfq",
                "gc%", "gc content", "orf", "motif", "single-cell", "scrna", "seurat", "scanpy",
            ),
        ),
        Rule(
            id = "drug_discovery",
            engineLabel = "Drug Discovery, QSAR & ADMET Engine",
            targetTag = null,
            domainId = "drug_discovery",
            keywords = listOf(
                "drug", "ic50", "pic50", "ki", "ec50", "kinase", "inhibitor", "smiles",
                "admet", "pk", "lipinski", "qed", "veber", "bbb", "herg", "cyp", "solubility",
                "docking", "binding", "affinity", "pose", "plip", "qsar", "chembl", "pubchem",
                "compound", "ligand", "receptor", "molecule", "cheminformatics", "tanimoto",
                "osimertinib", "gefitinib", "erlotinib", "afatinib", "imatinib", "metformin",
            ),
        ),
        Rule(
            id = "clinical",
            engineLabel = "Clinical Trials & Biostatistics Engine",
            targetTag = null,
            domainId = "clinical",
            keywords = listOf(
                "clinical", "trial", "patient", "cohort", "survival", "kaplan", "cox",
                "hazard", "odds", "anova", "ttest", "t-test", "welch", "mann-whitney",
                "regression", "p-value", "pvalue", "fda", "pgx", "biomarker", "phase",
            ),
        ),
        Rule(
            id = "literature",
            engineLabel = "Literature Synthesis & Manuscript Studio",
            targetTag = null,
            domainId = "literature",
            keywords = listOf(
                "paper", "literature", "pubmed", "pmid", "europe pmc", "biorxiv", "arxiv",
                "review", "citation", "manuscript", "abstract", "imrad", "nature", "cell",
                "nejm", "docx", "pdf", "xlsx", "pptx", "report", "document", "draft",
            ),
        ),
        Rule(
            id = "microscopy",
            engineLabel = "OpenCV / Image QC & 300-DPI Figure Engine",
            targetTag = null,
            domainId = "microscopy",
            keywords = listOf(
                "image", "microscopy", "gel", "blot", "western", "histology", "fluorescence",
                "cell count", "otsu", "laplacian", "png", "figure", "plot", "chart", "heatmap",
                "boxplot", "scatter", "visualize", "visualization",
            ),
        ),
        Rule(
            id = "python",
            engineLabel = "Python Script & Registered CPython Runtime",
            targetTag = "python_emulator",
            domainId = null,
            keywords = listOf(
                "python", "python3", "py", ".py", "script", "emulator", "pandas",
                "numpy", "scipy", "matplotlib", "sklearn", "scikit", "code", "compute",
            ),
        ),
        Rule(
            id = "notebook",
            engineLabel = "Jupyter Notebook Builder (.ipynb v4)",
            targetTag = "notebook",
            domainId = null,
            keywords = listOf(
                "notebook", "jupyter", "ipynb", ".ipynb", "cell", "reproducible",
            ),
        ),
        Rule(
            id = "colab",
            engineLabel = "Google Colab Handoff Package",
            targetTag = "colab",
            domainId = null,
            keywords = listOf(
                "colab", "google colab", "gpu", "t4", "drive notebook",
            ),
        ),
        Rule(
            id = "kaggle",
            engineLabel = "Kaggle Kernel & Metadata Exporter",
            targetTag = "kaggle",
            domainId = null,
            keywords = listOf(
                "kaggle", "kaggel", "kernel", "kernel-metadata", "competition",
            ),
        ),
        Rule(
            id = "docker",
            engineLabel = "Automated Docker Workflow Image Builder",
            targetTag = "docker",
            domainId = null,
            keywords = listOf(
                "docker", "dockerfile", "container", "image", "compose", "docker-compose",
                "backend", "fastapi", "sandbox",
            ),
        ),
        Rule(
            id = "terminal",
            engineLabel = "Executive Terminal & Termux Bridge",
            targetTag = null,
            domainId = null,
            keywords = listOf(
                "terminal", "shell", "bash", "cli", "command", "termux", "exec", "linux",
            ),
        ),
        Rule(
            id = "autotask",
            engineLabel = "Background AutoTask & Artifact Map Orchestrator",
            targetTag = "local_autotask",
            domainId = null,
            keywords = listOf(
                "autotask", "auto task", "background", "automate", "automated", "workflow",
                "pipeline", "schedule", "queue", "job", "resume", "checkpoint", "zip",
                "bundle", "artifact map", "artifact", "lineage", "full",
            ),
        ),
    )

    fun analyze(
        prompt: String,
        attachedFileNames: List<String> = emptyList(),
        backendOnline: Boolean = false,
    ): AutoWorkflowPlan {
        val haystack = buildString {
            append(prompt.lowercase(Locale.US))
            if (attachedFileNames.isNotEmpty()) {
                append(' ')
                append(attachedFileNames.joinToString(" ").lowercase(Locale.US))
            }
        }

        val matchedRules = mutableListOf<Rule>()
        val matchedKeywords = linkedSetOf<String>()

        for (rule in rules) {
            var ruleMatched = false
            for (kw in rule.keywords) {
                val hit = if (kw.length <= 3 && kw.all { it.isLetterOrDigit() }) {
                    Regex("\\b${Regex.escape(kw)}\\b").containsMatchIn(haystack)
                } else {
                    haystack.contains(kw)
                }
                if (hit) {
                    matchedKeywords.add(kw)
                    ruleMatched = true
                }
            }
            if (ruleMatched) matchedRules.add(rule)
        }

        // File-extension auto triggers
        val exts = attachedFileNames.map { it.substringAfterLast('.', "").lowercase(Locale.US) }.toSet()
        if (exts.any { it in setOf("csv", "tsv", "xlsx") }) {
            matchedKeywords.add("tabular-qc")
        }
        if (exts.any { it in setOf("fasta", "fa", "fastq", "fq", "vcf") }) {
            matchedKeywords.add("sequence-qc")
            if (matchedRules.none { it.id == "omics" }) {
                rules.firstOrNull { it.id == "omics" }?.let { matchedRules.add(it) }
            }
        }
        if (exts.any { it in setOf("py", "ipynb") }) {
            rules.firstOrNull { it.id == "python" }?.let { if (it !in matchedRules) matchedRules.add(it) }
            rules.firstOrNull { it.id == "notebook" }?.let { if (it !in matchedRules) matchedRules.add(it) }
        }

        val engines = linkedSetOf<String>()
        engines.add("Local-First QC & Artifact Map Vault")
        matchedRules.forEach { engines.add(it.engineLabel) }

        val targets = linkedSetOf<String>()
        matchedRules.mapNotNull { it.targetTag }.forEach { targets.add(it) }
        if (backendOnline) targets.add("backend_sse")

        val hasColab = "colab" in targets
        val hasKaggle = "kaggle" in targets
        val hasDocker = "docker" in targets
        val hasNotebook = "notebook" in targets || hasColab || hasKaggle
        val hasPython = "python_emulator" in targets || hasNotebook || hasDocker
        val hasAutoTask = "local_autotask" in targets || hasDocker || hasColab || hasKaggle || hasNotebook

        if (hasNotebook) targets.add("notebook")
        if (hasPython) targets.add("python_emulator")
        if (hasAutoTask) targets.add("local_autotask")
        if (targets.isEmpty()) targets.add("local_autotask")

        val domainId = matchedRules.firstNotNullOfOrNull { it.domainId } ?: "bioinformatics"

        val titleCore = prompt.trim()
            .replace(Regex("\\s+"), " ")
            .take(44)
            .ifBlank { attachedFileNames.firstOrNull() ?: "Automated BioGen Run" }

        val bannerParts = buildList {
            add("${engines.size} hidden engine(s)")
            if (hasDocker) add("Docker")
            if (hasColab) add("Colab")
            if (hasKaggle) add("Kaggle")
            if (hasNotebook && !hasColab && !hasKaggle) add(".ipynb")
            if (hasPython && !hasNotebook && !hasDocker) add("Python")
            if (hasAutoTask && isEmpty()) add("AutoTask")
        }

        return AutoWorkflowPlan(
            matchedKeywords = matchedKeywords.take(12),
            activatedEngines = engines.toList(),
            executionTargets = targets.toList(),
            domainId = domainId,
            shouldGenerateNotebook = hasNotebook,
            shouldGenerateDockerBundle = hasDocker,
            shouldGeneratePythonScript = hasPython,
            shouldQueueBackgroundTask = hasAutoTask,
            shouldBuildArtifactMap = true,
            summaryBanner = "Auto-activated ${bannerParts.joinToString(" · ")}",
            suggestedJobTitle = titleCore,
        )
    }
}
