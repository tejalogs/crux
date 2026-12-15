// Packages uBlock Origin's scriptlets (GPL-3.0) for Crux, the way Brave ships them.
//
// Filter lists only name a scriptlet and give it arguments; the code that runs is this file's output,
// which is reviewed and shipped inside the app. Run it from the repo root after setting UBO_TAG and
// UBO_COMMIT (see docs/SITE_RULES.md for the other places that name the version and hash):
//   node tools/ubo-scriptlets/build.mjs
import { execFileSync } from 'node:child_process';
import { mkdtempSync, rmSync, writeFileSync } from 'node:fs';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { pathToFileURL } from 'node:url';

const UBO_TAG = '1.77.4';
// The commit the tag named when this was reviewed; a moved tag stops the build.
const UBO_COMMIT = '107ff911f2c091fb38ef9b3d3c7e84e2d0eb18fa';
// Output: sha256 943ed02164f3e6072539501749a569b21e724cf7185b1622bfc90e20dce55cce (checked by ListScriptletsTest).
const OUT = 'app/src/main/assets/ubo-scriptlets.json';

const dir = mkdtempSync(join(tmpdir(), 'ubo-'));
try {
    const git = (...args) => execFileSync('git', args, { cwd: dir, stdio: 'ignore' });
    git('clone', '--quiet', '--depth', '1', '--branch', UBO_TAG, '--filter=blob:none', '--sparse',
        'https://github.com/gorhill/uBlock.git', '.');
    git('sparse-checkout', 'set', 'src/js/resources');
    const head = execFileSync('git', ['rev-parse', 'HEAD'], { cwd: dir, encoding: 'utf8' }).trim();
    if (head !== UBO_COMMIT) throw new Error(`${UBO_TAG} is ${head}, expected ${UBO_COMMIT}`);
    const entry = pathToFileURL(join(dir, 'src/js/resources/scriptlets.js')).href;
    const { builtinScriptlets } = await import(entry);

    const functions = {};
    const scriptlets = [];
    for (const s of builtinScriptlets) {
        const source = s.fn.toString();
        // Each must be a declaration that names itself, so it can be pasted into one scope.
        const declared = new RegExp(`^(?:async\\s+)?(?:function\\s*\\*?|class)\\s+${s.fn.name}\\b`);
        if (!s.fn.name || !declared.test(source)) throw new Error(`${s.name}: not a named declaration`);
        functions[s.name] = { fn: s.fn.name, source };
        if (s.name.endsWith('.fn')) continue;
        scriptlets.push({
            name: s.name.replace(/\.js$/, ''),
            aliases: (s.aliases ?? []).map(a => a.replace(/\.js$/, '')),
            // uBlock Origin 1.77.4 leaves trusted-prevent-xhr unflagged; a trusted- name is trusted here.
            trusted: s.requiresTrust === true || s.name.startsWith('trusted-'),
        });
    }
    // Every dependency, its dependencies first, so a scriptlet's code is complete on its own.
    const order = name => {
        const out = [];
        const visit = n => {
            if (out.includes(n)) return;
            const s = builtinScriptlets.find(x => x.name === n);
            if (!s) throw new Error(`missing dependency ${n}`);
            for (const d of s.dependencies ?? []) visit(d);
            out.push(n);
        };
        visit(name);
        return out;
    };
    for (const s of scriptlets) s.needs = order(`${s.name}.js`);

    const out = {
        source: `uBlock Origin ${UBO_TAG}, src/js/resources (https://github.com/gorhill/uBlock)`,
        license: 'GPL-3.0-or-later. Copyright (C) Raymond Hill and contributors.',
        functions,
        scriptlets,
    };
    writeFileSync(OUT, JSON.stringify(out, null, 0) + '\n');
    console.log(`${scriptlets.length} scriptlets, ${Object.keys(functions).length} functions -> ${OUT}`);
} finally {
    rmSync(dir, { recursive: true, force: true });
}
