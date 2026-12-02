#!/usr/bin/env node
// Merges the generated content_* parameters into the project's CURRENT Remote Config template,
// so publishing never wipes parameters, conditions or groups that were set up elsewhere.
//
//   firebase remoteconfig:get -o remote-config/current.json
//   node content/merge_remote_config.mjs
//   firebase deploy --only remoteconfig
//
// Reads  remote-config/current.json (live template) + remote-config/remoteconfig.template.json (ours)
// Writes remote-config/deploy.template.json (what firebase.json deploys)

import { readFileSync, writeFileSync, existsSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const dir = join(dirname(fileURLToPath(import.meta.url)), '..', 'remote-config');
const read = (f) => JSON.parse(readFileSync(join(dir, f), 'utf8').replace(/^﻿/, ''));

const current = existsSync(join(dir, 'current.json')) ? read('current.json') : { parameters: {} };
const ours = read('remoteconfig.template.json');

const merged = {};
if (current.conditions) merged.conditions = current.conditions;
merged.parameters = { ...(current.parameters || {}) };

// A content_* key living inside a parameter group would end up duplicated; move it to top level.
if (current.parameterGroups) {
  merged.parameterGroups = {};
  for (const [name, group] of Object.entries(current.parameterGroups)) {
    const params = Object.fromEntries(Object.entries(group.parameters || {}).filter(([k]) => !(k in ours.parameters)));
    merged.parameterGroups[name] = { ...group, parameters: params };
  }
}

const added = [], replaced = [];
for (const [key, value] of Object.entries(ours.parameters)) {
  (key in merged.parameters ? replaced : added).push(key);
  const existing = merged.parameters[key] || {};
  // Keep any conditional values the parameter already had.
  merged.parameters[key] = existing.conditionalValues ? { ...value, conditionalValues: existing.conditionalValues } : value;
}

writeFileSync(join(dir, 'deploy.template.json'), JSON.stringify(merged, null, 2));
const kept = Object.keys(current.parameters || {}).filter((k) => !(k in ours.parameters));
console.log(`Kept ${kept.length} existing parameter(s)${kept.length ? ': ' + kept.join(', ') : ''}`);
console.log(`Added: ${added.join(', ') || 'none'}`);
console.log(`Replaced: ${replaced.join(', ') || 'none'}`);
console.log(`Size: ${(Buffer.byteLength(JSON.stringify(merged)) / 1024).toFixed(0)} KB -> remote-config/deploy.template.json`);
