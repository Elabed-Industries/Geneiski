package app.eddy.browser.biotech

/** Small policy router. Skill matches cannot authorize execution or network use. */
internal object LocalFirstRouting {
    data class Decision(val mode: String, val reason: String, val expression: String? = null)
    private val formats = mapOf(
        "csv" to "table", "tsv" to "table", "fa" to "fasta", "fasta" to "fasta", "fna" to "fasta",
        "fq" to "fastq", "fastq" to "fastq", "pdb" to "pdb"
    )
    private val explicit = mapOf("table" to listOf("tabular qc", "table qc", "csv qc", "missing values", "describe columns", "فحص الجدول"),
        "fasta" to listOf("fasta qc", "fasta quality", "fasta lengths", "فحص fasta"),
        "fastq" to listOf("fastq qc", "read quality", "q30", "phred", "فحص fastq"),
        "pdb" to listOf("pdb qc", "count atoms", "chain count", "فحص pdb"))
    private val qc = listOf("quality check", "quality control", "inspect", "check", "profile", "qc", "describe", "overview", "فحص", "وصف", "راجع")
    private val explain = listOf("interpret", "explain", "summarize", "summarise", "discuss", "اشرح", "فسر", "لخص")
    private val external = listOf("docking","design","protein engineering","sequence generation","molecular dynamics","deseq2","alignment",
        "assembly","fastqc","variant calling","trim reads","single cell","scanpy","gromacs","alphafold","primer","mtt","ic50",
        "anova","regression","welch","volcano","kaplan","survival","permanova","manhattan","stouffer","mofa","snf","deconvolution","impute","t test")
    private val negative = listOf("don't", "dont", "do not", "without running", "no analysis", "never", "بدون تشغيل", "لا تحلل", "ما تحللش")
    private val expression = Regex("""[()\d+\-*/%. \t]{1,120}""")
    private fun tokens(text: String) = " " + java.text.Normalizer.normalize(text.lowercase(), java.text.Normalizer.Form.NFKC)
        .replace(Regex("""[أإآٱ]"""), "ا").replace("ى", "ي").replace("ة", "ه")
        .replace(Regex("""\p{M}+"""), "").replace(Regex("""[^\p{L}\p{N}]+"""), " ").trim() + " "
    private fun has(n: String, choices: List<String>) = choices.any { n.contains(tokens(it)) }
    fun choose(prompt: String, names: List<String>, allowModel: Boolean): Decision {
        val text = prompt.trim()
        val n = tokens(text)
        val command = Regex("""^/(calc|python)(\s+|$)""", RegexOption.IGNORE_CASE)
        if (command.containsMatchIn(text)) {
            val arg = text.replaceFirst(command, "").trim()
            return if (arg.isEmpty()) Decision("needs_input", "provide_expression") else Decision("local", "explicit_calculation", arg)
        }
        val guidedCommand = Regex("""^/(inspect|analyze)(\s+|$)""", RegexOption.IGNORE_CASE)
        if (guidedCommand.containsMatchIn(text)) {
            return if (names.isEmpty()) Decision("needs_input", "attach_supported_data")
            else if (names.any { formats[it.substringAfterLast('.', "").lowercase()] == "table" }) Decision("guided", "explicit_guided_analysis")
            else Decision("needs_input", "task_input_mismatch")
        }
        if (has(n, negative)) return Decision("needs_input", "no_automatic_execution")
        if (has(n, external)) return Decision("needs_runtime", "method_not_in_local_allowlist")
        val arithmetic = text.replaceFirst(Regex("""^(calculate|compute|evaluate)\s+""", RegexOption.IGNORE_CASE), "")
        if (expression.matches(arithmetic) && arithmetic.any { it.isDigit() } &&
            (arithmetic != text || arithmetic.any { it in "+-*/%" }))
            return Decision("local", "numeric_expression", arithmetic)
        val wanted = explicit.filterValues { has(n,it) }.keys
        if (names.isNotEmpty()) {
            val found = names.map { formats[it.substringAfterLast('.', "").lowercase()] }
            if (found.any { it == null }) return Decision("needs_input","unsupported_attachment_format")
            if (wanted.isNotEmpty() && found.filterNotNull().toSet() != wanted) return Decision("needs_input","task_input_mismatch")
            if (text.isNotEmpty() && wanted.isEmpty() && !has(n, qc+explain)) return Decision("needs_input","ambiguous_attachment_request")
            return if (allowModel && has(n,explain)) Decision("hybrid","opted_in_report_explanation")
            else Decision("local","registered_local_qc")
        }
        if (wanted.isNotEmpty() || (has(n,qc) && has(n,listOf("file","data","dataset","csv","tsv","fasta","fastq","pdb","جدول","ملف","بيانات"))))
            return Decision("needs_input","attach_supported_data")
        if (has(n,listOf("previous result","last run","prior analysis","النتيجه السابقه")))
            return Decision("memory","local_result_retrieval")
        return if (allowModel) Decision("cloud","external_assistance") else Decision("needs_input","no_local_match")
    }
}
