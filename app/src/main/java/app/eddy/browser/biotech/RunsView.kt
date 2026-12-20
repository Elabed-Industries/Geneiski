package app.eddy.browser.biotech

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.UiEffect
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayInputStream

private const val RUNS_HOST = "runs.biogen.invalid"

/** This bridge exists only in a dedicated WebView with no remote frames or navigation. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun RunsView(vm: BrowserViewModel) {
    var rendererLost by remember { mutableStateOf(false) }
    if (rendererLost) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Button(
                onClick = { rendererLost = false },
                modifier = Modifier.testTag("runs_reopen_btn"),
            ) {
                Text("Reopen Runs and resume from History")
            }
        }
    } else {
        RunsContent(vm) { rendererLost = true }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun RunsContent(vm: BrowserViewModel, onRendererLost: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val api = remember { ResearchGateway() }
    var view by remember { mutableStateOf<WebView?>(null) }
    var pending by remember { mutableStateOf<String?>(null) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        val text = pending
        pending = null
        if (uri != null && text != null) {
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        checkNotNull(context.contentResolver.openOutputStream(uri)).bufferedWriter().use { it.write(text) }
                    }.isSuccess
                }
                Toast.makeText(context, if (ok) "Report saved" else "Save failed", Toast.LENGTH_SHORT).show()
            }
        }
    }
    LaunchedEffect(api) {
        while (isActive) {
            delay(30000)
            withContext(Dispatchers.IO) { api.expire() }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            view?.removeJavascriptInterface("RunsNative")
            view?.destroy()
            view = null
            pending = null
            Thread { api.expire(true) }.start()
        }
    }
    AndroidView(
        modifier = Modifier.fillMaxSize(),
        factory = { ctx ->
            val loader = WebViewAssetLoader.Builder().setDomain(RUNS_HOST)
                .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx)).build()
            val paths = setOf(
                "runs.html", "runs.js", "runs.css", "stats.js", "catalog.json",
                "advisor.js", "statui.js", "stat.css", "sheet.js", "papa.js",
                "skills.js", "skills.css", "skills-index.json", "LICENSE-BioSkills.txt", "LICENSE-Scientific-Agent-Skills.txt", "sequenceqc.js",
            ).map { "/assets/biogen/$it" }.toSet()
            val skillGuidePath = Regex("/assets/biogen/(?:skills-guides|skill-references)/[a-z0-9-]+\\.json")
            WebView(ctx).apply {
                view = this
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                importantForAutofill = android.view.View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
                webViewClient = object : WebViewClient() {
                    override fun onRenderProcessGone(dead: WebView, detail: RenderProcessGoneDetail): Boolean {
                        if (view === dead) {
                            view = null
                            (dead.parent as? android.view.ViewGroup)?.removeView(dead)
                            dead.destroy()
                            onRendererLost()
                        }
                        return true
                    }
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = true
                    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                        val u = request.url
                        if (u.scheme == "https" && u.authority == RUNS_HOST && (u.encodedPath in paths || skillGuidePath.matches(u.encodedPath.orEmpty()))) {
                            loader.shouldInterceptRequest(u)?.let { return it }
                        }
                        return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean =
                        vm.effects.trySend(UiEffect.ChooseFile(callback, params)).isSuccess
                }
                addJavascriptInterface(
                    object {
                        @JavascriptInterface fun send(id: Int, action: String, request: String) {
                            scope.launch {
                                val response = try {
                                    if (action in setOf("skill_draft", "skill_open")) {
                                        require(request.length <= 512)
                                        val skillId = JSONObject(request).getString("id")
                                        val skill = withContext(Dispatchers.Default) { vm.skillCatalog.byId(skillId) }
                                        require(skill != null && skill.route != "reference")
                                        if (action == "skill_draft") {
                                            vm.openSkillDraft(vm.skillCatalog.draft(skill))
                                        } else {
                                            require(skill.route == "studio")
                                            vm.openBiogenStudio(BiogenStudioMode.STARK_BIOGEN)
                                        }
                                        JSONObject().put("ok", true)
                                    } else if (action in setOf("save", "chart", "report")) {
                                        require(request.length <= 18000000 && pending == null)
                                        val (mime, suffix) = when (action) {
                                            "chart" -> "image/svg+xml" to ".svg"
                                            "report" -> "text/plain" to ".txt"
                                            else -> "application/json" to ".json"
                                        }
                                        val body = if (action == "save") request else JSONObject(request).getString("content")
                                        val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                                            addCategory(Intent.CATEGORY_OPENABLE)
                                            type = mime
                                            putExtra(Intent.EXTRA_TITLE, "BioGen-" + System.currentTimeMillis() + suffix)
                                        }
                                        pending = body
                                        try { save.launch(intent) } catch (e: Exception) { pending = null; throw e }
                                        JSONObject().put("ok", true)
                                    } else {
                                        require(request.length <= 4096)
                                        withContext(Dispatchers.IO) { api.handle(action, JSONObject(request)) }
                                    }
                                } catch (cancel: CancellationException) {
                                    throw cancel
                                } catch (e: Exception) {
                                    val msg = when (e) {
                                        is IllegalStateException -> e.message ?: "Check the connection."
                                        is IllegalArgumentException -> "Check your credentials and input format."
                                        else -> "Request failed. Check the network and Galaxy job status before retrying."
                                    }
                                    JSONObject().put("error", msg)
                                }
                                val encoded = JSONObject.quote(response.toString())
                                view?.evaluateJavascript("window.receiveRun($id,$encoded)", null)
                            }
                        }
                    },
                    "RunsNative",
                )
                loadUrl(BiogenStudioMode.RUNS.assetPath + "#" + vm.researchStartPage.fragment)
            }
        },
    )
}
