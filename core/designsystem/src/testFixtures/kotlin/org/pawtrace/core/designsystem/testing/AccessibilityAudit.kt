package org.pawtrace.core.designsystem.testing

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutInfo
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsOwner
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import java.io.File

/**
 * Looks for what would stop somebody in what is on the screen (RNF-A11Y-01 to 03): controls without a name or
 * too small for a finger, texts that are cut, and news that a screen reader cannot say.
 *
 * The colours are the job of the test of the palettes.
 */
internal class AccessibilityAudit {
    private var hasLooked = false
    private var problems: List<String> = emptyList()
    private var cutTexts: List<String> = emptyList()
    private var transcript: List<String> = emptyList()

    /** Looks at the whole screen each time that it is drawn. Before that, a screen reader finds nothing. */
    @Composable
    fun Screen(content: @Composable () -> Unit) {
        val root = LocalView.current as RootForTest
        val density = LocalDensity.current
        Box(
            Modifier.drawWithContent {
                drawContent()
                look(root.semanticsOwner, density)
            },
        ) { content() }
    }

    /**
     * Fails if there is any problem.
     *
     * @param isPreview it shows the start of long texts on purpose, and something else shows them whole.
     * @param transcriptFile where to write what a screen reader would say, in its order, to read it.
     */
    fun assertClean(
        transcriptFile: File,
        isPreview: Boolean,
    ) {
        // Without a task of Roborazzi nothing is drawn, and there is nothing to look at.
        check(!isDrawing || hasLooked) { "The audit has not seen the screen" }
        val found = if (isPreview) problems else problems + cutTexts
        if (!hasLooked) return
        transcriptFile.parentFile?.mkdirs()
        transcriptFile.writeText(transcript.joinToString("\n", postfix = "\n"))
        if (found.isNotEmpty()) throw AssertionError(found.distinct().joinToString("\n", prefix = "Accessibility:\n"))
    }

    private fun look(
        screen: SemanticsOwner,
        density: Density,
    ) {
        // What does not fit on the screen is in the tree, but nobody can get to it.
        val stops = screen.getAllSemanticsNodes(mergingEnabled = true).filter { it.layoutInfo.isPlaced }
        val parts = screen.getAllSemanticsNodes(mergingEnabled = false)
        val speech = Speech(parts.associateBy { it.id }, stops.map { it.id }.toSet())
        transcript = stops.mapNotNull(speech::of)
        problems = stops.flatMap { it.problems(speech.words(it), density) }
        cutTexts = parts.mapNotNull { it.cutText() }
        hasLooked = true
    }

    private companion object {
        val SMALLEST = 48.dp
        val isDrawing: Boolean
            get() = listOf("record", "verify", "compare").any { System.getProperty("roborazzi.test.$it") == "true" }
    }

    private fun SemanticsNode.problems(
        words: String,
        density: Density,
    ): List<String> {
        // Compose also answers the touches around what is small. It counts them here only for a click.
        val isClick = SemanticsActions.OnClick in config
        val touch = with(density) { (if (isClick) touchBoundsInRoot.size else layoutInfo.size()).toDpSize() }
        // What does not fit in the picture is cut, and says nothing about its size.
        val isWhole = boundsInRoot.size.let { it.width >= size.width && it.height >= size.height }
        val isSmall = minOf(touch.width, touch.height) < SMALLEST - 0.5.dp
        return listOfNotNull(
            "Without a name: $config".takeIf { isAction && words.isEmpty() },
            "Too small, ${touch.width} x ${touch.height}: $words".takeIf { isAction && isWhole && isSmall },
            "News that nobody hears: $config".takeIf { SemanticsProperties.LiveRegion in config && words.isEmpty() },
        )
    }

    private fun SemanticsNode.cutText(): String? {
        val results = mutableListOf<TextLayoutResult>()
        val hasText = config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results) == true
        val layout = results.firstOrNull()?.takeIf { hasText } ?: return null
        val isShort = layout.didOverflowHeight && layout.multiParagraph.height > layout.size.height + 1
        val isCut = isShort || (0 until layout.lineCount).any(layout::isLineEllipsized)
        return if (isCut) "Cut: ${layout.layoutInput.text}" else null
    }
}

/**
 * What a screen reader says.
 *
 * @param parts everything that is on the screen, by its id.
 * @param stops the ids of those where the reader stops. Each one says also what it has inside.
 */
private class Speech(
    private val parts: Map<Int, SemanticsNode>,
    private val stops: Set<Int>,
) {
    fun of(stop: SemanticsNode): String? {
        val words = words(stop)
        val extras = stop.extras()
        return if (words.isEmpty() && extras.isEmpty()) null else "$words [${extras.joinToString()}]"
    }

    /** The parts know the order, and the stop knows which ones are hidden from the reader. */
    fun words(stop: SemanticsNode): String {
        val audible = stop.texts() + stop.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        return parts[stop.id]
            ?.let(::said)
            .orEmpty()
            .filter { it in audible }
            .joinToString()
    }

    private fun said(part: SemanticsNode): List<String> {
        // A description speaks for everything that is inside.
        part.config.getOrNull(SemanticsProperties.ContentDescription)?.let { return it }
        return part.texts().filter { it.isNotBlank() } + part.children.filter { it.id !in stops }.flatMap(::said)
    }

    private fun SemanticsNode.texts(): List<String> =
        config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } +
            listOfNotNull(config.getOrNull(SemanticsProperties.EditableText)?.text)

    private fun SemanticsNode.extras(): List<String> =
        listOfNotNull(
            config.getOrNull(SemanticsProperties.Role)?.toString(),
            config.getOrNull(SemanticsProperties.StateDescription),
            config.getOrNull(SemanticsProperties.ToggleableState)?.toString(),
            config.getOrNull(SemanticsProperties.Selected)?.let { if (it) "selected" else "not selected" },
            "heading".takeIf { SemanticsProperties.Heading in config },
            "disabled".takeIf { SemanticsProperties.Disabled in config },
            "live".takeIf { SemanticsProperties.LiveRegion in config },
            "action".takeIf { isAction },
        )
}

private fun LayoutInfo.size() = Size(width.toFloat(), height.toFloat())

private val SemanticsNode.isAction: Boolean
    get() =
        listOf(SemanticsActions.OnClick, SemanticsActions.SetText, SemanticsActions.SetProgress).any { it in config }
