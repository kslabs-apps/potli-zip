package com.ks.zipextractor.selftest

import androidx.compose.runtime.tooling.ComposeToolingApi
import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import com.ks.utility.selftest.Box
import com.ks.utility.selftest.LayoutAudit
import kotlinx.coroutines.delay
import kotlin.math.abs

/**
 * Finds, presses, fills in and checks what [window] shows, through the semantics a screen reader gets.
 * [latin] are the words that stay in Latin letters in Hindi; [names] the file names and paths on screen,
 * which may also be shortened with an ellipsis.
 */
@OptIn(ComposeToolingApi::class)
internal class ScreenDriver(private val window: ComposeWindow, latin: List<String>, private val names: List<String>) {
    /** Longest first: the check takes them out in this order, and "zip" must not break up "plain.zip". */
    private val allowedLatin = (latin + names).sortedByDescending { it.length }

    class Item(val node: SemanticsNode) {
        val texts: List<String> =
            node.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + node.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        val tag: String? = node.config.getOrNull(SemanticsProperties.TestTag)
        val editable: String? = node.config.getOrNull(SemanticsProperties.EditableText)?.text
        val enabled: Boolean = SemanticsProperties.Disabled !in node.config
        val clickable: Boolean = SemanticsActions.OnClick in node.config
    }

    /** Dialogs and menus are layers of their own, the topmost last. */
    private fun items(): List<Item> = window.semanticsOwners.flatMap { all(it.rootSemanticsNode) }.map(::Item)

    private fun all(node: SemanticsNode): List<SemanticsNode> = listOf(node) + node.children.flatMap(::all)

    private fun topmost(wanted: (Item) -> Boolean): Item? = items().lastOrNull(wanted)

    fun node(text: String): Item? = topmost { text in it.texts }

    fun count(text: String): Int = items().count { text in it.texts }

    /** Polls [probe] until it gives a value; the step fails after [LIMIT_MS]. */
    suspend fun <T : Any> await(what: String, probe: suspend () -> T?): T {
        val end = System.nanoTime() + LIMIT_MS * 1_000_000
        while (true) {
            probe()?.let { return it }
            if (System.nanoTime() > end) error("waited ${LIMIT_MS / 1000} s for $what; on screen: ${items().flatMap { it.texts }.distinct().joinToString(" | ").take(500)}")
            delay(40)
        }
    }

    suspend fun awaitText(text: String) = await("\"$text\"") { node(text) }

    suspend fun awaitTag(tag: String) = await(tag) { topmost { it.tag == tag } }

    suspend fun awaitGone(tag: String) = await("$tag gone") { (topmost { it.tag == tag } == null).takeIf { it } }

    suspend fun click(text: String) = press("\"$text\"") { text in it.texts }

    suspend fun clickTag(tag: String) = press(tag) { it.tag == tag }

    private suspend fun press(what: String, wanted: (Item) -> Boolean) {
        val item = await("$what to press") { topmost { it.clickable && it.enabled && wanted(it) } }
        check(item.node.config[SemanticsActions.OnClick].action?.invoke() == true) { "$what did not take the press" }
    }

    suspend fun type(what: String, text: String, wanted: (Item) -> Boolean) {
        val field = await(what) { topmost { SemanticsActions.SetText in it.node.config && wanted(it) } }
        check(field.node.config[SemanticsActions.SetText].action?.invoke(AnnotatedString(text)) == true) { "$what did not take the text" }
        delay(SETTLE_MS)
    }

    // ---- What is drawn -------------------------------------------------------------------------------

    private fun layoutOf(node: SemanticsNode): TextLayoutResult? {
        val results = mutableListOf<TextLayoutResult>()
        node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(results)
        return results.firstOrNull()
    }

    private fun drawnTexts(): List<SemanticsNode> =
        window.semanticsOwners.flatMap { all(it.unmergedRootSemanticsNode) }.filter { SemanticsProperties.Text in it.config }

    /** Whether [text] is drawn in a light colour, as a dark theme does; null when it is not on screen. */
    fun textIsLight(text: String): Boolean? = drawnTexts().lastOrNull { n -> n.config[SemanticsProperties.Text].any { it.text == text } }
        ?.let(::layoutOf)?.let { it.layoutInput.style.color.luminance() > 0.25f }

    /** Not `hasVisualOverflow`, which is true here for every text: this result is made anew from rounded sizes. */
    private fun cutOff(layout: TextLayoutResult): Boolean =
        layout.multiParagraph.height > layout.size.height + 1 ||
            (0 until layout.lineCount).any { layout.isLineEllipsized(it) || layout.getLineRight(it) - layout.getLineLeft(it) > layout.size.width + 1 }

    private fun root(): Rect = window.semanticsOwners.first().rootSemanticsNode.boundsInWindow

    /** The content has been laid out again for the window's present size. */
    fun fillsWindow(): Boolean {
        val scale = window.graphicsConfiguration.defaultTransform
        val size = window.contentPane.size
        return abs(root().width - size.width * scale.scaleX) <= 2 && abs(root().height - size.height * scale.scaleY) <= 2
    }

    /**
     * Nothing is outside the window, squeezed, on top of something else or cut off, and with
     * [hindi] on no text is in English. Waits for the layout to settle first.
     */
    suspend fun audit(hindi: Boolean = false) {
        delay(SETTLE_MS)
        val bounds = root()
        val frame = Box("window", bounds.left, bounds.top, bounds.right, bounds.bottom)
        val problems = mutableListOf<String>()
        for (owner in window.semanticsOwners) {
            val shown = Box("screen", bounds.left, bounds.top, bounds.right, bounds.bottom, boxes(owner.rootSemanticsNode, inScroller = false))
            problems += LayoutAudit.audit(frame, shown).map { "$it" }
        }
        for (node in drawnTexts()) {
            val layout = layoutOf(node) ?: continue
            val text = node.config[SemanticsProperties.Text].joinToString(" ") { it.text }
            if (cutOff(layout) && names.none { it in text }) problems += "CUT OFF \"${text.take(60)}\""
        }
        if (hindi) problems += LayoutAudit.englishInHindi(items().flatMap { it.texts }, allowedLatin).map { "ENGLISH \"${it.take(60)}\"" }
        check(problems.isEmpty()) { "at ${window.width} x ${window.height}: ${problems.distinct().joinToString("; ")}" }
    }

    /** The nodes that show or do something, as a tree; inside a scroller only what is wholly visible counts. */
    private fun boxes(node: SemanticsNode, inScroller: Boolean): List<Box> {
        val scrolls = SemanticsProperties.VerticalScrollAxisRange in node.config || SemanticsProperties.HorizontalScrollAxisRange in node.config
        val inner = node.children.flatMap { boxes(it, inScroller || scrolls) }
        val item = Item(node)
        if (item.texts.isEmpty() && !item.clickable && item.editable == null) return inner
        val at = node.positionInWindow
        val whole = Rect(at.x, at.y, at.x + node.size.width, at.y + node.size.height)
        val visible = node.boundsInWindow
        if (inScroller && (abs(whole.width - visible.width) > 1 || abs(whole.height - visible.height) > 1)) return inner
        return listOf(Box(item.texts.firstOrNull() ?: item.tag ?: "unnamed", whole.left, whole.top, whole.right, whole.bottom, inner))
    }

    private companion object {
        const val LIMIT_MS = 15_000L
        const val SETTLE_MS = 200L
    }
}
