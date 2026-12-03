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
//   sample/kettle/depends.json                                        what each feature needs to work
//   sample/kettle/tour.json                                           the first-launch tour, with Glim's lines
//   sample/kettle/history.json                                        what the site read in the weeks before today
//
// Rules baked (contract/schema/bake-1.schema.json describes the output):
//   trouble     a feature is in trouble under a lens when its health there is bad or watch (General reads the
//               general health); lists are per lens, per room, in plan order (bay order, then tile order)
//   maxTrouble  the longest of those lists, today or in any past snapshot: the height of the tallest room
//   clears      approving an open (proposed) proposal takes its feature out of trouble under General and under the
//               proposal's own lens, wherever the feature is in trouble there; declining takes out nothing
//   sweepAt     the scan line crosses the site left to right, reaching a feature at its left edge's share of the width
//   fixture     the furniture a feature stands as on the light table: a desk while it is being built or reviewed,
//               otherwise one of the kit chosen steadily from its id, so the same feature always looks the same
//   readings    for every feature in trouble under a lens: why (the latest measurement's evidence, else the open
//               finding's own reading, else the lens's plain sentence; under General, which lenses read bad or watch)
//               and what clears it (the open proposals on that feature under that lens; under General, under any)
//   depends     each feature's dependencies as written, and the reverse: what needs it
//   walk        "next in trouble" order per lens: bad before watch, then plan order
//   replay      per lens, the features in trouble in the order the scan line reaches them
//   glim        Glim's lines: per lens, at the start and end of a scan, and after each verdict on each decision
//   tour        the tour steps, places and lenses checked, counts filled in
//   history     per past snapshot: every reading that differs from today (General is the worst lens reading), the
//               trouble lists as then, what has got better or worse since, and Glim's line for each lens
//   night       the swarm's night from scan.json (runs, builds, commits, failed checks, measurements) in time order,
//               each tied to its feature where one is named, with Glim's line
//   ledger      every proposal, open ones first, then by how far it got, each with what it says it moves
//   roomPlans   each room drawn on its own, as the stand-up's table zooms to it: its bays side by side across a
//               ROOM_W by ROOM_H sheet, each as wide as its share of the room's features, with a header for its name;
//               the features in a grid in each bay, the column count chosen so a cell is nearest 1.5 times as wide as
//               it is tall
//   bayGlyphs   the one fixture each bay stands as on the whole-site table, named by a feature that has it: the kind
//               most of the bay's features have; a tie goes to the kind that comes first in plan order
//   packs       the night's packs, oldest first: the lens, and of the proposals built on the pack how many are done,
//               failed or sent back for rework; a pack's ring is its done share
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
  path.join(SAMPLE, 'depends.json'),
  path.join(SAMPLE, 'tour.json'),
  path.join(SAMPLE, 'history.json'),
];
const TROUBLE = new Set(['bad', 'watch']);
const STAGES = new Set(['idea', 'specified', 'in-dev', 'in-review', 'flagged', 'live', 'deprecated']);

const problems = [];
const problem = (msg) => problems.push(msg);
const rel = (p) => path.relative(ROOT, p).replaceAll('\\', '/');

function bake() {
  const texts = SOURCES.map((p) => fs.readFileSync(p, 'utf8'));
  const [plan, scan, morning, lensSrc, featureSrc, dependSrc, tourSrc, historySrc] = texts.map((t, i) => {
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
  for (const l of lenses.slice(1)) if (!l.reads?.bad || !l.reads?.watch) problem(`lenses.json: ${l.id} needs reads.bad and reads.watch`);
  const lensById = new Map(lenses.map((l) => [l.id, l]));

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
    features[t.id] = { stage: f.stage, ...(f.progress != null && { progress: f.progress }), ...(f.rollout != null && { rollout: f.rollout }), sweepAt: round(t.box.x / width), fixture: fixtureOf(t.id, f.stage) };
  }
  for (const id of Object.keys(src)) if (!tileById.has(id)) problem(`features.json: ${id} is not a tile of plan.json`);

  // Readings: why each troubled feature is in trouble under each lens, and what would clear it.
  const open = scan.proposals.filter((p) => p.status === 'proposed').sort((a, b) => a.id.localeCompare(b.id));
  const latest = new Map();
  for (const m of [...scan.measurements].sort((a, b) => a.measured_at.localeCompare(b.measured_at))) latest.set(`${m.feature}|${m.lens}`, m);
  const section = (body, name) => body.split(/^## /m).find((x) => x.startsWith(name + '\n'))?.slice(name.length + 1).trim();
  const clearing = (p) => ({ proposal: p.id, title: p.title, impact: sentence(section(p.body, 'Impact') ?? '') });
  const readings = {};
  for (const t of [...plan.tiles].sort((a, b) => a.id.localeCompare(b.id))) {
    const r = {};
    for (const l of lenses.slice(1)) {
      const h = healthOf(t, l.id);
      if (!TROUBLE.has(h)) continue;
      const m = latest.get(`${t.id}|${l.id}`);
      const finding = open.find((p) => p.feature === t.id && p.lens === l.id);
      const said = finding && /The .+? lens reads: (.+?)\.(\s|$)/.exec(section(finding.body, 'Summary') ?? '')?.[1];
      const [why, source] = m ? [sentence(m.evidence.replace(/ at (base )?[0-9a-f]{7}( \(sample\))?$/, '')), 'measured']
        : said ? [sentence(said), 'finding'] : [l.reads[h], 'lens'];
      r[l.id] = { health: h, why, source, clears: open.filter((p) => p.feature === t.id && p.lens === l.id).map(clearing) };
    }
    if (TROUBLE.has(t.general)) {
      const named = (h) => lenses.slice(1).filter((l) => r[l.id]?.health === h).map((l) => l.name);
      const parts = [named('bad').length && `Reads bad under ${list(named('bad'))}`, named('watch').length && `watched under ${list(named('watch'))}`].filter(Boolean);
      const why = parts.length ? sentence(parts.join('; ')) : 'The general reading is in trouble, though no single lens is';
      r.general = { health: t.general, why, source: 'lenses', clears: open.filter((p) => p.feature === t.id).map(clearing) };
    }
    if (Object.keys(r).length) readings[t.id] = r;
  }

  // Dependencies, both ways.
  const depends = {};
  const dep = (id) => (depends[id] ??= { on: [], by: [] });
  for (const [id, on] of Object.entries(dependSrc.depends).sort(([a], [b]) => a.localeCompare(b))) {
    if (!tileById.has(id)) { problem(`depends.json: ${id} is not a tile of plan.json`); continue; }
    for (const o of on) {
      if (!tileById.has(o)) { problem(`depends.json: ${id} depends on unknown ${o}`); continue; }
      if (o === id) { problem(`depends.json: ${id} depends on itself`); continue; }
      dep(id).on.push(o);
      dep(o).by.push(id);
    }
  }
  for (const d of Object.values(depends)) d.by.sort();
  const sortedDepends = Object.fromEntries(Object.entries(depends).sort(([a], [b]) => a.localeCompare(b)));

  // Next in trouble: bad first, then watch, each in plan order. The replay: the same features as the line meets them.
  const planOrder = rooms.flatMap((r) => tilesInRoom(r.id));
  const walk = {};
  const replay = {};
  for (const l of lenses) {
    const inTrouble = planOrder.filter((t) => TROUBLE.has(healthOf(t, l.id)));
    walk[l.id] = [...inTrouble.filter((t) => healthOf(t, l.id) === 'bad'), ...inTrouble.filter((t) => healthOf(t, l.id) === 'watch')].map((t) => t.id);
    replay[l.id] = [...inTrouble].sort((a, b) => features[a.id].sweepAt - features[b.id].sweepAt || planOrder.indexOf(a) - planOrder.indexOf(b)).map((t) => t.id);
  }

  // Glim's lines.
  const countOf = (lens) => planOrder.filter((t) => TROUBLE.has(healthOf(t, lens))).length;
  const badOf = (lens) => planOrder.filter((t) => healthOf(t, lens) === 'bad').length;
  const openUnder = (lens) => open.filter((p) => lens === 'general' || p.lens === lens).length;
  const under = (l) => (l.id === 'general' ? 'Across every lens' : `Under ${l.name}`);
  const glim = { lens: {}, scan: {}, decide: {} };
  for (const l of lenses) {
    const n = countOf(l.id), b = badOf(l.id), o = openUnder(l.id);
    glim.lens[l.id] = n === 0 ? `${under(l)}, nothing is in trouble.` : `${under(l)}, ${n} ${n === 1 ? 'feature is' : 'features are'} in trouble; ${b} ${b === 1 ? 'reads' : 'read'} bad.`;
    glim.scan[l.id] = {
      start: l.id === 'general' ? 'Scanning the whole site. The line reads every feature, left to right.' : `Scanning under ${l.name}. The line reads every feature, left to right.`,
      done: `Scan done. ${n} in trouble, ${b} bad, ${o} ${o === 1 ? 'finding waits' : 'findings wait'} for a decision.`,
    };
  }
  const nameOf = (id) => tileById.get(id)?.name ?? id;
  for (const card of morning.cards.filter((c) => c.kind === 'decision' && c.decision)) {
    const pid = card.decision.proposal;
    const c = clears[pid];
    if (!c) { problem(`morning.json: decision ${card.id} names ${pid}, which is not an open proposal`); continue; }
    const f = nameOf(c.feature);
    const leaves = c.lenses.map((id) => lensById.get(id).name);
    glim.decide[pid] = {
      approve: leaves.length ? `Approved. ${f} comes out of trouble under ${list(leaves)}; the swarm builds the fix next.` : `Approved. The swarm builds it next; it clears no trouble on ${f}.`,
      defer: 'Deferred. It goes to the back of the queue; I will bring it up again.',
      hold: `Held. ${f} stays as it is and the finding stays open; nothing is built until you pick it up.`,
      decline: 'Declined. Nothing is built and nothing changes. A decline is final, and it is free.',
    };
  }

  // The tour.
  const tour = [];
  const fill = (text, id) => text.replace(/\{(\w+)(?::([\w.]+))?\}/g, (all, key, lens) => {
    if (key === 'features') return String(plan.tiles.length);
    if ((key === 'trouble' || key === 'bad') && lensById.has(lens)) return String(key === 'trouble' ? countOf(lens) : badOf(lens));
    problem(`tour.json: step ${id} has an unknown placeholder ${all}`);
    return all;
  });
  const wingIds = new Set(plan.wings.map((w) => w.id));
  for (const st of tourSrc.steps) {
    const pl = st.place;
    const known = pl.kind === 'site' ? pl.id == null
      : pl.kind === 'wing' ? wingIds.has(pl.id)
      : pl.kind === 'room' ? rooms.some((r) => r.id === pl.id)
      : pl.kind === 'feature' ? tileById.has(pl.id) : false;
    if (!known) problem(`tour.json: step ${st.id} names an unknown place ${pl.kind} ${pl.id ?? ''}`);
    if (!lensById.has(st.lens)) problem(`tour.json: step ${st.id} names an unknown lens ${st.lens}`);
    tour.push({ id: st.id, lens: st.lens, place: pl.id == null ? { kind: pl.kind } : { kind: pl.kind, id: pl.id }, say: fill(st.say, st.id) });
  }
  if (new Set(tour.map((t) => t.id)).size !== tour.length) problem('tour.json: a step id repeats');

  // History: the past snapshots, newest first. A snapshot lists only what differs from today; General is the worst
  // lens reading, as it is today for every feature (checked below), so it is worked out rather than listed.
  const RANK = { bad: 3, watch: 2, good: 1, unmeasured: 0, na: 0 };
  const worst = (healths) => {
    const w = healths.reduce((a, h) => (RANK[h] > RANK[a] ? h : a), 'na');
    return RANK[w] >= 2 ? w : 'good';
  };
  for (const t of plan.tiles) {
    if (worst(Object.values(t.health)) !== t.general) problem(`plan.json: ${t.id} general ${t.general} is not its worst lens reading`);
  }
  const HEALTHS = new Set(Object.keys(RANK));
  const history = { today: historySrc.today, snapshots: [] };
  let newer = historySrc.today;
  for (const snap of historySrc.snapshots) {
    if (!(snap.date < newer)) problem(`history.json: snapshot ${snap.id} is not older than the one before it`);
    newer = snap.date;
    const readings = {};
    for (const [fid, byLens] of Object.entries(snap.readings).sort(([a], [b]) => a.localeCompare(b))) {
      const tile = tileById.get(fid);
      if (!tile) { problem(`history.json: ${snap.id} names unknown feature ${fid}`); continue; }
      const then = { ...tile.health };
      for (const [lid, h] of Object.entries(byLens)) {
        if (!planLenses.has(lid)) problem(`history.json: ${snap.id} ${fid} names unknown lens ${lid}`);
        if (!HEALTHS.has(h)) problem(`history.json: ${snap.id} ${fid} has unknown health ${h}`);
        if (tile.health[lid] === h) problem(`history.json: ${snap.id} ${fid} ${lid} reads ${h}, the same as today`);
        then[lid] = h;
      }
      readings[fid] = { ...Object.fromEntries(Object.entries(byLens).sort(([a], [b]) => a.localeCompare(b))), general: worst(Object.values(then)) };
    }
    const healthThen = (t, lens) => readings[t.id]?.[lens] ?? healthOf(t, lens);
    const troubleThen = {};
    const since = {};
    const lines = {};
    for (const l of lenses) {
      troubleThen[l.id] = Object.fromEntries(rooms.map((r) => [r.id, tilesInRoom(r.id).filter((t) => TROUBLE.has(healthThen(t, l.id))).map((t) => t.id)]));
      const was = (t) => TROUBLE.has(healthThen(t, l.id));
      const now = (t) => TROUBLE.has(healthOf(t, l.id));
      // Better: out of trouble since, or bad then and watch now. Worse: the other way round.
      const better = planOrder.filter((t) => (was(t) && !now(t)) || (healthThen(t, l.id) === 'bad' && healthOf(t, l.id) === 'watch')).map((t) => t.id);
      const worse = planOrder.filter((t) => (!was(t) && now(t)) || (healthThen(t, l.id) === 'watch' && healthOf(t, l.id) === 'bad')).map((t) => t.id);
      since[l.id] = { better, worse };
      const n = planOrder.filter(was).length;
      lines[l.id] = `${snap.label}, ${n} ${n === 1 ? 'feature was' : 'features were'} in trouble ${l.id === 'general' ? 'across every lens' : `under ${l.name}`}. Since then ${better.length || "none"} got better and ${worse.length || "none"} got worse.`;
    }
    history.snapshots.push({ id: snap.id, date: snap.date, label: snap.label, readings, trouble: troubleThen, since, say: lines });
    // The tallest room over time, so the table keeps one height scale as you travel back.
    for (const byRoom of Object.values(troubleThen)) for (const ids of Object.values(byRoom)) maxTrouble = Math.max(maxTrouble, ids.length);
  }

  // The night: the swarm's runs, packs, builds and checks, in time order, with Glim's line for each.
  const byTitle = new Map(scan.proposals.map((p) => [p.title, p]));
  const clock = (iso) => iso.slice(11, 16);
  const night = [];
  for (const r of scan.runs) {
    const what = r.phase === 'propose' ? `reads ${r.scope?.features?.length ?? 'some'} features under ${list(r.lenses.map((id) => lensById.get(id)?.name ?? id))}` : `builds a pack of ${lensById.get(scan.packs.find((k) => r.note.includes(k.id))?.lens)?.name ?? 'approved'} fixes`;
    night.push({ at: r.started_at, kind: 'run', say: `${clock(r.started_at)}. ${/^[aeiou]/.test(r.phase) ? "An" : "A"} ${r.phase} run starts and ${what}.` });
  }
  for (const m of scan.measurements) {
    const l = lensById.get(m.lens);
    const name = nameOf(m.feature);
    night.push({ at: m.measured_at, kind: 'measure', feature: m.feature, lens: m.lens,
      say: `${clock(m.measured_at)}. ${name} measured ${m.phase === 'after' ? 'again ' : ''}under ${l?.name ?? m.lens}: ${m.value} ${m.value === 1 ? m.unit.replace(/s$/, "") : m.unit}.` });
  }
  for (const a of scan.activity) {
    if (a.kind === 'note') continue; // the run line already says the pack
    const title = a.text.replace(/^building /, '').replace(/ · [0-9a-f]{7} \(sample\)$/, '').replace(/^gate failed on (.+?): .*$/, '$1');
    const p = byTitle.get(title);
    const kind = a.kind === 'executing' ? 'build' : a.kind === 'committed' ? 'commit' : a.kind === 'error' ? 'fail' : 'note';
    const verb = { build: 'An agent starts on', commit: 'Committed', fail: 'A check failed on', note: 'Note on' }[kind];
    night.push({ at: a.at, kind, ...(p && { feature: p.feature, lens: p.lens }), say: `${clock(a.at)}. ${verb} "${title}"${p ? ` (${nameOf(p.feature)})` : ''}.` });
  }
  night.sort((x, y) => x.at.localeCompare(y.at) || x.kind.localeCompare(y.kind));
  for (const e of night) if (e.feature && !tileById.has(e.feature)) problem(`scan.json: the night names unknown feature ${e.feature}`);

  // The ledger: every proposal, open first, then by how far it got; newest first within each.
  const ORDER = ['proposed', 'approved', 'executing', 'rework', 'failed', 'done', 'declined'];
  for (const p of scan.proposals) if (!ORDER.includes(p.status)) problem(`scan.json: proposal ${p.id} has unknown status ${p.status}`);
  const ledger = [...scan.proposals]
    .sort((a, b) => ORDER.indexOf(a.status) - ORDER.indexOf(b.status) || b.created_at.localeCompare(a.created_at) || a.id.localeCompare(b.id))
    .map((p) => ({ id: p.id, title: p.title, feature: p.feature, lens: p.lens, status: p.status, size: p.size, risk: p.risk, raised: p.created_at.slice(0, 10), impact: sentence(section(p.body, 'Impact') ?? '') }));

  // Room plans: one sheet per room for the table's room view.
  const roomPlans = {};
  for (const r of rooms) {
    const bays = (baysOf.get(r.id) ?? []).sort(byOrder);
    const counts = bays.map((bay) => Math.max((tilesOf.get(bay.id) ?? []).length, 1));
    const total = counts.reduce((a, c) => a + c, 0);
    const free = ROOM_W - ROOM_GAP * (bays.length - 1);
    let x = 0;
    const outBays = [];
    const outTiles = [];
    bays.forEach((bay, i) => {
      const w = round1((free * counts[i]) / total);
      outBays.push({ id: bay.id, box: { x: round1(x), y: 0, w, h: ROOM_H } });
      const tiles = (tilesOf.get(bay.id) ?? []).sort(byOrder);
      const n = tiles.length;
      const gh = ROOM_H - BAY_HEADER;
      let cols = 1;
      for (let c = 1; c <= n; c++) {
        const ratio = (w / c) / (gh / Math.ceil(n / c));
        if (Math.abs(Math.log(ratio / CELL_ASPECT)) < Math.abs(Math.log(((w / cols) / (gh / Math.ceil(n / cols))) / CELL_ASPECT))) cols = c;
      }
      const rows = Math.max(Math.ceil(n / cols), 1);
      const cw = w / cols;
      const ch = gh / rows;
      tiles.forEach((t, k) => {
        const cx = x + (k % cols) * cw;
        const cy = BAY_HEADER + Math.floor(k / cols) * ch;
        outTiles.push({ id: t.id, box: { x: round1(cx + CELL_PAD), y: round1(cy + CELL_PAD), w: round1(cw - CELL_PAD * 2), h: round1(ch - CELL_PAD * 2) } });
      });
      x += w + ROOM_GAP;
    });
    roomPlans[r.id] = { width: ROOM_W, height: ROOM_H, bays: outBays, tiles: outTiles };
  }

  // Bay glyphs: at site scale each bay shows one fixture, its commonest kind, as the feature that first has it.
  const bayGlyphs = {};
  for (const bay of [...plan.bays].sort((a, b) => a.id.localeCompare(b.id))) {
    const tiles = (tilesOf.get(bay.id) ?? []).sort(byOrder).filter((t) => features[t.id]);
    if (!tiles.length) continue;
    const count = new Map();
    for (const t of tiles) count.set(features[t.id].fixture, (count.get(features[t.id].fixture) ?? 0) + 1);
    const top = Math.max(...count.values());
    bayGlyphs[bay.id] = tiles.find((t) => count.get(features[t.id].fixture) === top).id;
  }

  // The packs: what the swarm built on each branch overnight.
  const packs = [...scan.packs].sort((a, b) => a.created_at.localeCompare(b.created_at) || a.id.localeCompare(b.id)).map((k) => {
    if (!planLenses.has(k.lens)) problem(`scan.json: pack ${k.id} names unknown lens ${k.lens}`);
    const items = scan.proposals.filter((p) => p.pack_id === k.id);
    if (!items.length) problem(`scan.json: pack ${k.id} holds no proposal`);
    const n = (s) => items.filter((p) => p.status === s).length;
    return { id: k.id, lens: k.lens, status: k.status, items: items.length, done: n('done'), failed: n('failed'), rework: n('rework') };
  });
  for (const p of scan.proposals) if (p.pack_id && !scan.packs.some((k) => k.id === p.pack_id)) problem(`scan.json: proposal ${p.id} names unknown pack ${p.pack_id}`);

  const rev = crypto.createHash('sha256').update(texts.join('\u0000')).digest('hex').slice(0, 16);
  return {
    rev,
    lenses: lenses.map(({ reads, ...l }) => l),
    features, trouble, maxTrouble, clears, readings, depends: sortedDepends, walk, replay, glim, tour, history, night, ledger, packs, roomPlans, bayGlyphs,
  };
}

function groupBy(items, key) {
  const m = new Map();
  for (const it of items) m.set(it[key], [...(m.get(it[key]) ?? []), it]);
  return m;
}

/** A sentence: first letter up, no trailing full stop (the app adds none either; lines read as captions). */
const sentence = (t) => (t.charAt(0).toUpperCase() + t.slice(1)).replace(/[.\s]+$/, '');
/** "a", "a and b", "a, b and c". */
const list = (xs) => (xs.length < 2 ? xs.join('') : `${xs.slice(0, -1).join(', ')} and ${xs.at(-1)}`);

const FIXTURES = ['desk', 'round', 'shelf', 'sofa', 'plant'];
const fixtureOf = (id, stage) =>
  stage === 'in-dev' || stage === 'in-review' ? 'desk' : FIXTURES[crypto.createHash('sha256').update(id).digest()[0] % FIXTURES.length];

const round = (x) => Math.round(x * 10000) / 10000;
const round1 = (x) => Math.round(x * 10) / 10;

/** The room view's sheet, in its own units: wide, as the table is; bays split it side by side. */
const ROOM_W = 2400;
const ROOM_H = 1000;
const ROOM_GAP = 60;
const BAY_HEADER = 130;
const CELL_PAD = 16;
const CELL_ASPECT = 1.5;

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
