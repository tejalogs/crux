package org.crux.widget

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import org.crux.data.privacy.PrivacySettingsRepository
import org.koin.core.context.GlobalContext

/** The app lock, for what is seen outside the app. */
internal interface LockSwitch {
    /** Says something whenever the lock was turned on or off. */
    val changes: Flow<Boolean>

    /** True as well when nobody can tell: a title shown by mistake cannot be taken back. */
    suspend fun isOn(): Boolean
}

/** The switch in Settings. */
internal object AppLockSwitch : LockSwitch {
    private val settings: PrivacySettingsRepository? get() = GlobalContext.getOrNull()?.get<PrivacySettingsRepository>()

    override val changes: Flow<Boolean>
        get() = settings?.settings()?.map { it.requireAppLock }?.distinctUntilChanged() ?: flowOf(true)

    override suspend fun isOn(): Boolean = settings?.isAppLockOn() ?: true
}
