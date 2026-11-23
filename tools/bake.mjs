#!/usr/bin/env node
// Bake the Kettle sample: work out every rule the app would otherwise evaluate, and write the answers as JSON.
//
//   node tools/bake.mjs           write app/src/main/assets/kettle/baked.json
//   node tools/bake.mjs --check   exit 1 when baked.json is stale or a source breaks a rule below
//
// Sources (all hand-owned sample data, committed):
//   app/src/main/assets/kettle/plan.json, scan.json, morning.json   the sample as the app also reads it
//   sample/kettle/lenses.json                                         the lens manifests, in lens-bar order
//   sample/kettle/features.json                                       each feature's lifecycle stage
//
// Rules baked (contract/schema/bake-1.schema.json describes the output):
//   trouble     a feature is in trouble under a lens when its health there is bad or watch (General reads the
//               general health); lists are per lens, per room, in plan order (bay order, then tile order)
//   maxTrouble  the longest of those lists: the height of the tallest room
//   clears      approving an open (proposed) proposal takes its feature out of trouble under General and under the
//               proposal's own lens, wherever the feature is in trouble there; declining takes out nothing
//   sweepAt     the scan line crosses the site left to right, reaching a feature at its left edge's share of the width
//
// Exit 0 ok, 1 stale (--check) or a source that breaks a rule.
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const ASSETS = path.join(ROOT, 'app', 'src', 'main', 'assets', 'kettle');
const SAMPLE = path.join(ROOT, 'sample', 'kettle');
const OUT = path.join(ASSETS, 'baked.json');
const SOURCES = [
  path.join(ASSETS, 'plan.json'),
  path.join(ASSETS, 'scan.json'),
  path.join(ASSETS, 'morning.json'),
  path.join(SAMPLE, 'lenses.json'),
  path.join(SAMPLE, 'features.json'),
];
const TROUBLE = new Set(['bad', 'watch']);
const STAGES = new Set(['idea', 'specified', 'in-dev', 'in-review', 'flagged', 'live', 'deprecated']);

const problems = [];
const problem = (msg) => problems.push(msg);
const rel = (p) => path.relative(ROOT, p).replaceAll('\\', '/');

function bake() {
  const texts = SOURCES.map((p) => fs.readFileSync(p, 'utf8'));
  const [plan, scan, , lensSrc, featureSrc] = texts.map((t, i) => {
    try { return JSON.parse(t); } catch (e) { throw new Error(`${rel(SOURCES[i])}: ${e.message}`); }
  });

  // Lenses: General first, then exactly the plan's lens ids.
  const lenses = lensSrc.lenses;
  if (lenses[0]?.id !== 'general') problem('lenses.json: the first lens must be general');
  const others = lenses.slice(1).map((l) => l.id);
  const planLenses = new Set(plan.lenses);
  for (const id of others) if (!planLenses.has(id)) problem(`lenses.json: ${id} is not a lens of plan.json`);
  for (const id of plan.lenses) if (!others.includes(id)) problem(`lenses.json: plan.json lens ${id} has no manifest`);
  if (new Set(lenses.map((l) => l.id)).size !== lenses.length) problem('lenses.json: a lens id repeats');
  for (const l of lenses) if (!/^#[0-9A-F]{6}$/.test(l.accent)) problem(`lenses.json: ${l.id} accent ${l.accent} is not #RRGGBB`);

  // Plan order: wings by order, rooms by order within a wing, bays and tiles likewise.
  const byOrder = (a, b) => a.order - b.order;
  const wingOrder = new Map(plan.wings.map((w) => [w.id, w.order]));
  const rooms = [...plan.rooms].sort((a, b) => wingOrder.get(a.parentId) - wingOrder.get(b.parentId) || byOrder(a, b));
  const baysOf = groupBy(plan.bays, 'parentId');
  const tilesOf = groupBy(plan.tiles, 'parentId');
  const tilesInRoom = (roomId) => (baysOf.get(roomId) ?? []).sort(byOrder).flatMap((b) => (tilesOf.get(b.id) ?? []).sort(byOrder));
  const roomOfTile = new Map(rooms.flatMap((r) => tilesInRoom(r.id).map((t) => [t.id, r.id])));
  for (const t of plan.tiles) if (!roomOfTile.has(t.id)) problem(`plan.json: tile ${t.id} is in no room`);
  const tileById = new Map(plan.tiles.map((t) => [t.id, t]));

  const healthOf = (tile, lens) => (lens === 'general' ? tile.general : tile.health[lens]);

  // Trouble per lens, per room.
  const trouble = {};
  let maxTrouble = 1;
  for (const l of lenses) {
    trouble[l.id] = {};
    for (const r of rooms) {
      const list = tilesInRoom(r.id).filter((t) => TROUBLE.has(healthOf(t, l.id))).map((t) => t.id);
      trouble[l.id][r.id] = list;
      maxTrouble = Math.max(maxTrouble, list.length);
    }
  }

  // What approving each open proposal clears.
  const clears = {};
  for (const p of [...scan.proposals].filter((p) => p.status === 'proposed').sort((a, b) => a.id.localeCompare(b.id))) {
    const tile = tileById.get(p.feature);
    if (!tile) { problem(`scan.json: proposal ${p.id} names unknown feature ${p.feature}`); continue; }
    if (!planLenses.has(p.lens)) problem(`scan.json: proposal ${p.id} names unknown lens ${p.lens}`);
    clears[p.id] = { feature: p.feature, lenses: ['general', p.lens].filter((l) => TROUBLE.has(healthOf(tile, l))) };
  }

  // Features: stage from the source, sweep position from the plan.
  const width = Math.max(...plan.wings.map((w) => w.box.x + w.box.w));
  const src = featureSrc.features;
  const features = {};
  for (const t of [...plan.tiles].sort((a, b) => a.id.localeCompare(b.id))) {
    const f = src[t.id];
    if (!f) { problem(`features.json: no stage for ${t.id}`); continue; }
    if (!STAGES.has(f.stage)) problem(`features.json: ${t.id} has unknown stage ${f.stage}`);
    if ((f.progress != null) !== (f.stage === 'in-dev')) problem(`features.json: ${t.id}: progress belongs to in-dev, and only there`);
    if ((f.rollout != null) !== (f.stage === 'flagged')) problem(`features.json: ${t.id}: rollout belongs to flagged, and only there`);
    features[t.id] = { stage: f.stage, ...(f.progress != null && { progress: f.progress }), ...(f.rollout != null && { rollout: f.rollout }), sweepAt: round(t.box.x / width) };
  }
  for (const id of Object.keys(src)) if (!tileById.has(id)) problem(`features.json: ${id} is not a tile of plan.json`);

  const rev = crypto.createHash('sha256').update(texts.join('\u0000')).digest('hex').slice(0, 16);
  return { rev, lenses, features, trouble, maxTrouble, clears };
}

function groupBy(items, key) {
  const m = new Map();
  for (const it of items) m.set(it[key], [...(m.get(it[key]) ?? []), it]);
  return m;
}

const round = (x) => Math.round(x * 10000) / 10000;

const check = process.argv.includes('--check');
const text = JSON.stringify(bake(), null, 2) + '\n';
if (problems.length) {
  for (const p of problems) console.error(`error ${p}`);
  process.exit(1);
}
if (check) {
  const current = fs.existsSync(OUT) ? fs.readFileSync(OUT, 'utf8').replaceAll('\r\n', '\n') : null;
  if (current !== text) {
    console.error(`stale ${rel(OUT)}: run node tools/bake.mjs`);
    process.exit(1);
  }
  console.log(`ok    ${rel(OUT)} up to date`);
} else {
  fs.writeFileSync(OUT, text);
  console.log(`wrote ${rel(OUT)}`);
}
