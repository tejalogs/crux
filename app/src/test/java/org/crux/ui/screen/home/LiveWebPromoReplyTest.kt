package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import org.junit.Assume.assumeTrue

/** Runs the X promo-reply script in node against a small mock of a post's page. */
class LiveWebPromoReplyTest {
    @Test
    fun itIsOffUntilTurnedOn() {
        assertFalse(SiteTweak.XPromoReplies.defaultOn)
    }

    @Test
    fun onlyPitchingRepliesGo() {
        // "parent" is older than the opened post, "author" answers their own post, "quote" only quotes a pitch.
        assertEquals("tg bio coin name card hex", run("/op/status/100"))
    }

    @Test
    fun anAddressWithoutTheAuthorStillKeepsTheirReplies() {
        assertEquals("tg bio coin name card hex", run("/i/status/100"))
    }

    @Test
    fun whatAPostAnswersStaysWhenThePostItselfIsGone() {
        assertEquals("tg bio coin name card hex", run("/op/status/100", openedMounted = false))
    }

    @Test
    fun thePhotoViewerOverTheTimelineHidesNothing() {
        assertEquals("", run("/op/status/100/photo/1"))
    }

    @Test
    fun nothingIsReadOutsideAPostsPage() {
        assertEquals("", run("/home"))
    }

    private fun run(path: String, openedMounted: Boolean = true): String {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val file = File.createTempFile("promo_replies", ".js")
        try {
            file.writeText(harness(path, openedMounted))
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            check(process.waitFor(30, TimeUnit.SECONDS) && process.exitValue() == 0) { output }
            return output.trim()
        } finally {
            file.delete()
        }
    }

    private fun canRun(command: String): Boolean =
        runCatching { ProcessBuilder(command, "--version").start().waitFor() == 0 }.getOrDefault(false)

    private fun harness(path: String, openedMounted: Boolean): String =
        """
        var location = { pathname: '$path' };
        var hidden = [];
        var el = function (text, extra) {
          return Object.assign({ textContent: text, closest: function () { return null; },
            querySelector: function () { return null; }, querySelectorAll: function () { return []; },
            getAttribute: function () { return null; } }, extra || {});
        };
        var post = function (key, handle, id, text, opts) {
          opts = opts || {};
          var link = el('', { getAttribute: function () { return '/' + handle + '/status/' + id; } });
          var time = el('', { closest: function () { return link; } });
          var profile = el('', { getAttribute: function () { return '/' + handle; } });
          var images = opts.emoji ? [el('', { getAttribute: function () { return opts.emoji; } })] : [];
          var name = el(opts.name || handle, { querySelector: function () { return profile; },
            querySelectorAll: function () { return images; } });
          var quoteBox = el('', { querySelector: function () { return el(''); } });
          var body = el(text, { closest: function () { return opts.quoted ? quoteBox : null; } });
          var p = el(handle + text + (opts.name || ''), {
            key: key,
            id: id,
            querySelector: function (s) { return s === 'time' ? time : null; },
            querySelectorAll: function (s) {
              if (s.indexOf('User-Name') !== -1) return [name];
              return s.indexOf('tweetText') !== -1 ? [body] : [];
            }
          });
          p.contains = function (n) { return n === quoteBox; };
          return p;
        };
        var posts = [
          post('parent', 'someone', '90', 'join my telegram channel'),
          post('opened', 'op', '100', 'link in bio'),
          post('plain', 'a', '101', 'Great point, I agree'),
          post('tg', 'b', '102', 'Free signals https://t.me/abcd'),
          post('bio', 'c', '103', 'Full video in my bio'),
          post('coin', 'd', '104', 'CA: 7xKXtg2CW87d97TXJSDpbD5jBkheTqA83TZRuJosgAsU'),
          post('name', 'e', '105', 'wow', { name: 'Anna', emoji: '🔞' }),
          post('card', 'f', '106', 'see this https://onlyfans.com/x'),
          post('author', 'op', '107', 'link in bio'),
          post('biotalk', 'g', '108', 'He has a biology degree and a great profile'),
          post('quote', 'h', '109', 'join my telegram channel', { quoted: true }),
          post('class', 'i', '110', 'I learned more in bio class than here'),
          post('student', 'j', '111', 'Nice thread', { name: 'Sam, PhD student in Bio' }),
          post('hex', 'k', '112', 'buy 0xAbCdEf0123456789aBcDeF0123456789AbCdEf01')
        ].filter(function (p) { return $openedMounted || p.key !== 'opened'; });
        var document = {
          querySelector: function () { return null; },
          querySelectorAll: function () { return posts; }
        };
        var keep = {};
        var hiddenEls = new WeakSet();
        var cellSel = null;
        var virtualUnitOf = function () { return null; };
        var postDetailId = function () { var m = /\/status\/([0-9]+)/.exec(location.pathname); return m ? m[1] : null; };
        var hide = function (n) { hidden.push(n.key); return true; };
        __SCRIPT__
        console.log(hidden.join(' '));
        """.trimIndent().replace("__SCRIPT__", X_PROMO_REPLY_JS)
}
