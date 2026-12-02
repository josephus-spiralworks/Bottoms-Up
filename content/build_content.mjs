#!/usr/bin/env node
// Merges content/parts/<mode>_NN.json into the app's bundled content and Remote Config files.
//
//   node content/build_content.mjs [--version N]
//
// Outputs:
//   app/src/main/assets/content/<mode>.json      bundled in the APK (offline default)
//   remote-config/<mode>.json                    paste into Remote Config parameter content_<mode>
//   remote-config/remoteconfig.template.json     whole template, for "Publish from a file"
//
// The app only takes remote content whose version is HIGHER than what it already has, so bump
// --version every time you publish changes (the bundled copy should keep the version it shipped with).

import { createHash } from 'node:crypto';
import { readFileSync, writeFileSync, readdirSync, mkdirSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const here = dirname(fileURLToPath(import.meta.url));
const root = join(here, '..');
const partsDir = join(here, 'parts');
const assetsDir = join(root, 'app', 'src', 'main', 'assets', 'content');
const remoteDir = join(root, 'remote-config');

const args = process.argv.slice(2);
const vIdx = args.indexOf('--version');
const version = vIdx >= 0 ? parseInt(args[vIdx + 1], 10) : 1;
if (!Number.isInteger(version) || version < 1) throw new Error('--version must be a positive integer');

const MODES = {
  truth_or_dare: 'tod',
  never_have_i_ever: 'nhie',
  most_likely: 'mlt',
  trivia: 'triv',
  spin_the_bottle: 'spin',
  forbidden_words: 'fw',
};
const CATS = new Set(['friends', 'couples', 'coworkers', 'strangers', 'nsfw']);

const norm = (s) => s.toLowerCase().replace(/[^a-z0-9]+/g, ' ').trim();
const problems = [];

function validate(mode, c, where) {
  const bad = (msg) => { problems.push(`${where}: ${msg} -> ${JSON.stringify(c).slice(0, 120)}`); return false; };
  if (typeof c.text !== 'string' || !c.text.trim()) return bad('missing text');
  if (!Array.isArray(c.cat) || !c.cat.length || c.cat.some((x) => !CATS.has(x))) return bad('bad cat');
  if (![1, 2, 3].includes(c.lvl)) return bad('bad lvl');
  if (c.sips != null && !(Number.isInteger(c.sips) && c.sips >= 1 && c.sips <= 10)) return bad('bad sips');
  switch (mode) {
    case 'truth_or_dare':
      if (!['truth', 'dare'].includes(c.type)) return bad('type must be truth/dare');
      break;
    case 'trivia':
      if (!Array.isArray(c.options) || c.options.length !== 4) return bad('needs 4 options');
      if (new Set(c.options.map((o) => String(o).trim().toLowerCase())).size !== 4) return bad('duplicate options');
      if (!Number.isInteger(c.answer) || c.answer < 0 || c.answer > 3) return bad('bad answer');
      break;
    case 'spin_the_bottle':
      if (!c.text.includes('{target}')) return bad('missing {target}');
      break;
    case 'forbidden_words':
      if (!Array.isArray(c.forbidden) || c.forbidden.length < 3) return bad('needs forbidden words');
      break;
  }
  const placeholders = c.text.match(/\{[^}]*\}/g) || [];
  if (placeholders.some((p) => !['{player}', '{random}', '{target}'].includes(p))) return bad('unknown placeholder');
  return true;
}

function clean(mode, c) {
  const out = { id: c.id };
  if (mode === 'truth_or_dare') out.type = c.type;
  out.text = c.text.trim();
  out.cat = [...new Set(c.cat)];
  out.lvl = c.lvl;
  if (c.sips != null) out.sips = c.sips;
  if (mode === 'trivia') { out.options = c.options; out.answer = c.answer; if (c.topic) out.topic = c.topic; }
  if (mode === 'forbidden_words') out.forbidden = c.forbidden;
  return out;
}

mkdirSync(assetsDir, { recursive: true });
mkdirSync(remoteDir, { recursive: true });
const files = readdirSync(partsDir).filter((f) => f.endsWith('.json')).sort();
const template = { parameters: {} };
const summary = [];

for (const [mode, prefix] of Object.entries(MODES)) {
  const cards = [];
  const seenText = new Set();
  const seenId = new Set();
  for (const f of files.filter((f) => f.startsWith(mode + '_'))) {
    const raw = readFileSync(join(partsDir, f), 'utf8').replace(/^﻿/, '');
    let arr;
    try { arr = JSON.parse(raw); } catch (e) { problems.push(`${f}: invalid JSON (${e.message})`); continue; }
    if (!Array.isArray(arr)) arr = arr.cards || [];
    arr.forEach((c, i) => {
      if (!validate(mode, c, `${f}#${i}`)) return;
      const key = (c.type || '') + '|' + norm(c.text);
      if (seenText.has(key)) return; // silently drop exact duplicates
      seenText.add(key);
      if (!c.id) c.id = `${prefix}_` + createHash('sha1').update(mode + key).digest('hex').slice(0, 10);
      if (seenId.has(c.id)) { problems.push(`${f}#${i}: duplicate id ${c.id}`); return; }
      seenId.add(c.id);
      cards.push(clean(mode, c));
    });
  }
  const payload = JSON.stringify({ mode, version, cards });
  writeFileSync(join(assetsDir, `${mode}.json`), payload);
  writeFileSync(join(remoteDir, `${mode}.json`), payload);
  template.parameters[`content_${mode}`] = {
    defaultValue: { value: payload },
    description: `Bottoms Up ${mode} cards (v${version}, ${cards.length} cards)`,
    valueType: 'JSON',
  };

  const grid = {};
  for (const c of cards) for (const cat of c.cat) {
    if (cat !== 'nsfw' && c.cat.includes('nsfw')) continue; // nsfw cards only count under nsfw
    grid[cat] ??= [0, 0, 0];
    grid[cat][c.lvl - 1]++;
  }
  summary.push({ mode, cards: cards.length, kb: (Buffer.byteLength(payload) / 1024).toFixed(0), grid });
}

writeFileSync(join(remoteDir, 'remoteconfig.template.json'), JSON.stringify(template, null, 2));

for (const s of summary) {
  console.log(`\n${s.mode}: ${s.cards} cards, ${s.kb} KB`);
  for (const [cat, [a, b, c]] of Object.entries(s.grid)) console.log(`  ${cat.padEnd(10)} mild ${String(a).padStart(4)}  spicy ${String(b).padStart(4)}  chaotic ${String(c).padStart(4)}`);
}
const totalKb = summary.reduce((n, s) => n + Number(s.kb), 0);
console.log(`\nTotal: ${summary.reduce((n, s) => n + s.cards, 0)} cards, ${totalKb} KB, version ${version}`);
if (problems.length) {
  console.log(`\n${problems.length} card(s) skipped:`);
  problems.forEach((p) => console.log('  ' + p));
}
