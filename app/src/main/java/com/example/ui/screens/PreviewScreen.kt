package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.ConsoleMessage
import android.webkit.JsResult
import android.webkit.WebChromeClient
import android.webkit.WebView
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DesktopWindows
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TabletAndroid
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.data.IdeProject
import com.example.data.ProjectFile
import com.example.ui.components.CloudServerNoticeBanner
import com.example.ui.components.EmptyPlaceholderCard
import com.example.ui.theme.MonoFontFamily

private enum class PreviewViewport(val label: String) {
    MOBILE("Mobile"),
    TABLET("Tablet"),
    DESKTOP("Desktop")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(
    project: IdeProject?,
    files: List<ProjectFile>,
    onBack: () -> Unit,
    onGeneratePreviewWithAgent: () -> Unit
) {
    BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Live Preview", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        PreviewPane(
            project = project,
            files = files,
            onGeneratePreviewWithAgent = onGeneratePreviewWithAgent,
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        )
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PreviewPane(
    project: IdeProject?,
    files: List<ProjectFile>,
    onGeneratePreviewWithAgent: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var viewport by remember { mutableStateOf(PreviewViewport.MOBILE) }
    var reloadNonce by remember { mutableIntStateOf(0) }
    val consoleLogs = remember { mutableStateListOf<String>() }

    val htmlFile = remember(files) {
        files.firstOrNull { it.name.equals("index.html", ignoreCase = true) }
            ?: files.firstOrNull { it.language == "html" }
    }

    val bundledHtml = remember(htmlFile, files, reloadNonce) {
        htmlFile?.content?.let { raw ->
            val allCss = files
                .filter { it.name.endsWith(".css", ignoreCase = true) && !it.directory }
                .joinToString("\n") { it.content }
            val allJs = files
                .filter {
                    it.name.endsWith(".js", ignoreCase = true) &&
                        !it.directory &&
                        !it.name.endsWith("config.js", ignoreCase = true)
                }
                .joinToString("\n") { it.content }

            var html = raw
            if (allCss.isNotBlank() && !html.contains(allCss.take(24))) {
                html = if (html.contains("</head>", ignoreCase = true)) {
                    html.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "<style>\n$allCss\n</style>\n</head>")
                } else {
                    "<style>\n$allCss\n</style>\n$html"
                }
            }
            if (allJs.isNotBlank() && !html.contains(allJs.take(24))) {
                html = if (html.contains("</body>", ignoreCase = true)) {
                    html.replaceFirst(Regex("</body>", RegexOption.IGNORE_CASE), "<script>\n$allJs\n</script>\n</body>")
                } else {
                    "$html\n<script>\n$allJs\n</script>"
                }
            }
            html
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(
                    selected = viewport == PreviewViewport.MOBILE,
                    onClick = { viewport = PreviewViewport.MOBILE },
                    label = { Text("Mobile") },
                    leadingIcon = { Icon(Icons.Rounded.PhoneAndroid, null, Modifier.padding(0.dp)) }
                )
                FilterChip(
                    selected = viewport == PreviewViewport.TABLET,
                    onClick = { viewport = PreviewViewport.TABLET },
                    label = { Text("Tablet") },
                    leadingIcon = { Icon(Icons.Rounded.TabletAndroid, null, Modifier.padding(0.dp)) }
                )
                FilterChip(
                    selected = viewport == PreviewViewport.DESKTOP,
                    onClick = { viewport = PreviewViewport.DESKTOP },
                    label = { Text("Web") },
                    leadingIcon = { Icon(Icons.Rounded.DesktopWindows, null, Modifier.padding(0.dp)) }
                )
            }
            IconButton(onClick = {
                consoleLogs.clear()
                reloadNonce++
            }) {
                Icon(Icons.Rounded.Refresh, contentDescription = "Refresh preview")
            }
        }

        if (bundledHtml != null) {
            val maxW = when (viewport) {
                PreviewViewport.MOBILE -> 390.dp
                PreviewViewport.TABLET -> 640.dp
                PreviewViewport.DESKTOP -> 980.dp
            }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.TopCenter
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .widthIn(max = maxW)
                        .fillMaxSize()
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    AndroidView(
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = true
                                settings.domStorageEnabled = true
                                settings.allowFileAccess = false
                                settings.allowContentAccess = false
                                webChromeClient = object : WebChromeClient() {
                                    override fun onConsoleMessage(msg: ConsoleMessage): Boolean {
                                        consoleLogs.add("[${msg.messageLevel()}] ${msg.message()}")
                                        return true
                                    }

                                    override fun onJsAlert(
                                        view: WebView?,
                                        url: String?,
                                        message: String?,
                                        result: JsResult?
                                    ): Boolean {
                                        consoleLogs.add("[ALERT] ${message.orEmpty()}")
                                        result?.confirm()
                                        return true
                                    }

                                    override fun onJsConfirm(
                                        view: WebView?,
                                        url: String?,
                                        message: String?,
                                        result: JsResult?
                                    ): Boolean {
                                        consoleLogs.add("[CONFIRM] ${message.orEmpty()}")
                                        result?.confirm()
                                        return true
                                    }
                                }
                            }
                        },
                        update = { webView ->
                            val loadKey = "$reloadNonce:${bundledHtml.hashCode()}:${bundledHtml.length}"
                            if (webView.tag != loadKey) {
                                webView.tag = loadKey
                                webView.loadDataWithBaseURL(
                                    null,
                                    bundledHtml,
                                    "text/html",
                                    "UTF-8",
                                    null
                                )
                            }
                        }
                    )
                }
            }

            if (consoleLogs.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(104.dp)
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Console Logs (${consoleLogs.size})", style = MaterialTheme.typography.labelSmall)
                            IconButton(onClick = { consoleLogs.clear() }) {
                                Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear console logs")
                            }
                        }
                        consoleLogs.takeLast(3).forEach { log ->
                            Text(
                                text = log,
                                fontFamily = MonoFontFamily,
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1
                            )
                        }
                    }
                }
            }
        } else {
            CloudServerNoticeBanner(
                title = "Native Preview Needs Cloud Emulator",
                body = "${project?.framework ?: "This project"} does not include a standalone index.html web preview. Flutter Web / HTML-CSS-JS apps render live right here in WebView; native Android/Expo/Kotlin previews require a Cloud Android Emulator endpoint."
            )
            EmptyPlaceholderCard(
                title = "No HTML preview entry found",
                subtitle = "Generate a self-contained index.html prototype with Nexora Agent for instant on-device live preview.",
                ctaLabel = "Generate Preview with Agent",
                onCtaClick = onGeneratePreviewWithAgent
            )
        }
    }
}
