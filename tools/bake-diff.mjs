#!/usr/bin/env node
// Compare two bakes and say what a judge would see change: room heights, the table's scale, the tallest room, what
// each deck decision clears, the first stop of "next in trouble", Glim's and the tour's lines, feature stages and
// fixtures, and the history, night and ledger. It names a README demo beat the new bake breaks (beat 3: lenses change
// the tallest room; beat 5: approving the first decision lowers a room), which today only SiteTest.kt:25-41 gates, at
// Gradle, behind a JDK.
//
//   node tools/bake-diff.mjs                    HEAD's baked.json -> the working copy (run after node tools/bake.mjs)
//   node tools/bake-diff.mjs --against <rev>    <rev>'s baked.json -> the working copy
//   node tools/bake-diff.mjs <a> [<b>]          a -> b (default the working copy); each a file path or a git rev
//   --strict                                    exit 1 when a WARN line is printed
//   --all                                       print every line (a section shows its first 12 otherwise)
//
// It reads baked output only and evaluates no app rule: heights are the baked trouble lists' lengths, as the app counts
// them. The rev fingerprint hashes the sample sources only, so equal revs with different output mean a rule in
// tools/bake.mjs changed; the tool says so. Any top-level key it does not know falls back to a path count.
// Exit 0 (1 with --strict and a warning; 2 when a side cannot be read).
import { execFileSync } from 'node:child_process';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSET = 'app/src/main/assets/kettle/baked.json';
const LIMIT = 12;

/** Deep equality on parsed JSON; object key order does not matter. */
function same(a, b) {
  if (a === b) return true;
  if (typeof a !== 'object' || typeof b !== 'object' || a === null || b === null) return false;
  if (Array.isArray(a) !== Array.isArray(b)) return false;
  if (Array.isArray(a)) return a.length === b.length && a.every((x, i) => same(x, b[i]));
  const ka = Object.keys(a), kb = Object.keys(b);
  return ka.length === kb.length && ka.every((k) => Object.hasOwn(b, k) && same(a[k], b[k]));
}

/** Keys of several objects, first seen first. */
const keysOf = (...objs) => [...new Set(objs.flatMap((o) => (o && typeof o === 'object' ? Object.keys(o) : [])))];
const fmt = (v) => (v === undefined ? '(none)' : typeof v === 'string' ? v : JSON.stringify(v));
const quote = (v) => (v === undefined ? '(none)' : JSON.stringify(v));
/** "a, b and 3 more". */
const some = (xs, n = 4) => (xs.length <= n ? xs.join(', ') : `${xs.slice(0, n).join(', ')} and ${xs.length - n} more`);

/** Every leaf of a JSON value as path -> value, in document order. */
function leaves(v, at, out = new Map()) {
  if (Array.isArray(v)) {
    if (!v.length) out.set(at, v);
    v.forEach((x, i) => leaves(x, `${at}[${i}]`, out));
  } else if (v && typeof v === 'object') {
    const ks = Object.keys(v);
    if (!ks.length) out.set(at, v);
    for (const k of ks) leaves(v[k], `${at}.${k}`, out);
  } else out.set(at, v);
  return out;
}

/** "<what>: 1 changed, 2 added, 0 removed (first: <path>)" over the leaves of two values. */
function pathCount(what, a, b) {
  const la = leaves(a, what), lb = leaves(b, what);
  const changed = [...lb.keys()].filter((p) => la.has(p) && !same(la.get(p), lb.get(p)));
  const added = [...lb.keys()].filter((p) => !la.has(p));
  const removed = [...la.keys()].filter((p) => !lb.has(p));
  const first = changed[0] ?? added[0] ?? removed[0];
  return `${what}: ${changed.length} changed, ${added.length} added, ${removed.length} removed (first: ${first})`;
}

/** "<what>: 1 added, 0 removed, 2 changed (first changed: <key>)" over two lists matched by key. */
function keyedCount(what, a = [], b = [], key) {
  const keyed = (xs) => {
    const seen = new Map();
    return new Map(xs.map((x) => {
      const k = key(x), n = (seen.get(k) ?? 0) + 1;
      seen.set(k, n);
      return [n === 1 ? k : `${k} #${n}`, x];
    }));
  };
  const ma = keyed(a), mb = keyed(b);
  const added = [...mb.keys()].filter((k) => !ma.has(k));
  const removed = [...ma.keys()].filter((k) => !mb.has(k));
  const changed = [...mb.keys()].filter((k) => ma.has(k) && !same(ma.get(k), mb.get(k)));
  const reordered = !added.length && !removed.length && !changed.length && !same(a, b);
  if (reordered) return `${what}: same entries, new order`;
  const first = changed.length ? ` (first changed: ${changed[0]})` : added.length ? ` (first added: ${added[0]})` : ` (first removed: ${removed[0]})`;
  return `${what}: ${added.length} added, ${removed.length} removed, ${changed.length} changed${first}`;
}

/** Rooms in plan order: the trouble lists are keyed in plan order under every lens. */
const roomsOf = (baked) => keysOf(...Object.values(baked.trouble ?? {}));

/** The tallest rooms under a lens (every room at the top height) and that height; null when nothing is in trouble. */
function tallest(baked, lens) {
  const rooms = baked.trouble?.[lens] ?? {};
  const n = Math.max(0, ...Object.values(rooms).map((l) => l.length));
  if (!n) return null;
  return { rooms: roomsOf(baked).filter((r) => (rooms[r]?.length ?? 0) === n), n };
}
const showTallest = (t) => (t ? `${t.rooms.join(' / ')} (${t.n})` : 'none');

/** Beat 3 holds when at least two lenses have a different tallest room (the first in plan order, as the app picks). */
function beat3(baked) {
  const firsts = (baked.lenses ?? []).map((l) => tallest(baked, l.id)?.rooms[0]).filter(Boolean);
  return { ok: new Set(firsts).size > 1, room: firsts[0] };
}

/** Beat 5 holds when the first deck decision's feature is in some room's trouble list under a lens it clears. */
function beat5(baked) {
  const first = Object.keys(baked.glim?.decide ?? {})[0];
  if (!first) return { ok: true };
  const c = baked.clears?.[first];
  const ok = !!c && c.lenses.some((l) => Object.values(baked.trouble?.[l] ?? {}).some((list) => list.includes(c.feature)));
  return { ok, first };
}

const KNOWN = ['rev', 'lenses', 'features', 'trouble', 'maxTrouble', 'clears', 'readings', 'depends', 'walk', 'replay', 'glim', 'tour', 'history', 'night', 'ledger'];

/**
 * What changes on screen between two baked objects, in demo order: [{ section, level: 'info' | 'warn', text }].
 * Empty when they are equal. Sections: rev, lenses, heights, scale, tallest, decisions, next, scan, glim, tour,
 * features, readings, depends, history, night, ledger, then any unknown top-level key under its own name.
 */
export function diffBaked(before, after) {
  const out = [];
  const add = (section, text, level = 'info') => out.push({ section, level, text });
  const differs = keysOf(after, before).filter((k) => k !== 'rev' && !same(before[k], after[k]));
  if (!differs.length) {
    if (before.rev !== after.rev) add('rev', `sources changed (rev ${fmt(before.rev)} -> ${fmt(after.rev)}), the output did not`);
    return out;
  }
  const changed = new Set(differs);
  const lensName = (id) => (after.lenses ?? []).find((l) => l.id === id)?.name ?? (before.lenses ?? []).find((l) => l.id === id)?.name ?? id;
  const lensIds = (key) => keysOf(Object.fromEntries([...(after.lenses ?? []), ...(before.lenses ?? [])].map((l) => [l.id, 1])), after[key], before[key]);

  // rev: the fingerprint of the sample sources.
  if (before.rev === after.rev) add('rev', 'same sources, different output: a rule in tools/bake.mjs changed');
  else add('rev', `sources changed (rev ${fmt(before.rev)} -> ${fmt(after.rev)})`);

  // lenses: the lens bar.
  if (changed.has('lenses')) {
    const a = before.lenses ?? [], b = after.lenses ?? [];
    const ma = new Map(a.map((l) => [l.id, l])), mb = new Map(b.map((l) => [l.id, l]));
    for (const l of b) if (!ma.has(l.id)) add('lenses', `lens ${l.name} (${l.id}) joins the lens bar`);
    for (const l of a) if (!mb.has(l.id)) add('lenses', `lens ${l.name} (${l.id}) leaves the lens bar`);
    for (const l of b) {
      const o = ma.get(l.id);
      if (!o) continue;
      for (const k of keysOf(l, o)) if (!same(o[k], l[k])) add('lenses', `lens ${l.id}: ${k} ${fmt(o[k])} -> ${fmt(l[k])}`);
    }
    const order = (xs) => xs.map((l) => l.id).filter((id) => ma.has(id) && mb.has(id));
    if (!same(order(a), order(b))) add('lenses', `lens bar order: ${order(a).join(', ')} -> ${order(b).join(', ')}`);
  }

  // heights: one line per room whose trouble list changes, under each lens.
  if (changed.has('trouble')) {
    for (const lens of lensIds('trouble')) {
      const A = before.trouble?.[lens] ?? {}, B = after.trouble?.[lens] ?? {};
      for (const room of keysOf(B, A)) {
        const a = A[room] ?? [], b = B[room] ?? [];
        const plus = b.filter((f) => !a.includes(f)), minus = a.filter((f) => !b.includes(f));
        if (!plus.length && !minus.length && a.length === b.length) continue; // same features; order is the scan's
        const who = [...plus.map((f) => `+${f}`), ...minus.map((f) => `-${f}`)];
        const what = who.length ? ` (${some(who)})` : '';
        add('heights', a.length === b.length
          ? `${lensName(lens)}  ${room} ${a.length}, same height${what}`
          : `${lensName(lens)}  ${room} ${a.length} -> ${b.length}${what}`);
      }
    }
  }

  // scale: the table draws every room against the tallest room over every lens and snapshot.
  if (changed.has('maxTrouble')) add('scale', `the full height moves, so every room on the table rescales (${fmt(before.maxTrouble)} -> ${fmt(after.maxTrouble)})`);

  // tallest: per lens, and demo beat 3.
  if (changed.has('trouble') || changed.has('lenses')) {
    for (const lens of lensIds('trouble')) {
      const a = tallest(before, lens), b = tallest(after, lens);
      if (!same(a?.rooms, b?.rooms)) add('tallest', `${lensName(lens)}  tallest room ${showTallest(a)} -> ${showTallest(b)}`);
    }
    const b3 = beat3(after);
    if (!b3.ok && (after.lenses ?? []).length > 1) add('tallest', `demo beat 3: every lens has the same tallest room (${b3.room ?? 'none'})${beat3(before).ok ? '' : ' (as before)'}`, 'warn');
  }

  // decisions: what each deck decision clears, the deck's order, and demo beat 5.
  if (changed.has('clears') || changed.has('glim') || changed.has('trouble')) {
    const da = Object.keys(before.glim?.decide ?? {}), db = Object.keys(after.glim?.decide ?? {});
    const where = (c) => (c ? `${c.feature} under ${c.lenses.map(lensName).join(', ') || 'no lens'}` : 'nothing');
    for (const pid of keysOf(Object.fromEntries(db.map((p) => [p, 1])), Object.fromEntries(da.map((p) => [p, 1])))) {
      const ca = before.clears?.[pid], cb = after.clears?.[pid];
      if (!da.includes(pid)) { add('decisions', `${pid} joins the deck; approving it clears ${where(cb)}`); continue; }
      if (!db.includes(pid)) { add('decisions', `${pid} leaves the deck`); continue; }
      if (same(ca, cb)) continue;
      if (!ca || !cb || ca.feature !== cb.feature) { add('decisions', `${pid} now clears ${where(cb)} (was ${where(ca)})`); continue; }
      const lost = ca.lenses.filter((l) => !cb.lenses.includes(l)), won = cb.lenses.filter((l) => !ca.lenses.includes(l));
      const kept = cb.lenses.filter((l) => ca.lenses.includes(l));
      const parts = [];
      if (lost.length) parts.push(`no longer clears ${lost.map(lensName).join(', ')}`);
      if (won.length) parts.push(`now also clears ${won.map(lensName).join(', ')}`);
      if (kept.length) parts.push(`still clears ${kept.map(lensName).join(', ')}`);
      add('decisions', `${pid} (${cb.feature}) ${parts.join('; ') || 'clears in a new lens order'}`);
    }
    const common = (xs, ys) => xs.filter((p) => ys.includes(p));
    if (!same(common(da, db), common(db, da))) add('decisions', `deck order: ${da.join(', ')} -> ${db.join(', ')}`);
    const off = keysOf(after.clears, before.clears).filter((p) => !db.includes(p) && !da.includes(p) && !same(before.clears?.[p], after.clears?.[p]));
    if (off.length) add('decisions', `clears change for ${off.length} proposal${off.length === 1 ? '' : 's'} outside the deck (no card approves them): ${some(off)}`);
    const b5 = beat5(after);
    if (!b5.ok) add('decisions', `demo beat 5: approving ${b5.first} lowers no room${beat5(before).ok ? '' : ' (as before)'}`, 'warn');
  }

  // next: the first stop of "next in trouble" per lens.
  if (changed.has('walk')) {
    for (const lens of lensIds('walk')) {
      const a = before.walk?.[lens] ?? [], b = after.walk?.[lens] ?? [];
      if (same(a, b)) continue;
      const L = lensName(lens);
      if (a[0] !== b[0]) {
        add('next', b.length ? `next in trouble under ${L} now starts at ${b[0]} (was ${a[0] ?? 'nothing'})` : `next in trouble under ${L} now finds nothing (was ${a[0]})`);
      } else add('next', `next in trouble under ${L} keeps ${a[0]} first; ${a.length === b.length ? `the order of its ${b.length} stops changes` : `${a.length} -> ${b.length} stops`}`);
    }
  }

  // scan: which features the scan line pins, per lens, in the order it reaches them.
  if (changed.has('replay')) {
    for (const lens of lensIds('replay')) {
      const a = before.replay?.[lens] ?? [], b = after.replay?.[lens] ?? [];
      if (same(a, b)) continue;
      const setSame = a.length === b.length && a.every((f) => b.includes(f));
      add('scan', setSame ? `scan under ${lensName(lens)}: the same ${b.length} pins rise in a new order` : `scan under ${lensName(lens)}: pins rise on ${a.length} -> ${b.length} features`);
    }
  }

  // glim: every line Glim says, old and new.
  if (changed.has('glim')) {
    const ga = before.glim ?? {}, gb = after.glim ?? {};
    const line = (label, x, y) => { if (!same(x, y)) add('glim', `${label}: ${quote(x)} -> ${quote(y)}`); };
    for (const id of keysOf(gb.lens, ga.lens)) line(`${lensName(id)} lens line`, ga.lens?.[id], gb.lens?.[id]);
    for (const id of keysOf(gb.scan, ga.scan)) {
      for (const k of keysOf(gb.scan?.[id], ga.scan?.[id])) line(`${lensName(id)} scan ${k}`, ga.scan?.[id]?.[k], gb.scan?.[id]?.[k]);
    }
    for (const pid of keysOf(gb.decide, ga.decide)) {
      for (const v of keysOf(gb.decide?.[pid], ga.decide?.[pid])) line(`${pid} ${v}`, ga.decide?.[pid]?.[v], gb.decide?.[pid]?.[v]);
    }
    for (const k of keysOf(gb, ga).filter((k) => !['lens', 'scan', 'decide'].includes(k) && !same(ga[k], gb[k]))) {
      add('glim', pathCount(`glim.${k}`, ga[k], gb[k]));
    }
  }

  // tour: each step's lens, place and line.
  if (changed.has('tour')) {
    const a = before.tour ?? [], b = after.tour ?? [];
    const ma = new Map(a.map((s) => [s.id, s])), mb = new Map(b.map((s) => [s.id, s]));
    const place = (p) => (p ? [p.kind, p.id].filter(Boolean).join(' ') : '(none)');
    for (const s of b) {
      const o = ma.get(s.id);
      if (!o) { add('tour', `step ${s.id} added: ${quote(s.say)}`); continue; }
      if (o.lens !== s.lens) add('tour', `step ${s.id} lens ${lensName(o.lens)} -> ${lensName(s.lens)}`);
      if (!same(o.place, s.place)) add('tour', `step ${s.id} place ${place(o.place)} -> ${place(s.place)}`);
      if (o.say !== s.say) add('tour', `step ${s.id}: ${quote(o.say)} -> ${quote(s.say)}`);
      for (const k of keysOf(s, o).filter((k) => !['id', 'lens', 'place', 'say'].includes(k))) if (!same(o[k], s[k])) add('tour', `step ${s.id} ${k} ${fmt(o[k])} -> ${fmt(s[k])}`);
    }
    for (const s of a) if (!mb.has(s.id)) add('tour', `step ${s.id} removed`);
    const order = (xs, m) => xs.map((s) => s.id).filter((id) => m.has(id));
    if (!same(order(a, mb), order(b, ma))) add('tour', `step order: ${a.map((s) => s.id).join(', ')} -> ${b.map((s) => s.id).join(', ')}`);
  }

  // features: stage, scan position, fixture; a field that appears or goes on many features is one line.
  if (changed.has('features')) {
    const A = before.features ?? {}, B = after.features ?? {};
    const added = Object.keys(B).filter((id) => !Object.hasOwn(A, id)), removed = Object.keys(A).filter((id) => !Object.hasOwn(B, id));
    if (added.length) add('features', `${added.length} feature${added.length === 1 ? '' : 's'} added: ${some(added)}`);
    if (removed.length) add('features', `${removed.length} feature${removed.length === 1 ? '' : 's'} removed: ${some(removed)}`);
    const both = Object.keys(B).filter((id) => Object.hasOwn(A, id));
    const total = Object.keys(B).length;
    for (const k of keysOf(...both.map((id) => B[id]), ...both.map((id) => A[id]))) {
      const gained = both.filter((id) => !Object.hasOwn(A[id], k) && Object.hasOwn(B[id], k));
      const lost = both.filter((id) => Object.hasOwn(A[id], k) && !Object.hasOwn(B[id], k));
      const moved = both.filter((id) => Object.hasOwn(A[id], k) && Object.hasOwn(B[id], k) && !same(A[id][k], B[id][k]));
      if (gained.length) {
        let detail;
        if (gained.length <= 3) detail = gained.map((id) => `${id} ${fmt(B[id][k])}`).join(', ');
        else {
          const tally = new Map();
          for (const id of gained) tally.set(fmt(B[id][k]), (tally.get(fmt(B[id][k])) ?? 0) + 1);
          detail = tally.size <= 8 ? [...tally].sort((x, y) => y[1] - x[1]).map(([v, n]) => `${v} ${n}`).join(', ') : `${tally.size} values`;
        }
        add('features', `new field features.*.${k} on ${gained.length} of ${total} (${detail})`);
      }
      if (lost.length) add('features', `field features.*.${k} gone from ${lost.length} of ${total}${lost.length <= 3 ? ` (${lost.join(', ')})` : ''}`);
      if (moved.length <= 3) for (const id of moved) add('features', `${id} ${k} ${fmt(A[id][k])} -> ${fmt(B[id][k])}`);
      else add('features', `features.*.${k} changes on ${moved.length} of ${total} (first: ${moved[0]} ${fmt(A[moved[0]][k])} -> ${fmt(B[moved[0]][k])})`);
    }
  }

  // readings: what each feature's sheet says under each lens.
  if (changed.has('readings')) {
    const A = before.readings ?? {}, B = after.readings ?? {};
    const pairs = (R) => Object.entries(R).flatMap(([f, ls]) => Object.keys(ls ?? {}).map((l) => [f, l]));
    const has = (R, [f, l]) => Object.hasOwn(R[f] ?? {}, l);
    const fresh = pairs(B).filter((p) => !has(A, p)), gone = pairs(A).filter((p) => !has(B, p));
    const moved = pairs(B).filter((p) => has(A, p) && !same(A[p[0]][p[1]], B[p[0]][p[1]]));
    const first = moved[0] ?? fresh[0] ?? gone[0];
    add('readings', `sheet readings: ${moved.length} changed, ${fresh.length} new, ${gone.length} gone (first: ${first[0]} under ${lensName(first[1])})`);
  }

  // depends: what each feature needs and what needs it.
  if (changed.has('depends')) {
    const ids = keysOf(after.depends, before.depends).filter((id) => !same(before.depends?.[id], after.depends?.[id]));
    add('depends', `${ids.length} feature${ids.length === 1 ? '' : 's'} change what they need or what needs them: ${some(ids)}`);
  }

  // history, night and ledger: counts.
  if (changed.has('history')) {
    if (before.history?.today !== after.history?.today) add('history', `today ${fmt(before.history?.today)} -> ${fmt(after.history?.today)}`);
    if (!same(before.history?.snapshots, after.history?.snapshots)) add('history', keyedCount('snapshots', before.history?.snapshots, after.history?.snapshots, (s) => s.id));
    const rest = keysOf(after.history, before.history).filter((k) => k !== 'today' && k !== 'snapshots' && !same(before.history?.[k], after.history?.[k]));
    for (const k of rest) add('history', pathCount(`history.${k}`, before.history?.[k], after.history?.[k]));
  }
  if (changed.has('night')) add('night', keyedCount('night', before.night, after.night, (e) => [e.at, e.kind, e.feature, e.lens].filter(Boolean).join(' ')));
  if (changed.has('ledger')) add('ledger', keyedCount('ledger', before.ledger, after.ledger, (p) => p.id));

  // anything else: a path count, so a new bake field still shows.
  for (const k of differs.filter((k) => !KNOWN.includes(k))) {
    if (!Object.hasOwn(before, k)) add(k, `new top-level key ${k} (${leaves(after[k], k).size} values)`);
    else if (!Object.hasOwn(after, k)) add(k, `top-level key ${k} removed`);
    else add(k, pathCount(k, before[k], after[k]));
  }
  return out;
}

const TITLES = { rev: 'fingerprint', lenses: 'lens bar', heights: 'room heights', scale: 'table scale', tallest: 'tallest room', decisions: 'decisions', next: 'next in trouble', scan: 'scan', glim: 'Glim', tour: 'tour', features: 'features', readings: 'sheet', depends: 'depends', history: 'history', night: 'night', ledger: 'ledger' };

/** The printed report: one heading per section, its lines indented, WARN lines first in their section. */
export function render(lines, { all = false } = {}) {
  if (!lines.length) return ['no on-screen change'];
  const out = [];
  const sections = [...new Set(lines.map((l) => l.section))];
  for (const s of sections) {
    out.push(TITLES[s] ?? s);
    const ls = lines.filter((l) => l.section === s);
    const shown = [...ls.filter((l) => l.level === 'warn'), ...ls.filter((l) => l.level !== 'warn').slice(0, all ? Infinity : LIMIT)];
    for (const l of shown) out.push(`  ${l.level === 'warn' ? 'WARN  ' : ''}${l.text}`);
    const hidden = ls.length - shown.length;
    if (hidden) out.push(`  ... ${hidden} more (--all)`);
  }
  if (lines.every((l) => l.section === 'rev')) out.push('no on-screen change');
  else {
    const w = lines.filter((l) => l.level === 'warn').length;
    out.push(`${lines.length} line${lines.length === 1 ? '' : 's'}, ${w} warning${w === 1 ? '' : 's'}`);
  }
  return out;
}

/** A side of the comparison: a file path if one exists, else a git rev (its committed baked.json). */
function load(spec) {
  if (spec === null) return { label: ASSET, json: JSON.parse(fs.readFileSync(path.join(ROOT, ASSET), 'utf8')) };
  if (fs.existsSync(spec) && fs.statSync(spec).isFile()) return { label: spec, json: JSON.parse(fs.readFileSync(spec, 'utf8')) };
  const object = spec.includes(':') ? spec : `${spec}:${ASSET}`;
  const text = execFileSync('git', ['show', object], { cwd: ROOT, encoding: 'utf8', maxBuffer: 1 << 28, stdio: ['ignore', 'pipe', 'pipe'] });
  return { label: object, json: JSON.parse(text) };
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const args = process.argv.slice(2);
  const flags = new Set(args.filter((a) => a.startsWith('--')));
  const pos = [];
  let against = null;
  for (let i = 0; i < args.length; i++) {
    if (args[i] === '--against') against = args[++i] ?? null;
    else if (!args[i].startsWith('--')) pos.push(args[i]);
  }
  const unknown = [...flags].filter((f) => !['--strict', '--all', '--against'].includes(f));
  if (unknown.length || pos.length > 2 || (flags.has('--against') && (!against || pos.length))) {
    console.error('usage: node tools/bake-diff.mjs [--against <rev> | <a> [<b>]] [--strict] [--all]');
    process.exit(2);
  }
  let a, b;
  try {
    a = load(pos[0] ?? against ?? 'HEAD');
    b = load(pos[1] ?? null);
  } catch (e) {
    console.error(`bake-diff: cannot read a side: ${(e.stderr?.toString() || e.message).trim()}`);
    process.exit(2);
  }
  const lines = diffBaked(a.json, b.json);
  console.log(`bake-diff  ${a.label} -> ${b.label}`);
  for (const l of render(lines, { all: flags.has('--all') })) console.log(l);
  process.exit(flags.has('--strict') && lines.some((l) => l.level === 'warn') ? 1 : 0);
}
