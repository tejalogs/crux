package org.crux.data.adblock

import org.crux.ui.screen.home.NodeHarness
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * The real engine for the tests, built for this computer from the same source as the app's (Gradle's
 * `buildAdblockForTests` task). On a machine without Rust those tests skip; on CI (CI=true) a
 * missing library fails them, so they can never turn green by not running.
 */
internal object RealEngine {
    private const val PATH_PROPERTY = "crux.adblock.library"

    fun require(): EngineLibrary {
        val built = System.getProperty(PATH_PROPERTY)?.let(::File)?.takeIf { it.isFile }
        if (built == null) {
            check(!NodeHarness.isCi()) { "the ad-block library was not built, and CI=true: these tests must run here" }
            assumeTrue("the ad-block library is not built: it needs Rust's cargo", false)
        }
        val loaded = AdblockNative.open { System.load(ownCopy(requireNotNull(built)).path) }
        check(loaded) { "the ad-block library does not load: ${AdblockNative.failure}" }
        return AdblockNative
    }

    /**
     * Java refuses to load one library file in two class loaders, and Robolectric's tests have their
     * own, so each loads a copy.
     */
    private fun ownCopy(library: File): File {
        val copy = File.createTempFile("adblock-for-tests", ".so")
        copy.deleteOnExit()
        Files.copy(library.toPath(), copy.toPath(), StandardCopyOption.REPLACE_EXISTING)
        return copy
    }
}

/** An engine built from [lists], each a text and whether it counts as uBlock Origin's own. */
internal fun EngineLibrary.buildFrom(
    vararg lists: Pair<String, Boolean>,
    scriptlets: ByteArray = ByteArray(0),
): Long {
    val files = lists.map { (text, _) -> File.createTempFile("list", ".txt").apply { deleteOnExit() }.also { it.writeText(text) } }
    return build(files.map { it.path }.toTypedArray(), lists.map { it.second }.toBooleanArray(), scriptlets)
}

/** The app's own scriptlets, as the engine gets them. */
internal val shippedScriptlets: ByteArray by lazy {
    EngineScriptlets.fromAsset(File("src/main/assets/ubo-scriptlets.json").readText())
}
