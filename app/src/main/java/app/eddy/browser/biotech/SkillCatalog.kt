package app.eddy.browser.biotech

import org.json.JSONObject
import java.util.Locale

/** Local retrieval over imported reference metadata. No model, network or executable loader. */
internal data class BioSkill(
    val id: String,
    val title: String,
    val family: String,
    val tool: String,
    val description: String,
    val route: String,
    val scope: String,
    val workflow: Boolean,
    val dependencies: List<String>,
)

internal class SkillCatalog(private val readIndex: () -> String) {
    private val index: List<BioSkill> by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        val root = JSONObject(readIndex())
        require(root.getInt("schema") == 1)
        val entries = root.getJSONArray("skills")
        require(entries.length() == root.getInt("skillCount") && entries.length() <= 2000)
        (0 until entries.length()).map { i ->
            val obj = entries.getJSONObject(i)
            val id = obj.getString("id")
            require(ID.matches(id))
            val deps = obj.getJSONArray("dependencies")
            BioSkill(
                id = id,
                title = obj.getString("title"),
                family = obj.getString("family"),
                tool = obj.getString("primaryTool"),
                description = obj.getString("description"),
                route = obj.getString("route"),
                scope = obj.getString("scope"),
                workflow = obj.getBoolean("workflow"),
                dependencies = (0 until deps.length()).map { deps.getString(it) },
            )
        }.also { items ->
            require(items.map { it.id }.toSet().size == items.size)
            require(items.all { it.route in routes })
        }
    }

    fun byId(id: String): BioSkill? = if (ID.matches(id)) index.firstOrNull { it.id == id } else null

    private data class Searchable(val skill: BioSkill, val titleTerms: Set<String>, val descTerms: Set<String>)
    private val searchIndex by lazy(LazyThreadSafetyMode.SYNCHRONIZED) {
        index.filter { it.route != "reference" }.map { skill ->
            Searchable(skill, terms("${skill.id} ${skill.title} ${skill.tool}").toSet(), terms(skill.description).toSet())
        }
    }

    /** High-confidence lexical matches only; no whole guide or command is sent to a model. */
    fun rank(question: String, limit: Int = 3): List<BioSkill> {
        val query = terms(question.take(2000)).filterNot { it in stopWords }.distinct().take(30)
        if (query.isEmpty()) return emptyList()
        val normalized = query.joinToString(" ")
        return searchIndex.mapNotNull { entry ->
            val titleHits = query.count { it in entry.titleTerms }
            val descHits = query.count { it in entry.descTerms && it !in entry.titleTerms }
            if (titleHits == 0 && descHits < 2) return@mapNotNull null
            // Exact full reference ID and multi-term titles strongly outrank description-only matches.
            val explicit = question.contains(entry.skill.id, ignoreCase = true)
            val phrase = normalized.length >= 4 && terms(entry.skill.title).joinToString(" ").contains(normalized)
            val points = titleHits * 9 + descHits * 2 + if (explicit) 60 else if (phrase) 10 else 0
            if (points < 8) null else entry.skill to points
        }.sortedWith(compareByDescending<Pair<BioSkill, Int>> { it.second }.thenBy { it.first.id })
            .take(limit.coerceIn(0, 3)).map { it.first }
    }

    fun allSkills(): List<BioSkill> = index

    fun routes(): List<String> = index.map { it.route }.distinct().sorted()

    fun families(): List<String> = index.map { it.family }.distinct().sorted()

    fun search(query: String, routeFilter: String? = null, familyFilter: String? = null, limit: Int = 80): List<BioSkill> {
        val trimmed = query.trim().lowercase(Locale.ROOT)
        val queryTerms = terms(trimmed).filterNot { it in stopWords }.distinct()
        return index.asSequence()
            .filter { routeFilter.isNullOrBlank() || it.route == routeFilter }
            .filter { familyFilter.isNullOrBlank() || it.family == familyFilter }
            .mapNotNull { skill ->
                if (trimmed.isEmpty()) return@mapNotNull skill to 1
                val hayTitle = "${skill.id} ${skill.title} ${skill.tool} ${skill.family}".lowercase(Locale.ROOT)
                val hayDesc = "${skill.description} ${skill.scope}".lowercase(Locale.ROOT)
                var score = 0
                if (hayTitle.contains(trimmed)) score += 30
                if (hayDesc.contains(trimmed)) score += 12
                queryTerms.forEach { t ->
                    if (hayTitle.contains(t)) score += 8
                    else if (hayDesc.contains(t)) score += 3
                }
                if (score > 0) skill to score else null
            }
            .sortedWith(compareByDescending<Pair<BioSkill, Int>> { it.second }.thenBy { it.first.title.lowercase(Locale.ROOT) })
            .take(limit)
            .map { it.first }
            .toList()
    }

    /** Only bounded names, runtime metadata and curated scope; no raw document instructions. */
    fun context(question: String): String {
        val refs = rank(question)
        if (refs.isEmpty()) return ""
        return buildString {
            append("Local reference matches (advisory only, not executed tools or evidence):\n")
            for (s in refs) {
                append("- ${s.id} | documented tool: ${clean(s.tool, 75)} | ${s.route}: ${clean(s.scope, 125)}")
                if (s.workflow && s.dependencies.isNotEmpty()) {
                    append(" | components: ${s.dependencies.take(2).joinToString(", ") { clean(it, 64) }}")
                }
                append('\n')
            }
        }.take(890) + "\nOnly the existing allowlisted app tools can execute; external skills need a separate runtime. Do not claim a reference was run."
    }

    /** A draft is shown for review; selecting a skill never submits an AI request. */
    fun draft(skill: BioSkill): String = buildString {
        append("Help me plan research using the scientific skill reference ${skill.id}. ")
        append("First ask about my inputs, study design, desired output, and available runtime. ")
        append("Documented primary tool: ${clean(skill.tool, 75)}. ")
        append("Explain the required steps, quality checks, limitations, and reproducibility. ")
        append("Clearly distinguish methods I can run in this app from tools needing external execution. Do not run anything or invent results until I provide inputs.")
    }

    companion object {
        private val ID = Regex("[a-z0-9-]+/[a-z0-9-]+")
        private val routes = setOf("statistics","lab","studio","assistant","external","reference","qc","integrated")
        private val words = Regex("[a-z0-9]+")
        private val stopWords = setOf("a","an","the","of","and","or","for","with","to","in","on","my","how","can","i","please","using","want","do","help","me","analysis","data","study","research","what","is","are","this","that","using","use","results")
        private fun terms(s: String) = words.findAll(s.lowercase(Locale.ROOT)).map { it.value }.toList()
        private fun clean(value: String, max: Int): String = value.replace(Regex("[\\p{Cntrl}<>]"), " ").take(max)
    }
}
