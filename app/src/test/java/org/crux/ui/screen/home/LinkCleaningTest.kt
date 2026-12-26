package org.crux.ui.screen.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.net.URI

/** One link as it is found, as it opens, and as it is shared or copied. */
private data class Row(
    val link: String,
    val opened: String,
    val shared: String = opened,
)

private fun unchanged(link: String) = Row(link, link)

/** Link cleaning with the rules the app ships. The links are made up, in the shape the sites really use. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], manifest = Config.NONE)
class LinkCleaningTest {
    private val rules = LinkCleaningRules.parse(File("src/main/assets/${LinkCleaningStore.ASSET}").readText())

    private fun check(vararg rows: Row) =
        rows.forEach { row ->
            LinkUse.entries.zip(listOf(row.opened, row.shared)).forEach { (use, expected) ->
                val cleaned = cleanLink(row.link, use, rules)
                assertEquals("$use ${row.link}", expected, cleaned)
                assertEquals("$use twice ${row.link}", cleaned, cleanLink(cleaned, use, rules))
            }
        }

    /** `java.net.URI` knows no host for these, but every browser does. */
    @Test
    fun hostsOfOtherScriptsAndWithAnUnderscoreAreCleanedToo() =
        check(
            Row("https://faß.de/a?utm_source=feed&b=1", "https://faß.de/a?b=1"),
            Row("https://my_blog.example.com/1?fbclid=x", "https://my_blog.example.com/1"),
            Row("https://l.instagram.com/?u=https%3A%2F%2Fmy_blog.example.com%2Fpost&e=x", "https://my_blog.example.com/post"),
            Row("https://l.facebook.com/l.php?u=https%3A%2F%2Ffa%C3%9F.de%2Fa%3Futm_source%3Dfeed", "https://faß.de/a"),
        )

    @Test
    fun x() =
        check(
            Row("https://x.com/asha/status/1234567890?s=46&t=AbCdEf", "https://x.com/asha/status/1234567890"),
            Row("https://twitter.com/asha/status/12?ref_src=twsrc%5Etfw&ref_url=https%3A%2F%2Fa.example", "https://twitter.com/asha/status/12"),
            Row("https://mobile.x.com/asha?s=21", "https://mobile.x.com/asha"),
            Row("https://x.com/asha/status/12?cxt=HHwWgMC", "https://x.com/asha/status/12?cxt=HHwWgMC", "https://x.com/asha/status/12"),
            unchanged("https://x.com/search?q=kotlin&src=typed_query&f=live"),
        )

    @Test
    fun xsSignedEmailLinksAndSignInPagesAreLeftWhole() =
        check(
            unchanged("https://x.com/i/redirect?url=https%3A%2F%2Fx.com%2Fasha%2Fstatus%2F12&t=1+16000&cn=ZmxleGli&sig=0a1b&iid=2c&uid=3&nid=4&s=5"),
            unchanged("https://twitter.com/i/redirect?url=https%3A%2F%2Ftwitter.com%2Fasha&t=1&s=2"),
            unchanged("https://x.com/i/flow/login?redirect_after_login=%2Fhome&t=1"),
            unchanged("https://x.com/i/oauth2/authorize?client_id=1&state=2&s=3"),
            unchanged("https://x.com/account/begin_password_reset?t=1"),
            unchanged("https://twitter.com/i/u?t=1&cn=ZmxleGli&sig=0a1b&iid=2c&uid=3"),
            unchanged("https://x.com/i/o?t=1&sig=0a1b&s=5"),
            // Not one of them: a member's page and a list whose addresses begin alike.
            Row("https://x.com/i/user/12?s=21", "https://x.com/i/user/12"),
        )

    @Test
    fun instagram() =
        check(
            Row("https://www.instagram.com/p/C1a2b3/?igsh=MzRl&img_index=2", "https://www.instagram.com/p/C1a2b3/?img_index=2"),
            Row("https://instagram.com/asha?igshid=abc%3D%3D", "https://instagram.com/asha"),
            Row(
                "https://www.instagram.com/reel/C1a2b3/?ig_rid=1&stkn=2&vrfl=3",
                "https://www.instagram.com/reel/C1a2b3/?ig_rid=1&vrfl=3",
                "https://www.instagram.com/reel/C1a2b3/",
            ),
            Row(
                "https://l.instagram.com/?u=https%3A%2F%2Fnews.example%2Fstory%3Futm_source%3Dig%26id%3D7&e=AT0abc&s=1",
                "https://news.example/story?id=7",
            ),
            unchanged("https://www.instagram.com/accounts/login/?next=%2Fasha%2F&source=desktop_nav"),
        )

    @Test
    fun reddit() =
        check(
            Row("https://www.reddit.com/r/kotlin/s/AbC?share_id=x1&utm_medium=android_app&utm_name=androidcss", "https://www.reddit.com/r/kotlin/s/AbC"),
            Row("https://www.reddit.com/r/kotlin/comments/1abc/title/?rdt=40123&context=3", "https://www.reddit.com/r/kotlin/comments/1abc/title/?context=3"),
            Row(
                "https://old.reddit.com/r/kotlin/comments/1abc/title/?ref=share&ref_source=link&sort=new",
                "https://old.reddit.com/r/kotlin/comments/1abc/title/?ref=share&ref_source=link&sort=new",
                "https://old.reddit.com/r/kotlin/comments/1abc/title/?sort=new",
            ),
            Row("https://out.reddit.com/t3_1abc?url=https%3A%2F%2Fnews.example%2Fa%3Ffbclid%3D1&token=AQ&app_name=web2x", "https://news.example/a"),
            Row(
                "https://click.redditmail.com/CL0/https:%2F%2Fwww.reddit.com%2Fr%2Fkotlin%2Fcomments%2F1abc%2F%3F%2524deep_link=true%26share_id=9/1/0100abc-000000/sig=300",
                "https://www.reddit.com/r/kotlin/comments/1abc/?%24deep_link=true",
                "https://www.reddit.com/r/kotlin/comments/1abc/",
            ),
            unchanged("https://www.reddit.com/search/?q=kotlin&type=link&t=week"),
        )

    @Test
    fun linkedIn() =
        check(
            Row("https://www.linkedin.com/posts/asha_kotlin-activity-712-AbCd?utm_source=share&utm_medium=member_android&rcm=ACoAAB", "https://www.linkedin.com/posts/asha_kotlin-activity-712-AbCd"),
            Row(
                "https://www.linkedin.com/comm/feed/update/urn:li:activity:71?midToken=AQ&midSig=1&trk=eml&trkEmail=eml-2&eid=3&otep=4&lipi=5",
                "https://www.linkedin.com/comm/feed/update/urn:li:activity:71",
            ),
            Row(
                "https://www.linkedin.com/jobs/view/3712/?alternateChannel=search&refId=a&trackingId=b&eBP=c",
                "https://www.linkedin.com/jobs/view/3712/?alternateChannel=search&eBP=c",
                "https://www.linkedin.com/jobs/view/3712/",
            ),
            Row("https://www.linkedin.com/in/asha?miniProfileUrn=urn%3Ali%3A1&trackingId=b", "https://www.linkedin.com/in/asha?miniProfileUrn=urn%3Ali%3A1"),
            Row("https://www.linkedin.com/safety/go?url=https%3A%2F%2Fnews.example%2Fa%3Futm_campaign%3D1&trk=feed", "https://news.example/a"),
        )

    @Test
    fun linkedInsMailSettingsAreLeftWholeAndItsWarningsAreNotSkipped() =
        check(
            unchanged("https://www.linkedin.com/comm/psettings/email-unsubscribe?midToken=AQ&midSig=1&eid=3&trk=eml"),
            unchanged("https://www.linkedin.com/redir/suspicious-page?url=https%3A%2F%2Fbad.example%2Fa"),
            unchanged("https://www.linkedin.com/redir/general-malware-page?url=https%3A%2F%2Fbad.example%2Fa"),
            Row("https://www.linkedin.com/redir/redirect?url=https%3A%2F%2Fnews.example%2Fa&urlhash=x&trk=y", "https://news.example/a"),
            Row("https://www.linkedin.com/redir/redirect/?url=https%3A%2F%2Fnews.example%2Fa", "https://news.example/a"),
        )

    @Test
    fun linkedInsJobSearchKeepsEverything() =
        check(
            unchanged("https://www.linkedin.com/jobs/search/?currentJobId=3712&keywords=kotlin&origin=JOBS_HOME&refId=a&trackingId=b&trk=c"),
            unchanged("https://www.linkedin.com/jobs/search-results/?keywords=android&refId=a"),
            unchanged("https://www.linkedin.com/comm/jobs/search?savedSearchId=1&refId=a&trk=eml"),
        )

    @Test
    fun mastodonAndTheOpenWeb() =
        check(
            unchanged("https://mastodon.social/@asha/112233?s=1&t=2"),
            Row("https://mastodon.social/share?text=hi&utm_source=blog", "https://mastodon.social/share?text=hi"),
            Row("https://news.example/2026/12/story.html?utm_source=nl&utm_brand=x&page=2#part-3", "https://news.example/2026/12/story.html?page=2#part-3"),
            Row("https://shop.example/item?id=7&fbclid=a&gclid=b&srsltid=c&_gl=d", "https://shop.example/item?id=7"),
            Row("https://blog.example/post?mc_cid=1&mc_eid=2&_hsenc=3&_hsmi=4&li_fat_id=5&rdt_cid=6", "https://blog.example/post"),
        )

    @Test
    fun videoAndMusic() =
        check(
            Row("https://youtu.be/dQw4?si=abc&t=42", "https://youtu.be/dQw4?t=42"),
            Row("https://www.youtube.com/watch?v=dQw4&pp=ygU&t=30s", "https://www.youtube.com/watch?v=dQw4&pp=ygU&t=30s", "https://www.youtube.com/watch?v=dQw4&t=30s"),
            Row("https://open.spotify.com/track/1a2b?si=9f&context=spotify%3Aplaylist%3A1", "https://open.spotify.com/track/1a2b?context=spotify%3Aplaylist%3A1"),
        )

    @Test
    fun shopsAndNewsLoseTheirOwnMarksOnlyWhenShared() =
        check(
            Row(
                "https://www.amazon.in/dp/B0ABC?tag=maker-21&th=1&psc=1&pd_rd_r=x&ref_=ast",
                "https://www.amazon.in/dp/B0ABC?tag=maker-21&th=1&psc=1&pd_rd_r=x&ref_=ast",
                "https://www.amazon.in/dp/B0ABC?psc=1",
            ),
            Row(
                "https://www.nytimes.com/2026/12/24/world/a.html?smid=url-share&unlocked_article_code=1.kE",
                "https://www.nytimes.com/2026/12/24/world/a.html?smid=url-share&unlocked_article_code=1.kE",
                "https://www.nytimes.com/2026/12/24/world/a.html?unlocked_article_code=1.kE",
            ),
            Row(
                "https://www.theguardian.com/world/2026/dec/24/a?CMP=Share_AndroidApp_Other",
                "https://www.theguardian.com/world/2026/dec/24/a?CMP=Share_AndroidApp_Other",
                "https://www.theguardian.com/world/2026/dec/24/a",
            ),
            Row(
                "https://www.google.com/search?q=kotlin&sca_esv=1&ei=2&ved=3",
                "https://www.google.com/search?q=kotlin&sca_esv=1&ei=2&ved=3",
                "https://www.google.com/search?q=kotlin",
            ),
        )

    @Test
    fun whatALinkLeadsToIsKeptWhenSharedToo() =
        check(
            unchanged("https://www.facebook.com/media/set/?set=a.123&type=3"),
            Row("https://www.facebook.com/asha/posts/1?__tn__=R&ref=b", "https://www.facebook.com/asha/posts/1?__tn__=R&ref=b", "https://www.facebook.com/asha/posts/1"),
            Row(
                "https://www.wsj.com/a/b?st=AbC&reflink=desktopwebshare_permalink",
                "https://www.wsj.com/a/b?st=AbC&reflink=desktopwebshare_permalink",
                "https://www.wsj.com/a/b?st=AbC",
            ),
            unchanged("https://www.amazon.com/s?keywords=usb+cable"),
            unchanged("https://www.amazon.co.uk/gp/search?keywords=usb+cable&refinements=p_36%3A1"),
            Row(
                "https://www.amazon.in/s/ref=nb?k=usb&refinements=p_36&qid=1&crid=2",
                "https://www.amazon.in/s/ref=nb?k=usb&refinements=p_36&qid=1&crid=2",
                "https://www.amazon.in/s/ref=nb?k=usb&refinements=p_36",
            ),
            // On a product's page the search it was found with is only a trace.
            Row(
                "https://www.amazon.com/dp/B0ABC?keywords=usb&psc=1",
                "https://www.amazon.com/dp/B0ABC?keywords=usb&psc=1",
                "https://www.amazon.com/dp/B0ABC?psc=1",
            ),
        )

    @Test
    fun everyCampaignMarkGoesInSmallLettersAndCapitals() =
        check(
            Row("https://shop.example/a?utm_klaviyo_id=1&UTM_SOURCE=x&utm_nooverride=1&utm_hp_ref=2&id=3", "https://shop.example/a?id=3"),
            Row("https://shop.example/a?utm_sq=1&utm_feed=2&utm_expid=3&utm_pageloadtype=4&utm_cta=5&FBCLID=6&Gclid=7", "https://shop.example/a"),
            unchanged("https://shop.example/a?utm=1&my_utm_source=2&S=3"),
        )

    /** The old cleaner took these names off every site, and broke the links. */
    @Test
    fun everydayNamesElsewhereAreLeftAlone() =
        check(
            unchanged("https://calendar.example/event?eid=NmFzZGY"),
            unchanged("https://parcels.example/status?trackingId=1Z999"),
            unchanged("https://files.example/open?share_id=55&trk=2&rdt=3"),
            unchanged("https://shop.example/?s=shoes&t=men&si=4&refId=9&a=1"),
            unchanged("https://notx.com/a?s=1&t=2"),
            unchanged("https://urldefense.com/v3/__https:/news.example/a?utm_source=x__;!!abc"),
        )

    @Test
    fun oddLinksComeBackAsTheyWere() {
        check(
            unchanged("https://example.com/a?&&b=1&"),
            unchanged("https://example.com/#/route?utm_source=1"),
            unchanged("mailto:asha@example.com?subject=utm_source"),
            unchanged("not a link"),
            unchanged(""),
            // A name inside a value is no parameter.
            unchanged("https://example.com/go?next=%2Fa%3Futm_source%3D1"),
        )
        assertEquals("http://example.com/?b=1", cleanLink("http://example.com/?fbclid=1&b=1", LinkUse.Open, rules))
        // Four counters inside each other: unwrapping stops, and nothing breaks.
        val nested = (1..4).fold("https://news.example/a") { link, _ -> "https://l.instagram.com/?u=" + java.net.URLEncoder.encode(link, "UTF-8") }
        assertTrue(cleanLink(nested, LinkUse.Open, rules).startsWith("https://l.instagram.com/?u="))
    }

    @Test
    fun withoutTheShippedFileCruxsOwnNamesStillWork() {
        assertEquals("https://x.com/a/status/1", cleanLink("https://x.com/a/status/1?s=1&t=2", LinkUse.Share, LinkCleaningRules.None))
        assertEquals("https://a.example/", cleanLink("https://a.example/?utm_source=1&gclid=2", LinkUse.Open, LinkCleaningRules.None))
    }

    @Test
    fun aPatternIsReadAsBraveReadsIt() {
        fun matches(
            pattern: String,
            link: String,
        ): Boolean {
            val uri = URI(link)
            val address = LinkAddress(uri.scheme, uri.host, uri.rawPath + "?" + uri.rawQuery)
            return requireNotNull(AddressPattern.parse(pattern)).matches(address)
        }
        assertTrue(matches("*://*.x.com/i/redirect?*", "https://x.com/i/redirect?t=1"))
        assertTrue(matches("*://*.x.com/i/redirect?*", "http://mobile.x.com/i/redirect?t=1"))
        assertFalse(matches("*://*.x.com/i/redirect?*", "https://x.com/i/redirects?t=1"))
        assertFalse(matches("*://*.x.com/*", "https://notx.com/?t=1"))
        assertFalse(matches("*://www.google.com/search?*", "https://google.com/search?q=1"))
        assertFalse("a dot is a dot", matches("*://*/a.b/*", "https://example.com/axb/?q=1"))
        assertFalse(matches("https://*.app.link/*", "http://a.app.link/?q=1"))
        assertNull(AddressPattern.parse("ftp://a.example/*"))
        assertNotNull(AddressPattern.parse("*://*/*"))
    }

    @Test
    fun theShippedFileSaysWhereItIsFromAndUnderWhichLicence() {
        val text = File("src/main/assets/${LinkCleaningStore.ASSET}").readText()
        assertTrue(text.contains("https://mozilla.org/MPL/2.0/"))
        assertTrue(Regex("\"commit\":\"[0-9a-f]{40}\"").containsMatchIn(text))
        val sum = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
        assertEquals("the asset changed without tools/link-cleaning/build.py", ASSET_SHA256, sum)
    }

    private companion object {
        const val ASSET_SHA256 = "88ba18e93e0ef51d35cb3c674bb010f63888d5f0f8d54b162baf3579de74d170"
    }
}
