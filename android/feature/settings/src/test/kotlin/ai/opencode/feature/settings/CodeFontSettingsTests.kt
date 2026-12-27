package ai.opencode.feature.settings

import ai.opencode.core.experiments.ExperimentalFeature
import ai.opencode.core.experiments.key
import ai.opencode.core.sharing.SharedStore
import ai.opencode.core.store.TestStore
import ai.opencode.core.testing.TestIsolationRule
import ai.opencode.core.ui.fonts.CodeFontClient
import ai.opencode.core.ui.fonts.InterfaceFontClient
import ai.opencode.core.ui.fonts.InterfaceFontSharedKeys
import ai.opencode.core.ui.fonts.CodeFontCommitException
import ai.opencode.core.ui.fonts.CodeFontSharedKeys
import ai.opencode.core.ui.fonts.SymbolFontFile
import ai.opencode.core.ui.fonts.SymbolFontImportError
import ai.opencode.core.ui.fonts.SymbolFontImportException
import ai.opencode.core.ui.fonts.SymbolFontSharedKeys
import android.net.Uri
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.awaitCancellation
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CodeFontSettingsTests {
    @get:Rule val isolation = TestIsolationRule()

    private val saved = SymbolFontFile("a".repeat(64), "Saved.ttf", 100)
    private val uri get() = Uri.parse("content://test/font")

    @Test fun experimentOffDoesNotImport() = runTest {
        val shared = SettingsTestShared()
        val store = TestStore(CodeFontSettingsFeature.State(), CodeFontSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[CodeFontClient] = CodeFontClient(
                prepare = { error("Disabled experiment must not import") },
                apply = { error("Not applying") },
                reset = {},
                discard = {}, load = { null }, prune = {},
            )
        }
        store.send(CodeFontSettingsFeature.Action.Picked(uri))
        store.finish()
        assertNull(shared.get(CodeFontSharedKeys.selection))
    }

    @Test fun rejectedFontPreservesExistingCodeAndSymbolSelections() = runTest {
        val shared = SettingsTestShared()
        shared.set(ExperimentalFeature.codeFonts.key, true)
        shared.set(CodeFontSharedKeys.selection, saved)
        shared.set(SymbolFontSharedKeys.selection, saved)
        val store = TestStore(CodeFontSettingsFeature.State(), CodeFontSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[CodeFontClient] = CodeFontClient(
                prepare = { throw SymbolFontImportException(SymbolFontImportError.InvalidFont) },
                apply = { error("Not applying") },
                reset = {},
                discard = {}, load = { null }, prune = {},
            )
        }
        store.send(CodeFontSettingsFeature.Action.Picked(uri)) { it.copy(busy = true) }
        store.receive(CodeFontSettingsFeature.Action.Failed(SymbolFontImportError.InvalidFont)) {
            it.copy(busy = false, error = SymbolFontImportError.InvalidFont)
        }
        store.finish()
        assertEquals(saved, shared.get(CodeFontSharedKeys.selection))
        assertEquals(saved, shared.get(SymbolFontSharedKeys.selection))
    }

    @Test fun resetDoesNotAffectInterfaceOrSymbolFont() = runTest {
        val shared = SettingsTestShared()
        shared.set(CodeFontSharedKeys.selection, saved)
        shared.set(SymbolFontSharedKeys.selection, saved)
        shared.set(InterfaceFontSharedKeys.selection, saved)
        shared.set(SymbolFontSharedKeys.fitMonospace, false)
        val store = TestStore(CodeFontSettingsFeature.State(), CodeFontSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[CodeFontClient] = CodeFontClient.testValue.let {
                CodeFontClient(it.prepare, it.apply, { shared.set(CodeFontSharedKeys.selection, null) }, it.discard, it.load, it.prune)
            }
        }
        store.send(CodeFontSettingsFeature.Action.Reset) { it.copy(busy = true) }
        store.receive(CodeFontSettingsFeature.Action.Applied) { it.copy(busy = false) }
        store.finish()
        assertNull(shared.get(CodeFontSharedKeys.selection))
        assertEquals(saved, shared.get(InterfaceFontSharedKeys.selection))
        assertEquals(saved, shared.get(SymbolFontSharedKeys.selection))
        assertFalse(shared.get(SymbolFontSharedKeys.fitMonospace))
    }
    @Test fun leavingPageCancelsImportAndReopeningHasCleanState() = runTest {
        val shared = SettingsTestShared()
        shared.set(ExperimentalFeature.codeFonts.key, true)
        var cancelled = false
        val appearance = SettingsFeature.State(path = listOf(SettingsPage.Appearance))
        val initial = appearance.copy(path = appearance.path + SettingsPage.Fonts)
        val store = TestStore(appearance, SettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[CodeFontClient] = CodeFontClient(
                prepare = {
                    try { awaitCancellation() } finally { cancelled = true }
                },
                apply = { error("Not applying") },
                reset = {},
                discard = {}, load = { null }, prune = {},
            )
        }
        store.send(SettingsFeature.Action.PagePushed(SettingsPage.Fonts)) { initial }
        store.send(SettingsFeature.Action.PagePushed(SettingsPage.CodeFonts)) {
            it.copy(path = initial.path + SettingsPage.CodeFonts, codeFonts = CodeFontSettingsFeature.State())
        }
        store.send(SettingsFeature.Action.CodeFonts(CodeFontSettingsFeature.Action.Picked(uri))) {
            it.copy(codeFonts = it.codeFonts!!.copy(busy = true))
        }
        store.send(SettingsFeature.Action.BackTapped) { initial }
        assertTrue(cancelled)
        store.send(SettingsFeature.Action.PagePushed(SettingsPage.CodeFonts)) {
            it.copy(path = initial.path + SettingsPage.CodeFonts, codeFonts = CodeFontSettingsFeature.State())
        }
        store.send(SettingsFeature.Action.BackTapped) { initial }
        store.send(SettingsFeature.Action.BackTapped) { appearance }
        store.finish()
    }

    @Test fun failedResetShowsErrorAndKeepsSelection() = runTest {
        val shared = SettingsTestShared()
        shared.set(CodeFontSharedKeys.selection, saved)
        val store = TestStore(CodeFontSettingsFeature.State(), CodeFontSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[CodeFontClient] = CodeFontClient.testValue.let {
                CodeFontClient(it.prepare, it.apply, { throw CodeFontCommitException(java.io.IOException()) }, it.discard, it.load, it.prune)
            }
        }
        store.send(CodeFontSettingsFeature.Action.Reset) { it.copy(busy = true) }
        store.receive(CodeFontSettingsFeature.Action.SaveFailed) { it.copy(busy = false, saveFailed = true) }
        store.finish()
        assertEquals(saved, shared.get(CodeFontSharedKeys.selection))
    }

    @Test fun leavingInterfacePageCancelsImportAndReopeningHasCleanState() = runTest {
        val shared = SettingsTestShared()
        shared.set(ExperimentalFeature.interfaceFonts.key, true)
        var cancelled = false
        val appearance = SettingsFeature.State(path = listOf(SettingsPage.Appearance))
        val initial = appearance.copy(path = appearance.path + SettingsPage.Fonts)
        val store = TestStore(appearance, SettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[InterfaceFontClient] = InterfaceFontClient(
                prepare = { try { awaitCancellation() } finally { cancelled = true } },
                apply = { error("Not applying") }, reset = {}, discard = {}, load = { null }, prune = {},
            )
        }
        store.send(SettingsFeature.Action.PagePushed(SettingsPage.Fonts)) { initial }
        store.send(SettingsFeature.Action.PagePushed(SettingsPage.InterfaceFonts)) {
            it.copy(path = initial.path + SettingsPage.InterfaceFonts, interfaceFonts = InterfaceFontSettingsFeature.State())
        }
        store.send(SettingsFeature.Action.InterfaceFonts(InterfaceFontSettingsFeature.Action.Picked(uri))) {
            it.copy(interfaceFonts = it.interfaceFonts!!.copy(busy = true))
        }
        store.send(SettingsFeature.Action.BackTapped) { initial }
        assertTrue(cancelled)
        store.send(SettingsFeature.Action.PagePushed(SettingsPage.InterfaceFonts)) {
            it.copy(path = initial.path + SettingsPage.InterfaceFonts, interfaceFonts = InterfaceFontSettingsFeature.State())
        }
        store.send(SettingsFeature.Action.BackTapped) { initial }
        store.send(SettingsFeature.Action.BackTapped) { appearance }
        store.finish()
    }

    @Test fun interfaceResetPreservesCodeAndSymbolFonts() = runTest {
        val shared = SettingsTestShared()
        shared.set(InterfaceFontSharedKeys.selection, saved)
        shared.set(CodeFontSharedKeys.selection, saved)
        shared.set(SymbolFontSharedKeys.selection, saved)
        val store = TestStore(InterfaceFontSettingsFeature.State(), InterfaceFontSettingsFeature(), this) {
            this[SharedStore] = shared.store
            this[InterfaceFontClient] = InterfaceFontClient.testValue.let {
                InterfaceFontClient(it.prepare, it.apply, { shared.set(InterfaceFontSharedKeys.selection, null) }, it.discard, it.load, it.prune)
            }
        }
        store.send(InterfaceFontSettingsFeature.Action.Reset) { it.copy(busy = true) }
        store.receive(InterfaceFontSettingsFeature.Action.Applied) { it.copy(busy = false) }
        store.finish()
        assertNull(shared.get(InterfaceFontSharedKeys.selection))
        assertEquals(saved, shared.get(CodeFontSharedKeys.selection))
        assertEquals(saved, shared.get(SymbolFontSharedKeys.selection))
    }
}
