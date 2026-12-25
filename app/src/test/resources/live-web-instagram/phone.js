'use strict';
// The small page of ../live-web-x with the few more things Instagram's scripts ask a browser for: where
// something lies on the screen (its `at` attribute: left,top,width,height; what is in it fills it), how
// long a list is (`long`), promises, videos that can be started, and a finger that swipes and taps.
const { Page } = require('../live-web-x/page.js');
const { Element, parse } = require('../live-web-x/dom.js');

const define = (name, get) => Object.defineProperty(Element.prototype, name, { get, configurable: true });
define('offsetHeight', function () { return this.getBoundingClientRect().height; });
define('offsetWidth', function () { return this.getBoundingClientRect().width; });
define('scrollHeight', function () { return Number(this.getAttribute('long')) || this.clientHeight; });
Element.prototype.getElementsByTagName = function (tag) { return this.querySelectorAll(tag); };
Element.prototype.compareDocumentPosition = function (other) {
  if (this === other) return 0;
  if (this.contains(other)) return 20;
  if (other.contains(this)) return 10;
  const all = this.getRootNode().descendants();
  return all.indexOf(this) < all.indexOf(other) ? 4 : 2;
};
const placed = (e) => { const [left, top, width, height] = e.getAttribute('at').split(',').map(Number); return { left, top, width, height, right: left + width, bottom: top + height, x: left, y: top }; };

class Phone extends Page {
  constructor(options) { super({ url: 'https://www.instagram.com/', ...options }); }

  makeDocument(cookie) {
    const doc = super.makeDocument(cookie);
    doc.dispatchEvent = (ev) => !this.fire(ev.type, doc, ev).defaultPrevented;
    doc.elementFromPoint = (x, y) => {
      const hit = doc.body.descendants().filter((e) => e.hasAttribute('at') && this.isShown(e)).filter((e) => { const b = placed(e); return x >= b.left && x < b.right && y >= b.top && y < b.bottom; });
      return hit[hit.length - 1] || doc.body;
    };
    return doc;
  }

  makeWindow(width, height) {
    const win = super.makeWindow(width, height);
    const page = this;
    this.soon = [];
    this.played = [];
    win.Promise = { resolve: () => ({ then: (f) => { page.soon.push(f); } }), reject: (error) => ({ error, catch() {} }) };
    win.DOMException = class { constructor(message, name) { this.message = message; this.name = name; } };
    win.HTMLMediaElement = class { play() { page.played.push(this); this.paused = false; return 'plays'; } };
    return win;
  }

  /** What observers and promises wait for, as the browser does before it draws. */
  settle() {
    for (let i = 0; i < 50; i++) {
      super.settle();
      if (!this.soon.length) return;
      this.soon.splice(0).forEach((f) => f());
    }
    throw new Error('the page never settles');
  }

  isShown(e) { for (let p = e; p && p.nodeType === 1; p = p.parentElement) if (this.own(p, 'display') === 'none') return false; return true; }
  boxOf(e) {
    for (let p = e; p && p.nodeType === 1; p = p.parentElement) if (p.hasAttribute('at') && this.isShown(e)) return placed(p);
    return super.boxOf(e);
  }
  add(parent, html) { this.change(() => parse(this, html).forEach((n) => parent.appendChild(n))); }

  /** One step of a finger. Says what the site got to see of it and whether the browser may scroll. */
  step(kind, target, x, y) {
    const seen = [];
    const listen = (type) => { const l = { type, capture: true, fn: () => seen.push(type) }; this.document.listeners.push(l); return l; };
    const touch = { start: 'touchstart', move: 'touchmove', end: 'touchend' }[kind], pointer = { start: 'pointerdown', move: 'pointermove', end: 'pointerup' }[kind];
    const own = [listen(pointer), listen(touch)];
    this.fire(pointer, target, { pointerType: 'touch', isPrimary: true, clientX: x, clientY: y });
    const ev = this.fire(touch, target, { touches: kind === 'end' ? [] : [{ clientX: x, clientY: y }] });
    this.document.listeners = this.document.listeners.filter((l) => !own.includes(l));
    return { seen, scrolls: !ev.defaultPrevented };
  }
  swipe(target, dx, dy, x = 200, y = 500) {
    const steps = [this.step('start', target, x, y)];
    for (let i = 1; i <= 5; i++) steps.push(this.step('move', target, x + (dx * i) / 5, y + (dy * i) / 5));
    steps.push(this.step('end', target, x + dx, y + dy));
    this.wait(200);
    return { seen: [...new Set(steps.flatMap((s) => s.seen))], scrolls: steps.every((s) => s.scrolls) };
  }
  /** A tap ends in the browser's own click, whatever became of the touches. */
  tap(target, x = 200, y = 400) {
    const seen = [...this.step('start', target, x, y).seen, ...this.step('end', target, x, y).seen];
    const clicks = [];
    const l = { type: 'click', capture: false, fn: () => clicks.push('click') };
    this.document.listeners.push(l);
    this.fire('click', target);
    this.document.listeners = this.document.listeners.filter((o) => o !== l);
    return [...seen, ...clicks];
  }
  /** The site starts a video, as its player does. */
  play(video) { const out = this.window.HTMLMediaElement.prototype.play.call(video); this.settle(); return out === 'plays'; }
}

module.exports = { Phone };
