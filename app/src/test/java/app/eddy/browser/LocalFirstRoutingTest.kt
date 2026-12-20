package app.eddy.browser

import app.eddy.browser.biotech.LlmResponseValidators
import app.eddy.browser.biotech.LocalFirstRouting
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LocalFirstRoutingTest {

    @Test
    fun arabicNormalizationAndNegationBlockExecution() {
        val d1 = LocalFirstRouting.choose("بدون تشغيل فحص الجدول", listOf("data.csv"), allowModel = true)
        assertEquals("needs_input", d1.mode)
        assertEquals("no_automatic_execution", d1.reason)

        val d2 = LocalFirstRouting.choose("فحص الجدول", listOf("cohort.csv"), allowModel = false)
        assertEquals("local", d2.mode)
        assertEquals("registered_local_qc", d2.reason)
    }

    @Test
    fun unsupportedMethodsRequireRuntime() {
        val d = LocalFirstRouting.choose("run DESeq2 on counts", listOf("counts.csv"), allowModel = true)
        assertEquals("needs_runtime", d.mode)
        assertEquals("method_not_in_local_allowlist", d.reason)
    }

    @Test
    fun guidedCommandsRouteExplicitlyForTables() {
        val dInspect = LocalFirstRouting.choose("/inspect", listOf("sample.csv"), allowModel = false)
        assertEquals("guided", dInspect.mode)

        val dMissing = LocalFirstRouting.choose("/analyze", emptyList(), allowModel = false)
        assertEquals("needs_input", dMissing.mode)

        val dMismatch = LocalFirstRouting.choose("/inspect", listOf("reads.fastq"), allowModel = false)
        assertEquals("needs_input", dMismatch.mode)
        assertEquals("task_input_mismatch", dMismatch.reason)
    }

    @Test
    fun extractVisibleTextDropsThinkingChunks() {
        val msg = JSONObject().put(
            "content",
            JSONArray()
                .put(JSONObject().put("type", "thinking").put("thinking", "hidden chain"))
                .put(JSONObject().put("type", "text").put("text", "Visible answer.")),
        )
        assertEquals("Visible answer.", LlmResponseValidators.extractVisibleText(msg))
    }

    @Test
    fun tablePlanValidatorRejectsExtraKeysAndUnknownActions() {
        val ok = LlmResponseValidators.validateTablePlanJson(
            """{"action":"matrix_qc","rationale":"Check column totals and zeros."}""",
            setOf("matrix_qc", "describe"),
        )
        assertEquals("matrix_qc", ok.first)

        val rejectedExtra = runCatching {
            LlmResponseValidators.validateTablePlanJson(
                """{"action":"matrix_qc","rationale":"ok","script":"rm -rf /"}""",
                setOf("matrix_qc"),
            )
        }
        assertTrue(rejectedExtra.isFailure)

        val rejectedAction = runCatching {
            LlmResponseValidators.validateTablePlanJson(
                """{"action":"execute_python","rationale":"run code"}""",
                setOf("describe"),
            )
        }
        assertTrue(rejectedAction.isFailure)
    }

    @Test
    fun discussionValidatorRejectsNumbersAndLinks() {
        val valid = LlmResponseValidators.validateDiscussionNotesJson(
            """{"discussion":"The comparison warrants further validation.","limitations":"Review experimental assumptions carefully."}""",
        )
        assertEquals("The comparison warrants further validation.", valid.first)

        val withDigits = runCatching {
            LlmResponseValidators.validateDiscussionNotesJson(
                """{"discussion":"The p value was 0.05.","limitations":"Small sample."}""",
            )
        }
        assertTrue(withDigits.isFailure)

        val withUrl = runCatching {
            LlmResponseValidators.validateDiscussionNotesJson(
                """{"discussion":"See https://example.com for details.","limitations":"Small sample."}""",
            )
        }
        assertTrue(withUrl.isFailure)

        val withNewline = runCatching {
            LlmResponseValidators.validateDiscussionNotesJson(
                """{"discussion":"Line one\nLine two","limitations":"Review carefully."}""",
            )
        }
        assertTrue(withNewline.isFailure)
    }

    @Test
    fun mistralCostEstimateMatchesPublishedFlatRates() {
        val usd = LlmResponseValidators.estimateMistralUsd("mistral-5-0-nano", 2_400_000L, 600_000L)
        assertEquals(0.432, usd, 1e-9)
        assertEquals(0.0, LlmResponseValidators.estimateMistralUsd("other-model", 1_000_000L, 1_000_000L), 1e-9)
    }
}
