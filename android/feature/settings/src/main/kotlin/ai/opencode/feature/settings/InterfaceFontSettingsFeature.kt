package ai.opencode.feature.settings

import ai.opencode.core.dependencies.Dependency
import ai.opencode.core.experiments.ExperimentalFeature
import ai.opencode.core.experiments.key
import ai.opencode.core.sharing.shared
import ai.opencode.core.store.Effect
import ai.opencode.core.store.cancellable
import ai.opencode.core.store.Reduced
import ai.opencode.core.store.Reducer
import ai.opencode.core.ui.fonts.InterfaceFontCandidate
import ai.opencode.core.ui.fonts.InterfaceFontClient
import ai.opencode.core.ui.fonts.CodeFontCommitException
import ai.opencode.core.ui.fonts.CodeFontStalePreviewException
import ai.opencode.core.ui.fonts.SymbolFontImportError
import ai.opencode.core.ui.fonts.SymbolFontImportException
import android.net.Uri
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.awaitCancellation

class InterfaceFontSettingsFeature : Reducer<InterfaceFontSettingsFeature.State, InterfaceFontSettingsFeature.Action> {
    data class State(
        val busy: Boolean = false,
        val candidate: InterfaceFontCandidate? = null,
        val error: SymbolFontImportError? = null,
        val saveFailed: Boolean = false,
        val previewExpired: Boolean = false,
    )

    sealed interface Action {
        data class Picked(val uri: Uri) : Action
        data class Prepared(val candidate: InterfaceFontCandidate) : Action
        data object Applied : Action
        data object SaveFailed : Action
        data object PreviewExpired : Action
        data class Failed(val error: SymbolFontImportError) : Action
        data object Apply : Action
        data object Cancel : Action
        data object Reset : Action
        data object Finished : Action
    }

    private val client by Dependency(InterfaceFontClient)
    private enum class CancelID { Preview }

    override fun reduce(state: State, action: Action): Reduced<State, Action> {
        val enabled = shared(ExperimentalFeature.interfaceFonts.key).value
        return when (action) {
            is Action.Picked -> {
                if (!enabled || state.busy) return Reduced(state)
                Reduced(state.copy(busy = true, error = null, saveFailed = false, previewExpired = false), Effect.run { send ->
                    var prepared: InterfaceFontCandidate? = null
                    try {
                        prepared = client.prepare(action.uri)
                        send(Action.Prepared(prepared))
                    } catch (cancelled: CancellationException) {
                        withContext(NonCancellable) { prepared?.let { client.discard(it) } }
                        throw cancelled
                    } catch (error: SymbolFontImportException) {
                        send(Action.Failed(error.reason))
                    } catch (_: Exception) {
                        send(Action.Failed(SymbolFontImportError.Unreadable))
                    }
                })
            }
            is Action.Prepared -> {
                if (!enabled) Reduced(State(), Effect.run { client.discard(action.candidate) })
                else Reduced(State(candidate = action.candidate), Effect.run<Action> {
                    // This lease is scoped to the page and its root window. Replacing the
                    // preview, leaving settings or destroying the window releases only its file.
                    try {
                        awaitCancellation()
                    } finally {
                        withContext(NonCancellable) { client.discard(action.candidate) }
                    }
                }.cancellable(CancelID.Preview, cancelInFlight = true))
            }
            Action.Apply -> {
                val candidate = state.candidate ?: return Reduced(state)
                if (!enabled || state.busy) return Reduced(state)
                Reduced(state.copy(busy = true, error = null, saveFailed = false, previewExpired = false), Effect.run { send ->
                    try {
                        client.apply(candidate)
                        send(Action.Applied)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: CodeFontStalePreviewException) {
                        send(Action.PreviewExpired)
                    } catch (_: CodeFontCommitException) {
                        send(Action.SaveFailed)
                    } catch (error: SymbolFontImportException) {
                        send(Action.Failed(error.reason))
                    } catch (_: Exception) {
                        send(Action.Failed(SymbolFontImportError.Unreadable))
                    }
                })
            }
            Action.Applied -> Reduced(State(), Effect.cancel(CancelID.Preview))
            Action.PreviewExpired -> Reduced(State(previewExpired = true), Effect.cancel(CancelID.Preview))
            Action.SaveFailed -> Reduced(state.copy(busy = false, saveFailed = true))
            Action.Cancel -> {
                val candidate = state.candidate ?: return Reduced(state)
                if (state.busy) return Reduced(state)
                Reduced(State(busy = true), Effect.run { send ->
                    client.discard(candidate)
                    send(Action.Finished)
                })
            }
            Action.Reset -> {
                if (state.busy) return Reduced(state)
                Reduced(state.copy(busy = true, error = null, saveFailed = false, previewExpired = false), Effect.run { send ->
                    try {
                        client.reset(state.candidate)
                        send(Action.Applied)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: CodeFontCommitException) {
                        send(Action.SaveFailed)
                    } catch (_: Exception) {
                        send(Action.Failed(SymbolFontImportError.Unreadable))
                    }
                })
            }
            Action.Finished -> Reduced(state.copy(busy = false), Effect.cancel(CancelID.Preview))
            is Action.Failed -> Reduced(state.copy(busy = false, error = action.error))
        }
    }
}
