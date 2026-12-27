'use strict';
// node run.js <folder with Instagram's scripts> <cases file>: runs every case and prints one JSON line,
// {name: null or what went wrong}. Each case gets a fresh page.
const fs = require('fs');
const path = require('path');
const { Phone } = require('./phone.js');
const client = require('./client.js');

const [folder, file] = process.argv.slice(2);
const script = (name) => fs.readFileSync(path.join(folder, `${name}.js`), 'utf8');
/** A page with the scripts named in `on`, as Kotlin wrote them. */
const open = (on, html, options = {}) => new Phone({ html, scripts: [].concat(on).map(script), ...options });

const results = {};
const check = (ok, what) => { if (!ok) throw new Error(what); };
check.is = (want, got, what) => { const a = JSON.stringify(want), b = JSON.stringify(got); if (a !== b) throw new Error(`${what}: wanted ${a}, got ${b}`); };
const test = (name, body) => {
  try { body(); results[name] = null; } catch (e) { results[name] = `${e.message}\n${String(e.stack).split('\n').slice(1, 6).join('\n')}`; }
};
/** The engine's last totals: ads and other things hidden, posts seen, swipes stopped, caught up. */
const totals = (page) => { const all = page.sent.filter((m) => m.level === 'debug' && /:\d+,\d+,\d+,\d+,\d+$/.test(m.text)); return all.length ? all[all.length - 1].text.split(':').pop().split(',').map(Number) : [0, 0, 0, 0, 0]; };

require(path.resolve(file))({ test, check, open, script, totals, ...client });
console.log(JSON.stringify(results));
