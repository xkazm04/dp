// node --test tools/bake-diff.test.mjs
// Each case diffs a small hand-made baked object (the shape of bake-1, a fraction of the size) against an edited copy,
// and asserts the line the operator reads. Nothing here reads or writes the real baked.json except the last two cases,
// which only read it.
import test from 'node:test';
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import fs from 'node:fs';
import os from 'node:os';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { diffBaked } from './bake-diff.mjs';

const CLI = fileURLToPath(new URL('./bake-diff.mjs', import.meta.url));
const REAL = fileURLToPath(new URL('../app/src/main/assets/kettle/baked.json', import.meta.url));

/** 133 features, like the Kettle sample: the eight the cases name, then filler. */
function base() {
  const named = ['ci-pipeline', 'failed-payment-dunning', 'tax-handling', 'payout-reconciliation', 'magic-link-login',
    'audit-log', 'book-a-class', 'quiet-feature'];
  const ids = [...named];
  for (let i = ids.length; i < 133; i++) ids.push(`filler-${String(i).padStart(3, '0')}`);
  const features = Object.fromEntries(ids.map((id, i) => [id, { stage: 'live', sweepAt: Math.round((i / 133) * 10000) / 10000 }]));
  const lens = (id, name) => ({ id, name, short: name.slice(0, 2), glyph: 'plan', line: 'solid', accent: '#DCEBFA' });
  return {
    rev: 'd0a50232a9a128c3',
    lenses: [lens('general', 'General'), lens('security', 'Security'), lens('development', 'Development')],
    features,
    trouble: {
      general: { platform: ['ci-pipeline', 'audit-log'], payments: ['failed-payment-dunning', 'tax-handling', 'payout-reconciliation'], identity: ['magic-link-login'] },
      security: { platform: ['ci-pipeline', 'audit-log', 'filler-010', 'filler-011'], payments: ['failed-payment-dunning', 'tax-handling', 'payout-reconciliation'] },
      development: { payments: ['failed-payment-dunning', 'tax-handling'], booking: ['book-a-class'] },
    },
    maxTrouble: 13,
    clears: {
      'kf-053': { feature: 'payout-reconciliation', lenses: ['general', 'security'] },
      'kf-024': { feature: 'magic-link-login', lenses: ['general'] },
      'kf-020': { feature: 'tax-handling', lenses: ['general', 'development'] },
      'kf-099': { feature: 'audit-log', lenses: ['general', 'security'] },
    },
    readings: {
      'payout-reconciliation': { security: { health: 'bad', why: 'A security review is pending', source: 'lens', clears: ['kf-053'] } },
    },
    depends: { 'payout-reconciliation': { on: ['tax-handling'], by: [] } },
    walk: {
      general: ['ci-pipeline', 'payout-reconciliation', 'tax-handling'],
      security: ['ci-pipeline', 'failed-payment-dunning', 'payout-reconciliation'],
      development: ['tax-handling', 'book-a-class'],
    },
    replay: { general: ['ci-pipeline', 'tax-handling'], security: ['ci-pipeline'], development: ['book-a-class'] },
    glim: {
      lens: { general: 'Across every lens, 6 features are in trouble; 2 read bad.', security: 'Under Security, 7 features are in trouble; 1 reads bad.', development: 'Under Development, 3 features are in trouble; 0 read bad.' },
      scan: { general: { start: 'Scanning the whole site.', done: 'Scan done. 6 in trouble.' }, security: { start: 'Scanning under Security.', done: 'Scan done. 7 in trouble.' }, development: { start: 'Scanning under Development.', done: 'Scan done. 3 in trouble.' } },
      decide: Object.fromEntries(['kf-053', 'kf-024', 'kf-020'].map((p) => [p, { approve: `Approved ${p}.`, defer: 'Deferred.', hold: 'Held.', decline: 'Declined. A decline is final, and it is free.' }])),
    },
    tour: [
      { id: 'site', lens: 'general', place: { kind: 'site' }, say: 'This is Kettle.' },
      { id: 'lens', lens: 'security', place: { kind: 'room', id: 'payments' }, say: 'A lens reads the same building another way.' },
    ],
    history: { today: '2026-11-10', snapshots: [{ id: 'w-1', date: '2026-11-03', label: 'A week ago', readings: {}, trouble: {}, since: {}, say: {} }] },
    night: [{ at: '2026-11-10T06:15:41.097Z', kind: 'run', say: '06:15. A run starts.' }],
    ledger: [{ id: 'kf-053', title: 'Reconcile payouts', feature: 'payout-reconciliation', lens: 'security', status: 'proposed', size: 'M', risk: 3, raised: '2026-10-08', impact: 'Moves it' }],
  };
}

const pair = () => [base(), base()];
const of = (lines, section) => lines.filter((l) => l.section === section).map((l) => l.text);

test('two identical baked objects: no sections; the CLI says "no on-screen change" and exits 0', () => {
  const [a, b] = pair();
  assert.deepEqual(diffBaked(a, b), []);
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bake-diff-'));
  try {
    fs.writeFileSync(path.join(dir, 'a.json'), JSON.stringify(a, null, 2));
    fs.writeFileSync(path.join(dir, 'b.json'), JSON.stringify(b));
    const r = spawnSync(process.execPath, [CLI, path.join(dir, 'a.json'), path.join(dir, 'b.json')], { encoding: 'utf8' });
    assert.equal(r.status, 0, r.stderr);
    assert.match(r.stdout, /no on-screen change/);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('a room grows under one lens: one heights line, nothing for unchanged rooms or lenses', () => {
  const [a, b] = pair();
  b.trouble.security.payments.push('filler-020');
  b.rev = 'ffffffffffffffff';
  const heights = of(diffBaked(a, b), 'heights');
  assert.equal(heights.length, 1, heights.join('\n'));
  assert.match(heights[0], /^Security {2}payments 3 -> 4\b/);
});

test('maxTrouble 13 -> 14: every room on the table rescales', () => {
  const [a, b] = pair();
  b.maxTrouble = 14;
  b.rev = 'ffffffffffffffff';
  const scale = of(diffBaked(a, b), 'scale');
  assert.equal(scale.length, 1);
  assert.match(scale[0], /every room on the table rescales/);
  assert.match(scale[0], /\(13 -> 14\)/);
});

test('a deck decision clears one lens fewer: a decisions line names it and the lens it no longer clears', () => {
  const [a, b] = pair();
  assert.ok('kf-053' in b.glim.decide, 'kf-053 is a deck decision');
  b.clears['kf-053'].lenses = ['general'];
  b.rev = 'ffffffffffffffff';
  const lines = diffBaked(a, b);
  const decisions = of(lines, 'decisions');
  assert.equal(decisions.length, 1, decisions.join('\n'));
  assert.match(decisions[0], /kf-053/);
  assert.match(decisions[0], /no longer clears Security/);
  assert.ok(!lines.some((l) => l.level === 'warn'), 'kf-053 still lowers payments under General');
});

test('the first deck decision clears nothing in trouble: WARN demo beat 5', () => {
  const [a, b] = pair();
  assert.equal(Object.keys(b.glim.decide)[0], 'kf-053', 'kf-053 is the first deck decision');
  const inTrouble = new Set(Object.values(b.trouble).flatMap((rooms) => Object.values(rooms).flat()));
  assert.ok(!inTrouble.has('quiet-feature'));
  b.clears['kf-053'] = { feature: 'quiet-feature', lenses: ['general', 'security'] };
  b.rev = 'ffffffffffffffff';
  const warns = diffBaked(a, b).filter((l) => l.level === 'warn').map((l) => l.text);
  assert.deepEqual(warns, ['demo beat 5: approving kf-053 lowers no room']);
});

test('every feature gains a new key (the F2 shape): one collapsed line, not 133', () => {
  const [a, b] = pair();
  const kinds = ['desk', 'round', 'shelf'];
  Object.values(b.features).forEach((f, i) => { f.fixture = kinds[i % 3]; });
  const features = of(diffBaked(a, b), 'features');
  assert.equal(features.length, 1, features.join('\n'));
  assert.match(features[0], /^new field features\.\*\.fixture on 133 of 133\b/);
});

test('same rev, different output: the rule-change note; a moved rev does not say it', () => {
  const [a, b] = pair();
  b.maxTrouble = 14;
  assert.deepEqual(of(diffBaked(a, b), 'rev'), ['same sources, different output: a rule in tools/bake.mjs changed']);
  b.rev = 'ffffffffffffffff';
  assert.ok(!of(diffBaked(a, b), 'rev').some((t) => /a rule in tools\/bake\.mjs changed/.test(t)));
});

test('the walk under Security starts elsewhere: next in trouble names the new first stop', () => {
  const [a, b] = pair();
  b.walk.security[0] = 'X';
  b.rev = 'ffffffffffffffff';
  assert.deepEqual(of(diffBaked(a, b), 'next'), ['next in trouble under Security now starts at X (was ci-pipeline)']);
});

test('--strict exits 1 when a warn line exists, and 0 without it', () => {
  const [a, b] = pair();
  b.clears['kf-053'] = { feature: 'quiet-feature', lenses: ['general'] };
  const dir = fs.mkdtempSync(path.join(os.tmpdir(), 'bake-diff-'));
  try {
    fs.writeFileSync(path.join(dir, 'a.json'), JSON.stringify(a));
    fs.writeFileSync(path.join(dir, 'b.json'), JSON.stringify(b));
    const args = [CLI, path.join(dir, 'a.json'), path.join(dir, 'b.json')];
    const loose = spawnSync(process.execPath, args, { encoding: 'utf8' });
    assert.equal(loose.status, 0, loose.stderr);
    assert.match(loose.stdout, /WARN +demo beat 5: approving kf-053 lowers no room/);
    const strict = spawnSync(process.execPath, [...args, '--strict'], { encoding: 'utf8' });
    assert.equal(strict.status, 1);
  } finally {
    fs.rmSync(dir, { recursive: true, force: true });
  }
});

test('every lens gets the same tallest room: WARN demo beat 3', () => {
  const [a, b] = pair();
  b.trouble.development.platform = ['ci-pipeline', 'audit-log', 'filler-010'];
  b.trouble.general.platform.push('filler-010', 'filler-011');
  b.rev = 'ffffffffffffffff';
  const lines = diffBaked(a, b);
  assert.ok(lines.some((l) => l.level === 'warn' && l.text === 'demo beat 3: every lens has the same tallest room (platform)'), JSON.stringify(lines, null, 1));
});

test('an unknown top-level key falls back to a generic path count', () => {
  const [a, b] = pair();
  a.extra = { x: 1, y: [1, 2] };
  b.extra = { x: 2, y: [1, 2, 3], z: true };
  b.rev = 'ffffffffffffffff';
  assert.deepEqual(of(diffBaked(a, b), 'extra'), ['extra: 1 changed, 2 added, 0 removed (first: extra.x)']);
});

test('the committed baked.json against an in-memory copy of itself: nothing; with a new field on every feature: the F2 lines', () => {
  const real = JSON.parse(fs.readFileSync(REAL, 'utf8'));
  const copy = structuredClone(real);
  assert.deepEqual(diffBaked(real, copy), []);
  // A key no feature has yet: fixture until the in-flight fixture work lands, then a stand-in.
  const key = Object.values(real.features).some((f) => 'fixture' in f) ? 'probe' : 'fixture';
  for (const f of Object.values(copy.features)) f[key] = 'round';
  const lines = diffBaked(real, copy);
  const n = Object.keys(real.features).length;
  assert.deepEqual(lines.map((l) => l.section), ['rev', 'features']);
  assert.match(of(lines, 'features')[0], new RegExp(`^new field features\\.\\*\\.${key} on ${n} of ${n}\\b`));
});
