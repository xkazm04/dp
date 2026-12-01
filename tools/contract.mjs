#!/usr/bin/env node
// Validate every shipped asset against its JSON Schema root, so the schema is the contract for all its keywords and
// not only the ones the generated Kotlin can express (types, required keys, enums).
//
//   node tools/contract.mjs --check   exit 0 when the four assets conform, 1 on any violation or schema problem
//
// Zero dependencies: a validator for exactly the draft 2020-12 subset contract/schema uses. It fails closed: a schema
// keyword it does not implement, anywhere in any schema, fails the gate before any asset is read against it, so a
// constraint is never skipped silently. Implemented:
//   type, $ref (local and cross-file), anyOf, enum, const, properties, required, additionalProperties (false or a
//   schema), items (one schema), minimum, maximum, minLength, maxLength (in code points), pattern (ECMA-262, u flag),
//   minItems, maxItems. Annotations allowed and ignored: $schema, $id, $defs, $comment, title, description.
// Output: one line per violation, "<asset> <json path>: <what>"; an asset with more than 20 is grouped by place.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { ROOTS } from './gen-kotlin.mjs';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SCHEMA_DIR = path.join(ROOT, 'contract', 'schema');
const ASSET_DIR = path.join(ROOT, 'app', 'src', 'main', 'assets', 'kettle');
const GROUP_OVER = 20;

// Which schema root each shipped asset is read through: the same binding KettleBundle.parse makes in Kotlin.
export const ASSETS = [
  { asset: 'plan.json', file: 'plan-1.schema.json', pointer: '#' },
  { asset: 'scan.json', file: 'scan-wire-1.schema.json', pointer: '#/$defs/scanSnapshot' },
  { asset: 'morning.json', file: 'morning-deck-1.schema.json', pointer: '#/$defs/morningDeck' },
  { asset: 'baked.json', file: 'bake-1.schema.json', pointer: '#' },
];

const CHECKED = new Set(['type', '$ref', 'anyOf', 'enum', 'const', 'properties', 'required', 'additionalProperties', 'items',
  'minimum', 'maximum', 'minLength', 'maxLength', 'pattern', 'minItems', 'maxItems']);
const ANNOTATIONS = new Set(['$schema', '$id', '$defs', '$comment', 'title', 'description']);
const TYPES = new Set(['object', 'array', 'string', 'integer', 'number', 'boolean', 'null']);

const readJson = (file) => JSON.parse(fs.readFileSync(file, 'utf8'));
const esc = (k) => k.replace(/~/g, '~0').replace(/\//g, '~1');
const J = (x) => JSON.stringify(x);

export function loadSchemas(dir = SCHEMA_DIR) {
  const files = fs.readdirSync(dir).filter((f) => f.endsWith('.schema.json')).sort();
  return new Map(files.map((f) => [f, readJson(path.join(dir, f))]));
}

export function loadAssets(dir = ASSET_DIR) {
  return new Map(ASSETS.map((a) => [a.asset, readJson(path.join(dir, a.asset))]));
}

let defaultDocs;
const schemas = () => (defaultDocs ??= loadSchemas());

function resolve(docs, file, pointer) {
  let node = docs.get(file);
  for (const part of pointer.replace(/^#\/?/, '').split('/').filter(Boolean)) {
    node = node?.[part.replace(/~1/g, '/').replace(/~0/g, '~')];
  }
  return node;
}

// "$ref" -> [file, pointer], relative to the schema file it appears in
const refTarget = (file, ref) => {
  const hash = ref.indexOf('#');
  return hash < 0 ? [ref, '#'] : [hash === 0 ? file : ref.slice(0, hash), ref.slice(hash)];
};

const regexes = new Map();
const regex = (p) => {
  if (!regexes.has(p)) regexes.set(p, new RegExp(p, 'u'));
  return regexes.get(p);
};

const unsupported = (node, at) => Object.keys(node).filter((k) => !CHECKED.has(k) && !ANNOTATIONS.has(k))
  .map((k) => `unsupported keyword ${k} at ${at}`);

/** Every schema node in every document: keywords outside the implemented set, bad types, $refs that do not resolve. */
export function lintSchemas(docs = schemas()) {
  const problems = [];
  const walk = (file, ptr, node) => {
    const at = `${file}${ptr}`;
    if (node === null || typeof node !== 'object' || Array.isArray(node)) { problems.push(`not a schema at ${at}`); return; }
    problems.push(...unsupported(node, at));
    for (const t of node.type === undefined ? [] : [].concat(node.type)) if (!TYPES.has(t)) problems.push(`unknown type ${J(t)} at ${at}`);
    if (node.$ref !== undefined) {
      const [f, p] = refTarget(file, node.$ref);
      if (resolve(docs, f, p) === undefined) problems.push(`unresolved $ref ${node.$ref} at ${at}`);
    }
    if (node.pattern !== undefined) {
      try { regex(node.pattern); } catch { problems.push(`pattern ${node.pattern} does not compile at ${at}`); }
    }
    for (const k of ['properties', '$defs']) for (const [name, sub] of Object.entries(node[k] ?? {})) walk(file, `${ptr}/${k}/${esc(name)}`, sub);
    if (node.items !== undefined) walk(file, `${ptr}/items`, node.items);
    if (node.additionalProperties !== undefined && typeof node.additionalProperties !== 'boolean') walk(file, `${ptr}/additionalProperties`, node.additionalProperties);
    if (node.anyOf !== undefined) node.anyOf.forEach((sub, i) => walk(file, `${ptr}/anyOf/${i}`, sub));
  };
  for (const [file, doc] of docs) walk(file, '#', doc);
  return problems;
}

const jsonType = (x) => (x === null ? 'null' : Array.isArray(x) ? 'array' : typeof x === 'number' && Number.isInteger(x) ? 'integer' : typeof x);
const join = (base, key) => (base ? `${base}.${key}` : key);

/**
 * Validate value against the schema node at file + pointer. Returns the violations, each
 * {path, shape, keyword, message, schema}: path is the JSON path in the value ("" at its root), shape the same path
 * with indices and map keys blanked, schema the file#pointer of the node that said no. Throws on a keyword the
 * validator does not implement or a $ref that does not resolve: it never skips a constraint.
 */
export function validate(file, pointer, value, docs = schemas()) {
  const out = [];
  const node = resolve(docs, file, pointer);
  if (node === undefined) throw new Error(`${file}${pointer} does not resolve`);
  check(docs, file, pointer, node, value, '', '', out);
  return out;
}

function check(docs, file, ptr, node, x, at, shape, out) {
  const where = `${file}${ptr}`;
  const bad = unsupported(node, where);
  if (bad.length) throw new Error(bad[0]);
  const no = (keyword, message) => out.push({ path: at, shape, keyword, message, schema: where });

  if (node.$ref !== undefined) {
    const [f, p] = refTarget(file, node.$ref);
    const target = resolve(docs, f, p);
    if (target === undefined) throw new Error(`unresolved $ref ${node.$ref} at ${where}`);
    check(docs, f, p, target, x, at, shape, out);
  }
  if (node.anyOf !== undefined) {
    const passes = node.anyOf.some((sub, i) => {
      const trial = [];
      check(docs, file, `${ptr}/anyOf/${i}`, sub, x, at, shape, trial);
      return trial.length === 0;
    });
    if (!passes) no('anyOf', `matches none of the ${node.anyOf.length} anyOf branches`);
  }
  if (node.type !== undefined) {
    const types = [].concat(node.type);
    const t = jsonType(x);
    if (!types.includes(t) && !(t === 'integer' && types.includes('number'))) {
      no('type', `expected ${types.join(' or ')}, got ${t}`);
      return;
    }
  }
  if (node.enum !== undefined && !node.enum.some((e) => J(e) === J(x))) no('enum', `${J(x)} is not one of ${node.enum.map(J).join(', ')}`);
  if (node.const !== undefined && J(node.const) !== J(x)) no('const', `${J(x)} is not the const ${J(node.const)}`);

  if (typeof x === 'number') {
    if (node.minimum !== undefined && x < node.minimum) no('minimum', `${x} is below minimum ${node.minimum}`);
    if (node.maximum !== undefined && x > node.maximum) no('maximum', `${x} is above maximum ${node.maximum}`);
  }
  if (typeof x === 'string') {
    const len = [...x].length;
    if (node.minLength !== undefined && len < node.minLength) no('minLength', `is ${len} characters, below minLength ${node.minLength}`);
    if (node.maxLength !== undefined && len > node.maxLength) no('maxLength', `is ${len} characters, above maxLength ${node.maxLength}`);
    if (node.pattern !== undefined && !regex(node.pattern).test(x)) no('pattern', `does not match ${node.pattern}`);
  }
  if (Array.isArray(x)) {
    if (node.minItems !== undefined && x.length < node.minItems) no('minItems', `has ${x.length} items, below minItems ${node.minItems}`);
    if (node.maxItems !== undefined && x.length > node.maxItems) no('maxItems', `has ${x.length} items, above maxItems ${node.maxItems}`);
    if (node.items !== undefined) x.forEach((y, i) => check(docs, file, `${ptr}/items`, node.items, y, `${at}[${i}]`, `${shape}[]`, out));
  }
  if (jsonType(x) === 'object') {
    for (const k of node.required ?? []) if (!Object.hasOwn(x, k)) no('required', `missing required key ${k}`);
    for (const [k, y] of Object.entries(x)) {
      if (node.properties && Object.hasOwn(node.properties, k)) {
        check(docs, file, `${ptr}/properties/${esc(k)}`, node.properties[k], y, join(at, k), join(shape, k), out);
      } else if (node.additionalProperties === false) {
        no('additionalProperties', `unexpected key ${k} (additionalProperties false)`);
      } else if (node.additionalProperties !== undefined && node.additionalProperties !== true) {
        check(docs, file, `${ptr}/additionalProperties`, node.additionalProperties, y, join(at, k), join(shape, '*'), out);
      }
    }
  }
}

const line = (asset, place, message) => `${asset}${place ? ` ${place}` : ''}: ${message}`;

function report(asset, found) {
  if (found.length <= GROUP_OVER) return found.map((v) => line(asset, v.path, v.message));
  const groups = new Map();
  for (const v of found) {
    const key = `${v.shape}\u0000${v.keyword}`;
    if (!groups.has(key)) groups.set(key, { first: v, n: 0 });
    groups.get(key).n++;
  }
  return [...groups.values()].map(({ first, n }) => (n === 1
    ? line(asset, first.path, first.message)
    : line(asset, first.shape, `${n} x ${first.keyword}, first at ${first.path || '(root)'}: ${first.message}`)));
}

/** The gate: lint every schema, then validate every asset. {code, violations: lines, summary}. */
export function run({ docs = schemas(), assets = loadAssets() } = {}) {
  const lint = lintSchemas(docs);
  if (lint.length) {
    return { code: 1, violations: lint, summary: `FAIL  ${lint.length} schema problem${lint.length === 1 ? '' : 's'}: the validator checks no asset against a schema it cannot read whole` };
  }
  const violations = [];
  const failing = [];
  for (const a of ASSETS) {
    const found = assets.has(a.asset)
      ? validate(a.file, a.pointer, assets.get(a.asset), docs)
      : [{ path: '', shape: '', keyword: 'missing', message: 'missing', schema: `${a.file}${a.pointer}` }];
    if (!found.length) continue;
    violations.push(...report(a.asset, found));
    failing.push(`${a.asset} against ${a.file}${a.pointer} (${found.length} violation${found.length === 1 ? '' : 's'})`);
  }
  if (!failing.length) return { code: 0, violations, summary: `ok    ${ASSETS.length} assets conform` };
  return { code: 1, violations, summary: `FAIL  ${failing.length} of ${ASSETS.length} assets break the contract: ${failing.join('; ')}` };
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const args = process.argv.slice(2);
  if (args.some((a) => a !== '--check')) {
    console.error('usage: node tools/contract.mjs --check');
    process.exit(2);
  }
  let r;
  try {
    r = run();
  } catch (e) {
    r = { code: 1, violations: [], summary: `FAIL  ${e.message}` };
  }
  for (const v of r.violations) console.error(v);
  (r.code ? console.error : console.log)(r.summary);
  process.exit(r.code);
}
