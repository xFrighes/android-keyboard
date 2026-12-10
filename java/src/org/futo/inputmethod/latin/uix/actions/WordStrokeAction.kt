package org.futo.inputmethod.latin.uix.actions

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitTouchSlopOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.futo.inputmethod.engine.general.GeneralIME
import org.futo.inputmethod.latin.R
import org.futo.inputmethod.latin.common.Constants
import org.futo.inputmethod.latin.uix.Action
import org.futo.inputmethod.latin.uix.ActionWindow
import org.futo.inputmethod.latin.uix.KeyboardManagerForAction
import org.futo.inputmethod.latin.uix.LocalKeyboardScheme
import org.futo.inputmethod.latin.uix.PersistentActionState
import java.io.IOException

internal val WordStrokeAction = Action(
    icon = R.drawable.edit_text,
    name = R.string.word_stroke_title,
    simplePressImpl = null,
    persistentState = { StrokeState(it) },
    windowImpl = { manager, state -> WordStrokeWindow(manager, state as StrokeState) },
)

private class StrokeState(private val manager: KeyboardManagerForAction) : PersistentActionState {
    val lexicon by lazy {
        manager.getContext().assets.open("word_stroke_en.dictdata").use(StrokeLexicon::load)
    }

    override suspend fun cleanUp() {}
    override fun close() {}
}

private class WordStrokeWindow(
    private val manager: KeyboardManagerForAction,
    private val state: StrokeState,
) : ActionWindow() {
    override val fixedWindowHeight = 244.dp

    private val capitalizeFirst = manager.isShifted()
    private var lexicon by mutableStateOf<StrokeLexicon?>(null)
    private var loadFailed by mutableStateOf(false)
    private var draft by mutableStateOf<List<String>>(emptyList())
    private var letters by mutableStateOf<StrokeLetters?>(null)
    private var contextHints by mutableStateOf<List<String>>(emptyList())

    @Composable
    override fun windowName() = stringResource(R.string.word_stroke_title)

    @Composable
    override fun WindowTitleBar(rowScope: RowScope) {
        with(rowScope) {
            Text(
                windowName(),
                modifier = Modifier.weight(1f).align(Alignment.CenterVertically),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                enabled = draft.isNotEmpty() || letters != null,
                onClick = {
                    val pending = letters
                    if (pending != null) letters = pending.withoutLetter()
                    else draft = draft.dropLast(1)
                },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 8.dp),
            ) {
                Text(stringResource(R.string.word_stroke_undo))
            }
            TextButton(
                enabled = draft.isNotEmpty(),
                onClick = {
                    if (!manager.isDeviceLocked()) manager.typeText(draft.joinToString(""))
                    manager.closeActionWindow()
                },
                modifier = Modifier.heightIn(min = 48.dp),
                contentPadding = PaddingValues(horizontal = 12.dp),
            ) {
                Text(stringResource(R.string.word_stroke_insert))
            }
        }
    }

    @Composable
    override fun WindowContents(keyboardShown: Boolean) {
        LaunchedEffect(state) {
            try {
                lexicon = withContext(Dispatchers.IO) { state.lexicon }
            } catch (_: IOException) {
                loadFailed = true
            }
        }
        var predictions by remember(draft) { mutableStateOf<List<String>>(emptyList()) }
        LaunchedEffect(draft) {
            if (draft.isNotEmpty()) {
                predictions = (manager.getCurrentIME() as? GeneralIME)
                    ?.predictDraftWords(draft.joinToString(""))
                    .orEmpty()
                    .map { it.lowercase() }
                    .filter { it.matches(englishWord) }
                    .distinct()
            }
        }

        val view = LocalView.current
        val pending = letters
        val dictionary = lexicon
        val candidates = if (pending == null) predictions else remember(dictionary, pending, contextHints) {
            dictionary?.candidates(pending, contextHints).orEmpty()
        }
        val scheme = LocalKeyboardScheme.current
        val previewScroll = rememberScrollState()
        LaunchedEffect(previewScroll.maxValue) {
            if (previewScroll.maxValue != Int.MAX_VALUE) previewScroll.scrollTo(previewScroll.maxValue)
        }
        val addWord = { word: String ->
            manager.performHapticAndAudioFeedback(Constants.CODE_TAB, view)
            val beginning = draft.lastOrNull().let { it == "." || it == "?" || (it == null && capitalizeFirst) }
            val display = when {
                word == "i" || word.startsWith("i'") || beginning ->
                    word.replaceFirstChar { it.uppercaseChar() }
                else -> word
            }
            draft = draft + if (draft.isEmpty()) display else " $display"
            letters = null
            manager.announce(display)
        }

        Column(Modifier.fillMaxSize().padding(top = 4.dp)) {
            Box(Modifier.fillMaxWidth().height(46.dp).verticalScroll(previewScroll)) {
                Text(
                    when {
                        draft.isNotEmpty() -> draft.joinToString("")
                        loadFailed -> stringResource(R.string.word_stroke_unavailable)
                        dictionary == null -> stringResource(R.string.word_stroke_loading)
                        else -> stringResource(R.string.word_stroke_prompt)
                    },
                    modifier = Modifier.padding(horizontal = 12.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = scheme.onSurface,
                )
            }

            val hint = when {
                pending?.last != null -> "${pending.literal.uppercase()} · " +
                    stringResource(R.string.word_stroke_choose_word)
                pending != null -> "${pending.literal.uppercase()} → " +
                    stringResource(R.string.word_stroke_last_letter)
                draft.isNotEmpty() -> stringResource(R.string.word_stroke_prompt)
                else -> ""
            }
            Text(
                hint,
                modifier = Modifier.padding(horizontal = 12.dp),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
                minLines = 1,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            val selectLabel = stringResource(R.string.word_stroke_add_word)
            // Reset scroll when a new word or clue puts the best choice at the start of the row.
            key(draft, pending) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth().height(48.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    items(candidates, key = { it }) { word ->
                        Box(
                            modifier = Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp))
                                .background(scheme.keyboardContainer)
                                .clickable(onClickLabel = selectLabel, role = Role.Button) { addWord(word) }
                                .padding(horizontal = 14.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                word, fontSize = 18.sp, color = scheme.onKeyboardContainer,
                                maxLines = 1,
                            )
                        }
                    }
                    if (pending == null && draft.isNotEmpty() && draft.last() !in punctuation) {
                        items(punctuation.keys.toList(), key = { it }) { symbol ->
                            val name = stringResource(punctuation.getValue(symbol))
                            TextButton(
                                onClick = { draft = draft + symbol },
                                modifier = Modifier.semantics { contentDescription = name },
                                contentPadding = PaddingValues(0.dp),
                            ) { Text(symbol, fontSize = 21.sp) }
                        }
                    }
                }
            }

            StrokeKeys(
                letters = pending,
                enabled = dictionary != null,
                modifier = Modifier.weight(1f),
                onTap = { letter ->
                    manager.performHapticAndAudioFeedback(Constants.CODE_TAB, view)
                    if ((letters?.middle?.length ?: 0) < 40) {
                        if (letters == null) contextHints = predictions
                        letters = letters?.withLetter(letter) ?: StrokeLetters(letter)
                    }
                },
                onStroke = { clue ->
                    manager.performHapticAndAudioFeedback(Constants.CODE_TAB, view)
                    contextHints = predictions
                    letters = clue
                },
            )
        }
    }
}

private val englishWord = Regex("[a-z]+(?:'[a-z]+)*")
private val punctuation = mapOf(
    "." to R.string.word_stroke_period,
    "," to R.string.word_stroke_comma,
    "?" to R.string.word_stroke_question_mark,
)

private val letterRows = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")
private const val COLUMN_COUNT = 10

private fun letterAt(position: StrokePoint, size: IntSize): Char? {
    val row = (position.y * letterRows.size / size.height).toInt()
    if (position.y !in 0f..<size.height.toFloat() || row !in letterRows.indices) return null
    val keys = letterRows[row]
    val column = position.x * COLUMN_COUNT / size.width - (COLUMN_COUNT - keys.length) / 2f
    if (column < 0f) return null
    return keys.getOrNull(column.toInt())
}

@Composable
private fun StrokeKeys(
    letters: StrokeLetters?,
    enabled: Boolean,
    modifier: Modifier,
    onTap: (Char) -> Unit,
    onStroke: (StrokeLetters) -> Unit,
) {
    val performStroke by rememberUpdatedState(onStroke)
    var trail by remember { mutableStateOf<List<StrokePoint>>(emptyList()) }
    val scheme = LocalKeyboardScheme.current

    Box(modifier.fillMaxWidth().pointerInput(enabled) {
        if (!enabled) return@pointerInput
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val downPoint = down.position.toStrokePoint()
            val first = letterAt(downPoint, size) ?: return@awaitEachGesture
            val start = awaitTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                ?: return@awaitEachGesture
            var target = start.position.toStrokePoint()
            val path = mutableListOf(downPoint, target)
            trail = path.toList()
            try {
                val ended = drag(down.id) {
                    target = it.position.toStrokePoint()
                    if (path.size < 256 && path.last().distanceTo(target) >= 3.dp.toPx()) {
                        path.add(target)
                        trail = path.toList()
                    }
                    it.consume()
                }
                val last = letterAt(target, size)
                if (ended && last != null) {
                    if (path.last() != target) path.add(target)
                    val anchors = strokeAnchors(path, size.width * 0.075f)
                    val middle = anchors.drop(1).dropLast(1).mapNotNull { letterAt(it, size) }
                        .joinToString("").take(8)
                    performStroke(StrokeLetters(first, last, middle))
                }
            } finally {
                trail = emptyList()
            }
        }
    }) {
        Column(Modifier.fillMaxSize()) {
            for (row in letterRows) {
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    val inset = (COLUMN_COUNT - row.length) / 2f
                    if (inset > 0) Spacer(Modifier.weight(inset))
                    for (letter in row) {
                        val chosen = letter == letters?.first || letter == letters?.last
                        Box(
                            Modifier.weight(1f).fillMaxHeight().padding(2.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (chosen) scheme.primary else scheme.keyboardContainer)
                                .clickable(enabled = enabled, role = Role.Button) { onTap(letter) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                letter.uppercaseChar().toString(),
                                color = if (chosen) scheme.onPrimary else scheme.onKeyboardContainer,
                                fontSize = 22.sp,
                            )
                        }
                    }
                    if (inset > 0) Spacer(Modifier.weight(inset))
                }
            }
        }
        Canvas(Modifier.matchParentSize()) {
            val points = trail
            if (points.size >= 2) {
                val line = Path().apply {
                    moveTo(points.first().x, points.first().y)
                    for (point in points.drop(1)) lineTo(point.x, point.y)
                }
                drawPath(line, scheme.primary.copy(alpha = 0.7f), style = Stroke(5.dp.toPx(), cap = StrokeCap.Round))
            }
        }
    }
}

private fun Offset.toStrokePoint() = StrokePoint(x, y)
