#!/usr/bin/env node
// Baut aus docs/wiki/ eine einzelne HTML-Seite zum Ansehen und Herzeigen (Graph, Suche, alle Seiten).
// Aufruf: node scripts/wiki-ansicht.mjs <ziel.html>   – Vorlage: scripts/wiki-ansicht.html
import { readFileSync, writeFileSync, readdirSync, statSync } from 'node:fs';
import { join, relative, dirname } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = join(dirname(fileURLToPath(import.meta.url)), '..');
const wiki = join(root, 'docs/wiki');
const ziel = process.argv[2];
if (!ziel) { console.error('Aufruf: node scripts/wiki-ansicht.mjs <ziel.html>'); process.exit(1); }

const dateien = [];
(function walk(d) {
  for (const f of readdirSync(d).sort()) {
    const p = join(d, f);
    if (statSync(p).isDirectory()) walk(p); else if (f.endsWith('.md')) dateien.push(p);
  }
})(wiki);

const pages = dateien.map(p => {
  const src = readFileSync(p, 'utf8');
  const m = src.match(/^---\n([\s\S]*?)\n---\n/);
  const fm = m ? m[1] : '';
  const get = k => (fm.match(new RegExp('^' + k + ':[ \\t]*(.*)$', 'm')) || [])[1]?.trim() ?? '';
  const codeBlock = fm.match(/^code:[ \t]*\n((?:[ \t]+-[ \t].*\n?)*)/m)?.[1] ?? '';
  return {
    path: relative(wiki, p),
    titel: get('titel'),
    stand: get('stand'),
    quellen: get('quellen').replace(/^\[|\]$/g, ''),
    code: [...codeBlock.matchAll(/-[ \t]+(.*)/g)].map(x => x[1].trim()),
    body: m ? src.slice(m[0].length) : src,
  };
});

const heute = new Date().toLocaleDateString('de-AT', { day: '2-digit', month: '2-digit', year: 'numeric' });
const daten = JSON.stringify({ pages, erzeugt: heute }).replace(/</g, '\\u003c');
const html = readFileSync(join(root, 'scripts/wiki-ansicht.html'), 'utf8').split('__DATEN__').join(daten);
writeFileSync(ziel, html);
console.log(`${pages.length} Seiten → ${ziel} (${Math.round(html.length / 1024)} KB)`);
