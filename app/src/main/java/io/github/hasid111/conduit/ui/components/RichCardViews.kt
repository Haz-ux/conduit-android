package io.github.hasid111.conduit.ui.components

import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color as AndroidColor
import android.webkit.WebSettings
import android.webkit.WebView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.OpenInFull
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.delay

/**
 * Conduit Diff Card for unified `diff` / `patch` blocks with +added / -removed counters
 * and colored line highlights.
 */
@Composable
fun DiffBlockCard(
    diffText: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val context = LocalContext.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }

    val lines = remember(diffText) { diffText.lines() }
    val addedCount = remember(lines) { lines.count { it.startsWith("+") && !it.startsWith("+++") } }
    val removedCount = remember(lines) { lines.count { it.startsWith("-") && !it.startsWith("---") } }
    val shape = RoundedCornerShape(ConduitRadii.CodeBlock)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.codeBg)
            .border(1.dp, palette.line, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.cardSurface)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("diff", style = MaterialTheme.typography.labelSmall, color = palette.textTertiary)
                if (addedCount > 0) {
                    Text("+$addedCount", style = MaterialTheme.typography.labelSmall, color = palette.success)
                }
                if (removedCount > 0) {
                    Text("−$removedCount", style = MaterialTheme.typography.labelSmall, color = palette.danger)
                }
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Diff", diffText))
                        copied = true
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy diff",
                    tint = if (copied) palette.success else palette.textTertiary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = if (copied) "Copied" else "Copy",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (copied) palette.success else palette.textTertiary,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 6.dp),
        ) {
            lines.forEach { line ->
                val (bg, fg) = when {
                    line.startsWith("+") && !line.startsWith("+++") ->
                        palette.success.copy(alpha = 0.14f) to palette.success
                    line.startsWith("-") && !line.startsWith("---") ->
                        palette.danger.copy(alpha = 0.14f) to palette.danger
                    line.startsWith("@@") ->
                        palette.working.copy(alpha = 0.12f) to palette.working
                    else -> Color.Transparent to palette.textSecondary
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(bg)
                        .padding(horizontal = 12.dp, vertical = 1.dp),
                ) {
                    Text(text = line.ifEmpty { " " }, style = ConduitCodeTextStyle, color = fg)
                }
            }
        }
    }
}

/**
 * Display LaTeX math block rendered with KaTeX in a lightweight transparent WebView,
 * with a clean toggle to inspect/copy the raw LaTeX source.
 */
@Composable
fun MathBlockCard(
    latex: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val shape = RoundedCornerShape(ConduitRadii.CodeBlock)
    val textColorHex = if (palette.isDark) "#FFFFFF" else "#111318"
    val escaped = remember(latex) { escapeForJsString(latex.trim()) }
    val html = remember(escaped, textColorHex) {
        """
        <!doctype html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <link rel="stylesheet" href="https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/katex.min.css">
          <script defer src="https://cdn.jsdelivr.net/npm/katex@0.16.11/dist/katex.min.js"></script>
          <style>
            html, body { margin: 0; padding: 8px 12px; background: transparent; color: $textColorHex; overflow-x: auto; font-family: system-ui, sans-serif; }
            #math { text-align: center; font-size: 16px; }
          </style>
        </head>
        <body>
          <div id="math"><code>${escapeHtml(latex.trim())}</code></div>
          <script>
            window.addEventListener('load', function() {
              if (window.katex) {
                try {
                  katex.render("$escaped", document.getElementById('math'), { displayMode: true, throwOnError: false });
                } catch (e) {}
              }
            });
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.line, shape),
    ) {
        SandboxedWebView(
            html = html,
            height = 84.dp,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/**
 * Mermaid diagram card with Diagram / Code toggle and Full-screen viewer.
 */
@Composable
fun MermaidDiagramCard(
    diagramSource: String,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var showCode by remember { mutableStateOf(false) }
    var fullScreen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ConduitRadii.CodeBlock)

    val mermaidTheme = if (palette.isDark) "dark" else "default"
    val bgHex = if (palette.isDark) "#12141B" else "#FFFFFF"
    val html = remember(diagramSource, mermaidTheme, bgHex) {
        """
        <!doctype html>
        <html>
        <head>
          <meta name="viewport" content="width=device-width, initial-scale=1.0">
          <script src="https://cdn.jsdelivr.net/npm/mermaid@11/dist/mermaid.min.js"></script>
          <style>
            html, body { margin: 0; padding: 10px; background: $bgHex; color: ${if (palette.isDark) "#fff" else "#111"}; font-family: system-ui, sans-serif; }
            .mermaid { display: flex; justify-content: center; }
          </style>
        </head>
        <body>
          <div class="mermaid">${escapeHtml(diagramSource)}</div>
          <script>
            if (window.mermaid) {
              mermaid.initialize({ startOnLoad: true, theme: '$mermaidTheme', securityLevel: 'strict' });
            }
          </script>
        </body>
        </html>
        """.trimIndent()
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.codeBg)
            .border(1.dp, palette.line, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.cardSurface)
                .padding(horizontal = 12.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("mermaid", style = MaterialTheme.typography.labelSmall, color = palette.accent)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { showCode = !showCode }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (showCode) Icons.Rounded.Visibility else Icons.Rounded.Code,
                        contentDescription = "Toggle Mermaid code",
                        tint = palette.textTertiary,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = if (showCode) "Diagram" else "Source",
                        style = MaterialTheme.typography.labelSmall,
                        color = palette.textTertiary,
                    )
                }
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Expand diagram",
                    tint = palette.textTertiary,
                    modifier = Modifier
                        .size(16.dp)
                        .clickable { fullScreen = true },
                )
            }
        }

        if (showCode) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(12.dp),
            ) {
                Text(text = diagramSource, style = ConduitCodeTextStyle, color = palette.textPrimary)
            }
        } else {
            SandboxedWebView(html = html, height = 240.dp, modifier = Modifier.fillMaxWidth())
        }
    }

    if (fullScreen) {
        FullScreenWebDialog(html = html, onDismiss = { fullScreen = false })
    }
}

/**
 * Interactive `::preview` HTML card rendered in a sandboxed WebView with `window.hermes.send`
 * safely stubbed to return `{ status: 'undelivered' }` (matching upstream Conduit).
 */
@Composable
fun HtmlPreviewCard(
    rawHtml: String,
    title: String = "Interactive Preview",
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    var fullScreen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(ConduitRadii.Card)

    val wrappedHtml = remember(rawHtml) {
        val guardScript = """<script>window.hermes={send:function(){return Promise.resolve({status:'undelivered'});}};</script>"""
        val headMatch = Regex("<head[^>]*>", RegexOption.IGNORE_CASE).find(rawHtml)
        if (headMatch != null) {
            rawHtml.replaceRange(headMatch.range, "${headMatch.value}$guardScript")
        } else {
            "<!doctype html><html><head><meta name=\"viewport\" content=\"width=device-width,initial-scale=1\">$guardScript</head><body>$rawHtml</body></html>"
        }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(palette.cardSurface)
            .border(1.dp, palette.lineStrong, shape),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(palette.glassStrong)
                .padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(title, style = MaterialTheme.typography.labelMedium, color = palette.accent)
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { fullScreen = true }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.OpenInFull,
                    contentDescription = "Open full screen",
                    tint = palette.textSecondary,
                    modifier = Modifier.size(14.dp),
                )
                Text("Full Screen", style = MaterialTheme.typography.labelSmall, color = palette.textSecondary)
            }
        }

        SandboxedWebView(html = wrappedHtml, height = 280.dp, modifier = Modifier.fillMaxWidth())
    }

    if (fullScreen) {
        FullScreenWebDialog(html = wrappedHtml, onDismiss = { fullScreen = false })
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SandboxedWebView(
    html: String,
    height: Dp?,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = if (height != null) modifier.height(height) else modifier.fillMaxSize(),
        factory = { context ->
            WebView(context).apply {
                setBackgroundColor(AndroidColor.TRANSPARENT)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    cacheMode = WebSettings.LOAD_DEFAULT
                    builtInZoomControls = true
                    displayZoomControls = false
                }
                loadDataWithBaseURL("https://conduit.local/", html, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            if (webView.tag != html) {
                webView.tag = html
                webView.loadDataWithBaseURL("https://conduit.local/", html, "text/html", "UTF-8", null)
            }
        },
    )
}

@Composable
private fun FullScreenWebDialog(
    html: String,
    onDismiss: () -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0xFF0B0D12)),
        ) {
            SandboxedWebView(html = html, height = null, modifier = Modifier.fillMaxSize())
            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(16.dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.65f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close full screen",
                    tint = Color.White,
                )
            }
        }
    }
}

private fun escapeHtml(raw: String): String =
    raw.replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")

private fun escapeForJsString(raw: String): String =
    raw.replace("\\", "\\\\")
        .replace("\"", "\\\"")
        .replace("\n", "\\n")
        .replace("\r", "")
