#!/usr/bin/env node
// Generate kotlinx.serialization classes from the JSON Schemas in contract/schema.
//
//   node tools/gen-kotlin.mjs           write app/src/main/java/io/github/xkazm04/dp/contract/**
//   node tools/gen-kotlin.mjs --check   exit 1 when a generated file is stale, missing or extra
//
// One Kotlin file per schema, in its own package, so names never collide across schemas. A $ref into another
// schema becomes a fully qualified name. The generated files are committed: Gradle builds the app without Node.
//
// Mapping (the subset of draft 2020-12 the contract uses):
//   object + properties          -> @Serializable data class (optional property -> nullable, default null)
//   object + additionalProperties -> Map<String, T>; an object with neither -> JsonObject
//   array                        -> List<T>
//   enum of strings              -> enum class, one @SerialName per value; identical inline value sets in one
//                                   schema share the first name
//   type [T, "null"] / anyOf [T, null] -> T?; any other anyOf, or no type -> JsonElement
//   string / integer / number / boolean -> String / Int / Double / Boolean; const -> its base type
// Exit 0 ok, 1 stale (--check) or a schema it cannot map.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const ROOT = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
const SCHEMA_DIR = path.join(ROOT, 'contract', 'schema');
const BASE_PKG = 'io.github.xkazm04.dp.contract';
const OUT_DIR = path.join(ROOT, 'app', 'src', 'main', 'java', ...BASE_PKG.split('.'));

// file -> Kotlin package and the class the document root becomes (null: the root only groups $defs)
export const ROOTS = [
  { file: 'plan-1.schema.json', pkg: 'plan', root: 'Plan' },
  { file: 'shared-focus-1.schema.json', pkg: 'focus', root: null },
  { file: 'decision-brief-1.schema.json', pkg: 'brief', root: 'DecisionBrief' },
  { file: 'morning-deck-1.schema.json', pkg: 'morning', root: null },
  { file: 'scan-wire-1.schema.json', pkg: 'scan', root: null },
  { file: 'bake-1.schema.json', pkg: 'bake', root: 'Bake' },
];

const KEYWORDS = new Set(['as', 'break', 'class', 'continue', 'do', 'else', 'false', 'for', 'fun', 'if', 'in', 'interface', 'is',
  'null', 'object', 'package', 'return', 'super', 'this', 'throw', 'true', 'try', 'typealias', 'typeof', 'val', 'var', 'when', 'while']);

const pascal = (s) => s.replace(/(^|[^A-Za-z0-9]+)([A-Za-z0-9])/g, (_, __, c) => c.toUpperCase());
const camel = (s) => { const p = pascal(s); return p.charAt(0).toLowerCase() + p.slice(1); };
const ident = (s) => (KEYWORDS.has(s) ? `\`${s}\`` : s);
const enumEntry = (v) => { const e = String(v).replace(/[^A-Za-z0-9]+/g, '_').replace(/([a-z0-9])([A-Z])/g, '$1_$2').replace(/^_+|_+$/g, '').toUpperCase(); return /^[0-9]/.test(e) || !e ? `V_${e}` : e; };
const kdoc = (text, indent = '') => (text ? `${indent}/** ${text.replace(/\s+/g, ' ').replace(/\*\//g, '* /').trim()} */\n` : '');

const docs = new Map(ROOTS.map((r) => [r.file, JSON.parse(fs.readFileSync(path.join(SCHEMA_DIR, r.file), 'utf8'))]));
const rootOf = (file) => ROOTS.find((r) => r.file === file) ?? fail(`no ROOTS row for ${file}`);
function fail(msg) { throw new Error(msg); }

function resolve(file, pointer) {
  let node = docs.get(file) ?? fail(`unknown schema ${file}`);
  for (const part of pointer.replace(/^#\/?/, '').split('/').filter(Boolean)) node = node?.[part.replace(/~1/g, '/').replace(/~0/g, '~')];
  return node ?? fail(`${file}${pointer} does not resolve`);
}

// The class name a node at pointer gets: #/$defs/x -> X; #/$defs/x/properties/p -> XP; .../items -> ...Item
function nameAt(file, pointer) {
  const parts = pointer.replace(/^#\/?/, '').split('/').filter(Boolean);
  let name = '';
  for (let i = 0; i < parts.length; i++) {
    const p = parts[i];
    if (p === '$defs' || p === 'properties') { name += pascal(parts[++i]); continue; }
    if (p === 'items') name += 'Item';
    else if (p === 'additionalProperties') name += 'Value';
    else if (p === 'anyOf' || p === 'oneOf') { i++; }
    else fail(`cannot name ${file}${pointer}`);
  }
  if (!parts.length || parts[0] === 'properties') name = (rootOf(file).root ?? fail(`${file} has no root class`)) + name;
  return name;
}

const isNull = (s) => s && (s.type === 'null' || (Array.isArray(s.type) && s.type.length === 1 && s.type[0] === 'null'));

class Unit {
  constructor(file) {
    this.file = file; this.pkg = rootOf(file).pkg;
    this.classes = new Map(); // name -> { kind: 'data' | 'enum', node, pointer }
    this.enumBySet = new Map(); // value set -> name
    this.usesJson = false;
  }
  fq(file, name) { return file === this.file ? name : `${BASE_PKG}.${rootOf(file).pkg}.${name}`; }
}

const units = new Map(ROOTS.map((r) => [r.file, new Unit(r.file)]));

// Register (once) the class a node needs; return its Kotlin type in the context of `ctx` (the unit that uses it).
function typeOf(ctx, file, pointer, node) {
  if (node.$ref) {
    const [refFile, refPtr] = node.$ref.startsWith('#') ? [file, node.$ref] : node.$ref.split('#').map((s, i) => (i ? `#${s}` : s));
    return typeOf(ctx, refFile, refPtr, resolve(refFile, refPtr));
  }
  for (const key of ['anyOf', 'oneOf']) {
    if (!node[key]) continue;
    const opts = node[key];
    const rest = opts.map((s, i) => [s, i]).filter(([s]) => !isNull(s));
    if (rest.length === 1 && rest.length < opts.length) return nullable(typeOf(ctx, file, `${pointer}/${key}/${rest[0][1]}`, rest[0][0]));
    ctx.usesJson = true;
    return 'JsonElement';
  }
  const unit = units.get(file);
  if (node.enum) {
    const values = node.enum.filter((v) => v !== null);
    if (!values.every((v) => typeof v === 'string')) { ctx.usesJson = true; return 'JsonPrimitive'; }
    const set = JSON.stringify([...values].sort());
    let name = unit.enumBySet.get(set);
    if (!name) {
      name = nameAt(file, pointer);
      if (unit.classes.has(name)) fail(`${file}: ${name} is generated twice`);
      unit.classes.set(name, { kind: 'enum', node: { ...node, enum: values }, pointer });
      unit.enumBySet.set(set, name);
    }
    const t = ctx.fq(file, name);
    return values.length < node.enum.length ? nullable(t) : t;
  }
  const types = Array.isArray(node.type) ? node.type : node.type ? [node.type] : [];
  const nonNull = types.filter((t) => t !== 'null');
  const opt = nonNull.length < types.length;
  if (nonNull.length > 1) { ctx.usesJson = true; return nullableIf('JsonPrimitive', opt); }
  const t = nonNull[0] ?? (node.const !== undefined ? typeof node.const : undefined);
  switch (t) {
    case 'string': return nullableIf('String', opt);
    case 'integer': return nullableIf('Int', opt);
    case 'number': return nullableIf('Double', opt);
    case 'boolean': return nullableIf('Boolean', opt);
    case 'array': {
      if (!node.items) { ctx.usesJson = true; return nullableIf('JsonArray', opt); }
      return nullableIf(`List<${typeOf(ctx, file, `${pointer}/items`, node.items)}>`, opt);
    }
    case 'object': {
      if (node.properties) {
        const name = nameAt(file, pointer);
        const seen = unit.classes.get(name);
        if (seen && seen.pointer !== pointer) fail(`${file}: ${name} names both ${seen.pointer} and ${pointer}`);
        if (!seen) { unit.classes.set(name, { kind: 'data', node, pointer }); emitFields(file, pointer, node); }
        return nullableIf(ctx.fq(file, name), opt);
      }
      if (node.additionalProperties && typeof node.additionalProperties === 'object') {
        return nullableIf(`Map<String, ${typeOf(ctx, file, `${pointer}/additionalProperties`, node.additionalProperties)}>`, opt);
      }
      ctx.usesJson = true;
      return nullableIf('JsonObject', opt);
    }
    default:
      ctx.usesJson = true;
      return nullableIf('JsonElement', opt);
  }
}
const nullable = (t) => (t.endsWith('?') ? t : `${t}?`);
const nullableIf = (t, yes) => (yes ? nullable(t) : t);

// Resolve every field type of a data class now, so classes it needs are registered.
function emitFields(file, pointer, node) {
  const unit = units.get(file);
  const required = new Set(node.required ?? []);
  const entry = unit.classes.get(nameAt(file, pointer));
  entry.fields = Object.entries(node.properties).map(([key, prop]) => {
    let type = typeOf(unit, file, `${pointer}/properties/${key}`, prop);
    const optional = !required.has(key);
    if (optional) type = nullable(type);
    return { key, name: camel(key) || 'value', type, optional, doc: prop.description };
  });
}

function render(unit) {
  const out = [];
  for (const [name, c] of unit.classes) {
    out.push(kdoc(c.node.description ?? c.node.title));
    if (c.kind === 'enum') {
      out.push(`@Serializable\nenum class ${name} {\n`);
      out.push(c.node.enum.map((v) => `    @SerialName(${JSON.stringify(v)}) ${enumEntry(v)},\n`).join(''));
      out.push('}\n\n');
      continue;
    }
    out.push(`@Serializable\ndata class ${name}(\n`);
    for (const f of c.fields) {
      out.push(kdoc(f.doc, '    '));
      const serial = f.name !== f.key ? `@SerialName(${JSON.stringify(f.key)}) ` : '';
      out.push(`    ${serial}val ${ident(f.name)}: ${f.type}${f.optional ? ' = null' : ''},\n`);
    }
    out.push(')\n\n');
  }
  const doc = docs.get(unit.file);
  const imports = ['kotlinx.serialization.SerialName', 'kotlinx.serialization.Serializable'];
  if (unit.usesJson) imports.push('kotlinx.serialization.json.*');
  return `// Generated by tools/gen-kotlin.mjs from contract/schema/${unit.file}. Do not edit; run \`node tools/gen-kotlin.mjs\`.\n` +
    `// ${(doc.title ?? unit.file).replace(/\s+/g, ' ')}\n` +
    `@file:Suppress("unused")\n\npackage ${BASE_PKG}.${unit.pkg}\n\n${imports.map((i) => `import ${i}`).join('\n')}\n\n` +
    out.join('').replace(/\n+$/, '\n');
}

export function generate() {
  for (const r of ROOTS) {
    const doc = docs.get(r.file);
    if (r.root) typeOf(units.get(r.file), r.file, '#', doc);
    for (const def of Object.keys(doc.$defs ?? {})) typeOf(units.get(r.file), r.file, `#/$defs/${def}`, doc.$defs[def]);
  }
  const files = new Map();
  for (const unit of units.values()) files.set(path.join(OUT_DIR, unit.pkg, `${pascal(unit.pkg)}Contract.kt`), render(unit));
  return files;
}

if (process.argv[1] && path.resolve(process.argv[1]) === fileURLToPath(import.meta.url)) {
  const check = process.argv.includes('--check');
  const onDisk = fs.readdirSync(SCHEMA_DIR).filter((f) => f.endsWith('.schema.json'));
  const unlisted = onDisk.filter((f) => !ROOTS.some((r) => r.file === f));
  if (unlisted.length) { console.log(`FAIL  schemas with no ROOTS row: ${unlisted.join(', ')}`); process.exit(1); }
  const files = generate();
  const rel = (p) => path.relative(ROOT, p).replace(/\\/g, '/');
  let stale = 0;
  const existing = fs.existsSync(OUT_DIR) ? fs.readdirSync(OUT_DIR, { recursive: true }).map((f) => path.join(OUT_DIR, f)).filter((f) => f.endsWith('.kt')) : [];
  for (const [file, text] of files) {
    const now = fs.existsSync(file) ? fs.readFileSync(file, 'utf8').replace(/\r\n/g, '\n') : null;
    if (now === text) continue;
    stale++;
    if (check) console.log(`STALE ${rel(file)}`);
    else { fs.mkdirSync(path.dirname(file), { recursive: true }); fs.writeFileSync(file, text); console.log(`wrote ${rel(file)}`); }
  }
  for (const file of existing.filter((f) => !files.has(f))) {
    stale++;
    if (check) console.log(`EXTRA ${rel(file)}`);
    else { fs.rmSync(file); console.log(`removed ${rel(file)}`); }
  }
  const classes = [...units.values()].reduce((n, u) => n + u.classes.size, 0);
  if (check) { console.log(stale ? `\n${stale} generated file(s) out of date: run node tools/gen-kotlin.mjs` : `ok    ${files.size} files, ${classes} types, up to date`); process.exit(stale ? 1 : 0); }
  console.log(`ok    ${files.size} files, ${classes} types`);
}
