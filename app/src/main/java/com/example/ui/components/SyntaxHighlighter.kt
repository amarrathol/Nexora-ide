package com.example.ui.components

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import com.example.ui.theme.NexoraSemanticColors

private val KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "data", "sealed", "enum",
    "package", "import", "return", "if", "else", "when", "for", "while", "try", "catch",
    "override", "private", "public", "suspend", "async", "await", "const", "let", "function",
    "export", "default", "from", "def", "new", "final", "static", "void", "true", "false", "null"
)

private val TOKEN_REGEX = Regex(
    """(//.*$|#.*$|/\*[\s\S]*?\*/)|("(?:\\.|[^"\\])*"|'(?:\\.|[^'\\])*'|`[^`]*`)|(\b\d+(?:\.\d+)?\b)|(\b[A-Z][a-zA-Z0-9_]*\b)|(\b[a-z_][a-zA-Z0-9_]*\b)""",
    setOf(RegexOption.MULTILINE)
)

fun highlightCode(code: String, colors: NexoraSemanticColors): AnnotatedString = buildAnnotatedString {
    append(code)
    TOKEN_REGEX.findAll(code).forEach { match ->
        val range = match.range
        when {
            match.groups[1] != null -> addStyle(
                SpanStyle(color = colors.syntaxComment),
                range.first,
                range.last + 1
            )
            match.groups[2] != null -> addStyle(
                SpanStyle(color = colors.syntaxString),
                range.first,
                range.last + 1
            )
            match.groups[3] != null -> addStyle(
                SpanStyle(color = colors.syntaxNumber),
                range.first,
                range.last + 1
            )
            match.groups[4] != null -> addStyle(
                SpanStyle(color = colors.syntaxType),
                range.first,
                range.last + 1
            )
            match.groups[5] != null && match.value in KEYWORDS -> addStyle(
                SpanStyle(color = colors.syntaxKeyword, fontWeight = FontWeight.Medium),
                range.first,
                range.last + 1
            )
        }
    }
}
