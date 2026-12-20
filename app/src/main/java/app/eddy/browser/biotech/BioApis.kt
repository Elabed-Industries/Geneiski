package app.eddy.browser.biotech

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.roundToInt

data class VerifiedCitation(
    val title: String,
    val subtitle: String,
    val url: String,
    val badge: String,
)

data class ToolOutput(
    val summary: String,
    val payload: String,
    val citations: List<VerifiedCitation> = emptyList(),
)

/**
 * Keyless live biomedical REST/GraphQL client used by the autonomous Biotech Agent.
 * Connects directly to Europe PMC, PubMed E-utilities, Ensembl, UniProt, STRING,
 * Open Targets, and PubChem PUG REST.
 */
object BioApis {
    private const val UA = "STARK-BioGen-Eddy/2.0 (Android Biotech Browser)"
    private const val TIMEOUT_MS = 14_000

    suspend fun searchLiterature(query: String, source: String = "europepmc", limit: Int = 5): ToolOutput =
        withContext(Dispatchers.IO) {
            val cleanQuery = query.trim()
            if (cleanQuery.isEmpty()) return@withContext ToolOutput("Empty query", "No query provided.")
            val n = limit.coerceIn(1, 8)
            val usePubMed = source.equals("pubmed", ignoreCase = true)
            if (usePubMed) searchPubMed(cleanQuery, n) else searchEuropePmc(cleanQuery, n)
        }

    private fun searchEuropePmc(query: String, limit: Int): ToolOutput {
        val enc = URLEncoder.encode(query, "UTF-8")
        val url = "https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=$enc&format=json&resultType=lite&pageSize=$limit"
        val raw = httpGet(url) ?: return ToolOutput("Europe PMC unavailable", "Could not reach Europe PMC API.")
        val json = runCatching { JSONObject(raw) }.getOrNull()
            ?: return ToolOutput("Parse error", "Invalid JSON from Europe PMC.")
        val hitCount = json.optInt("hitCount", 0)
        val results = json.optJSONObject("resultList")?.optJSONArray("result") ?: JSONArray()
        val citations = mutableListOf<VerifiedCitation>()
        val sb = StringBuilder("Europe PMC query \"$query\" ($hitCount total hits, showing ${results.length()}):\n")
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val title = item.optString("title").trim().ifBlank { "Untitled article" }
            val authors = item.optString("authorString").take(90)
            val journal = item.optString("journalTitle").ifBlank { item.optString("source") }
            val year = item.optString("pubYear")
            val pmid = item.optString("pmid")
            val pmcid = item.optString("pmcid")
            val doi = item.optString("doi")
            val cited = item.optInt("citedByCount", 0)
            val isOa = item.optString("isOpenAccess") == "Y"
            val link = when {
                pmid.isNotBlank() -> "https://pubmed.ncbi.nlm.nih.gov/$pmid/"
                pmcid.isNotBlank() -> "https://europepmc.org/article/PMC/$pmcid"
                doi.isNotBlank() -> "https://doi.org/$doi"
                else -> "https://europepmc.org/search?query=$enc"
            }
            sb.append("${i + 1}. $title ($year, $journal) | Authors: $authors | PMID: ${pmid.ifBlank { "n/a" }} | Citations: $cited | OA: ${if (isOa) "Yes" else "No"} | URL: $link\n")
            citations += VerifiedCitation(
                title = title.take(110),
                subtitle = listOfNotNull(journal.ifBlank { null }, year.ifBlank { null }, if (cited > 0) "$cited cites" else null).joinToString(" · "),
                url = link,
                badge = if (pmid.isNotBlank()) "PMID $pmid" else "Europe PMC",
            )
        }
        return ToolOutput(
            summary = "Found $hitCount papers on Europe PMC (top ${citations.size} loaded)",
            payload = sb.toString(),
            citations = citations,
        )
    }

    private fun searchPubMed(query: String, limit: Int): ToolOutput {
        val enc = URLEncoder.encode(query, "UTF-8")
        val esearchRaw = httpGet("https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esearch.fcgi?db=pubmed&term=$enc&retmax=$limit&retmode=json")
            ?: return searchEuropePmc(query, limit)
        val esearch = runCatching { JSONObject(esearchRaw) }.getOrNull() ?: return searchEuropePmc(query, limit)
        val res = esearch.optJSONObject("esearchresult") ?: return searchEuropePmc(query, limit)
        val total = res.optString("count", "0")
        val idList = res.optJSONArray("idlist") ?: JSONArray()
        if (idList.length() == 0) {
            return ToolOutput("0 PubMed hits for \"$query\"", "PubMed returned no results for \"$query\".")
        }
        val ids = (0 until idList.length()).map { idList.getString(it) }
        val sumRaw = httpGet("https://eutils.ncbi.nlm.nih.gov/entrez/eutils/esummary.fcgi?db=pubmed&id=${ids.joinToString(",")}&retmode=json")
            ?: return ToolOutput("PubMed summary failed", "Found PMIDs: ${ids.joinToString(", ")}")
        val sumObj = runCatching { JSONObject(sumRaw).optJSONObject("result") }.getOrNull()
        val citations = mutableListOf<VerifiedCitation>()
        val sb = StringBuilder("PubMed query \"$query\" ($total total hits):\n")
        ids.forEachIndexed { idx, pmid ->
            val rec = sumObj?.optJSONObject(pmid)
            val title = rec?.optString("title").orEmpty().ifBlank { "PubMed Article $pmid" }
            val journal = rec?.optString("fulljournalname").orEmpty().ifBlank { rec?.optString("source").orEmpty() }
            val pubdate = rec?.optString("pubdate").orEmpty()
            val link = "https://pubmed.ncbi.nlm.nih.gov/$pmid/"
            sb.append("${idx + 1}. $title ($pubdate, $journal) | PMID: $pmid | URL: $link\n")
            citations += VerifiedCitation(title.take(110), "$journal · $pubdate".trim(' ', '·'), link, "PMID $pmid")
        }
        return ToolOutput(
            summary = "Found $total PubMed records (top ${citations.size} loaded)",
            payload = sb.toString(),
            citations = citations,
        )
    }

    suspend fun searchPapersDetailed(query: String, limit: Int = 8): List<PaperSearchHit> =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isEmpty()) return@withContext emptyList()
            val enc = URLEncoder.encode(clean, "UTF-8")
            val url = "https://www.ebi.ac.uk/europepmc/webservices/rest/search?query=$enc&format=json&resultType=core&pageSize=${limit.coerceIn(1, 15)}"
            val raw = httpGet(url) ?: return@withContext emptyList()
            val results = runCatching {
                JSONObject(raw).optJSONObject("resultList")?.optJSONArray("result")
            }.getOrNull() ?: return@withContext emptyList()
            buildList {
                for (i in 0 until results.length()) {
                    val item = results.optJSONObject(i) ?: continue
                    val title = item.optString("title").trim().ifBlank { continue }
                    val pmid = item.optString("pmid").ifBlank { item.optString("id") }
                    val pmcid = item.optString("pmcid")
                    val doi = item.optString("doi")
                    val link = when {
                        pmid.isNotBlank() -> "https://pubmed.ncbi.nlm.nih.gov/$pmid/"
                        pmcid.isNotBlank() -> "https://europepmc.org/article/PMC/$pmcid"
                        doi.isNotBlank() -> "https://doi.org/$doi"
                        else -> "https://europepmc.org/search?query=$enc"
                    }
                    val abstractRaw = item.optString("abstractText").replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
                    add(
                        PaperSearchHit(
                            pmid = pmid,
                            title = title,
                            authors = item.optString("authorString").ifBlank { "Research Consortium" }.take(110),
                            journal = item.optString("journalTitle").ifBlank { item.optString("source", "Europe PMC") },
                            year = item.optString("pubYear").ifBlank { "Recent" },
                            abstractText = abstractRaw,
                            url = link,
                        ),
                    )
                }
            }
        }

    suspend fun searchClinicalTrials(query: String, limit: Int = 5): ToolOutput =
        withContext(Dispatchers.IO) {
            val clean = query.trim()
            if (clean.isEmpty()) return@withContext ToolOutput("Empty query", "No clinical trial query provided.")
            val enc = URLEncoder.encode(clean, "UTF-8")
            val raw = httpGet("https://clinicaltrials.gov/api/v2/studies?query.term=$enc&pageSize=${limit.coerceIn(1, 8)}")
                ?: return@withContext ToolOutput("ClinicalTrials.gov unavailable", "Could not reach ClinicalTrials.gov v2 API.")
            val studies = runCatching { JSONObject(raw).optJSONArray("studies") }.getOrNull() ?: JSONArray()
            val citations = mutableListOf<VerifiedCitation>()
            val sb = StringBuilder("ClinicalTrials.gov v2 results for \"$clean\" (${studies.length()} loaded):\n")
            for (i in 0 until studies.length()) {
                val ps = studies.optJSONObject(i)?.optJSONObject("protocolSection") ?: continue
                val idMod = ps.optJSONObject("identificationModule")
                val statusMod = ps.optJSONObject("statusModule")
                val designMod = ps.optJSONObject("designModule")
                val nct = idMod?.optString("nctId").orEmpty()
                val title = idMod?.optString("briefTitle").orEmpty().ifBlank { nct }
                val status = statusMod?.optString("overallStatus").orEmpty()
                val phases = designMod?.optJSONArray("phases")?.let { arr ->
                    (0 until arr.length()).joinToString("/") { arr.optString(it) }
                }.orEmpty()
                val url = "https://clinicaltrials.gov/study/$nct"
                sb.append("${i + 1}. $nct: $title | Status: $status | Phase: ${phases.ifBlank { "N/A" }} | URL: $url\n")
                citations += VerifiedCitation(title.take(110), "$status · ${phases.ifBlank { "Trial" }}", url, nct)
            }
            ToolOutput("Found ${studies.length()} clinical trial(s)", sb.toString(), citations)
        }

    suspend fun lookupGeneMultiomics(symbol: String, species: String = "human"): ToolOutput =
        withContext(Dispatchers.IO) {
            val sym = symbol.trim().uppercase()
            if (sym.isEmpty()) return@withContext ToolOutput("Missing gene symbol", "No gene symbol provided.")
            val ensemblSpecies = when (species.lowercase()) {
                "mouse", "mus_musculus", "10090" -> "mus_musculus"
                "rat", "rattus_norvegicus", "10116" -> "rattus_norvegicus"
                else -> "homo_sapiens"
            }
            val taxId = when (ensemblSpecies) {
                "mus_musculus" -> "10090"
                "rattus_norvegicus" -> "10116"
                else -> "9606"
            }

            coroutineScope {
                val ensemblDeferred = async { fetchEnsembl(sym, ensemblSpecies) }
                val uniprotDeferred = async { fetchUniProt(sym, taxId) }
                val stringDeferred = async { fetchStringPartners(sym, taxId) }

                val ensembl = ensemblDeferred.await()
                val uniprot = uniprotDeferred.await()
                val stringPartners = stringDeferred.await()
                val openTargets = if (ensembl?.ensemblId != null && ensemblSpecies == "homo_sapiens") {
                    fetchOpenTargets(ensembl.ensemblId)
                } else emptyList()

                val citations = mutableListOf<VerifiedCitation>()
                val sb = StringBuilder("Multi-omics Dossier for $sym ($ensemblSpecies):\n")

                if (ensembl != null) {
                    sb.append("- Ensembl: ${ensembl.ensemblId} | Chr ${ensembl.chromosome}:${ensembl.start}-${ensembl.end} (strand ${ensembl.strand}) | Biotype: ${ensembl.biotype} | Desc: ${ensembl.description}\n")
                    citations += VerifiedCitation(
                        title = "$sym (${ensembl.ensemblId}) — Ensembl",
                        subtitle = "Chr ${ensembl.chromosome}:${ensembl.start}-${ensembl.end} · ${ensembl.biotype}",
                        url = "https://www.ensembl.org/$ensemblSpecies/Gene/Summary?g=${ensembl.ensemblId}",
                        badge = "Ensembl",
                    )
                } else {
                    sb.append("- Ensembl: not found for $sym ($ensemblSpecies)\n")
                }

                if (uniprot != null) {
                    sb.append("- UniProt: ${uniprot.accession} (${uniprot.proteinName}) | Length: ${uniprot.lengthAa} aa | Mass: ${uniprot.massDa} Da\n")
                    if (uniprot.functionSummary.isNotBlank()) {
                        sb.append("- Function: ${uniprot.functionSummary.take(420)}\n")
                    }
                    sb.append("- AlphaFold 3D: https://alphafold.ebi.ac.uk/entry/${uniprot.accession}\n")
                    citations += VerifiedCitation(
                        title = "${uniprot.proteinName} (${uniprot.accession})",
                        subtitle = "${uniprot.lengthAa} aa · UniProtKB/Swiss-Prot",
                        url = "https://www.uniprot.org/uniprotkb/${uniprot.accession}/entry",
                        badge = "UniProt",
                    )
                    citations += VerifiedCitation(
                        title = "AlphaFold 3D Structure: $sym (${uniprot.accession})",
                        subtitle = "Predicted 3D atomic coordinates & pLDDT",
                        url = "https://alphafold.ebi.ac.uk/entry/${uniprot.accession}",
                        badge = "AlphaFold",
                    )
                }

                if (stringPartners.isNotEmpty()) {
                    sb.append("- STRING PPI Partners: ${stringPartners.joinToString(", ")}\n")
                    citations += VerifiedCitation(
                        title = "STRING Interaction Network: $sym",
                        subtitle = "Top partners: ${stringPartners.take(4).joinToString(", ")}",
                        url = "https://string-db.org/network/$taxId.$sym",
                        badge = "STRING",
                    )
                }

                if (openTargets.isNotEmpty() && ensembl != null) {
                    sb.append("- Open Targets Top Disease Associations: ${openTargets.joinToString("; ")}\n")
                    citations += VerifiedCitation(
                        title = "Open Targets Platform: $sym",
                        subtitle = openTargets.take(2).joinToString(" · "),
                        url = "https://platform.opentargets.org/target/${ensembl.ensemblId}/associations",
                        badge = "Open Targets",
                    )
                }

                val summaryParts = buildList {
                    ensembl?.let { add("Chr ${it.chromosome}") }
                    uniprot?.let { add("UniProt ${it.accession} (${it.lengthAa} aa)") }
                    if (stringPartners.isNotEmpty()) add("${stringPartners.size} STRING PPIs")
                    if (openTargets.isNotEmpty()) add("${openTargets.size} disease links")
                }
                ToolOutput(
                    summary = if (summaryParts.isEmpty()) "No records found for $sym" else "$sym: ${summaryParts.joinToString(" · ")}",
                    payload = sb.toString(),
                    citations = citations,
                )
            }
        }

    suspend fun lookupCompoundAdmet(compoundName: String): ToolOutput =
        withContext(Dispatchers.IO) {
            val clean = compoundName.trim()
            if (clean.isEmpty()) return@withContext ToolOutput("Missing compound", "No compound name provided.")
            val enc = URLEncoder.encode(clean, "UTF-8").replace("+", "%20")
            val props = "MolecularFormula,MolecularWeight,CanonicalSMILES,ConnectivitySMILES,XLogP,TPSA,HBondDonorCount,HBondAcceptorCount,RotatableBondCount,IUPACName"
            val url = "https://pubchem.ncbi.nlm.nih.gov/rest/pug/compound/name/$enc/property/$props/JSON"
            val raw = httpGet(url) ?: return@withContext ToolOutput("PubChem lookup failed", "Could not fetch compound \"$clean\" from PubChem.")
            val row = runCatching {
                JSONObject(raw).getJSONObject("PropertyTable").getJSONArray("Properties").getJSONObject(0)
            }.getOrNull() ?: return@withContext ToolOutput("Compound not found", "PubChem had no match for \"$clean\".")

            val cid = row.optLong("CID", 0L)
            val formula = row.optString("MolecularFormula", "n/a")
            val mw = row.optString("MolecularWeight").toDoubleOrNull() ?: row.optDouble("MolecularWeight", 0.0)
            val smiles = row.optString("CanonicalSMILES").ifBlank { row.optString("ConnectivitySMILES") }
            val xLogP = if (row.has("XLogP")) row.optDouble("XLogP", 0.0) else 0.0
            val tpsa = row.optDouble("TPSA", 0.0)
            val hbd = row.optInt("HBondDonorCount", 0)
            val hba = row.optInt("HBondAcceptorCount", 0)
            val rotBonds = row.optInt("RotatableBondCount", 0)
            val iupac = row.optString("IUPACName").take(140)

            val admet = BioComputation.computeAdmetProfile(mw, xLogP, tpsa, hbd, hba, rotBonds, smiles)
            val pubchemUrl = "https://pubchem.ncbi.nlm.nih.gov/compound/$cid"

            val payload = buildString {
                append("PubChem Compound Dossier: $clean (CID $cid)\n")
                append("- Formula: $formula | MW: ${mw.roundToInt()} Da | XLogP3: $xLogP | TPSA: $tpsa Å²\n")
                append("- HBD: $hbd | HBA: $hba | Rotatable Bonds: $rotBonds\n")
                append("- SMILES: $smiles\n")
                if (iupac.isNotBlank()) append("- IUPAC: $iupac\n")
                append("- Lipinski Ro5: ${if (admet.lipinskiPass) "PASS" else "FAIL"} (${admet.lipinskiViolations} violations) | Veber: ${if (admet.veberPass) "PASS" else "FAIL"}\n")
                append("- Delaney ESOL LogS: ${admet.esolLogS} (${admet.solubilityClass})\n")
                append("- ${admet.boiledEggSummary}\n")
                append("- Verdict: ${admet.drugLikenessVerdict}\n")
                append("- URL: $pubchemUrl\n")
            }

            ToolOutput(
                summary = "$clean (CID $cid): MW ${mw.roundToInt()} · XLogP $xLogP · GI ${admet.giAbsorption} · BBB ${if (admet.bbbPermeant) "Yes" else "No"}",
                payload = payload,
                citations = listOf(
                    VerifiedCitation(
                        title = "$clean (PubChem CID $cid)",
                        subtitle = "$formula · MW ${mw.roundToInt()} · GI ${admet.giAbsorption} · ${admet.solubilityClass}",
                        url = pubchemUrl,
                        badge = "PubChem",
                    ),
                ),
            )
        }

    fun analyzeDnaTool(rawSequence: String): ToolOutput {
        val r = BioComputation.analyzeDnaSequence(rawSequence)
        if (r.lengthBp == 0) {
            return ToolOutput("No valid DNA bases found", "Input contained no A/C/G/T bases.")
        }
        val cutsText = if (r.restrictionCuts.isEmpty()) "None of the 12 common cloning enzymes cut this sequence"
        else r.restrictionCuts.joinToString("; ") { "${it.enzyme} (${it.site}) @ bp ${it.positions.joinToString(",")}" }
        val payload = buildString {
            append("DNA Sequence & Cloning Report${if (r.header.isNotBlank()) " — ${r.header}" else ""}:\n")
            append("- Length: ${r.lengthBp} bp | GC: ${r.gcPercent}% | AT: ${r.atPercent}% | Tm: ${r.tmCelsius} °C\n")
            append("- ORFs (frames 1–3, ≥6 aa): ${r.orfCount} detected (longest ${r.longestOrfAa} aa)\n")
            append("- Restriction Sites: $cutsText\n")
            r.forwardPrimer?.let { append("- ${it.direction}: 5'-${it.sequence}-3' (${it.lengthBp}bp, GC ${it.gcPercent}%, Tm ${it.tmCelsius}°C)\n") }
            r.reversePrimer?.let { append("- ${it.direction}: 5'-${it.sequence}-3' (${it.lengthBp}bp, GC ${it.gcPercent}%, Tm ${it.tmCelsius}°C)\n") }
            append("- Frame-1 Translation (${r.frame1Translation.length} aa): ${r.frame1Translation.take(120)}${if (r.frame1Translation.length > 120) "..." else ""}\n")
            append("- Reverse Complement: ${r.reverseComplement.take(120)}${if (r.reverseComplement.length > 120) "..." else ""}\n")
        }
        return ToolOutput(
            summary = "${r.lengthBp} bp · GC ${r.gcPercent}% · ${r.orfCount} ORF(s) · ${r.restrictionCuts.size} cut(s)",
            payload = payload,
        )
    }

    private data class EnsemblGene(
        val ensemblId: String,
        val chromosome: String,
        val start: Long,
        val end: Long,
        val strand: Int,
        val biotype: String,
        val description: String,
    )

    private data class UniProtEntry(
        val accession: String,
        val proteinName: String,
        val lengthAa: Int,
        val massDa: Int,
        val functionSummary: String,
    )

    private fun fetchEnsembl(symbol: String, species: String): EnsemblGene? {
        val enc = URLEncoder.encode(symbol, "UTF-8")
        val raw = httpGet("https://rest.ensembl.org/lookup/symbol/$species/$enc?content-type=application/json") ?: return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        val id = o.optString("id").ifBlank { return null }
        return EnsemblGene(
            ensemblId = id,
            chromosome = o.optString("seq_region_name", "?"),
            start = o.optLong("start", 0L),
            end = o.optLong("end", 0L),
            strand = o.optInt("strand", 1),
            biotype = o.optString("biotype", "protein_coding"),
            description = o.optString("description").substringBefore(" [Source:").trim(),
        )
    }

    private fun fetchUniProt(symbol: String, taxId: String): UniProtEntry? {
        val q = URLEncoder.encode("gene_exact:$symbol AND organism_id:$taxId AND reviewed:true", "UTF-8")
        val raw = httpGet("https://rest.uniprot.org/uniprotkb/search?query=$q&format=json&size=1") ?: return null
        val entry = runCatching { JSONObject(raw).getJSONArray("results").getJSONObject(0) }.getOrNull() ?: return null
        val acc = entry.optString("primaryAccession").ifBlank { return null }
        val name = entry.optJSONObject("proteinDescription")
            ?.optJSONObject("recommendedName")
            ?.optJSONObject("fullName")
            ?.optString("value")
            .orEmpty().ifBlank { symbol }
        val seq = entry.optJSONObject("sequence")
        val len = seq?.optInt("length", 0) ?: 0
        val mass = seq?.optInt("molWeight", 0) ?: 0
        var fn = ""
        val comments = entry.optJSONArray("comments")
        if (comments != null) {
            for (i in 0 until comments.length()) {
                val c = comments.optJSONObject(i) ?: continue
                if (c.optString("commentType") == "FUNCTION") {
                    fn = c.optJSONArray("texts")?.optJSONObject(0)?.optString("value").orEmpty()
                    if (fn.isNotBlank()) break
                }
            }
        }
        return UniProtEntry(acc, name, len, mass, fn)
    }

    private fun fetchStringPartners(symbol: String, taxId: String): List<String> {
        val enc = URLEncoder.encode(symbol, "UTF-8")
        val raw = httpGet("https://string-db.org/api/json/interaction_partners?identifiers=$enc&species=$taxId&limit=6") ?: return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val pA = o.optString("preferredName_A")
                val pB = o.optString("preferredName_B")
                val partner = if (pA.equals(symbol, true)) pB else pA
                val score = o.optDouble("score", 0.0)
                if (partner.isNotBlank()) add("$partner (${(score * 100).roundToInt()}%)")
            }
        }.distinct()
    }

    private fun fetchOpenTargets(ensemblId: String): List<String> {
        val query = """{"query":"query T(${'$'}id: String!){ target(ensemblId: ${'$'}id){ associatedDiseases(page:{index:0,size:5}){ rows{ score disease{ name } } } } }","variables":{"id":"$ensemblId"}}"""
        val raw = httpPostJson("https://api.platform.opentargets.org/api/v4/graphql", query) ?: return emptyList()
        val rows = runCatching {
            JSONObject(raw).getJSONObject("data").getJSONObject("target").getJSONObject("associatedDiseases").getJSONArray("rows")
        }.getOrNull() ?: return emptyList()
        return buildList {
            for (i in 0 until rows.length()) {
                val r = rows.optJSONObject(i) ?: continue
                val disease = r.optJSONObject("disease")?.optString("name").orEmpty()
                val score = (r.optDouble("score", 0.0) * 100).roundToInt()
                if (disease.isNotBlank()) add("$disease (score $score%)")
            }
        }
    }

    private fun httpGet(url: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Accept", "application/json")
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun httpPostJson(url: String, body: String): String? = runCatching {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("User-Agent", UA)
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
        }
        try {
            conn.outputStream.bufferedWriter().use { it.write(body) }
            if (conn.responseCode !in 200..299) return@runCatching null
            conn.inputStream.bufferedReader().use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}
