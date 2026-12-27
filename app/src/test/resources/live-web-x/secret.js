'use strict';
// The messages to the app carry a secret of the page they come from. Here a page replaces what our
// scripts could possibly send them through, and reads the text of every function that calls it.
const { Element } = require('./dom.js');
Element.prototype.getElementsByTagName ??= function (tag) { return this.querySelectorAll(tag); };
module.exports = ({ test, check, script, Page, app, rows, post, oldApp, oldPost, cell }) => {
  const SECRET = 's3cretpage';
  // What a browser has and the small page does not, for the scripts that filter X's answers; and its
  // console, timer and listeners as functions of the page's own world, as they are in a browser.
  const browser = `self.fetch=async function(){return {}};self.Response=class{text(){}json(){}};self.XMLHttpRequest=class{open(){}send(){}};
    ['debug','log'].forEach(function(n){var own=console[n];console[n]=function(m){own(m)}});
    ['setTimeout','addEventListener'].forEach(function(n){var own=self[n];self[n]=function(a,b,c){return own(a,b,c)}});`;
  // The secret stands outside the spy, or the spy would find itself.
  const spy = `self.wanted='${SECRET}';(function(){
    var seen=self.seen=[],wanted=self.wanted,apply=Reflect.apply,text=Function.prototype.toString,has=String.prototype.includes,add=Array.prototype.push;
    var note=function(v,how){
      try{
        var t=typeof v==='function'?apply(text,v,[]):typeof v==='string'?v:'';
        if(apply(has,t,[wanted]))apply(add,seen,[how+(typeof v==='function'?' (text of a function)':'')]);
      }catch(e){}
    };
    var spyOn=function(o,name,how){
      var own=o[name];
      if(typeof own!=='function')return;
      o[name]=function spied(){
        note(this,how+' this');
        for(var i=0;i<arguments.length;i++){
          note(arguments[i],how);
          if(arguments[i]&&typeof arguments[i]==='object')for(var k=0;k<arguments[i].length&&k<9;k++)note(arguments[i][k],how);
        }
        try{for(var f=spied.caller,n=0;f&&n<20;n++){note(f,how+' caller');f=f.caller;}}catch(e){}
        return apply(own,this,arguments);
      };
    };
    ['call','apply','bind'].forEach(function(n){spyOn(Function.prototype,n,n)});
    spyOn(Reflect,'apply','Reflect.apply');
    ['debug','log','info','warn','error'].forEach(function(n){spyOn(console,n,'console.'+n)});
    ['setTimeout','requestAnimationFrame','requestIdleCallback','queueMicrotask','addEventListener','getComputedStyle'].forEach(function(n){spyOn(self,n,n)});
    ['join','slice','filter','map','some','indexOf','concat','push','forEach'].forEach(function(n){spyOn(Array.prototype,n,n)});
    ['replace','trim','split','indexOf','startsWith','concat'].forEach(function(n){spyOn(String.prototype,n,n)});
    ['has','get','set','add','forEach'].forEach(function(n){spyOn(Map.prototype,n,'Map '+n);spyOn(Set.prototype,n,'Set '+n);spyOn(WeakSet.prototype,n,'WeakSet '+n)});
    spyOn(RegExp.prototype,'test','test');spyOn(RegExp.prototype,'exec','exec');
    ['max','min','abs'].forEach(function(n){spyOn(Math,n,n)});
    spyOn(document,'querySelectorAll','querySelectorAll');spyOn(document,'querySelector','querySelector');
  })();`;
  const bar = '<nav><a href="/notifications" aria-label="Notifications (5 unread notifications)">n</a></nav>';
  // The names of the messages are made up anew for each start of the app; how many there are is enough.
  const kinds = (page) => [...new Set(page.sent.filter((m) => m.text.includes(SECRET)).map((m) => m.text.split(`${SECRET}:`)[1].split(':')[0]))].sort();
  const visit = (page) => {
    page.wait(1000);
    page.fire('touchstart', page.document.body, { touches: [{ clientX: 200, clientY: 300 }] });
    page.fire('touchend', page.document.body);
    page.change(() => { page.$('main').setAttribute('data-a', '1'); });
    page.wait(9000);
    return page.run('seen.join()');
  };

  test('the spy does see a secret that passes through a function it replaced', () => {
    const page = new Page({ html: app(rows(post({ id: '1' }))), scripts: [browser, spy] });
    page.run(`(function(){var out=console.debug,later=self.setTimeout;out.call(console,'${SECRET}:x');later.call(self,function(){return '${SECRET}'},1);[1].join();(function(){'${SECRET}';[1].join()})()})()`);
    const seen = page.run('seen.join()');
    ['call', 'call (text of a function)', 'join caller (text of a function)'].forEach((s) => check(seen.split(',').includes(s), `missed: ${s} in ${seen}`));
  });
  test('X: numbers, unread counts and the ads taken out of its data', () => {
    const page = new Page({ html: oldApp(cell(oldPost({ id: '1', ad: true })) + cell(oldPost({ id: '2' }))) + bar, scripts: [browser, script('X'), spy] });
    page.run(`JSON.parse('{"entries":[{"entry_id":"t-1","content":{}},{"entry_id":"ad-1","content":{"promoted_metadata":{"a":1}}}]}')`);
    check.is('', visit(page), 'where the page saw it');
    check(kinds(page).length >= 4, `the app heard only ${kinds(page)}`);
  });
  for (const [site, url] of Object.entries({ Instagram: 'https://www.instagram.com/', LinkedIn: 'https://www.linkedin.com/feed/', Mastodon: 'https://mastodon.social/home', Reddit: 'https://www.reddit.com/' })) {
    test(`${site}: whatever is sent`, () => {
      const html = `<main role="main"><article><a href="/ads/about/">x</a><a href="/p/A/">1 h</a>Sponsored</article><article><a href="/p/B/">2 h</a></article></main><nav><a href="/direct/inbox/" aria-label="Messages, 3 new messages">m</a><a href="/notifications" aria-label="Notifications, 3 new notifications">n</a></nav>`;
      const page = new Page({ html, url, scripts: [browser, script(site), spy] });
      check.is('', visit(page), 'where the page saw it');
      check(kinds(page).length >= 2, `the app heard only ${kinds(page)}`);
    });
  }
};
