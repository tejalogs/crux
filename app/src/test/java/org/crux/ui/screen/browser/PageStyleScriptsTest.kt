package org.crux.ui.screen.browser

import java.io.File
import java.util.concurrent.TimeUnit
import org.crux.ui.screen.home.NodeHarness
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The page scripts of Crux's browser, run by node against a small stand-in for a page. */
class PageStyleScriptsTest {
    private val css = ".ad,a[href^=\"https://ads.example/\"]{display:none!important}"

    @Test
    fun theSheetIsAddedOnceAndPutBackWhenThePageThrowsItOut() {
        val out =
            run(
                PageStyleScripts.addStyle(css),
                PageStyleScripts.addStyle(css),
                "say(document.adoptedStyleSheets.map(s=>s.css))",
                "document.adoptedStyleSheets=[{css:'own'}]",
                PageStyleScripts.look(0, emptyList()),
                "say(document.adoptedStyleSheets.map(s=>s.css))",
            )
        assertEquals("""["${css.replace("\"", "\\\"")}"]""", out[0])
        assertEquals("""["own","${css.replace("\"", "\\\"")}"]""", out[1])
    }

    @Test
    fun moreStyleJoinsTheFirst() {
        val out =
            run(
                PageStyleScripts.addStyle(".a{display:none}"),
                PageStyleScripts.addStyle(".b{display:none}"),
                "say(document.adoptedStyleSheets.length)",
            )
        assertEquals(listOf("2"), out)
    }

    @Test
    fun theListsScriptRunsOnceAndAMistakeInItStopsNothingElse() {
        val script = PageStyleScripts.runOnce("var x=1; say('ran')")
        assertEquals(listOf("\"ran\"", "\"after\""), run(script, script, "say('after')", "say(typeof x)").take(2))
        val out = run(PageStyleScripts.addStyle(css), PageStyleScripts.runOnce("var = broken("), "say(document.adoptedStyleSheets.length)")
        assertEquals(listOf("1"), out)
    }

    @Test
    fun aLookBringsTheNamesInUse() {
        val look =
            lookAt(
                "add('div',{id:'top',classes:['banner','wide']}); add('p',{classes:['wide']}); add('span',{});",
                PageStyleScripts.look(0, emptyList()),
            )!!
        assertEquals(PageLook(elements = 3, asksForPassword = false, classes = listOf("banner", "wide"), ids = listOf("top")), look)
    }

    @Test
    fun anUnchangedPageIsNotReadAgain() {
        val look = lookAt("add('div',{id:'top',classes:['banner']});", PageStyleScripts.look(1, emptyList()))!!
        assertEquals(PageLook(elements = 1, asksForPassword = false, classes = emptyList(), ids = emptyList()), look)
    }

    @Test
    fun onlyAPasswordFieldThatCanBeSeenMeansASignIn() {
        assertTrue(lookAt("add('input',{type:'password',width:200,height:40});", PageStyleScripts.look(0, emptyList()))!!.asksForPassword)
        assertFalse(lookAt("add('input',{type:'password',width:0,height:0});", PageStyleScripts.look(0, emptyList()))!!.asksForPassword)
        assertFalse(lookAt("add('input',{type:'text',width:200,height:40});", PageStyleScripts.look(0, emptyList()))!!.asksForPassword)
    }

    @Test
    fun framesAndPicturesWithAStoppedAddressAreFoldedUpAndNothingElse() {
        val out =
            run(
                """
                var ad=add('iframe',{src:'https://ads.example/f?x=1#slot'});
                var pixel=add('img',{src:'https://ads.example/p.gif'});
                var photo=add('img',{src:'https://news.example/photo.jpg'});
                """,
                PageStyleScripts.look(0, listOf("https://ads.example/f?x=1", "https://ads.example/p.gif")),
                "say([ad,pixel,photo].map(e=>e.style.display||'shown'))",
            )
        assertEquals(listOf("""["none","none","shown"]"""), out)
    }

    @Test
    fun whatStaysOnThePageHasARandomNameAndIsNotListed() {
        val out = run(PageStyleScripts.addStyle(css), PageStyleScripts.runOnce("1"), "say(Object.keys(document).join().toLowerCase())")
        assertFalse(out.single(), "crux" in out.single() || "cx" in out.single())
        val scripts = PageStyleScripts.addStyle("") + PageStyleScripts.runOnce("") + PageStyleScripts.look(0, emptyList())
        assertFalse("crux" in scripts.lowercase() || "cx" in scripts.lowercase())
    }

    @Test
    fun aPageThatAnswersNonsenseIsLeftAlone() {
        listOf(null, "", "null", "undefined", "[]", "[1,false]", "{\"a\":1}", "[\"x\",true,[],[]]")
            .forEach { assertNull(it, PageStyleScripts.parseLook(it)) }
        assertNull("a page without elements answers nothing", lookAt("document.getElementsByTagName=null;", PageStyleScripts.look(0, emptyList())))
    }

    private fun lookAt(
        page: String,
        look: String,
    ): PageLook? = PageStyleScripts.parseLook(run(page, "answer($look)".replace(";)", ")")).lastOrNull())

    /** Runs each piece by itself, as WebView does, and returns the lines they said. */
    private fun run(vararg pieces: String): List<String> {
        val file = File.createTempFile("page-style", ".js")
        try {
            val sources = pieces.joinToString(",\n") { kotlinx.serialization.json.JsonPrimitive(it).toString() }
            file.writeText("$PAGE\nfor(const source of [$sources]){try{(0,eval)(source)}catch(e){}}")
            val process = ProcessBuilder(NodeHarness.require(), file.path).redirectErrorStream(true).start()
            val text = process.inputStream.bufferedReader().readText()
            assertTrue("node did not finish", process.waitFor(20, TimeUnit.SECONDS))
            assertEquals(text, 0, process.exitValue())
            return text.lines().filter { it.isNotBlank() }
        } finally {
            file.delete()
        }
    }

    private companion object {
        val PAGE =
            """
            globalThis.say=v=>console.log(JSON.stringify(v));
            globalThis.answer=v=>console.log(v===null?'null':JSON.stringify(v));
            globalThis.CSSStyleSheet=class{replaceSync(css){this.css=css}};
            const elements=[];
            const matches=(el,one)=>{
              const m=/^(\w+)\[(\w+)(?:="(\w+)")?\]$/.exec(one.trim());
              return el.tag===m[1]&&el[m[2]]!==undefined&&(m[3]===undefined||el[m[2]]===m[3]);
            };
            globalThis.add=(tag,o)=>{
              const el={tag,classList:o.classes||[],getAttribute:n=>n==='id'?(o.id||null):null,
                src:o.src,type:o.type,offsetWidth:o.width||0,offsetHeight:o.height||0,
                style:{setProperty(n,v){this[n]=v}}};
              elements.push(el);return el;
            };
            globalThis.document={
              adoptedStyleSheets:[],
              getElementsByTagName:()=>elements,
              querySelectorAll:s=>elements.filter(el=>s.split(',').some(one=>matches(el,one)))
            };
            """.trimIndent()
    }
}
