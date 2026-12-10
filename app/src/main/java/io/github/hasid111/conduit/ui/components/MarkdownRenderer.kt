package io.github.hasid111.conduit.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckBox
import androidx.compose.material.icons.rounded.CheckBoxOutlineBlank
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.hasid111.conduit.ui.theme.ConduitCodeTextStyle
import io.github.hasid111.conduit.ui.theme.ConduitPalette
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette
import kotlinx.coroutines.delay

sealed interface MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock
    data class Paragraph(val text: String) : MarkdownBlock
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock
    data class BlockQuote(val text: String) : MarkdownBlock
    data class BulletItem(val text: String) : MarkdownBlock
    data class NumberedItem(val number: String, val text: String) : MarkdownBlock
    data class TaskItem(val checked: Boolean, val text: String) : MarkdownBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock
    data class MathBlock(val latex: String) : MarkdownBlock
    data class HtmlPreview(val html: String, val title: String = "Interactive Preview") : MarkdownBlock
    data object Divider : MarkdownBlock
}

object MarkdownParser {
    private val HEADING_REGEX = Regex("""^(#{1,6})\s+(.+)$""")
    private val TASK_REGEX = Regex("""^[-*+]\s+\[([ xX])]\s+(.+)$""")
    private val BULLET_REGEX = Regex("""^[-*+]\s+(.+)$""")
    private val NUMBERED_REGEX = Regex("""^(\d+[.)])\s+(.+)$""")
    private val DIVIDER_REGEX = Regex("""^(\*{3,}|-{3,}|_{3,})$""")
    private val TABLE_SEP_REGEX = Regex("""^\|?(\s*:?-+:?\s*\|)+\s*:?-+:?\s*\|?$""")

    private fun parseTableRow(line: String): List<String> =
        line.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split("|")
            .map { it.trim() }

    fun parse(markdown: String): List<MarkdownBlock> {
        val blocks = mutableListOf<MarkdownBlock>()
        val lines = markdown.lines()
        var i = 0

        while (i < lines.size) {
            val line = lines[i]
            val trimmed = line.trim()

            if (trimmed.isEmpty()) {
                i++
                continue
            }

            if (trimmed.startsWith("```")) {
                val lang = trimmed.removePrefix("```").trim()
                val codeLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines += lines[i]
                    i++
                }
                if (i < lines.size) i++ // skip closing fence
                val body = codeLines.joinToString("\n")
                if (lang.equals("html-preview", ignoreCase = true) || lang.equals("preview", ignoreCase = true)) {
                    blocks += MarkdownBlock.HtmlPreview(html = body)
                } else {
                    blocks += MarkdownBlock.CodeBlock(language = lang, code = body)
                }
                continue
            }

            if (trimmed.startsWith(":::preview") || trimmed.startsWith("::preview")) {
                val previewLines = mutableListOf<String>()
                i++
                while (i < lines.size && !lines[i].trim().startsWith(":::") && !lines[i].trim().startsWith("::")) {
                    previewLines += lines[i]
                    i++
                }
                if (i < lines.size) i++
                if (previewLines.isNotEmpty()) {
                    blocks += MarkdownBlock.HtmlPreview(html = previewLines.joinToString("\n"))
                }
                continue
            }

            if (trimmed.startsWith("$$") || trimmed == "\\[") {
                val closing = if (trimmed == "\\[") "\\]" else "$$"
                val singleLine = trimmed.startsWith("$$") && trimmed.length > 4 && trimmed.endsWith("$$")
                if (singleLine) {
                    blocks += MarkdownBlock.MathBlock(trimmed.removeSurrounding("$$").trim())
                    i++
                    continue
                }
                val mathLines = mutableListOf<String>()
                val firstRemainder = trimmed.removePrefix("$$").removePrefix("\\[").trim()
                if (firstRemainder.isNotEmpty()) mathLines += firstRemainder
                i++
                while (i < lines.size && !lines[i].trim().endsWith(closing)) {
                    mathLines += lines[i]
                    i++
                }
                if (i < lines.size) {
                    val lastRemainder = lines[i].trim().removeSuffix(closing).trim()
                    if (lastRemainder.isNotEmpty()) mathLines += lastRemainder
                    i++
                }
                blocks += MarkdownBlock.MathBlock(mathLines.joinToString("\n").trim())
                continue
            }

            if (DIVIDER_REGEX.matches(trimmed)) {
                blocks += MarkdownBlock.Divider
                i++
                continue
            }

            HEADING_REGEX.matchEntire(trimmed)?.let { m ->
                blocks += MarkdownBlock.Heading(level = m.groupValues[1].length, text = m.groupValues[2].trim())
                i++
                continue
            }

            TASK_REGEX.matchEntire(trimmed)?.let { m ->
                blocks += MarkdownBlock.TaskItem(
                    checked = m.groupValues[1].equals("x", ignoreCase = true),
                    text = m.groupValues[2],
                )
                i++
                continue
            }

            BULLET_REGEX.matchEntire(trimmed)?.let { m ->
                blocks += MarkdownBlock.BulletItem(m.groupValues[1])
                i++
                continue
            }

            NUMBERED_REGEX.matchEntire(trimmed)?.let { m ->
                blocks += MarkdownBlock.NumberedItem(m.groupValues[1], m.groupValues[2])
                i++
                continue
            }

            if (trimmed.startsWith(">")) {
                val quoteLines = mutableListOf<String>()
                while (i < lines.size && lines[i].trim().startsWith(">")) {
                    quoteLines += lines[i].trim().removePrefix(">").trimStart()
                    i++
                }
                blocks += MarkdownBlock.BlockQuote(quoteLines.joinToString("\n"))
                continue
            }

            if (trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
                val headers = parseTableRow(trimmed)
                i += 2
                val rows = mutableListOf<List<String>>()
                while (i < lines.size) {
                    val rowLine = lines[i].trim()
                    if (rowLine.isEmpty() || !rowLine.contains("|")) break
                    rows += parseTableRow(rowLine)
                    i++
                }
                blocks += MarkdownBlock.Table(headers = headers, rows = rows)
                continue
            }

            val paraLines = mutableListOf<String>()
            while (i < lines.size) {
                val next = lines[i].trim()
                if (next.isEmpty() ||
                    next.startsWith("```") ||
                    next.startsWith(":::preview") ||
                    next.startsWith("::preview") ||
                    next.startsWith("$$") ||
                    next == "\\[" ||
                    next.startsWith(">") ||
                    DIVIDER_REGEX.matches(next) ||
                    HEADING_REGEX.matches(next) ||
                    TASK_REGEX.matches(next) ||
                    BULLET_REGEX.matches(next) ||
                    NUMBERED_REGEX.matches(next)
                ) {
                    break
                }
                paraLines += lines[i]
                i++
            }
            if (paraLines.isNotEmpty()) {
                blocks += MarkdownBlock.Paragraph(paraLines.joinToString("\n"))
            }
        }
        return blocks
    }
}

private fun isAllowedUrlScheme(url: String): Boolean {
    val uri = Uri.parse(url)
    return when (uri.scheme) {
        "http", "https" -> true
        "conduit" -> uri.host == "pair"
        else -> false
    }
}

private fun isExternalHttpUrl(url: String): Boolean {
    val uri = Uri.parse(url)
    return uri.scheme in setOf("http", "https")
}

@Composable
fun MarkdownText(
    markdown: String,
    textColor: Color = LocalConduitPalette.current.textPrimary,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }

    // URL confirmation dialog state
    var pendingUrl by remember { mutableStateOf<String?>(null) }
    val showConfirmation = pendingUrl != null

    // Validated URL opener: only allows http/https (with confirmation) and conduit://pair.
    // Arbitrary schemes (intent://, content://, file://, custom-scheme://) are blocked.
    fun safeOpenUrl(url: String) {
        if (!isAllowedUrlScheme(url)) return
        if (isExternalHttpUrl(url)) {
            pendingUrl = url
        } else {
            uriHandler.openUri(url)
        }
    }

    SelectionContainer {
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.titleLarge.copy(fontSize = 21.sp)
                        2 -> MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp)
                        3 -> MaterialTheme.typography.titleMedium
                        else -> MaterialTheme.typography.titleSmall
                    }
                    Text(
                        text = buildInlineAnnotatedString(block.text, palette, textColor) { url ->
                            safeOpenUrl(url)
                        },
                        style = style,
                        color = textColor,
                    )
                }

                is MarkdownBlock.Paragraph -> {
                    Text(
                        text = buildInlineAnnotatedString(block.text, palette, textColor) { url ->
                            safeOpenUrl(url)
                        },
                        style = MaterialTheme.typography.bodyLarge,
                        color = textColor,
                    )
                }

                is MarkdownBlock.CodeBlock -> {
                    when {
                        block.language.equals("mermaid", ignoreCase = true) -> {
                            MermaidDiagramCard(diagramSource = block.code)
                        }

                        block.language.equals("diff", ignoreCase = true) ||
                            block.language.equals("patch", ignoreCase = true) -> {
                            DiffBlockCard(diffText = block.code)
                        }

                        else -> {
                            HighlightedCodeBlock(
                                language = block.language,
                                code = block.code,
                            )
                        }
                    }
                }

                is MarkdownBlock.MathBlock -> {
                    MathBlockCard(latex = block.latex)
                }

                is MarkdownBlock.HtmlPreview -> {
                    HtmlPreviewCard(rawHtml = block.html, title = block.title)
                }

                is MarkdownBlock.BlockQuote -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(palette.cardSurface)
                            .border(1.dp, palette.line, RoundedCornerShape(10.dp))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 22.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(palette.accent)
                        )
                        Text(
                            text = buildInlineAnnotatedString(block.text, palette, palette.textSecondary) { url ->
                                safeOpenUrl(url)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textSecondary,
                        )
                    }
                }

                is MarkdownBlock.BulletItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = "•",
                            style = MaterialTheme.typography.bodyLarge,
                            color = palette.accent,
                        )
                        Text(
                            text = buildInlineAnnotatedString(block.text, palette, textColor) { url ->
                            safeOpenUrl(url)
                        },
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.NumberedItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        Text(
                            text = block.number,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = palette.accent,
                        )
                        Text(
                            text = buildInlineAnnotatedString(block.text, palette, textColor) { url ->
                            safeOpenUrl(url)
                        },
                            style = MaterialTheme.typography.bodyLarge,
                            color = textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.TaskItem -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            imageVector = if (block.checked) Icons.Rounded.CheckBox else Icons.Rounded.CheckBoxOutlineBlank,
                            contentDescription = null,
                            tint = if (block.checked) palette.success else palette.textTertiary,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = buildInlineAnnotatedString(block.text, palette, textColor) { url ->
                            safeOpenUrl(url)
                        },
                            style = MaterialTheme.typography.bodyLarge.copy(
                                textDecoration = if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                            ),
                            color = if (block.checked) palette.textTertiary else textColor,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                is MarkdownBlock.Table -> {
                    val tableShape = RoundedCornerShape(12.dp)
                    val colCount = maxOf(
                        block.headers.size,
                        block.rows.maxOfOrNull { it.size } ?: 0,
                    )
                    if (colCount > 0) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(tableShape)
                                .border(1.dp, palette.lineStrong, tableShape)
                                .horizontalScroll(rememberScrollState()),
                        ) {
                            Row(
                                modifier = Modifier
                                    .background(palette.cardSurface)
                                    .padding(vertical = 8.dp),
                            ) {
                                for (c in 0 until colCount) {
                                    Text(
                                        text = block.headers.getOrElse(c) { "" },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = palette.textPrimary,
                                        modifier = Modifier
                                            .padding(horizontal = 12.dp),
                                    )
                                }
                            }
                            block.rows.forEach { row ->
                                HorizontalDivider(color = palette.line)
                                Row(modifier = Modifier.padding(vertical = 7.dp)) {
                                    for (c in 0 until colCount) {
                                        Text(
                                            text = buildInlineAnnotatedString(
                                                row.getOrElse(c) { "" },
                                                palette,
                                                textColor,
                                            ) { url ->
                                                safeOpenUrl(url)
                                            },
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = textColor,
                                            modifier = Modifier.padding(horizontal = 12.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                MarkdownBlock.Divider -> {
                    HorizontalDivider(color = palette.lineStrong)
                }
            }
        }
    }
    }

    // External URL confirmation dialog
    if (showConfirmation) {
        pendingUrl?.let { url ->
            AlertDialog(
                onDismissRequest = { pendingUrl = null },
                title = { Text("Open external link?") },
                text = {
                    Column(modifier = Modifier.widthIn(max = 260.dp)) {
                        Text(
                            text = url.take(120),
                            style = MaterialTheme.typography.bodyMedium,
                            color = palette.textPrimary,
                        )
                        Text(
                            text = "This will open $url in your browser.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.textTertiary,
                        )
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            uriHandler.openUri(url)
                            pendingUrl = null
                        },
                    ) {
                        Text("Open")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { pendingUrl = null },
                    ) {
                        Text("Cancel")
                    }
                },
            )
        }
    }
}

@Composable
private fun HighlightedCodeBlock(
    language: String,
    code: String,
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

    val shape = RoundedCornerShape(ConduitRadii.CodeBlock)
    val highlighted = remember(code, palette.isDark) {
        highlightCode(code, palette)
    }

    Column(
        modifier = Modifier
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
            Text(
                text = language.ifBlank { "code" }.lowercase(),
                style = MaterialTheme.typography.labelSmall,
                color = palette.textTertiary,
            )
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        cm.setPrimaryClip(ClipData.newPlainText("Code", code))
                        copied = true
                    }
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                    contentDescription = "Copy code",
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

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text(
                text = highlighted,
                style = ConduitCodeTextStyle,
            )
        }
    }
}

private val INLINE_TOKEN_REGEX = Regex(
    """(`[^`]+`)|(\*\*[^*]+\*\*)|(__[^_]+__)|(~~[^~]+~~)|(\*[^*\n]+\*)|(\[([^\]]+)]\((https?://[^)\s]+)\))"""
)

private fun buildInlineAnnotatedString(
    text: String,
    palette: ConduitPalette,
    baseColor: Color,
    onOpenUrl: (String) -> Unit,
): AnnotatedString = buildAnnotatedString {
    var cursor = 0
    INLINE_TOKEN_REGEX.findAll(text).forEach { match ->
        if (match.range.first > cursor) {
            append(text.substring(cursor, match.range.first))
        }
        val token = match.value
        when {
            token.startsWith("`") && token.endsWith("`") -> {
                withStyle(
                    SpanStyle(
                        fontFamily = FontFamily.Monospace,
                        fontSize = 13.sp,
                        background = palette.codeBg,
                        color = palette.accentSoft,
                    )
                ) {
                    append(" ${token.substring(1, token.length - 1)} ")
                }
            }

            (token.startsWith("**") && token.endsWith("**")) ||
                (token.startsWith("__") && token.endsWith("__")) -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = baseColor)) {
                    append(token.substring(2, token.length - 2))
                }
            }

            token.startsWith("~~") && token.endsWith("~~") -> {
                withStyle(SpanStyle(textDecoration = TextDecoration.LineThrough, color = palette.textTertiary)) {
                    append(token.substring(2, token.length - 2))
                }
            }

            token.startsWith("*") && token.endsWith("*") -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic, color = baseColor)) {
                    append(token.substring(1, token.length - 1))
                }
            }

            token.startsWith("[") -> {
                val label = match.groupValues[7]
                val url = match.groupValues[8]
                val link = LinkAnnotation.Url(
                    url = url,
                    styles = TextLinkStyles(
                        style = SpanStyle(
                            color = palette.accent,
                            textDecoration = TextDecoration.Underline,
                        )
                    ),
                    linkInteractionListener = { runCatching { onOpenUrl(url) } },
                )
                pushLink(link)
                append(label)
                pop()
            }
        }
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        append(text.substring(cursor))
    }
}

private val CODE_TOKEN_REGEX = Regex(
    """(//[^\n]*|#[^\n]*|/\*[\s\S]*?\*/)|("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*')|\b(\d+(?:\.\d+)?)\b|\b(fun|val|var|class|object|interface|data|sealed|enum|suspend|return|if|else|when|for|while|try|catch|import|package|def|async|await|const|let|function|export|from|type|true|false|null|None|SELECT|FROM|WHERE|INSERT|UPDATE|DELETE)\b"""
)

private fun highlightCode(code: String, palette: ConduitPalette): AnnotatedString {
    val commentColor = if (palette.isDark) Color(0xFF7B8499) else Color(0xFF6B7280)
    val stringColor = if (palette.isDark) Color(0xFF8ADBA3) else Color(0xFF177845)
    val numberColor = if (palette.isDark) Color(0xFFFAD47A) else Color(0xFFB9831F)
    val keywordColor = if (palette.isDark) Color(0xFF9E7AF5) else Color(0xFF6E47CC)

    return buildAnnotatedString {
        var cursor = 0
        CODE_TOKEN_REGEX.findAll(code).forEach { match ->
            if (match.range.first > cursor) {
                withStyle(SpanStyle(color = palette.textPrimary)) {
                    append(code.substring(cursor, match.range.first))
                }
            }
            val color = when {
                match.groupValues[1].isNotEmpty() -> commentColor
                match.groupValues[2].isNotEmpty() -> stringColor
                match.groupValues[3].isNotEmpty() -> numberColor
                else -> keywordColor
            }
            withStyle(SpanStyle(color = color)) {
                append(match.value)
            }
            cursor = match.range.last + 1
        }
        if (cursor < code.length) {
            withStyle(SpanStyle(color = palette.textPrimary)) {
                append(code.substring(cursor))
            }
        }
    }
}
