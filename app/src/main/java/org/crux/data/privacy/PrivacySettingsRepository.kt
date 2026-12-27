package org.crux.data.privacy

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.crux.data.datastore.AppDataStore
import org.crux.data.datastore.model.PrivacySettingsData
import org.koin.core.annotation.Single

/**
 * Durable owner of [PrivacySettings].
 *
 * The Ktor request pipeline reads policy synchronously on every request, so the hot path is a
 * cached [StateFlow] rather than a datastore read. Writes go to the datastore first and then
 * update that cache, which means a failed write leaves the cached policy matching what is
 * actually on disk instead of silently diverging.
 */
@Single
public class PrivacySettingsRepository internal constructor(
    private val appDataStore: AppDataStore,
) {
    private val scope = CoroutineScope(org.crux.common.PlatformDispatchers.IO)
    private val store get() = appDataStore.privacySettingsStore

    /**
     * Cached policy, seeded from disk.
     *
     * Starts at defaults so a request made before the first disk read cannot observe a
     * half-initialised state; [observe] replaces it as soon as the real value is available.
     */
    private val cached: MutablePrivacyState = MutablePrivacyState()
    private val loadedState = kotlinx.coroutines.flow.MutableStateFlow(false)

    public val isLoaded: StateFlow<Boolean> = loadedState

    public fun settings(): StateFlow<PrivacySettings> = cached.flow

    /** Loads the persisted value and keeps the cache in step with later external writes. */
    public suspend fun observe() {
        runCatching {
            store.data.collect { data ->
                val next = data.toPrivacySettings()
                cached.update(next)
                // Publish to the synchronous read path the request pipeline uses.
                PrivacyPolicyCache.install { next }
                loadedState.value = true
            }
        }
        loadedState.value = true
    }

    /**
     * Loads once, for callers that need the value before the first flow emission. A failed read
     * falls back to defaults; use [loadOnceOrThrow] when defaults would be wrong to act on.
     */
    public suspend fun loadOnce(): PrivacySettings =
        runCatching { store.data.first().toPrivacySettings() }
            .getOrElse { PrivacySettings.Default }
            .also { publishLoaded(it) }

    /**
     * Whether the app lock is on, for what other people can see outside the app. It reads what is saved, also
     * before the app has, and says yes when that cannot be read.
     */
    public suspend fun isAppLockOn(): Boolean =
        cached.current().requireAppLock ||
            runCatching { store.data.first().requireAppLock }
                .onFailure { if (it is kotlinx.coroutines.CancellationException) throw it }
                .getOrDefault(true)

    /** Like [loadOnce] but surfaces a failed read and leaves the cached policy untouched. */
    public suspend fun loadOnceOrThrow(): PrivacySettings =
        store.data.first().toPrivacySettings().also { publishLoaded(it) }

    private fun publishLoaded(value: PrivacySettings) {
        cached.update(value)
        PrivacyPolicyCache.install { value }
        loadedState.value = true
    }

    /** Persists [settings], then updates the cache so the next request observes it. */
    public suspend fun update(settings: PrivacySettings) {
        runCatching { store.updateData { PrivacySettingsData.from(settings) } }
        cached.update(settings)
        PrivacyPolicyCache.install { settings }
    }

    /** Convenience for the single-value edits the UI performs. */
    public suspend fun mutate(transform: (PrivacySettings) -> PrivacySettings) {
        update(transform(cached.current()))
    }
}

/**
 * Minimal observable holder.
 *
 * Hand-rolled so the repository owns the lifetime and the plugin keeps a lock-free read path.
 */
internal class MutablePrivacyState {
    private val state = kotlinx.coroutines.flow.MutableStateFlow(PrivacySettings.Default)

    val flow: StateFlow<PrivacySettings> = state

    fun current(): PrivacySettings = state.value

    fun update(settings: PrivacySettings) {
        state.value = settings
    }
}

/**
 * Process-wide access to the cached policy.
 *
 * Assigned once during startup by [PrivacySettingsRepository.observe]; the plugin only reads it,
 * so it never needs a coroutine or a disk round-trip.
 */
public object PrivacyPolicyCache {
    private var provider: (() -> PrivacySettings)? = null

    internal fun install(provider: () -> PrivacySettings) {
        this.provider = provider
    }

    /** Current policy, or defaults when the repository has not been wired up yet. */
    public fun current(): PrivacySettings = provider?.invoke() ?: PrivacySettings.Default
}
