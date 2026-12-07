package org.crux.ui.screen.home

import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs Reddit's real caret guard (its profile's initJs) under node against a fake search input on a
 * virtual clock, and types into it while a fake "Reddit" moves the caret back to 0 the ways the
 * real site does. Skipped when node is not installed.
 */
class LiveWebRedditCaretGuardTest {
    @Test
    fun aLateCaretResetDoesNotReverseTheText() {
        assertEquals("abc", cases().str("lateReset"))
    }

    @Test
    fun aSwappedInSearchInputDoesNotReverseTheText() {
        assertEquals("abc", cases().str("swap"))
    }

    @Test
    fun aLetterTheKeyboardPutAtZeroIsMovedToTheCaret() {
        assertEquals("abc", cases().str("insertAtZero"))
    }

    @Test
    fun aCaretThePersonTappedToTheStartStaysThere() {
        assertEquals("xabc", cases().str("tapToStart"))
    }

    @Test
    fun theCaretIsNeverMovedWhileTheKeyboardComposes() {
        assertEquals("0", cases().str("composingMoves"))
    }

    @Test
    fun theKeyboardsOwnCaretMoveAfterACommitIsCorrected() {
        assertEquals("ab c", cases().str("commitOrder"))
    }

    @Test
    fun aCaretHandleDraggedToTheStartStaysThere() {
        assertEquals("hello", cases().str("handleDrag"))
    }

    @Test
    fun aSearchInputSwappedInLateStillTakesTheNextWordAtTheEnd() {
        assertEquals("catsdog", cases().str("lateSwapComposed"))
    }

    @Test
    fun aCancelledWordAtTheStartLeavesTheCaretThere() {
        assertEquals("0", cases().str("cancelledAtStart"))
    }

    @Test
    fun theFirstWordGboardComposesIsNotReversed() {
        assertEquals("cat", cases().str("firstWordComposed"))
    }

    @Test
    fun aLateResetBeforeAComposedWordIsUndone() {
        assertEquals("cats dog", cases().str("lateResetComposed"))
    }

    @Test
    fun aDoubledFirstLetterKeepsTheCaretAfterIt() {
        assertEquals("llama", cases().str("doubledLetter"))
    }

    @Test
    fun aOneStepMoveToTheStartAMomentLaterIsThePersons() {
        assertEquals("ba", cases().str("oneStepToStart"))
    }

    @Test
    fun plainTypingIsLeftAlone() {
        assertEquals("hello", cases().str("plain"))
        assertEquals("0", cases().str("plainMoves"))
    }

    private fun JsonObject.str(key: String): String = this[key]?.jsonPrimitive?.contentOrNull ?: "null"

    private fun cases(): JsonObject {
        val node = listOf("node", "/usr/local/bin/node", "/opt/homebrew/bin/node").firstOrNull { canRun(it) }
        assumeTrue("node is not installed", node != null)
        val dir = kotlin.io.path.createTempDirectory("caretguard").toFile()
        try {
            val init = LiveWebSite.Reddit.scriptProfile().initJs
            val file = File(dir, "harness.js").apply { writeText(HARNESS_HEAD + "function install(){\n" + init + "\n}\n" + CASES) }
            val process = ProcessBuilder(node, file.path).redirectErrorStream(true).start()
            val output = process.inputStream.bufferedReader().readText()
            assertTrue("harness did not finish", process.waitFor(30, TimeUnit.SECONDS))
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
        /** A virtual clock, a fake document and a fake input; every case installs a fresh guard. */
        const val HARNESS_HEAD = """
var clock,tasks,micro,document,moves,composingNow;
var realNow=Date.now;
Date.now=function(){return clock};
function reset(){clock=1000000;tasks=[];micro=[];moves=0;composingNow=false;
  document={activeElement:null,listeners:{},addEventListener:function(t,f){(this.listeners[t]=this.listeners[t]||[]).push(f)}};
}
function runMicro(){while(micro.length){micro.shift()()}}
function nMicro(f){micro.push(f)}
function nLater(f,ms){tasks.push({at:clock+(ms||0),fn:f});return tasks.length}
function nFrame(f){var next=Math.floor(clock/16)*16+16;tasks.push({at:next,fn:f});return tasks.length}
function advance(ms){
  var end=clock+ms;
  for(;;){
    runMicro();
    tasks.sort(function(a,b){return a.at-b.at});
    if(!tasks.length||tasks[0].at>end)break;
    var t=tasks.shift();
    if(t.at>clock)clock=t.at;
    t.fn();
  }
  clock=end;runMicro();
}
function makeInput(value,sel){
  var el={tagName:'INPUT',type:'search',value:value||'',selectionStart:sel||0,selectionEnd:sel||0,shadowRoot:null,ls:{}};
  el.setSelectionRange=function(a,b){if(composingNow)moves++;el.selectionStart=a;el.selectionEnd=b;fireEl(el,'selectionchange')};
  el.addEventListener=function(t,f){(el.ls[t]=el.ls[t]||[]).push(f)};
  return el;
}
function fireEl(el,t){(el.ls[t]||[]).slice().forEach(function(f){f({type:t})})}
function fire(t,ev){
  ev=ev||{};ev.type=t;var tgt=ev.target||document.activeElement;ev.target=tgt;
  ev.composedPath=function(){return [tgt]};
  (document.listeners[t]||[]).slice().forEach(function(f){f(ev)});
  runMicro();
}
function focus(el){document.activeElement=el;fire('focusin',{target:el});}
// The keyboard inserts at the caret (or at 0 when atZero), like Chromium's insertText.
function typeChar(ch,atZero){
  var el=document.activeElement;
  fire('beforeinput',{inputType:'insertText',data:ch,isComposing:composingNow,target:el});
  var s=atZero?0:el.selectionStart,e=atZero?0:el.selectionEnd;
  el.value=el.value.slice(0,s)+ch+el.value.slice(e);
  el.selectionStart=el.selectionEnd=s+ch.length;
  fire('input',{inputType:'insertText',data:ch,isComposing:composingNow,target:el});
}
// Chromium's IME commitText: the caret is read before beforeinput, the text goes in at the caret
// as it is after beforeinput, then the caret moves to the first reading plus the text length, and
// only then is the input event delivered.
function commitChar(ch){
  var el=document.activeElement,first=el.selectionStart;
  fire('beforeinput',{inputType:'insertText',data:ch,isComposing:false,target:el});
  var s=el.selectionStart,e=el.selectionEnd;
  el.value=el.value.slice(0,s)+ch+el.value.slice(e);
  el.selectionStart=el.selectionEnd=first+ch.length;
  fire('input',{inputType:'insertText',data:ch,isComposing:false,target:el});
}
function moveCaret(el,at){el.selectionStart=el.selectionEnd=at;fireEl(el,'selectionchange');fire('selectionchange',{target:el});}
"""

        const val CASES = """
var out={};
// Reddit's typeahead re-renders ~120 ms after each key and leaves the caret at 0.
reset();install();var el=makeInput();focus(el);advance(10);
'abc'.split('').forEach(function(ch){
  typeChar(ch);
  nLater(function(){var a=document.activeElement;a.selectionStart=a.selectionEnd=0},120);
  advance(300);
});
out.lateReset=el.value;
// Reddit swaps in a fresh <input> holding the same text, with the caret at 0.
reset();install();focus(makeInput());advance(10);
'abc'.split('').forEach(function(ch){
  typeChar(ch);
  nLater(function(){var v=document.activeElement.value;focus(makeInput(v,0))},80);
  advance(300);
});
out.swap=document.activeElement.value;
// The keyboard's own idea of the caret is 0 although the field reports it further on.
reset();install();el=makeInput();focus(el);advance(10);
typeChar('a');advance(300);typeChar('b',true);advance(300);typeChar('c',true);advance(300);
out.insertAtZero=el.value;
// The person taps the start of the text and types there.
reset();install();el=makeInput();focus(el);advance(10);
'abc'.split('').forEach(function(ch){typeChar(ch);advance(300)});
fire('touchstart',{target:el});el.selectionStart=el.selectionEnd=0;fire('touchend',{target:el});fire('click',{target:el});
advance(100);typeChar('x');advance(300);
out.tapToStart=el.value;
// While composing, a reset to 0 is left for the keyboard; the guard never moves the caret.
reset();install();el=makeInput();focus(el);advance(10);
typeChar('a');advance(300);
fire('compositionstart',{target:el});composingNow=true;
typeChar('b');nLater(function(){el.selectionStart=el.selectionEnd=0},50);advance(200);
out.composingMoves=String(moves);
composingNow=false;
// Typing with no reset at all: nothing is touched.
reset();install();el=makeInput();focus(el);advance(10);
var sr=el.setSelectionRange,plainMoves=0;el.setSelectionRange=function(a,b){plainMoves++;sr(a,b)};
'hello'.split('').forEach(function(ch){typeChar(ch);advance(50)});advance(2000);
out.plain=el.value;out.plainMoves=String(plainMoves);
// A late reset, then the keyboard commits a space and a letter (Chromium's commit order).
reset();install();el=makeInput();focus(el);advance(10);
typeChar('a');advance(100);typeChar('b');advance(6000);
el.selectionStart=el.selectionEnd=0;
commitChar(' ');advance(100);commitChar('c');advance(300);
out.commitOrder=el.value;
// The person drags the caret handle (no touch events reach the page) back to the start.
reset();install();el=makeInput();focus(el);advance(10);
'ello'.split('').forEach(function(ch){typeChar(ch);advance(100)});
[3,2,1,0].forEach(function(p){moveCaret(el,p);advance(30)});advance(200);
typeChar('h');advance(300);
out.handleDrag=el.value;
// Reddit swaps in a new input 2.2 s after the last key; the next word is composed by Gboard.
reset();install();focus(makeInput());advance(10);
'cats'.split('').forEach(function(ch){typeChar(ch);advance(100)});
advance(2200);focus(makeInput(document.activeElement.value,0));advance(50);
fire('compositionstart',{target:document.activeElement});composingNow=true;
'dog'.split('').forEach(function(ch){typeChar(ch);advance(80)});
composingNow=false;fire('compositionend',{target:document.activeElement,data:'dog'});advance(300);
out.lateSwapComposed=document.activeElement.value;
// A word started at the very start and cancelled leaves the caret at the start.
reset();install();el=makeInput();focus(el);advance(10);
'world'.split('').forEach(function(ch){typeChar(ch);advance(100)});
fire('touchstart',{target:el});moveCaret(el,0);fire('touchend',{target:el});advance(600);
fire('compositionstart',{target:el});composingNow=true;composingNow=false;
fire('compositionend',{target:el,data:''});advance(300);
out.cancelledAtStart=String(el.selectionStart);
// Gboard composes the first word into an empty box; Reddit resets mid-word, Gboard finishes it.
reset();install();el=makeInput();focus(el);advance(10);
'cat'.split('').forEach(function(ch){
  fire('compositionstart',{target:el});composingNow=true;
  typeChar(ch);nLater(function(){el.selectionStart=el.selectionEnd=0},40);advance(60);
  composingNow=false;fire('compositionend',{target:el,data:ch});advance(80);
});
out.firstWordComposed=el.value;
// A reset 6 s after the last edit, then Gboard composes the next word.
reset();install();el=makeInput();focus(el);advance(10);
fire('compositionstart',{target:el});composingNow=true;
'cats'.split('').forEach(function(ch){typeChar(ch);advance(60)});
composingNow=false;fire('compositionend',{target:el,data:'cats'});advance(100);
typeChar(' ');advance(6000);el.selectionStart=el.selectionEnd=0;
fire('compositionstart',{target:el});composingNow=true;
'dog'.split('').forEach(function(ch){typeChar(ch);advance(60)});
composingNow=false;fire('compositionend',{target:el,data:'dog'});advance(300);
out.lateResetComposed=el.value;
// The keyboard inserts at 0 next to the same letter.
reset();install();el=makeInput();focus(el);advance(10);
typeChar('l');advance(300);'lama'.split('').forEach(function(ch){typeChar(ch,true);advance(300)});
out.doubledLetter=el.value;
// One step of cursor control from 1 to 0, a moment after typing, is the person's.
reset();install();el=makeInput();focus(el);advance(10);
typeChar('a');advance(1500);moveCaret(el,0);advance(300);typeChar('b');advance(300);
out.oneStepToStart=el.value;
console.log(JSON.stringify(out));
"""
    }
}
