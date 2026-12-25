'use strict';
// A small page to run X's page script in under plain node: a tree, a selector engine that knows
// :has, :not and :is, a stylesheet that really decides what shows, observers, and a clock the test
// moves by hand. Only what the script uses.

const VOID = new Set(['img', 'input', 'br', 'use', 'path']);
const BLOCK = new Set(['div', 'p', 'ul', 'li', 'article', 'section', 'main', 'header', 'h1', 'h2', 'h3']);

class Style {
  constructor(page) { this.map = new Map(); this.page = page; }
  setProperty(name, value, priority) { this.map.set(name, { value: String(value), important: priority === 'important' }); this.page.touched(); }
  removeProperty(name) { this.map.delete(name); this.page.touched(); }
  getPropertyValue(name) { return this.map.has(name) ? this.map.get(name).value : ''; }
  get display() { return this.getPropertyValue('display'); }
  get visibility() { return this.getPropertyValue('visibility'); }
  get transform() { return this.getPropertyValue('transform'); }
  get position() { return this.getPropertyValue('position'); }
  get top() { return this.getPropertyValue('top'); }
  get overflow() { return this.getPropertyValue('overflow'); }
  set overflow(v) { this.setProperty('overflow', v); }
}

class Node {
  constructor(page) { this.page = page; this.parentNode = null; }
  get parentElement() { return this.parentNode && this.parentNode.nodeType === 1 ? this.parentNode : null; }
  get isConnected() { let n = this; while (n.parentNode) n = n.parentNode; return n === this.page.document; }
  getRootNode() { let n = this; while (n.parentNode) n = n.parentNode; return n; }
  remove() { if (this.parentNode) this.parentNode.removeChild(this); }
}

class Text extends Node {
  constructor(page, data) { super(page); this.data = data; }
  get nodeType() { return 3; }
  get textContent() { return this.data; }
}

class Element extends Node {
  constructor(page, tag) {
    super(page);
    this.localName = tag.toLowerCase();
    this.attrs = new Map();
    this.childNodes = [];
    this.style = new Style(page);
    this.listeners = [];
    this.shadowRoot = null;
  }
  get nodeType() { return this.localName === '#document' ? 9 : 1; }
  get tagName() { return this.localName.toUpperCase(); }
  get children() { return this.childNodes.filter((n) => n.nodeType === 1); }
  get firstElementChild() { return this.children[0] || null; }
  get childElementCount() { return this.children.length; }
  sibling(step) { const all = this.parentNode ? this.parentNode.children : []; return all[all.indexOf(this) + step] || null; }
  get nextElementSibling() { return this.sibling(1); }
  get previousElementSibling() { return this.sibling(-1); }
  get textContent() { return this.childNodes.map((n) => n.textContent).join(''); }
  set textContent(v) { this.replaceChildren(...(v === '' ? [] : [new Text(this.page, String(v))])); }
  get id() { return this.getAttribute('id') || ''; }
  get src() { return this.getAttribute('src') || ''; }
  get poster() { return this.getAttribute('poster') || ''; }
  get href() { return this.hasAttribute('href') ? new URL(this.getAttribute('href'), this.page.window.location.href).href : ''; }
  get naturalWidth() { return Number(this.getAttribute('w') || 0); }
  /** As a browser gives it: nothing that is not shown, and a new line for each block. */
  get innerText() {
    const say = (n, shown) => {
      if (n.nodeType === 3) return shown ? n.data : '';
      if (this.page.own(n, 'display') === 'none' || /^(STYLE|SCRIPT|SVG)$/.test(n.tagName)) return '';
      const v = this.page.own(n, 'visibility');
      const inner = n.childNodes.map((c) => say(c, v ? v !== 'hidden' : shown)).join('');
      return BLOCK.has(n.localName) ? `\n${inner}\n` : inner;
    };
    return say(this, this.page.computed(this, 'visibility') !== 'hidden').replace(/\n{2,}/g, '\n').trim();
  }
  cloneNode() {
    const copy = new Element(this.page, this.localName);
    this.attrs.forEach((v, k) => copy.attrs.set(k, v));
    copy.childNodes = this.childNodes.map((n) => { const c = n.nodeType === 3 ? new Text(this.page, n.data) : n.cloneNode(true); c.parentNode = copy; return c; });
    return copy;
  }
  replaceChild(node, old) { this.insertBefore(node, old); return this.removeChild(old); }
  getAttribute(name) { return this.attrs.has(name) ? this.attrs.get(name) : null; }
  hasAttribute(name) { return this.attrs.has(name); }
  setAttribute(name, value) { this.attrs.set(name, String(value)); this.page.changed({ type: 'attributes', target: this, attributeName: name, addedNodes: [], removedNodes: [] }); }
  removeAttribute(name) { if (this.attrs.delete(name)) this.page.changed({ type: 'attributes', target: this, attributeName: name, addedNodes: [], removedNodes: [] }); }
  appendChild(node) { return this.insertBefore(node, null); }
  insertBefore(node, before) {
    node.remove();
    const at = before ? this.childNodes.indexOf(before) : this.childNodes.length;
    this.childNodes.splice(at, 0, node);
    node.parentNode = this;
    this.page.changed({ type: 'childList', target: this, addedNodes: [node], removedNodes: [] });
    return node;
  }
  removeChild(node) {
    this.childNodes = this.childNodes.filter((n) => n !== node);
    node.parentNode = null;
    this.page.changed({ type: 'childList', target: this, addedNodes: [], removedNodes: [node] });
    return node;
  }
  replaceChildren(...nodes) {
    this.childNodes.slice().forEach((n) => this.removeChild(n));
    nodes.forEach((n) => this.appendChild(n));
  }
  set innerHTML(html) { this.replaceChildren(...parse(this.page, html)); }
  contains(other) { for (let n = other; n; n = n.parentNode) if (n === this) return true; return false; }
  descendants() { return this.children.flatMap((c) => [c, ...c.descendants()]); }
  querySelectorAll(selector) { const list = parseList(selector); return this.descendants().filter((e) => matchesAny(e, list, this)); }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
  matches(selector) { return matchesAny(this, parseList(selector), null); }
  closest(selector) { const list = parseList(selector); for (let e = this; e && e.nodeType === 1; e = e.parentElement) if (matchesAny(e, list, null)) return e; return null; }
  addEventListener(type, fn, options) { this.listeners.push({ type, fn, capture: options === true || !!(options && options.capture) }); }
  removeEventListener() {}
  getBoundingClientRect() { return this.page.boxOf(this); }
  get clientHeight() { return this.getBoundingClientRect().height; }
  get clientWidth() { return this.getBoundingClientRect().width; }
  get scrollHeight() { return this.clientHeight; }
  get isContentEditable() { return this.hasAttribute('contenteditable'); }
}

// ---- HTML ----
function parse(page, html) {
  const root = { childNodes: [] };
  const stack = [root];
  const token = /<!--[\s\S]*?-->|<(\/?)([a-zA-Z][\w-]*)((?:\s+[\w:@/.-]+(?:=(?:"[^"]*"|'[^']*'|[^\s>]+))?)*)\s*(\/?)>|([^<]+)/g;
  let m;
  while ((m = token.exec(html))) {
    const top = stack[stack.length - 1];
    if (m[5] !== undefined) {
      if (m[5].trim() || (top !== root && m[5].includes(' '))) add(top, new Text(page, unescapeHtml(m[5])));
    } else if (m[1]) {
      const at = stack.map((e) => e.localName).lastIndexOf(m[2].toLowerCase());
      if (at > 0) stack.length = at;
    } else if (m[2]) {
      const e = new Element(page, m[2]);
      const attr = /([\w:@/.-]+)(?:=(?:"([^"]*)"|'([^']*)'|([^\s>]+)))?/g;
      let a;
      while ((a = attr.exec(m[3]))) e.attrs.set(a[1], unescapeHtml(a[2] ?? a[3] ?? a[4] ?? ''));
      (e.getAttribute('style') || '').split(';').forEach((d) => { const i = d.indexOf(':'); if (i > 0) e.style.setProperty(d.slice(0, i).trim(), d.slice(i + 1).trim()); });
      add(top, e);
      if (!m[4] && !VOID.has(e.localName)) stack.push(e);
    }
  }
  return root.childNodes;
  function add(parent, node) { parent.childNodes.push(node); if (parent !== root) node.parentNode = parent; }
}
const unescapeHtml = (s) => s.replace(/&lt;/g, '<').replace(/&gt;/g, '>').replace(/&quot;/g, '"').replace(/&nbsp;/g, '\u00a0').replace(/&amp;/g, '&');

// ---- selectors ----
const cache = new Map();
function parseList(text) {
  if (!cache.has(text)) cache.set(text, splitTop(text, ',').map((s) => parseComplex(s.trim())));
  return cache.get(text);
}
function splitTop(text, by) {
  const out = [];
  let depth = 0, quote = '', from = 0;
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quote) { if (c === quote) quote = ''; continue; }
    if (c === '"' || c === "'") quote = c;
    else if (c === '(' || c === '[') depth++;
    else if (c === ')' || c === ']') depth--;
    else if (c === by && depth === 0) { out.push(text.slice(from, i)); from = i + 1; }
  }
  out.push(text.slice(from));
  return out;
}
function parseComplex(text) {
  const parts = [];
  let i = 0, joint = ' ';
  if (!text) throw new SyntaxError('empty selector');
  while (i < text.length) {
    const gap = /^\s*([>+~])?\s*/.exec(text.slice(i));
    if (gap[0]) { if (parts.length || gap[1]) joint = gap[1] || ' '; i += gap[0].length; }
    const start = i;
    let depth = 0, quote = '';
    for (; i < text.length; i++) {
      const c = text[i];
      if (quote) { if (c === quote) quote = ''; continue; }
      if (c === '"' || c === "'") quote = c;
      else if (c === '(' || c === '[') depth++;
      else if (c === ')' || c === ']') depth--;
      else if (depth === 0 && /[\s>+~]/.test(c)) break;
    }
    if (i === start) throw new SyntaxError('bad selector ' + text);
    parts.push({ joint, tests: parseCompound(text.slice(start, i)) });
    joint = ' ';
  }
  return parts;
}
function parseCompound(text) {
  const tests = [];
  const rx = /^(?:([*]|[a-zA-Z][\w-]*)|#((?:[\w-]|\\.)+)|\.((?:[\w-]|\\.)+)|\[\s*([\w:-]+)\s*(?:([~^$*|]?=)\s*(?:"([^"]*)"|'([^']*)'|([^\]\s]+))\s*(i)?\s*)?\]|:([\w-]+))/;
  let rest = text;
  while (rest) {
    const m = rx.exec(rest);
    if (!m) throw new SyntaxError('bad selector ' + text);
    rest = rest.slice(m[0].length);
    if (m[1]) { const t = m[1].toLowerCase(); if (t !== '*') tests.push((e) => e.localName === t); }
    else if (m[2]) tests.push((e) => e.id === m[2]);
    else if (m[3]) tests.push((e) => (e.getAttribute('class') || '').split(/\s+/).includes(m[3]));
    else if (m[4]) tests.push(attributeTest(m[4], m[5], m[6] ?? m[7] ?? m[8] ?? '', !!m[9]));
    else {
      let inner = null;
      if (rest[0] === '(') { const end = closing(rest); inner = rest.slice(1, end); rest = rest.slice(end + 1); }
      tests.push(pseudoTest(m[10], inner));
    }
  }
  return tests;
}
function closing(text) {
  let depth = 0, quote = '';
  for (let i = 0; i < text.length; i++) {
    const c = text[i];
    if (quote) { if (c === quote) quote = ''; continue; }
    if (c === '"' || c === "'") quote = c;
    else if (c === '(') depth++;
    else if (c === ')' && --depth === 0) return i;
  }
  throw new SyntaxError('unclosed ' + text);
}
function attributeTest(name, op, value, loose) {
  const low = (s) => (loose ? s.toLowerCase() : s);
  const v = low(value);
  return (e) => {
    if (!e.hasAttribute(name)) return false;
    const a = low(e.getAttribute(name));
    if (!op) return true;
    if (op === '=') return a === v;
    if (!v) return false;
    if (op === '^=') return a.startsWith(v);
    if (op === '$=') return a.endsWith(v);
    if (op === '*=') return a.includes(v);
    if (op === '~=') return a.split(/\s+/).includes(v);
    return a === v || a.startsWith(v + '-');
  };
}
function pseudoTest(name, inner) {
  if (name === 'has') { const list = parseList(inner); return (e) => scopeOf(e, list).some((d) => list.some((s) => matchComplex(d, s, s.length - 1, e, true))); }
  if (name === 'not') { const list = parseList(inner); return (e) => !matchesAny(e, list, null); }
  if (name === 'is' || name === 'where') { const list = parseList(inner); return (e) => matchesAny(e, list, null); }
  if (name === 'root') return (e) => e.localName === 'html';
  if (name === 'active' || name === 'hover' || name === 'focus') return () => false;
  throw new SyntaxError('unknown pseudo-class ' + name);
}
const scopeOf = (e, list) => (list.some((s) => /[+~]/.test(s[0].joint)) && e.parentNode ? e.parentNode.descendants() : e.descendants());
const matchesAny = (e, list, scope) => list.some((s) => matchComplex(e, s, s.length - 1, scope, false));
function matchComplex(e, parts, i, scope, relative) {
  if (!parts[i].tests.every((t) => t(e))) return false;
  const joint = parts[i].joint;
  if (i === 0) {
    if (!relative) return true;
    if (joint === '>') return e.parentNode === scope;
    if (joint === '+') return e.previousElementSibling === scope;
    if (joint === '~') { for (let p = e.previousElementSibling; p; p = p.previousElementSibling) if (p === scope) return true; return false; }
    return e !== scope && scope.contains(e);
  }
  const inScope = (n) => n && n.nodeType === 1 && (!relative || (scope.contains(n) && n !== scope));
  if (joint === '>') return inScope(e.parentElement) && matchComplex(e.parentElement, parts, i - 1, scope, relative);
  if (joint === '+') return !!e.previousElementSibling && matchComplex(e.previousElementSibling, parts, i - 1, scope, relative);
  if (joint === '~') { for (let p = e.previousElementSibling; p; p = p.previousElementSibling) if (matchComplex(p, parts, i - 1, scope, relative)) return true; return false; }
  for (let p = e.parentElement; inScope(p); p = p.parentElement) if (matchComplex(p, parts, i - 1, scope, relative)) return true;
  return false;
}

module.exports = { Element, Text, parse, parseList, matchesAny, splitTop };
