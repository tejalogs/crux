package org.crux.ui.screen.home

import androidx.compose.ui.unit.dp
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * The shown dock must never cover a site's own bottom bar: the bar is lifted by exactly the part of
 * the page the dock covers, and drops back when the dock hides. The page script runs under node
 * against a fake phone-sized page (skipped when node is not installed).
 */
class LiveWebDockLiftTest {
    @Test
    fun theOverlapIsTheDockPartAboveTheSystemBar() {
        // Floating dock: 56dp bar + 16dp margin over a 48dp three-button bar, or a 24dp gesture bar.
        assertEquals(72.dp, liveDockOverlap(120.dp, 48.dp, useBottomTabs = true, immersive = false, imeShown = false))
        assertEquals(72.dp, liveDockOverlap(96.dp, 24.dp, useBottomTabs = true, immersive = false, imeShown = false))
        // Some devices report no navigation bar inset while the system bar inset is there.
        assertEquals(120.dp, liveDockOverlap(120.dp, 0.dp, useBottomTabs = true, immersive = false, imeShown = false))
    }

    @Test
    fun noLiftWhileTheDockIsHidden() {
        // A hidden dock leaves only the system bar in the scaffold's inset.
        assertEquals(0.dp, liveDockOverlap(48.dp, 48.dp, useBottomTabs = true, immersive = false, imeShown = false))
    }

    @Test
    fun noLiftOnAnImmersivePageWhileTypingOrWithoutBottomTabs() {
        assertEquals(0.dp, liveDockOverlap(120.dp, 48.dp, useBottomTabs = true, immersive = true, imeShown = false))
        assertEquals(0.dp, liveDockOverlap(120.dp, 48.dp, useBottomTabs = true, immersive = false, imeShown = true))
        assertEquals(0.dp, liveDockOverlap(120.dp, 48.dp, useBottomTabs = false, immersive = false, imeShown = false))
    }

    @Test
    fun theScriptClampsItsInput() {
        assertTrue(dockLiftScript(-5).endsWith("})(0);"))
        assertTrue(dockLiftScript(99_999).endsWith("})($DOCK_LIFT_MAX_PX);"))
    }

    @Test
    fun theSiteBarAndItsFloatingButtonAreLiftedAboveTheDock() {
        val r = cases()
        assertEquals("true", r.str("barLifted"))
        assertEquals("true", r.str("fabLifted"))
        assertEquals("-72", r.str("liftCss"))
    }

    @Test
    fun onlyTheBarItselfIsMarkedNotItsContentOrTheFeed() {
        val r = cases()
        assertEquals("false", r.str("linkMarked"))
        assertEquals("false", r.str("feedMarked"))
        assertEquals("false", r.str("headerMarked"))
    }

    @Test
    fun xsBarHungAboveAZeroHeightAnchorIsLifted() {
        assertEquals("true", cases().str("xAnchorLifted"))
    }

    @Test
    fun aFullScreenLayerIsNeverLifted() {
        assertEquals("false", cases().str("dialogLifted"))
    }

    @Test
    fun theBarDropsBackWhenTheDockHides() {
        assertEquals("0", cases().str("droppedCss"))
    }

    @Test
    fun theRuleIsRemovedOnceTheBarIsBackDown() {
        // No translate left, so the site's own fixed menus and transitions work as before.
        assertEquals("", cases().str("styleAfterDrop"))
    }

    @Test
    fun aBarInsideALiftedOneIsNotLiftedTwice() {
        assertEquals("false", cases().str("wrapperLifted"))
    }

    @Test
    fun nothingIsAddedToAPageWhileTheDockNeverCoveredIt() {
        assertEquals("false", cases().str("styleWithoutLift"))
    }

    @Test
    fun aBarDrawnAfterLoadIsFoundByTheLaterLook() {
        assertEquals("true", cases().str("lateBarLifted"))
    }

    @Test
    fun theOffsetUsesTranslateSoTheSiteTransformIsKept() {
        val js = dockLiftScript(100)
        assertTrue(js.contains("{translate:0 "))
        assertFalse(js.contains("transform:"))
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.contentOrNull ?: "null"

    private fun cases(): JsonObject = sharedCases

    private fun runCases(): JsonObject {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val dir = kotlin.io.path.createTempDirectory("docklift").toFile()
        try {
            // 72dp at a 2.75 density: what the dock covers on a typical phone.
            val names = "var ATTR='${DockLiftMarks.lifted}',STYLE_ID='${DockLiftMarks.style}';\n"
            val fns =
                "function lift198(){\n${dockLiftScript(198)}\n}\nfunction lift0(){\n${dockLiftScript(0)}\n}\n"
            val file = File(dir, "harness.js").apply { writeText(names + HARNESS + fns + CASES) }
            val outFile = File(dir, "out.txt")
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).redirectOutput(outFile).start()
            val finished = process.waitFor(30, TimeUnit.SECONDS)
            if (!finished) process.destroyForcibly()
            assertTrue("harness did not finish", finished)
            val output = outFile.readText()
            assertEquals("harness failed:\n$output", 0, process.exitValue())
            return Json.parseToJsonElement(output.trim().lines().last()).jsonObject
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun canRun(command: String): Boolean =
        runCatching {
            val p = ProcessBuilder(command, "--version").redirectErrorStream(true).start()
            p.inputStream.readBytes()
            p.waitFor(10, TimeUnit.SECONDS) && p.exitValue() == 0
        }.getOrDefault(false)

    private companion object {
        // One node run serves every test.
        val sharedCases: JsonObject by lazy { LiveWebDockLiftTest().runCases() }

        /** A 400x800 page with fake elements: each has a position and a box; hits list the deepest first. */
        const val HARNESS = """
var tasks=[];
function setTimeout(f){tasks.push(f);return tasks.length}
function clearTimeout(id){if(id>0)tasks[id-1]=null}
function runTasks(){var t=tasks;tasks=[];t.forEach(function(f){if(f)f()})}
var VH=800,VW=400,all=[],ids={};
function el(tag,parent,pos,box){
  var e={tagName:tag,parentElement:parent,pos:pos||'static',box:box,attrs:{},
    hasAttribute:function(n){return n in this.attrs},setAttribute:function(n,v){this.attrs[n]=v},
    querySelector:function(){var self=this;for(var i=0;i<all.length;i++){var c=all[i];if(c===self||!c.hasAttribute(ATTR))continue;for(var p=c.parentElement;p;p=p.parentElement){if(p===self)return c}}return null},
    getBoundingClientRect:function(){var b=this.box||{top:0,bottom:0,left:0,right:0};return {top:b.top,bottom:b.bottom,left:b.left,right:b.right,height:b.bottom-b.top,width:b.right-b.left}}};
  all.push(e);return e;
}
var root=el('HTML',null,'static',{top:0,bottom:VH,left:0,right:VW});
var body=el('BODY',root,'static',{top:0,bottom:VH,left:0,right:VW});
function getComputedStyle(e){return {position:e.pos}}
var window={innerHeight:VH,innerWidth:VW,devicePixelRatio:2.75,visualViewport:{scale:1}};
window.top=window;
var document={documentElement:root,body:body,
  head:{appendChild:function(s){s.isConnected=true;ids[s.id]=s}},
  getElementById:function(id){return ids[id]||null},
  createElement:function(){return {id:'',textContent:''}},
  querySelector:function(sel){for(var i=0;i<all.length;i++){if(all[i].hasAttribute(ATTR))return all[i]}return null},
  elementsFromPoint:function(x,y){
    var hit=all.filter(function(e){var b=e.box;return b&&x>=b.left&&x<b.right&&y>=b.top&&y<b.bottom});
    var depth=function(e){var n=0;for(var p=e;p;p=p.parentElement)n++;return n};
    return hit.sort(function(a,b){return depth(b)-depth(a)});
  }};
function liftCss(){var s=ids[STYLE_ID];if(!s)return null;var m=/translate:0 (-?\d+)px/.exec(s.textContent);return m?m[1]:null}
"""

        const val CASES = """
var out={};
var header=el('DIV',body,'fixed',{top:0,bottom:53,left:0,right:VW});
var feed=el('DIV',body,'static',{top:0,bottom:VH,left:0,right:VW});
var post=el('ARTICLE',feed,'static',{top:600,bottom:VH,left:0,right:VW});
var bar=el('DIV',body,'fixed',{top:VH-53,bottom:VH,left:0,right:VW});
var link=el('A',bar,'static',{top:VH-53,bottom:VH,left:0,right:80});
var fab=el('DIV',body,'fixed',{top:VH-53-72,bottom:VH-53-16,left:VW-72,right:VW-16});
var dialog=el('DIV',body,'fixed',{top:0,bottom:VH,left:0,right:VW});
dialog.box=null;
lift0();
out.styleWithoutLift=String(!!ids[STYLE_ID]);
lift198();
out.barLifted=String(bar.hasAttribute(ATTR));
out.fabLifted=String(fab.hasAttribute(ATTR));
out.liftCss=liftCss();
out.linkMarked=String(link.hasAttribute(ATTR));
out.feedMarked=String(feed.hasAttribute(ATTR)||post.hasAttribute(ATTR));
out.headerMarked=String(header.hasAttribute(ATTR));
var layer=el('DIV',body,'fixed',{top:0,bottom:VH,left:0,right:VW});
var sheetText=el('P',layer,'static',{top:VH-40,bottom:VH,left:0,right:VW});
var lateBar=el('NAV',body,'fixed',{top:VH-50,bottom:VH,left:0,right:VW});
bar.box=null;link.box=null;
runTasks();
out.dialogLifted=String(layer.hasAttribute(ATTR));
out.lateBarLifted=String(lateBar.hasAttribute(ATTR));
// X's layout: a zero-height fixed anchor on the bottom edge, the bar positioned above it.
var anchor=el('DIV',body,'fixed',{top:VH,bottom:VH,left:0,right:VW});
var hung=el('DIV',anchor,'absolute',{top:VH-53,bottom:VH,left:0,right:VW});
var xBar=el('NAV',hung,'relative',{top:VH-53,bottom:VH,left:0,right:VW});
runTasks();
lift198();
runTasks();
out.xAnchorLifted=String(anchor.hasAttribute(ATTR));
anchor.box=null;hung.box=null;xBar.box=null;
var wrapper=el('DIV',body,'fixed',{top:VH-90,bottom:VH,left:0,right:VW});
var innerBar=el('DIV',wrapper,'fixed',{top:VH-50,bottom:VH,left:0,right:VW});
innerBar.setAttribute(ATTR,'');
lateBar.box=null;layer.box=null;sheetText.box=null;
lift198();
runTasks();
out.wrapperLifted=String(wrapper.hasAttribute(ATTR));
lift0();
out.droppedCss=liftCss();
runTasks();
out.styleAfterDrop=ids[STYLE_ID].textContent;
console.log(JSON.stringify(out));
"""
    }
}
