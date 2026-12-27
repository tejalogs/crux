'use strict';
// A page around dom.js: it runs scripts at document start as the app does, applies their stylesheet,
// lays blocks out one below the other, and has a clock and a finger the test moves by hand.
const vm = require('vm');
const { Element, Text, parse, parseList, matchesAny, splitTop } = require('./dom.js');

const px = (v) => { const m = /^(-?[\d.]+)px$|^0$/.exec(String(v).trim()); return m ? Number(m[1] || 0) : null; };

class Page {
  /** has: whether this WebView knows `:has()`. framed: whether the page is inside another one. early: scripts run before the page has any element. */
  constructor({ url = 'https://x.com/home', html = '', head = '', scripts = [], has = true, storage = {}, cookie = '', framed = false, early = false, width = 412, height = 800 } = {}) {
    this.has = has;
    this.observers = [];
    this.watchers = [];
    this.timers = [];
    this.now = 1_800_000_000_000;
    this.sent = [];
    this.painted = new Set();
    this.scroll = 0;
    this.touched();
    this.storage = new Map(Object.entries(storage));
    this.writes = [];
    this.document = this.makeDocument(cookie);
    this.window = this.makeWindow(width, height);
    if (framed) this.run('top=parent={}');
    this.go(url);
    const { documentElement, head: top, body } = this.document;
    if (early) { documentElement.remove(); Object.assign(this.document, { documentElement: null, head: null, body: null }); }
    scripts.forEach((s) => this.run(s));
    // Then the page arrives, and is painted.
    this.change(() => {
      if (early) { Object.assign(this.document, { documentElement, head: top, body }); this.document.appendChild(documentElement); }
      this.document.head.replaceChildren(...this.document.head.childNodes, ...parse(this, head));
      this.document.body.innerHTML = html;
    });
    this.document.readyState = 'complete';
    this.fire('DOMContentLoaded', this.document);
    this.wait(1600);
  }

  makeDocument(cookie) {
    const doc = new Element(this, '#document');
    const root = new Element(this, 'html');
    const head = new Element(this, 'head');
    const body = new Element(this, 'body');
    this.document = doc;
    doc.childNodes = [root]; root.parentNode = doc;
    root.childNodes = [head, body]; head.parentNode = root; body.parentNode = root;
    Object.assign(doc, { documentElement: root, head, body, readyState: 'loading', hidden: false, activeElement: body, scrollingElement: root, defaultView: null });
    doc.createElement = (tag) => new Element(this, tag);
    doc.createElementNS = (_, tag) => new Element(this, tag);
    doc.elementFromPoint = () => body;
    doc.elementsFromPoint = () => [];
    doc.createTextNode = (text) => new Text(this, text);
    doc.dispatchEvent = (ev) => this.fire(ev.type, doc, ev);
    Object.defineProperty(doc, 'cookie', { get: () => cookie, set() { throw new Error('a cookie was written'); } });
    return doc;
  }

  makeWindow(width, height) {
    const page = this;
    const local = {
      getItem: (k) => (page.storage.has(k) ? page.storage.get(k) : null),
      setItem: (k, v) => { page.storage.set(k, String(v)); page.writes.push([k, String(v)]); },
      removeItem: (k) => { page.storage.delete(k); page.writes.push([k, null]); },
      key: (i) => [...page.storage.keys()][i] ?? null,
      get length() { return page.storage.size; },
    };
    const listeners = [];
    const win = {
      document: this.document,
      navigator: { onLine: true, userAgent: 'test' },
      innerWidth: width,
      innerHeight: height,
      localStorage: local,
      CSS: { supports: (s) => page.has || !/:has\(/.test(s) },
      setTimeout: (f, ms) => { page.timers.push({ at: page.now + (ms || 0), f, id: page.timers.length }); return page.timers.length; },
      clearTimeout: (id) => { page.timers = page.timers.filter((t) => t.id !== id - 1); },
      getComputedStyle: (e) => page.styleOf(e),
      addEventListener: (type, fn, o) => listeners.push({ type, fn, capture: o === true || !!(o && o.capture), passive: !!(o && o.passive) }),
      removeEventListener: (type, fn) => { const i = listeners.findIndex((l) => l.type === type && l.fn === fn); if (i >= 0) listeners.splice(i, 1); },
      get scrollY() { return page.scroll; },
      get pageYOffset() { return page.scroll; },
      scrollTo() { throw new Error('the page was scrolled by the script'); },
      getSelection: () => page.selected || '',
      CustomEvent: class { constructor(type, { detail } = {}) { this.type = type; this.detail = detail; } },
      MutationObserver: class {
        constructor(fn) { this.fn = fn; }
        observe(target, options) { page.observers.push({ fn: this.fn, target, options, records: [], self: this }); }
        disconnect() { page.observers = page.observers.filter((o) => o.self !== this); }
      },
      IntersectionObserver: class {
        constructor(fn) { this.fn = fn; this.seen = new Set(); page.watchers.push(this); }
        observe(e) { this.seen.add(e); }
        unobserve(e) { this.seen.delete(e); }
        disconnect() { this.seen.clear(); }
      },
    };
    const say = (level) => (...args) => this.sent.push({ level, text: args.map(String).join(' ') });
    win.console = { debug: say('debug'), log: say('log'), warn: say('warn'), error: say('error'), info: say('info') };
    this.listeners = listeners;
    this.context = vm.createContext(win);
    vm.runInContext('(now)=>{window=self=top=parent=globalThis;Date.now=now}', this.context)(() => this.now);
    return win;
  }

  go(url) {
    const u = new URL(url);
    this.window.location = { href: u.href, protocol: u.protocol, host: u.host, hostname: u.hostname, pathname: u.pathname, search: u.search, hash: u.hash, origin: u.origin };
    this.document.location = this.window.location;
  }

  run(script) { const out = vm.runInContext(script, this.context); this.settle(); return out; }

  // ---- change and time ----
  touched() { this.dirty = true; this.stale = true; }
  changed(record) {
    this.touched();
    this.observers.forEach((o) => {
      const { options } = o;
      if (!(o.target === record.target || (options.subtree && o.target.contains(record.target)))) return;
      if (record.type === 'childList' ? !options.childList : !options.attributes || (options.attributeFilter && !options.attributeFilter.includes(record.attributeName))) return;
      o.records.push(record);
    });
  }
  /** Delivers what observers wait for, as the browser does before it draws. */
  settle() {
    for (let i = 0; i < 50; i++) {
      const due = this.observers.filter((o) => o.records.length);
      if (!due.length) return;
      due.forEach((o) => o.fn.call(o.self, o.records.splice(0), o.self));
    }
    throw new Error('the page never settles');
  }
  /** One change by the site's own code, then what the person would see. */
  change(fn) { const out = fn(); this.settle(); this.paint(); return out; }
  paint() {
    const walk = (e, shown) => {
      if (this.own(e, 'display') === 'none') return;
      const v = this.own(e, 'visibility');
      const now = v ? v !== 'hidden' : shown;
      if (now) this.painted.add(e);
      e.children.forEach((c) => walk(c, now));
    };
    walk(this.document.body, true);
  }
  wait(ms) {
    const until = this.now + ms;
    for (;;) {
      const next = this.timers.filter((t) => t.at <= until).sort((a, b) => a.at - b.at || a.id - b.id)[0];
      if (!next) break;
      this.timers.splice(this.timers.indexOf(next), 1);
      this.now = Math.max(this.now, next.at);
      next.f.call(this.window);
      this.settle();
    }
    this.now = until;
    this.paint();
  }

  // ---- input ----
  fire(type, target = this.document.body, init = {}) {
    const path = [];
    for (let e = target; e; e = e.parentNode) path.push(e);
    const ev = {
      type, target, isTrusted: true, defaultPrevented: false, cancelable: true, touches: [], changedTouches: [],
      composedPath: () => [...path, this.window],
      preventDefault() { if (this.cancelable && !this.passive) this.defaultPrevented = true; },
      stopPropagation() { this.stopped = true; },
      stopImmediatePropagation() { this.stopped = this.halted = true; },
      ...init,
    };
    const call = (list, capture) => list.filter((l) => l.type === type && l.capture === capture).forEach((l) => { if (!ev.halted) { ev.passive = l.passive; l.fn.call(null, ev); } });
    call(this.listeners, true);
    path.slice().reverse().forEach((e) => { if (!ev.stopped) call(e.listeners || [], true); });
    path.forEach((e) => { if (!ev.stopped) call(e.listeners || [], false); });
    if (!ev.stopped) call(this.listeners, false);
    this.settle();
    return ev;
  }
  /** The person touches the page and lifts the finger. */
  touch(target) {
    this.fire('touchstart', target, { touches: [{ clientX: 200, clientY: 400 }] });
    this.fire('touchend', target);
  }
  scrollTo(y) { this.scroll = y; this.dirty = true; this.touch(); this.fire('scroll', this.document); this.paint(); }
  /** What an IntersectionObserver would report for posts in the middle of the screen. */
  look() {
    const top = 0.3 * this.window.innerHeight, bottom = 0.7 * this.window.innerHeight;
    this.watchers.forEach((w) => {
      const entries = [...w.seen].map((e) => ({ target: e, boundingClientRect: this.boxOf(e) }));
      entries.forEach((x) => { x.isIntersecting = x.boundingClientRect.height > 0 && x.boundingClientRect.top < bottom && x.boundingClientRect.bottom > top; });
      if (entries.length) w.fn(entries, w);
    });
  }

  // ---- looks ----
  readSheet() {
    const text = this.document.querySelectorAll('style').map((s) => s.textContent).join('\n');
    if (this.sheetText === text) return;
    this.sheetText = text;
    this.sheet = splitRules(text).flatMap(([selector, body]) => {
      if (selector.startsWith('@') || (!this.has && selector.includes(':has('))) return [];
      try { return [{ list: parseList(selector), set: declarations(body) }]; } catch (e) { return []; }
    });
  }
  /** What the stylesheet and the element's own style declare for it, kept until something changes. */
  declared(e) {
    if (this.stale) { this.styles = new Map(); this.readSheet(); this.stale = false; }
    if (this.styles.has(e)) return this.styles.get(e);
    const out = new Map();
    const put = (d, name) => { const had = out.get(name); if (!had || d.important || !had.important) out.set(name, d); };
    this.sheet.forEach((r) => { if (matchesAny(e, r.list, null)) r.set.forEach(put); });
    e.style.map.forEach(put);
    this.styles.set(e, out);
    return out;
  }
  /** The value a property gets from there; no inheritance. */
  own(e, name) { const d = this.declared(e).get(name); return d ? d.value : ''; }
  styleOf(e) {
    const page = this;
    return new Proxy({}, { get: (_, key) => (typeof key === 'string' ? page.computed(e, key.replace(/[A-Z]/g, (c) => '-' + c.toLowerCase())) : undefined) });
  }
  computed(e, name) {
    if (name === 'get-property-value') return (n) => this.computed(e, n);
    const v = this.own(e, name);
    if (name === 'visibility' && !v) return e.parentElement ? this.computed(e.parentElement, name) : 'visible';
    if (name === 'position') return v || 'static';
    if (name.startsWith('overflow')) return v || this.own(e, 'overflow') || 'visible';
    return v;
  }
  visible(e) {
    if (!e || !e.isConnected || this.computed(e, 'visibility') === 'hidden') return false;
    for (let p = e; p && p.nodeType === 1; p = p.parentElement) if (this.own(p, 'display') === 'none') return false;
    return true;
  }
  /** Blocks one below the other; an element's own height is its `h` attribute, else its children's. */
  layout() {
    this.boxes = new Map();
    const place = (e, top) => {
      if (this.own(e, 'display') === 'none' || ['HEAD', 'STYLE', 'SCRIPT'].includes(e.tagName)) { hideAll(e); return 0; }
      let y = top;
      e.children.forEach((c) => { const h = place(c, y); if (this.computed(c, 'position') !== 'fixed') y += h; });
      let h = e.hasAttribute('h') ? Number(e.getAttribute('h')) : y - top;
      const least = px(this.own(e, 'min-height')), exact = px(this.own(e, 'height')), most = px(this.own(e, 'max-height'));
      if (exact !== null && !e.localName.match(/^(ul|div)$/)) h = exact;
      if (most !== null) h = Math.min(h, most);
      if (least !== null) h = Math.max(h, least);
      this.boxes.set(e, { top, height: h });
      return h;
    };
    const hideAll = (e) => [e, ...e.descendants()].forEach((d) => this.boxes.set(d, { top: 0, height: 0, none: true }));
    place(this.document.documentElement, 0);
    this.dirty = false;
  }
  boxOf(e) {
    if (this.dirty) this.layout();
    const b = this.boxes.get(e) || { top: 0, height: 0, none: true };
    const width = b.none ? 0 : this.window.innerWidth;
    const top = b.none ? 0 : b.top - this.scroll;
    return { top, bottom: top + b.height, height: b.height, width, left: 0, right: width, x: 0, y: top };
  }

  // ---- short questions for a test ----
  $(selector) { return this.document.querySelector(selector); }
  all(selector) { return this.document.querySelectorAll(selector); }
  sees(selector) { return this.visible(this.$(selector)); }
  height(selector) { return this.boxOf(this.$(selector)).height; }
  top(selector) { return this.boxOf(this.$(selector)).top; }
  bridge(name) { return this.sent.filter((m) => m.level === 'debug' && m.text.includes(name)).map((m) => m.text); }
}

function splitRules(text) {
  const out = [];
  let depth = 0, quote = '', from = 0, selector = '';
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quote) { if (c === quote) quote = ''; continue; }
    if (c === '"' || c === "'") quote = c;
    else if (c === '{' && depth++ === 0) { selector = text.slice(from, i).trim(); from = i + 1; }
    else if (c === '}' && --depth === 0) { out.push([selector, text.slice(from, i)]); from = i + 1; }
  }
  return out;
}
function declarations(body) {
  const out = new Map();
  splitTop(body, ';').forEach((d) => {
    const i = d.indexOf(':');
    if (i < 0) return;
    const raw = d.slice(i + 1).trim();
    const important = /!important$/.test(raw);
    const value = raw.replace(/\s*!important$/, '');
    const name = d.slice(0, i).trim();
    out.set(name, { value, important });
  });
  return out;
}

module.exports = { Page, Text };
