package ai.opencode.core.ui.fonts

import ai.opencode.core.sharing.SharedBytes
import ai.opencode.core.sharing.SharedStorageKind
import ai.opencode.core.sharing.SharedStore
import androidx.compose.ui.text.font.FontFamily
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import kotlinx.coroutines.CompletableDeferred
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CodeFontTransactionsTests {
    @get:Rule val folder = TemporaryFolder()

    private val bytes = MemoryBytes()
    private val store = SharedStore(bytes)
    private val selection = store.reference(CodeFontSharedKeys.selection)
    private val symbolSelection = store.reference(SymbolFontSharedKeys.selection)
    @Volatile private var validateActive: () -> Unit = {}
    private val active by lazy { SymbolFontStorage(folder.newFolder("active"), validate = { validateActive() }) }
    private val preview by lazy { SymbolFontStorage(folder.newFolder("preview"), validate = {}) }
    private val transactions by lazy {
        CodeFontTransactions(active, preview, store) { CodeFontFace(FontFamily.Monospace) }
    }

    private fun fixture(value: Int): ByteArray = ByteArrayOutputStream().also { bytes ->
        DataOutputStream(bytes).use {
            it.writeInt(0x00010000)
            it.writeShort(1)
            repeat(3) { _ -> it.writeShort(0) }
            it.writeInt(0x636D6170)
            it.writeInt(0)
            it.writeInt(28)
            it.writeInt(4)
            it.writeInt(value)
        }
    }.toByteArray()

    private suspend fun prepare(value: Int) = transactions.prepare {
        preview.importFont("Font$value.ttf", fixture(value).inputStream())
    }

    @Test fun interfaceTransactionsDoNotChangeCodeOrSymbolSelection() = runTest {
        val oldCode = active.importFont("Code.ttf", fixture(1).inputStream())
        selection.set(oldCode)
        symbolSelection.set(oldCode)
        val uiActive = SymbolFontStorage(folder.newFolder("ui-active"), validate = {})
        val uiPreview = SymbolFontStorage(folder.newFolder("ui-preview"), validate = {})
        val uiSelection = store.reference(InterfaceFontSharedKeys.selection)
        val ui = FontTransactions(uiActive, uiPreview, store, InterfaceFontSharedKeys.selection) {
            FontFamily.SansSerif
        }
        val codeCandidate = prepare(2)
        val uiCandidate = ui.prepare { uiPreview.importFont("UI.ttf", fixture(3).inputStream()) }
        assertNull(uiSelection.value)
        ui.apply(uiCandidate)
        assertEquals(uiCandidate.selection, uiSelection.value)
        assertEquals(oldCode, selection.value)
        assertEquals(oldCode, symbolSelection.value)
        transactions.apply(codeCandidate)
        assertEquals(codeCandidate.selection, selection.value)
        assertEquals(uiCandidate.selection, uiSelection.value)
        ui.reset(null)
        assertNull(uiSelection.value)
        assertEquals(codeCandidate.selection, selection.value)
        assertEquals(oldCode, symbolSelection.value)
        assertNotNull(active.verifiedFile(codeCandidate.selection))
        assertNull(uiActive.verifiedFile(uiCandidate.selection))
    }

    @Test fun previewDoesNotCommitAndCancelKeepsOldSelection() = runTest {
        val old = active.importFont("Old.ttf", fixture(1).inputStream())
        selection.set(old)
        symbolSelection.set(old)
        val candidate = prepare(2)
        assertEquals(old, selection.value)
        assertNotNull(preview.verifiedFile(candidate.selection))
        assertNull(active.verifiedFile(candidate.selection))
        transactions.discard(candidate)
        assertNull(preview.verifiedFile(candidate.selection))
        assertNotNull(active.verifiedFile(old))
        assertEquals(old, symbolSelection.value)
    }

    @Test fun applyCopiesVerifiedBytesAndPrunesOnlyCommittedSelection() = runTest {
        val old = active.importFont("Old.ttf", fixture(1).inputStream())
        selection.set(old)
        val candidate = prepare(2)
        transactions.apply(candidate)
        assertEquals(candidate.selection, selection.value)
        assertNotNull(transactions.load(candidate.selection))
        assertNull(active.verifiedFile(old))
        assertNull(preview.verifiedFile(candidate.selection))
        transactions.reset(null)
        assertNull(active.verifiedFile(candidate.selection))
    }

    @Test fun failedPreferenceWriteKeepsOldSelectionAndAllowsRetry() = runTest {
        val old = active.importFont("Old.ttf", fixture(1).inputStream())
        selection.set(old)
        val candidate = prepare(2)
        bytes.rejectWrites = true
        try {
            transactions.apply(candidate)
            fail("Expected commit failure")
        } catch (_: CodeFontCommitException) {
        }
        assertEquals(old, selection.value)
        assertNotNull(active.verifiedFile(old))
        assertNotNull(preview.verifiedFile(candidate.selection))
        assertEquals(old, SharedStore(bytes).reference(CodeFontSharedKeys.selection).value)
        bytes.rejectWrites = false
        transactions.apply(candidate)
        assertEquals(candidate.selection, selection.value)
        assertNull(active.verifiedFile(old))
    }

    @Test fun independentWindowPreviewsSurviveUntilTheirOwnerDiscards() = runTest {
        val first = prepare(1)
        val second = prepare(2)
        assertNotNull(preview.verifiedFile(first.selection))
        assertNotNull(preview.verifiedFile(second.selection))
        transactions.discard(first)
        assertNull(preview.verifiedFile(first.selection))
        assertNotNull(preview.verifiedFile(second.selection))
        transactions.apply(second)
        assertEquals(second.selection, selection.value)
    }

    @Test fun committingOneWindowInvalidatesOtherSavesButRetainsTheirPreviewFiles() = runTest {
        val first = prepare(1)
        val second = prepare(2)
        transactions.apply(first)
        assertNotNull(preview.verifiedFile(second.selection))
        try {
            transactions.apply(second)
            fail("Expected stale candidate rejection")
        } catch (_: CodeFontStalePreviewException) {
        }
        assertEquals(first.selection, selection.value)
        assertNull(preview.verifiedFile(second.selection))
        val retry = prepare(2)
        transactions.apply(retry)
        assertEquals(retry.selection, selection.value)
    }

    @Test fun sameDigestPreviewFilesAreRetainedUntilLastOwnerReleases() = runTest {
        val first = prepare(1)
        val second = prepare(1)
        transactions.discard(first)
        assertNotNull(preview.verifiedFile(second.selection))
        transactions.discard(second)
        assertNull(preview.verifiedFile(second.selection))
    }

    @Test fun resetInvalidatesOtherWindowsWithoutDeletingTheirPreview() = runTest {
        val old = active.importFont("Old.ttf", fixture(3).inputStream())
        selection.set(old)
        val first = prepare(1)
        val second = prepare(2)
        transactions.reset(first)
        assertNull(selection.value)
        assertNull(preview.verifiedFile(first.selection))
        assertNotNull(preview.verifiedFile(second.selection))
        try {
            transactions.apply(second)
            fail("Expected stale candidate rejection")
        } catch (_: CodeFontStalePreviewException) {
        }
        assertNull(selection.value)
    }

    @Test fun previewCountIsBoundedAndDiscardMakesRoom() = runTest {
        val candidates = (1..8).map { prepare(it) }
        try {
            prepare(9)
            fail("Expected preview limit")
        } catch (_: SymbolFontImportException) {
        }
        transactions.discard(candidates.first())
        val ninth = prepare(9)
        assertNotNull(preview.verifiedFile(ninth.selection))
        for (candidate in candidates.drop(1) + ninth) transactions.discard(candidate)
        assertNull(preview.verifiedFile(ninth.selection))
    }

    @Test fun cancelledApplyBeforeCommitDoesNotReplaceOldSelection() = runTest {
        val old = active.importFont("Old.ttf", fixture(1).inputStream())
        selection.set(old)
        val candidate = prepare(2)
        val copying = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        validateActive = {
            copying.complete(Unit)
            check(release.await(10, TimeUnit.SECONDS))
        }
        val job = launch { transactions.apply(candidate) }
        copying.await()
        job.cancel()
        release.countDown()
        job.join()
        validateActive = {}
        assertEquals(old, selection.value)
        assertNull(active.verifiedFile(candidate.selection))
        assertNotNull(preview.verifiedFile(candidate.selection))
        assertNotNull(active.verifiedFile(old))
    }

    @Test fun cancellationAfterCommitStartsCompletesSelection() = runTest {
        val old = active.importFont("Old.ttf", fixture(1).inputStream())
        selection.set(old)
        val candidate = prepare(2)
        val committing = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        bytes.beforeCommit = {
            committing.complete(Unit)
            check(release.await(10, TimeUnit.SECONDS))
        }
        val job = launch { transactions.apply(candidate) }
        committing.await()
        assertEquals(old, selection.value)
        job.cancel()
        release.countDown()
        job.join()
        assertEquals(candidate.selection, selection.value)
        assertEquals(candidate.selection, SharedStore(bytes).reference(CodeFontSharedKeys.selection).value)
        assertNotNull(active.verifiedFile(candidate.selection))
        assertNull(active.verifiedFile(old))
        assertNull(preview.verifiedFile(candidate.selection))
    }

    @Test fun failedResetKeepsSelectionAndPreviewUntilRetry() = runTest {
        val old = active.importFont("Old.ttf", fixture(1).inputStream())
        selection.set(old)
        val candidate = prepare(2)
        bytes.rejectWrites = true
        try {
            transactions.reset(candidate)
            fail("Expected reset commit failure")
        } catch (_: CodeFontCommitException) {
        }
        assertEquals(old, selection.value)
        assertNotNull(active.verifiedFile(old))
        assertNotNull(preview.verifiedFile(candidate.selection))
        bytes.rejectWrites = false
        transactions.reset(candidate)
        assertNull(selection.value)
        assertNull(active.verifiedFile(old))
        assertNull(preview.verifiedFile(candidate.selection))
    }

    private class MemoryBytes : SharedBytes {
        @Volatile var rejectWrites = false
        @Volatile var beforeCommit: () -> Unit = {}
        override fun writeCommittedPreference(id: String, data: ByteArray) {
            beforeCommit()
            super<SharedBytes>.writeCommittedPreference(id, data)
        }
        private val values = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
        override fun read(kind: SharedStorageKind, id: String): ByteArray? = values[id]
        override fun write(kind: SharedStorageKind, id: String, data: ByteArray?) {
            if (!rejectWrites) {
                if (data == null) values.remove(id) else values[id] = data
            }
        }
    }
}
