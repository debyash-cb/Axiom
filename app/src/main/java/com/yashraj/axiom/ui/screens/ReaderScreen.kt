package com.yashraj.axiom.ui.screens

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.yashraj.axiom.ui.components.AiAssistantSheet
import com.yashraj.axiom.ui.components.DraggableAiOrb
import com.yashraj.axiom.ui.theme.subjectAccentColor
import com.yashraj.axiom.ui.viewmodel.ActiveSession
import com.yashraj.axiom.ui.viewmodel.AxiomUiState

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ReaderScreen(
    session: ActiveSession,
    state: AxiomUiState,
    interceptRequest: (Uri) -> WebResourceResponse?,
    onPageContextExtracted: (String) -> Unit,
    onTogglePageContext: (Boolean) -> Unit,
    onSendAiPrompt: (String) -> Unit,
    onStopGeneration: () -> Unit,
    onClearChat: () -> Unit,
    onBack: () -> Unit
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var showAiModal by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    val accent = subjectAccentColor(session.chapter.subject)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .onSizeChanged { containerSize = it }
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Sleek Reader Header
            Surface(
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.chapter.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = session.chapter.subject,
                                style = MaterialTheme.typography.labelMedium,
                                color = accent
                            )
                            Spacer(Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(999.dp),
                                color = accent.copy(alpha = 0.16f)
                            ) {
                                Text(
                                    text = session.mode.badgeLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = accent,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    IconButton(onClick = { webViewRef?.reload() }) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = "Reload page",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Offline HTML WebView
            AndroidView(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        settings.cacheMode = WebSettings.LOAD_NO_CACHE
                        settings.builtInZoomControls = true
                        settings.displayZoomControls = false
                        settings.useWideViewPort = true
                        settings.loadWithOverviewMode = true

                        addJavascriptInterface(
                            object {
                                @JavascriptInterface
                                fun getStartMode(): String = session.mode.id

                                @JavascriptInterface
                                fun getChapterTitle(): String = session.chapter.title

                                @JavascriptInterface
                                fun sendContextToAi(text: String) {
                                    onPageContextExtracted(text)
                                }
                            },
                            "AxiomBridge"
                        )

                        webChromeClient = WebChromeClient()
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(
                                view: WebView?,
                                request: WebResourceRequest?
                            ): WebResourceResponse? {
                                val uri = request?.url ?: return null
                                return interceptRequest(uri)
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                view?.evaluateJavascript(
                                    "(function(){ return (document.body && document.body.innerText) ? document.body.innerText.slice(0, 2200) : ''; })()"
                                ) { raw ->
                                    val cleaned = raw
                                        ?.trim('"')
                                        ?.replace("\\n", "\n")
                                        ?.replace("\\t", " ")
                                        .orEmpty()
                                    if (cleaned.isNotBlank()) {
                                        onPageContextExtracted(cleaned)
                                    }
                                }
                            }
                        }

                        loadUrl(session.url)
                        webViewRef = this
                    }
                },
                update = { view ->
                    if (view.url != session.url) {
                        view.loadUrl(session.url)
                    }
                }
            )
        }

        // Hovering Draggable AI Button
        DraggableAiOrb(
            containerSize = containerSize,
            isModelLoaded = state.loadedModelName != null,
            onClick = { showAiModal = true }
        )

        if (showAiModal) {
            AiAssistantSheet(
                chapterTitle = session.chapter.title,
                loadedModelName = state.loadedModelName,
                ragChunkCount = state.ragChunkCount,
                usePageContext = state.usePageContextInAi,
                messages = state.chatMessages,
                isGenerating = state.isGenerating,
                onTogglePageContext = onTogglePageContext,
                onSendPrompt = onSendAiPrompt,
                onStopGeneration = onStopGeneration,
                onClearChat = onClearChat,
                onDismiss = { showAiModal = false }
            )
        }
    }
}
