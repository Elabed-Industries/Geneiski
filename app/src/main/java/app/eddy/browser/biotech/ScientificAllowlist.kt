package app.eddy.browser.biotech

import java.net.URI

/** A curated biomedical portal accessible directly from the STARK BioGen browser deck. */
data class ScientificPortal(
    val id: String,
    val name: String,
    val category: String,
    val url: String,
    val shortBadge: String,
)

/**
 * STARK BioGen 2.0 Controlled Reference Reader allowlist.
 * Covers peer-reviewed biomedical repositories, government genomic/chemical databases,
 * preprint servers, and clinical trial registries.
 */
object ScientificAllowlist {

    /** Root domains approved in Scientific Focus Mode (exact match or subdomain). */
    val APPROVED_DOMAINS: Map<String, String> = linkedMapOf(
        "pubmed.ncbi.nlm.nih.gov" to "Literature",
        "pmc.ncbi.nlm.nih.gov" to "Literature",
        "ncbi.nlm.nih.gov" to "NCBI / PubMed / ClinVar / PubChem",
        "europepmc.org" to "Literature",
        "biorxiv.org" to "Preprints",
        "medrxiv.org" to "Preprints",
        "crossref.org" to "DOI Registry",
        "doi.org" to "DOI Resolver",
        "ensembl.org" to "Genomics",
        "genome.ucsc.edu" to "Genomics",
        "uniprot.org" to "Proteomics",
        "alphafold.ebi.ac.uk" to "Protein Structure",
        "ebi.ac.uk" to "EMBL-EBI / ChEMBL",
        "rcsb.org" to "Protein Data Bank",
        "string-db.org" to "Protein Networks",
        "platform.opentargets.org" to "Target-Disease",
        "opentargets.org" to "Target-Disease",
        "clinicaltrials.gov" to "Clinical Trials",
        "reporter.nih.gov" to "NIH Grants",
        "wikipathways.org" to "Pathways",
        "reactome.org" to "Pathways",
        "gprofiler.cs.ut.ee" to "Enrichment",
        "biit.cs.ut.ee" to "Enrichment",
        "maayanlab.cloud" to "Enrichr",
        "mygene.info" to "Gene API",
        "mychem.info" to "Chemistry API",
        "toolshed.g2.bx.psu.edu" to "Galaxy ToolShed",
        "usegalaxy.org" to "Galaxy",
        "usegalaxy.eu" to "Galaxy Europe",
        "usegalaxy.org.au" to "Galaxy Australia",
        "nature.com" to "Peer-Reviewed Journal",
        "science.org" to "Peer-Reviewed Journal",
        "cell.com" to "Peer-Reviewed Journal",
        "nejm.org" to "Peer-Reviewed Journal",
        "thelancet.com" to "Peer-Reviewed Journal",
        "plos.org" to "Peer-Reviewed Journal",
        "elifesciences.org" to "Peer-Reviewed Journal",
        "appassets.androidplatform.net" to "STARK BioGen Local",
    )

    val PORTALS: List<ScientificPortal> = listOf(
        ScientificPortal("pubmed", "PubMed", "Literature", "https://pubmed.ncbi.nlm.nih.gov/", "PM"),
        ScientificPortal("epmc", "Europe PMC", "Literature", "https://europepmc.org/", "EP"),
        ScientificPortal("ensembl", "Ensembl", "Genomics", "https://www.ensembl.org/", "EN"),
        ScientificPortal("clinvar", "ClinVar", "Variants", "https://www.ncbi.nlm.nih.gov/clinvar/", "CV"),
        ScientificPortal("uniprot", "UniProt", "Proteomics", "https://www.uniprot.org/", "UP"),
        ScientificPortal("alphafold", "AlphaFold", "3D Structure", "https://alphafold.ebi.ac.uk/", "AF"),
        ScientificPortal("rcsb", "RCSB PDB", "3D Structure", "https://www.rcsb.org/", "PD"),
        ScientificPortal("pubchem", "PubChem", "Chemistry", "https://pubchem.ncbi.nlm.nih.gov/", "PC"),
        ScientificPortal("chembl", "ChEMBL", "Bioactivity", "https://www.ebi.ac.uk/chembl/", "CB"),
        ScientificPortal("opentargets", "Open Targets", "Multi-Omics", "https://platform.opentargets.org/", "OT"),
        ScientificPortal("string", "STRING", "PPI Network", "https://string-db.org/", "ST"),
        ScientificPortal("biorxiv", "bioRxiv", "Preprints", "https://www.biorxiv.org/", "BR"),
        ScientificPortal("trials", "ClinicalTrials", "Clinical", "https://clinicaltrials.gov/", "CT"),
    )

    fun extractHost(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return ""
        return runCatching {
            val uri = URI(trimmed)
            (uri.host ?: "").lowercase().trimEnd('.')
        }.getOrDefault("")
    }

    fun isApprovedHost(rawHost: String): Boolean {
        val host = rawHost.trim().lowercase().trimEnd('.')
        if (host.isEmpty()) return false
        return APPROVED_DOMAINS.keys.any { domain ->
            host == domain || host.endsWith(".$domain")
        }
    }

    fun isApprovedUrl(url: String): Boolean {
        val lower = url.trim().lowercase()
        if (lower.startsWith("about:") || lower.startsWith("blob:") || lower.startsWith("data:")) return true
        return isApprovedHost(extractHost(url))
    }

    fun categoryForHost(rawHost: String): String? {
        val host = rawHost.trim().lowercase().trimEnd('.')
        if (host.isEmpty()) return null
        return APPROVED_DOMAINS.entries.firstOrNull { (domain, _) ->
            host == domain || host.endsWith(".$domain")
        }?.value
    }
}
