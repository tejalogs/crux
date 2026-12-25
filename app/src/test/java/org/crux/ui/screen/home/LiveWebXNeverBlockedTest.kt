package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * X puts a notice about ad blockers in the place of "For you" when requests to its own hosts fail
 * (`/1.1/session/update.json` and `/1.1/graphql/viewer_context.json` on api.x.com). So the hosts
 * X's pages live on are never refused, whatever the protection level; its ad and tracker hosts are,
 * on Strict only. What a public list may run there is tested in [ListScriptletsTest].
 */
class LiveWebXNeverBlockedTest {
    @Test
    fun theHostsXLivesOnAreNeverRefused() {
        val own =
            listOf(
                "x.com", "www.x.com", "mobile.x.com", "api.x.com", "API.X.COM", "api.x.com.",
                "twitter.com", "mobile.twitter.com", "api.twitter.com", "upload.x.com", "chat.x.com",
                "abs.twimg.com", "abs-0.twimg.com", "pbs.twimg.com", "video.twimg.com", "ton.twimg.com",
            )
        ProtectionLevel.entries.forEach { level ->
            own.forEach { assertFalse("$level refuses $it", shouldBlockHost(LiveWebSite.X, level, it)) }
        }
    }

    @Test
    fun noRefusedNameIsAParentOfAnXHost() {
        // A name refuses everything below it, so none may be x.com itself or what api.x.com ends in.
        val refused = ProtectionLevel.entries.flatMap { blockedHostsFor(LiveWebSite.X, it) }.toSet()
        assertTrue(refused.isNotEmpty())
        assertEquals(emptySet<String>(), refused intersect setOf("com", "x.com", "api.x.com", "twitter.com", "api.twitter.com", "twimg.com"))
    }
}
