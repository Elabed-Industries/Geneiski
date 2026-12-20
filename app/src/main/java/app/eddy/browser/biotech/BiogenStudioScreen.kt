package app.eddy.browser.biotech

import android.annotation.SuppressLint
import android.net.Uri
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import app.eddy.browser.R
import app.eddy.browser.browser.BrowserViewModel
import app.eddy.browser.browser.Screen
import app.eddy.browser.browser.UiEffect
import app.eddy.browser.util.str

private const val BIOGEN_ASSET_HOST = "appassets.androidplatform.net"

/**
 * Embedded scientific workbench hosting the full STARK BioGen 2.0 Scientific Browser
 * (7 project categories, strict CSV templates, Offline 2D QSAR, Controlled Reference Reader,
 * IndexedDB Local Library) and RNA-Lite Suite (RNA-seq DE/Volcano/PCA/GSEA/Heatmap/UMAP/KM,
 * Genomics, Proteomics 3Dmol AlphaFold, Metabolomics RDKit, InstaDock+ADMET+PLIP+BOILED-Egg,
 * Benchling Sequence Lab) over a secure HTTPS WebViewAssetLoader origin.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun BiogenStudioScreen(vm: BrowserViewModel) {
    val context = LocalContext.current
    val mode = vm.biogenStudioMode
    var progress by remember { mutableIntStateOf(100) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val assetLoader = remember(context) {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(context))
            .build()
    }

    LaunchedEffect(mode) {
        val target = mode.assetPath
        val wv = webViewRef ?: return@LaunchedEffect
        if (mode != BiogenStudioMode.RUNS && wv.url != target) wv.loadUrl(target)
    }

    DisposableEffect(mode == BiogenStudioMode.RUNS) {
        onDispose {
            webViewRef?.destroy()
            webViewRef = null
        }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                IconButton(
                    onClick = { vm.screen = Screen.BROWSER },
                    modifier = Modifier.size(48.dp).testTag("biogen_studio_back"),
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, str(R.string.back))
                }

                val visibleModes = listOf(BiogenStudioMode.RUNS, BiogenStudioMode.STARK_BIOGEN)
                SingleChoiceSegmentedButtonRow(
                    Modifier.weight(1f).testTag("biogen_studio_switcher"),
                ) {
                    visibleModes.forEachIndexed { idx, entry ->
                        SegmentedButton(
                            selected = mode == entry,
                            onClick = { vm.biogenStudioMode = entry },
                            shape = SegmentedButtonDefaults.itemShape(idx, visibleModes.size),
                            modifier = Modifier.testTag("biogen_mode_${entry.name.lowercase()}"),
                        ) {
                            Text(
                                if (entry == BiogenStudioMode.STARK_BIOGEN) str(R.string.simple_home_biology_short) else str(R.string.simple_home_analysis_short),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }

                if (mode != BiogenStudioMode.RUNS) FilledTonalButton(
                    onClick = { vm.screen = Screen.BIOTECH_AGENT },
                    shape = CircleShape,
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("biogen_studio_ask_agent"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Agent", style = MaterialTheme.typography.labelMedium)
                }

                if (mode != BiogenStudioMode.RUNS) IconButton(
                    onClick = { webViewRef?.reload() },
                    modifier = Modifier.size(48.dp).testTag("biogen_studio_reload"),
                ) {
                    Icon(Icons.Rounded.Refresh, str(R.string.reload))
                }
            }

            if (mode != BiogenStudioMode.RUNS && progress in 1..99) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (mode == BiogenStudioMode.RUNS) {
                Box(Modifier.weight(1f).fillMaxWidth()) { RunsView(vm) }
            } else Box(Modifier.weight(1f).fillMaxWidth()) {
                AndroidView(
                    factory = { ctx ->
                        WebView(ctx).apply {
                            layoutParams = ViewGroup.LayoutParams(
                                ViewGroup.LayoutParams.MATCH_PARENT,
                                ViewGroup.LayoutParams.MATCH_PARENT,
                            )
                            settings.apply {
                                javaScriptEnabled = true
                                domStorageEnabled = true
                                databaseEnabled = true
                                useWideViewPort = true
                                loadWithOverviewMode = true
                                builtInZoomControls = true
                                displayZoomControls = false
                                allowFileAccess = false
                                allowContentAccess = true
                                mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                            }

                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun openRuns() { post { vm.biogenStudioMode = BiogenStudioMode.RUNS } }

                                    @JavascriptInterface
                                    fun openInBrowser(url: String) {
                                        if (url.startsWith("https://") || url.startsWith("http://")) {
                                            post { vm.openInNewTab(url) }
                                        }
                                    }

                                    @JavascriptInterface
                                    fun shareReport(text: String) {
                                        if (text.isNotBlank()) {
                                            post { vm.shareText(text) }
                                        }
                                    }
                                },
                                "AndroidBioBridge",
                            )

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): WebResourceResponse? {
                                    if (request.url.host.equals(BIOGEN_ASSET_HOST, ignoreCase = true)) {
                                        return assetLoader.shouldInterceptRequest(request.url)
                                    }
                                    return null
                                }

                                override fun shouldOverrideUrlLoading(
                                    view: WebView,
                                    request: WebResourceRequest,
                                ): Boolean {
                                    val url = request.url.toString()
                                    val host = request.url.host.orEmpty()
                                    if (host.equals(BIOGEN_ASSET_HOST, ignoreCase = true)) return false
                                    if (url.startsWith("https://") || url.startsWith("http://")) {
                                        vm.openInNewTab(url)
                                        return true
                                    }
                                    return false
                                }
                            }

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView, newProgress: Int) {
                                    progress = newProgress
                                }

                                override fun onShowFileChooser(
                                    webView: WebView,
                                    filePathCallback: ValueCallback<Array<Uri>>,
                                    fileChooserParams: FileChooserParams,
                                ): Boolean {
                                    vm.effects.trySend(UiEffect.ChooseFile(filePathCallback, fileChooserParams))
                                    return true
                                }
                            }

                            setDownloadListener { url, _, _, mime, _ ->
                                if (url.startsWith("data:", ignoreCase = true)) {
                                    vm.shareText(url)
                                } else if (url.startsWith("https://") || url.startsWith("http://")) {
                                    vm.openInNewTab(url)
                                }
                            }

                            loadUrl(mode.assetPath)
                            webViewRef = this
                        }
                    },
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}
