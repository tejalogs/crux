'use strict';
// node run.js <folder with X's scripts> <cases file>: runs every case and prints one JSON line,
// {name: null or what went wrong}. Each case gets a fresh page.
const fs = require('fs');
const path = require('path');
const { Page } = require('./page.js');
const x = require('./x-client.js');

const [folder, file] = process.argv.slice(2);
const script = (name) => fs.readFileSync(path.join(folder, `${name}.js`), 'utf8');
/** A page with the switches named in `on` (or 'all', or 'defaults'), as Kotlin wrote them. */
const open = (on, html, options = {}) => new Page({ html, scripts: [].concat(on).map(script), ...options });

const results = {};
const check = (ok, what) => { if (!ok) throw new Error(what); };
check.is = (want, got, what) => { const a = JSON.stringify(want), b = JSON.stringify(got); if (a !== b) throw new Error(`${what}: wanted ${a}, got ${b}`); };
const test = (name, body) => {
  try { body(); results[name] = null; } catch (e) { results[name] = `${e.message}\n${String(e.stack).split('\n').slice(1, 6).join('\n')}`; }
};
/** The engine's last totals: ads and other things hidden, posts seen, swipes stopped, caught up. */
const totals = (page) => { const all = page.sent.filter((m) => m.level === 'debug' && /:\d+,\d+,\d+,\d+,\d+$/.test(m.text)); return all.length ? all[all.length - 1].text.split(':').pop().split(',').map(Number) : [0, 0, 0, 0, 0]; };

require(path.resolve(file))({ test, check, open, script, totals, Page, ...x });
console.log(JSON.stringify(results));
