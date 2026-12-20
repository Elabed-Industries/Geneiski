package app.eddy.browser

import app.eddy.browser.biotech.ResearchGateway
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

/** Deterministic protocol tests. No network or real account is used. */
class ResearchGatewayTest {
    private var time = 40L
    private var submissions = 0
    private var reviews = 0
    private val params = JSONObject().put("site", "usegalaxy.org").put("key", "mock-key-123")
    private val api = ResearchGateway({ time }) { url, key, payload, ai ->
        assertFalse(url.contains("mock-key"))
        assertEquals("mock-key-123", key)
        if (ai) {
            assertTrue(url.startsWith("https://demo.ap-southeast-1.maas.aliyuncs.com/"))
            assertFalse(payload.toString().contains("private-row"))
            assertEquals("qwen3.7-flash", payload!!.getString("model"))
            reviews++
            val action = if (reviews == 1) "unknown" else "sensitivity"
            val reply = JSONObject().put("action",action).toString()
            JSONObject().append("choices",JSONObject().put("finish_reason","stop")
                .put("message",JSONObject().put("content",reply))).toString()
        } else {
            assertTrue(url.startsWith("https://usegalaxy.org/api/"))
            when (url.substringAfter("/api/").substringBefore("?")) {
                "users/current" -> """{"id":"u1"}"""
                "histories" -> """[{"id":"h1","name":"First"}]"""
                "histories/h1/contents" -> """[{"id":"d1","state":"ok","extension":"tabular"},{"id":"d2","state":"queued","extension":"tabular"}]"""
                "histories/h1/contents/d1" -> """{"id":"d1","history_id":"h1","state":"ok","extension":"tabular"}"""
                "histories/h1/contents/d1/display" -> "feature,log2fc,pvalue\nF,1,0.2"
                "tools" -> {
                    submissions++
                    assertEquals("wc_gnu",payload!!.getString("tool_id"))
                    assertEquals("d1",payload.getJSONObject("inputs").getJSONObject("input1").getString("id"))
                    """{"jobs":[{"id":"j1"}]}"""
                }
                else -> throw AssertionError("Unexpected endpoint")
            }
        }
    }
    private fun reject(action: String) {
        val failure = runCatching { api.handle(action, params) }.exceptionOrNull()
        assertTrue(failure is IllegalArgumentException || failure is IllegalStateException)
    }

    @Test fun browsingRequiresKnownHistoryAndReadyDataset() {
        reject("histories")
        api.handle("login", params)
        params.put("history", "h1")
        reject("contents")
        api.handle("histories", params)
        api.handle("contents", params)
        params.put("dataset", "d2")
        reject("table")
        params.put("dataset", "d1")
        assertTrue(api.handle("table",params).getString("text").startsWith("feature"))
        reject("count")
        params.put("confirmed", true)
        assertEquals("j1",api.handle("count",params).getString("job"))
        reject("count")
        assertEquals(1,submissions)
    }

    @Test fun hostAndSessionAreBound() {
        params.put("site","untrusted.invalid")
        reject("login")
        params.put("site","usegalaxy.org")
        api.handle("login", params)
        params.put("site","usegalaxy.eu")
        reject("histories")
        params.put("site","usegalaxy.org")
        time += 1_800_000L
        reject("histories")
    }

    @Test fun reviewLimitsAndOutputValidation() {
        params.put("workspace","demo").put("goal","test").put("alpha",0.05)
        params.put("tested",10).put("selected",2).put("positive",1).put("negative",1).put("raw","private-row")
        reject("review")
        api.handle("configure",params)
        reject("review")
        repeat(11) { assertEquals("sensitivity",api.handle("review",params).getString("action")) }
        reject("review")
        assertEquals(12,reviews)
        api.handle("configure",params)
        time += 1_800_001L
        reject("review")
        api.handle("configure",params)
        api.handle("disconnect",params)
        reject("review")
    }
}
