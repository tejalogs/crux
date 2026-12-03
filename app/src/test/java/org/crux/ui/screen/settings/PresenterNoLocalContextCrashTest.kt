package org.crux.ui.screen.settings

import android.content.Context
import app.cash.molecule.RecompositionMode
import app.cash.molecule.moleculeFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.crux.ui.presenter.settings.StoragePresenter
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import org.koin.dsl.module
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

/**
 * Verifies that presenters invoked inside PreCompose's `producePresenter` (which runs a standalone
 * Molecule composition without UI `CompositionLocal`s like `LocalContext`) resolve `Context` via
 * Koin instead of crashing with `CompositionLocal LocalContext not present`.
 */
@RunWith(RobolectricTestRunner::class)
class PresenterNoLocalContextCrashTest {
    @After
    fun tearDown() {
        stopKoin()
    }

    @Test
    fun allTabsAndStoragePresentersRunInsideStandaloneMoleculeFlowWithoutLocalContext() =
        runBlocking {
            stopKoin()
            val appContext: Context = RuntimeEnvironment.getApplication()
            startKoin {
                modules(module { single<Context> { appContext } })
            }
            val allTabsState =
                moleculeFlow(RecompositionMode.Immediate) {
                    AllTabsPresenter().body()
                }.first()
            assertTrue("webTabs should be populated", allTabsState.webTabs.isNotEmpty())

            val storageState =
                moleculeFlow(RecompositionMode.Immediate) {
                    StoragePresenter().body()
                }.first()
            assertTrue(storageState.userCount >= 0L)
        }
}
