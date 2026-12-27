package ai.opencode.app

import ai.opencode.core.testing.TestIsolationRule
import ai.opencode.core.ui.fonts.CodeFontClient
import ai.opencode.core.ui.fonts.InterfaceFontClient
import ai.opencode.core.ui.fonts.SymbolFontFile
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class CodeFontRuntimeTests {
    @get:Rule val isolation = TestIsolationRule()

    private val first = SymbolFontFile("a".repeat(64), "First.ttf", 100)
    private val second = SymbolFontFile("b".repeat(64), "Second.ttf", 100)

    @Test fun failedLoadLeavesDefaultRendering() = runTest {
        val shared = AppTestShared()
        val store = shared.appStore(shared.appState(), this)
        store.send(AppFeature.Action.CodeFontRequested(first)) { it.copy(codeFontSelection = first) }
        store.receive(AppFeature.Action.CodeFontLoaded(first, null))
        assertNull(store.state.codeFontFace)
        store.send(AppFeature.Action.CodeFontRequested(null)) { it.copy(codeFontSelection = null) }
        store.finish()
    }

    @Test fun replacementCancelsPreviousLoadAndIgnoresStaleResults() = runTest {
        val shared = AppTestShared()
        var cancelled = false
        val store = shared.appStore(shared.appState(), this) {
            this[CodeFontClient] = CodeFontClient(
                prepare = { error("Not importing") },
                apply = { error("Not applying") },
                reset = {},
                discard = {},
                load = { selection ->
                    if (selection == first) {
                        try {
                            awaitCancellation()
                        } finally {
                            cancelled = true
                        }
                    } else null
                },
                prune = {},
            )
        }
        store.send(AppFeature.Action.CodeFontRequested(first)) { it.copy(codeFontSelection = first) }
        store.send(AppFeature.Action.CodeFontRequested(second)) { it.copy(codeFontSelection = second) }
        store.receive(AppFeature.Action.CodeFontLoaded(second, null))
        store.send(AppFeature.Action.CodeFontLoaded(first, null))
        assertEquals(second, store.state.codeFontSelection)
        assertTrue(cancelled)
        store.finish()
    }
    @Test fun interfaceLoadCancellationAndStaleResultsAreIndependentOfCode() = runTest {
        val shared = AppTestShared()
        var cancelled = false
        val store = shared.appStore(shared.appState().copy(codeFontSelection = first), this) {
            this[InterfaceFontClient] = InterfaceFontClient(
                prepare = { error("Not importing") }, apply = { error("Not applying") },
                reset = {}, discard = {}, prune = {},
                load = { selection ->
                    if (selection == first) try { awaitCancellation() } finally { cancelled = true }
                    else null
                },
            )
        }
        store.send(AppFeature.Action.InterfaceFontRequested(first)) { it.copy(interfaceFontSelection = first) }
        store.send(AppFeature.Action.InterfaceFontRequested(second)) { it.copy(interfaceFontSelection = second) }
        store.receive(AppFeature.Action.InterfaceFontLoaded(second, null))
        store.send(AppFeature.Action.InterfaceFontLoaded(first, null))
        assertTrue(cancelled)
        assertEquals(second, store.state.interfaceFontSelection)
        assertEquals(first, store.state.codeFontSelection)
        store.send(AppFeature.Action.InterfaceFontRequested(null)) { it.copy(interfaceFontSelection = null) }
        store.finish()
    }
}
