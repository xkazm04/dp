// node --test tools/contract.test.mjs
// Each case mutates an in-memory copy of a committed asset (or schema) and asserts the violation line the gate prints.
import test from 'node:test';
import assert from 'node:assert/strict';
import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { ASSETS, loadAssets, loadSchemas, run, validate } from './contract.mjs';
import { ROOTS } from './gen-kotlin.mjs';

const CLI = fileURLToPath(new URL('./contract.mjs', import.meta.url));
const assets = () => structuredClone(loadAssets());

test('the four committed assets conform: --check exits 0 and says so', () => {
  const out = execFileSync(process.execPath, [CLI, '--check'], { encoding: 'utf8' });
  assert.match(out, /^ok {4}4 assets conform$/m);
  const r = run();
  assert.equal(r.code, 0);
  assert.deepEqual(r.violations, []);
});

test('the binding table names the four bundle files, each against a schema gen-kotlin knows', () => {
  assert.deepEqual(ASSETS.map((a) => a.asset), ['plan.json', 'scan.json', 'morning.json', 'baked.json']);
  for (const a of ASSETS) assert.ok(ROOTS.some((r) => r.file === a.file), `${a.file} is not a ROOTS row`);
  assert.deepEqual(ASSETS.find((a) => a.asset === 'scan.json'), { asset: 'scan.json', file: 'scan-wire-1.schema.json', pointer: '#/$defs/scanSnapshot' });
  assert.deepEqual(ASSETS.find((a) => a.asset === 'morning.json'), { asset: 'morning.json', file: 'morning-deck-1.schema.json', pointer: '#/$defs/morningDeck' });
});

test('sweepAt above its declared maximum is one violation (the value is still a legal number)', () => {
  const a = assets();
  a.get('baked.json').features['book-a-class'].sweepAt = 1.2;
  const r = run({ assets: a });
  assert.equal(r.code, 1);
  assert.deepEqual(r.violations, ['baked.json features.book-a-class.sweepAt: 1.2 is above maximum 1']);
});

test('a lower-case lens accent breaks the declared pattern', () => {
  const a = assets();
  a.get('baked.json').lenses[1].accent = '#b9dd6e';
  const r = run({ assets: a });
  assert.equal(r.code, 1);
  assert.deepEqual(r.violations, ['baked.json lenses[1].accent: does not match ^#[0-9A-F]{6}$']);
});

test('an unknown proposal status is an enum violation, validated against scan-wire-1#/$defs/scanSnapshot', () => {
  const a = assets();
  a.get('scan.json').proposals[0].status = 'shipped';
  const r = run({ assets: a });
  assert.equal(r.code, 1);
  assert.equal(r.violations.length, 1);
  assert.match(r.violations[0], /^scan\.json proposals\[0\]\.status: "shipped" is not one of /);
  assert.match(r.summary, /scan\.json against scan-wire-1\.schema\.json#\/\$defs\/scanSnapshot/);
  const found = validate('scan-wire-1.schema.json', '#/$defs/scanSnapshot', a.get('scan.json'));
  assert.deepEqual(found.map((v) => v.keyword), ['enum']);
});

test('an empty focus target id is a minLength violation reached through the cross-file $ref', () => {
  const a = assets();
  const cards = a.get('morning.json').cards;
  const i = cards.findIndex((c) => c.place?.target);
  assert.ok(i >= 0, 'the sample deck has a card with a place target');
  cards[i].place.target.id = '';
  const r = run({ assets: a });
  assert.equal(r.code, 1);
  assert.deepEqual(r.violations, [`morning.json cards[${i}].place.target.id: is 0 characters, below minLength 1`]);
  const [v] = validate('morning-deck-1.schema.json', '#/$defs/morningDeck', a.get('morning.json'));
  assert.equal(v.keyword, 'minLength');
  assert.equal(v.schema, 'shared-focus-1.schema.json#/$defs/focusTarget/properties/id');
});

test('an unknown top-level key in baked.json is rejected', () => {
  const a = assets();
  a.get('baked.json').x = 1;
  const r = run({ assets: a });
  assert.equal(r.code, 1);
  assert.deepEqual(r.violations, ['baked.json: unexpected key x (additionalProperties false)']);
});

test('a schema keyword the validator does not implement fails the gate closed', () => {
  const docs = structuredClone(loadSchemas());
  docs.get('bake-1.schema.json').properties.lenses.uniqueItems = true;
  const r = run({ docs });
  assert.equal(r.code, 1);
  assert.deepEqual(r.violations, ['unsupported keyword uniqueItems at bake-1.schema.json#/properties/lenses']);
  assert.throws(() => validate('bake-1.schema.json', '#', loadAssets().get('baked.json'), docs), /unsupported keyword uniqueItems at bake-1\.schema\.json#\/properties\/lenses/);
});

test('a keyword in a schema node no asset reaches still fails closed', () => {
  const docs = structuredClone(loadSchemas());
  docs.get('decision-brief-1.schema.json').$defs.unused = { type: 'array', contains: { type: 'string' } };
  const r = run({ docs });
  assert.equal(r.code, 1);
  assert.deepEqual(r.violations, ['unsupported keyword contains at decision-brief-1.schema.json#/$defs/unused']);
});
