package ai.opencode.core.ui.fonts

import ai.opencode.core.dependencies.AppContext
import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import ai.opencode.core.sharing.SharedKey
import ai.opencode.core.sharing.SharedStore
import ai.opencode.core.ui.OpenCodeTextStyleSet
import ai.opencode.core.ui.materialTypography
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.fonts.FontFamily as NativeFamily
import android.graphics.text.TextRunShaper
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import java.io.File

object InterfaceFontSharedKeys {
    val selection = SharedKey.appStorage<SymbolFontFile?>("appearance-interface-font", null)
}

class InterfaceFontFace internal constructor(
    val family: FontFamily,
    internal val hasOwnGlyph: (Int) -> Boolean = { false },
) {
    internal val styles = OpenCodeTextStyleSet(family)
    internal val typography = styles.materialTypography()
}

typealias InterfaceFontCandidate = FontCandidate<InterfaceFontFace>

class InterfaceFontClient(
    val prepare: suspend (Uri) -> InterfaceFontCandidate,
    val apply: suspend (InterfaceFontCandidate) -> Unit,
    val reset: suspend (InterfaceFontCandidate?) -> Unit,
    val discard: suspend (InterfaceFontCandidate) -> Unit,
    val load: suspend (SymbolFontFile) -> InterfaceFontFace?,
    val prune: suspend () -> Unit,
) {
    companion object Key : DependencyKey<InterfaceFontClient> {
        override val liveValue: InterfaceFontClient by lazy {
            val context = dependency(AppContext)
            val resolver = context.contentResolver
            val root = File(context.noBackupFilesDir, "interface-fonts")
            val active = SymbolFontStorage(File(root, "active"), ::validateInterfaceFont)
            val staging = SymbolFontStorage(File(root, "preview"), ::validateInterfaceFont)
            val transactions = FontTransactions(active, staging, dependency(SharedStore), InterfaceFontSharedKeys.selection, ::interfaceFontFace)
            InterfaceFontClient(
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

        override val testValue = InterfaceFontClient(
            prepare = { throw SymbolFontImportException(SymbolFontImportError.Unreadable) },
            apply = { throw SymbolFontImportException(SymbolFontImportError.Unreadable) },
            reset = {},
            discard = {},
            load = { null },
            prune = {},
        )
    }
}

internal suspend fun interfaceFontFace(file: File): InterfaceFontFace {
    val native = NativeFace(android.graphics.fonts.Font.Builder(file).build())
    native.prepareCoverage()
    return InterfaceFontFace(FontFamily(Font(file, FontWeight.Normal)), native::hasOwnGlyph)
}

internal fun validateInterfaceFont(file: File) {
    val font = regularStaticFont(file)
    val base = Typeface.CustomFallbackBuilder(NativeFamily.Builder(font).build()).build()
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 40f; typeface = base }
    for (point in 32..126) {
        val text = point.toChar().toString()
        val shaped = TextRunShaper.shapeTextRun(text, 0, text.length, 0, text.length, 0f, 0f, false, paint)
        require(shaped.glyphCount() == 1 && shaped.getGlyphId(0) != 0 &&
            shaped.getFont(0).sourceIdentifier == font.sourceIdentifier &&
            shaped.getFont(0).ttcIndex == font.ttcIndex) { "Missing printable ASCII" }
        val advance = paint.measureText(text)
        require(advance.isFinite() && advance > 0f) { "Invalid character advance" }
    }
}
