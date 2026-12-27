package ai.opencode.core.ui.fonts

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.log.AppLog
import ai.opencode.core.sharing.SharedKey
import ai.opencode.core.sharing.SharedStore
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily as NativeFamily
import android.graphics.text.TextRunShaper
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font as ComposeFont
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.text.TextStyle
import ai.opencode.core.ui.OpenCodeFonts
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

object CodeFontSharedKeys {
    val selection = SharedKey.appStorage<SymbolFontFile?>("appearance-code-font", null)
}

class CodeFontFace internal constructor(
    val family: FontFamily,
    internal val hasOwnGlyph: (Int) -> Boolean = { false },
    internal val cellAdvance: (FontWeight, FontStyle, FontSynthesis, Float) -> Float = { _, _, _, _ -> 0f },
)

val LocalCodeFont = compositionLocalOf<CodeFontFace?> { null }

val currentCodeFamily: FontFamily
    @Composable @ReadOnlyComposable get() = LocalCodeFont.current?.family ?: OpenCodeFonts.monospace

@Composable
@ReadOnlyComposable
fun TextStyle.withCodeFont(): TextStyle =
    if (fontFamily == OpenCodeFonts.monospace) copy(fontFamily = currentCodeFamily) else this

class FontCandidate<F> internal constructor(val selection: SymbolFontFile, val face: F)

typealias CodeFontCandidate = FontCandidate<CodeFontFace>

class CodeFontStalePreviewException : IOException("Code font preview expired")

class CodeFontCommitException(cause: Throwable) : IOException("Code font preference could not be saved", cause)

class CodeFontClient(
    val prepare: suspend (Uri) -> CodeFontCandidate,
    val apply: suspend (CodeFontCandidate) -> Unit,
    val reset: suspend (CodeFontCandidate?) -> Unit,
    val discard: suspend (CodeFontCandidate) -> Unit,
    val load: suspend (SymbolFontFile) -> CodeFontFace?,
    val prune: suspend () -> Unit,
) {
    companion object Key : DependencyKey<CodeFontClient> {
        override val liveValue: CodeFontClient by lazy {
            val context = dependency(AppContext)
            val resolver = context.contentResolver
            val store = dependency(SharedStore)
            val root = File(context.noBackupFilesDir, "code-fonts")
            val active = SymbolFontStorage(File(root, "active"), ::validateCodeFont)
            val staging = SymbolFontStorage(File(root, "preview"), ::validateCodeFont)
            val transactions = CodeFontTransactions(active, staging, store)
            CodeFontClient(
                prepare = { uri ->
                    transactions.prepare {
                        if (uri.scheme != "content") throw SymbolFontImportException(SymbolFontImportError.Unreadable)
                        val name = try {
                            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                                if (it.moveToFirst()) it.getString(0) else null
                            }
                        } catch (_: IllegalArgumentException) {
                            null
                        }
                        val input = resolver.openInputStream(uri)
                            ?: throw SymbolFontImportException(SymbolFontImportError.Unreadable)
                        input.use { staging.importFont(name.orEmpty(), it) }
                    }
                },
                apply = transactions::apply,
                reset = transactions::reset,
                discard = transactions::discard,
                load = transactions::load,
                prune = transactions::prune,
            )
        }

        override val testValue = CodeFontClient(
            prepare = { throw SymbolFontImportException(SymbolFontImportError.Unreadable) },
            apply = { throw SymbolFontImportException(SymbolFontImportError.Unreadable) },
            reset = {},
            discard = {},
            load = { null },
            prune = {},
        )
    }
}

internal suspend fun codeFontFace(file: File): CodeFontFace {
    val native = NativeFace(Font.Builder(file).build())
    native.prepareCoverage()
    val cache = BoundedCache<CodeCell, Float>(128)
    return CodeFontFace(FontFamily(ComposeFont(file, FontWeight.Normal)), native::hasOwnGlyph) { weight, style, synthesis, size ->
        cache.getOrPut(CodeCell(weight, style, synthesis, size)) {
            val bold = weight >= FontWeight.SemiBold && (synthesis == FontSynthesis.All || synthesis == FontSynthesis.Weight)
            val italic = style == FontStyle.Italic && (synthesis == FontSynthesis.All || synthesis == FontSynthesis.Style)
            val face = Typeface.create(native.typeface, if (bold) weight.weight else 400, italic)
            Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = face; textSize = size }.measureText("A")
        }
    }
}

private data class CodeCell(val weight: FontWeight, val style: FontStyle, val synthesis: FontSynthesis, val size: Float)

internal fun regularStaticFont(file: File): Font {
    RandomAccessFile(file, "r").use { input ->
        input.seek(4)
        val count = input.readUnsignedShort()
        input.seek(12)
        repeat(count) {
            require(input.readInt() != 0x66766172) { "Variable font" }
            input.skipBytes(12)
        }
    }
    val font = Font.Builder(file).build()
    require(font.style.weight == 400 && font.style.slant == 0) { "Regular upright font required" }
    return font
}

internal fun validateCodeFont(file: File) {
    val font = regularStaticFont(file)
    val base = Typeface.CustomFallbackBuilder(NativeFamily.Builder(font).build()).build()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 40f }
    for (weight in listOf(400, 700)) {
        for (italic in listOf(false, true)) {
            paint.typeface = Typeface.create(base, weight, italic)
            val cell = paint.measureText("A")
            require(cell.isFinite() && cell > 0f)
            for (point in 32..126) {
                val text = point.toChar().toString()
                val shaped = TextRunShaper.shapeTextRun(text, 0, text.length, 0, text.length, 0f, 0f, false, paint)
                require(shaped.glyphCount() == 1 && shaped.getGlyphId(0) != 0 &&
                    shaped.getFont(0).sourceIdentifier == font.sourceIdentifier &&
                    shaped.getFont(0).ttcIndex == font.ttcIndex) { "Missing printable ASCII" }
                require(kotlin.math.abs(paint.measureText(text) - cell) <= 0.1f) { "Non-monospace font" }
            }
        }
    }
}

internal class CodeFontTransactions(
    active: SymbolFontStorage,
    staging: SymbolFontStorage,
    store: SharedStore,
    createFace: suspend (File) -> CodeFontFace = ::codeFontFace,
) : FontTransactions<CodeFontFace>(active, staging, store, CodeFontSharedKeys.selection, createFace)

internal open class FontTransactions<F>(
    private val active: SymbolFontStorage,
    private val staging: SymbolFontStorage,
    private val store: SharedStore,
    private val selectionKey: SharedKey<SymbolFontFile?>,
    private val createFace: suspend (File) -> F,
) {
    private val mutex = Mutex()
    // Every settings page owns its candidate. Keep a bounded set across window stores.
    private val pending = LinkedHashMap<FontCandidate<F>, Long>()
    private var revision = 0L

    private fun prunePreviews() = staging.pruneKeeping(pending.keys.map { it.selection })

    suspend fun prepare(import: suspend () -> SymbolFontFile): FontCandidate<F> = mutex.withLock {
        if (pending.size >= 8) throw SymbolFontImportException(SymbolFontImportError.Unreadable)
        var prepared: FontCandidate<F>? = null
        try {
            try {
                prepared = withContext(Dispatchers.IO) {
                    val selection = import()
                    val file = staging.verifiedFile(selection)
                        ?: throw SymbolFontImportException(SymbolFontImportError.InvalidFont)
                    FontCandidate<F>(selection, createFace(file))
                }
                pending[checkNotNull(prepared)] = revision
            } finally {
                withContext(NonCancellable + Dispatchers.IO) { prunePreviews() }
            }
            currentCoroutineContext().ensureActive()
            checkNotNull(prepared)
        } catch (cancelled: CancellationException) {
            if (prepared != null) {
                pending.remove(prepared)
                withContext(NonCancellable + Dispatchers.IO) { prunePreviews() }
            }
            throw cancelled
        }
    }

    suspend fun apply(candidate: FontCandidate<F>) = mutex.withLock {
        if (pending[candidate] != revision) {
            pending.remove(candidate)
            withContext(NonCancellable + Dispatchers.IO) { prunePreviews() }
            throw CodeFontStalePreviewException()
        }
        try {
            val selection = withContext(Dispatchers.IO) {
                val file = staging.verifiedFile(candidate.selection)
                    ?: throw SymbolFontImportException(SymbolFontImportError.InvalidFont)
                file.inputStream().use { active.importFont(candidate.selection.displayName, it) }.also {
                    check(it.digest == candidate.selection.digest)
                }
            }
            // Cancellation before this point leaves the previous selection unchanged.
            // After Save reaches the commit point, complete both disk and observable state.
            currentCoroutineContext().ensureActive()
            withContext(NonCancellable + Dispatchers.IO) {
                commit(selection)
                pending.remove(candidate)
            }
        } finally {
            withContext(NonCancellable + Dispatchers.IO) {
                pruneActive()
                prunePreviews()
            }
        }
    }

    suspend fun reset(candidate: FontCandidate<F>?) = mutex.withLock {
        currentCoroutineContext().ensureActive()
        withContext(NonCancellable + Dispatchers.IO) {
            try {
                commit(null)
                if (candidate != null) pending.remove(candidate)
            } finally {
                pruneActive()
                prunePreviews()
            }
        }
    }

    private fun commit(selection: SymbolFontFile?) {
        try {
            store.commitAppStorage(selectionKey, selection)
            revision++
        } catch (error: Exception) {
            throw CodeFontCommitException(error)
        }
    }

    suspend fun discard(candidate: FontCandidate<F>) = mutex.withLock {
        pending.remove(candidate)
        withContext(NonCancellable + Dispatchers.IO) { prunePreviews() }
    }

    suspend fun load(selection: SymbolFontFile): F? = mutex.withLock {
        withContext(Dispatchers.IO) {
            try {
                active.verifiedFile(selection)?.let { createFace(it) }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: IOException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }
    }

    suspend fun prune() = mutex.withLock {
        withContext(Dispatchers.IO) {
            pruneActive()
            prunePreviews()
        }
    }

    private fun pruneActive() {
        try {
            val selected = store.reference(selectionKey).value
            if (store.isAppStoragePersisted(selectionKey, selected)) active.prune(selected)
        } catch (error: Exception) {
            AppLog.app.error { "Could not prune custom fonts: ${error::class.java.simpleName}" }
        }
    }
}
