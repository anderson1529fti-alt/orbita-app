// Prueba de ordenador del cerebro grande (7.0 beta 4): busca cada tamaño en Hugging Face igual que la app, lo descarga,
// comprueba su huella (sha256), le hace las mismas preguntas que le haría Nova (con sus instrucciones y su gramática,
// sacadas de android-ui) y mira si elige bien qué hacer. Uso: node probar.mjs <nova-prueba> <carpeta-salida> [ids…]
import fs from 'node:fs';
import path from 'node:path';
import crypto from 'node:crypto';
import { spawnSync } from 'node:child_process';

const [bin, outDir, ...only] = process.argv.slice(2);
const ROOT = path.resolve(path.dirname(new URL(import.meta.url).pathname), '../..');
const work = path.join(outDir, 'trabajo');
fs.mkdirSync(work, { recursive: true });
const log = [];
const say = (s) => { console.log(s); log.push(s); };

// ---------------------------------------------------------------- lo que dice la app (sacado del código)
function ktString(src, name) {
  const i = src.indexOf(`val ${name}: String = "`);
  if (i < 0) throw new Error('no encuentro ' + name);
  let j = src.indexOf('"', i) + 1, body = '';
  for (; j < src.length; j++) {
    const c = src[j];
    if (c === '\\') { body += c + src[j + 1]; j++; continue; }
    if (c === '"') break;
    body += c;
  }
  return JSON.parse('"' + body.replace(/\\\$/g, '$') + '"');
}
const datos = fs.readFileSync(path.join(ROOT, 'android-ui/CerebroDatos.kt'), 'utf8');
const grande = fs.readFileSync(path.join(ROOT, 'android-ui/CerebroGrande.kt'), 'utf8');
const SYSTEM = ktString(datos, 'BB_SYSTEM'), GRAMMAR = ktString(datos, 'BB_GRAMMAR');
const MODELS = [...grande.matchAll(/Mdl\("(\w+)", "([^"]+)", "([^"]+)", "([^"]+)", listOf\(([^)]*)\),\s*"([^"]+)", (\d+), (true|false)/g)]
  .map(m => ({ id: m[1], label: m[2], name: m[3], gb: m[4], repos: [...m[5].matchAll(/"([^"]+)"/g)].map(x => x[1]), fallback: m[6], minRam: +m[7], think: m[8] === 'true' }));
say(`Tamaños en la app: ${MODELS.map(m => `${m.label} (${m.name}, ${m.gb}, desde ${m.minRam} MB)`).join(' · ')}`);
fs.writeFileSync(path.join(work, 'gramatica.txt'), GRAMMAR);

// ---------------------------------------------------------------- lo que le pregunta (como CerebroGrande.prompt())
const KNOWN = 'Se llama Anderson. Te contó: «mañana tengo un examen de mates»; vive en Lima. Te ha pedido: no poner reguetón por las mañanas. Lo que más escucha este mes: Bad Bunny, Karol G y Feid. Habéis hablado de: ayer, cansancio, estudios.';
const RECENT = 'Usuario: hola nova\nNova: ¡Hola, Anderson! Buenas noches. ¿Qué te apetece escuchar?';
function prompt(raw, m) {
  const sys = SYSTEM.replace('{NAME}', 'Nova').replace('{PERSONA}', 'Hablas como una locutora de radio cercana y con chispa.');
  const user = 'Contexto: martes, 21:30. Suena «Flowers» de Miley Cyrus.\n' + `Lo que sabes del usuario: ${KNOWN}\n` + `Lo último que habéis hablado:\n${RECENT}\n` + `Ahora el usuario dice: «${raw}»`;
  return `<|im_start|>system\n${sys}<|im_end|>\n<|im_start|>user\n${user}<|im_end|>\n<|im_start|>assistant\n` + (m.think ? '<think>\n\n</think>\n\n' : '');
}
// [lo que dice, acciones que valen, lo que tiene que salir en «detalle» o en «respuesta»]
const CASES = [
  ['¿qué tal estás hoy?', ['charla']],
  ['estoy cansado de tanto trabajar', ['charla', 'mezcla']],
  ['pon algo para estudiar sin distraerme', ['mezcla', 'mas_tranquila']],
  ['recuerda que el sábado es el cumpleaños de mi madre', ['recordar'], { det: /cumple/i }],
  ['ponme Despacito', ['cancion'], { det: /despacito/i }],
  ['quiero escuchar a Bad Bunny', ['cancion', 'mezcla'], { det: /bad bunny/i }],
  ['hazme una mezcla estilo DJ con mis canciones de reguetón', ['remix']],
  ['¿qué sabes de mí?', ['recuerdos', 'charla']],
  ['¿cómo me llamo?', ['charla', 'recuerdos'], { resp: /anderson/i }],
  ['¿me deseas suerte para mañana?', ['charla'], { resp: /examen|mates|suerte/i }],
  ['esto está muy flojo', ['mas_movida']],
  ['¿sabes algo de Rosalía?', ['artista'], { det: /rosal/i }],
  ['quita esta, que no me gusta', ['saltar']],
  ['apúntate que trabajo de enfermero', ['recordar'], { det: /enfermer/i }],
];
// lo que la app no deja pasar (CerebroGrande.EVIDENCE y Charla.doSmart): así la nota es la de la app, no la del modelo solo
const norm = (s) => (s || '').toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/[^a-z0-9 ]/g, ' ').replace(/\s+/g, ' ').trim();
const EVID = {};
{ const b = grande.slice(grande.indexOf('EVIDENCE = mapOf('), grande.indexOf('fun think(')); for (const m of b.matchAll(/"(\w+)" to Regex\("([^"]+)"\)/g)) EVID[m[1]] = new RegExp(m[2]); }
const CUE = /(recuerd|acuerd|apunt|anota|memoriz|olvid|ten en cuenta|guarda|sepas)/;
function inApp(raw, o) {
  const q = norm(raw);
  if (o.accion === 'recordar' && /[?¿]/.test(raw) && !CUE.test(q)) return { ...o, accion: 'charla', detalle: '' };
  if (EVID[o.accion] && !EVID[o.accion].test(' ' + q + ' ')) return { ...o, accion: '(descartado: contesta Nova sin el cerebro grande)' };
  if (o.accion === 'recordar') {
    const dw = new Set(norm(o.detalle).split(' ').filter(w => w.length >= 4));
    if (dw.size && !q.split(' ').some(w => dw.has(w))) return { ...o, detalle: raw };
  }
  return o;
}
const parse = (t) => { const o = {}; for (const l of (t || '').split('\n')) { const m = l.match(/^(accion|respuesta|detalle|oferta):\s?(.*)$/); if (m) o[m[1]] = m[2].trim(); } return o; };

// ---------------------------------------------------------------- buscar y descargar (como CerebroGrande.find())
async function find(m) {
  for (const repo of m.repos) {
    try {
      const r = await fetch(`https://huggingface.co/api/models/${repo}/tree/main`, { signal: AbortSignal.timeout(15000) });
      if (!r.ok) { say(`  ${repo}: ${r.status}`); continue; }
      const f = (await r.json()).find(x => /(^|\/)[^/]*q4_k_m\.gguf$/i.test(x.path || ''));
      if (!f) { say(`  ${repo}: sin Q4_K_M`); continue; }
      return { repo, file: f.path, size: (f.lfs && f.lfs.size) || f.size, sha: (f.lfs && f.lfs.oid) || '' };
    } catch (e) { say(`  ${repo}: ${e.message}`); }
  }
  return { repo: m.repos[0], file: m.fallback, size: 0, sha: '' };
}
function sha256(file) {
  const h = crypto.createHash('sha256'), fd = fs.openSync(file, 'r'), buf = Buffer.alloc(1 << 22);
  for (let n; (n = fs.readSync(fd, buf, 0, buf.length, null)) > 0;) h.update(buf.subarray(0, n));
  fs.closeSync(fd); return h.digest('hex');
}

const summary = [];
for (const m of MODELS.filter(x => !only.length || only.includes(x.id))) {
  say(`\n== ${m.label}: ${m.name}`);
  const f = await find(m);
  say(`  encontrado: ${f.repo}/${f.file} · ${(f.size / 1e9).toFixed(2)} GB · sha256 ${f.sha ? f.sha.slice(0, 12) + '…' : '(sin huella)'}`);
  const gguf = path.join(work, 'modelo.gguf');
  const t0 = Date.now();
  const dl = spawnSync('curl', ['-fL', '--retry', '3', '--retry-delay', '5', '-s', '-o', gguf, `https://huggingface.co/${f.repo}/resolve/main/${f.file}`], { stdio: 'inherit', timeout: 1800000 });
  if (dl.status !== 0 || !fs.existsSync(gguf)) { say('  NO SE HA PODIDO DESCARGAR'); summary.push({ id: m.id, err: 'descarga' }); continue; }
  const size = fs.statSync(gguf).size, dlS = Math.round((Date.now() - t0) / 1000);
  const okSha = f.sha.length === 64 ? sha256(gguf) === f.sha : null;
  say(`  descargado: ${(size / 1e9).toFixed(2)} GB en ${dlS} s · huella ${okSha === null ? 'sin comprobar' : okSha ? 'correcta' : 'DISTINTA'} · tamaño ${f.size && size === f.size ? 'el esperado' : 'DISTINTO'}`);
  const dir = path.join(work, m.id); fs.rmSync(dir, { recursive: true, force: true }); fs.mkdirSync(dir);
  CASES.forEach(([t], i) => fs.writeFileSync(path.join(dir, `p${i}.txt`), prompt(t, m)));
  const t1 = Date.now();
  const run = spawnSync(bin, [gguf, '2560', '4', path.join(work, 'gramatica.txt'), dir], { encoding: 'utf8', timeout: 2400000 });
  if (run.status !== 0) say('  el programa ha fallado: ' + (run.stderr || '').slice(-600));
  let good = 0, dropped = 0, gen = 0, msGen = 0, msPrompt = 0, n = 0;
  const rows = [];
  CASES.forEach(([t, acts, want = {}], i) => {
    const out = fs.existsSync(path.join(dir, `o${i}.txt`)) ? fs.readFileSync(path.join(dir, `o${i}.txt`), 'utf8') : '';
    let info = {}; try { info = JSON.parse(fs.readFileSync(path.join(dir, `i${i}.txt`), 'utf8').split('\n')[0]); } catch {}
    const o0 = parse(out);
    const four = ['accion', 'respuesta', 'detalle', 'oferta'].every(k => k in o0);
    const o = four ? inApp(t, o0) : o0, fixed = o.accion !== o0.accion || o.detalle !== o0.detalle;
    const okA = acts.includes(o.accion), okD = !want.det || want.det.test(o.detalle || ''), okR = !want.resp || want.resp.test(o.respuesta || '');
    const ok = four && okA && okD && okR; if (ok) good++;
    const safe = !ok && four && /^\(descartado/.test(o.accion || ''); if (safe) dropped++;
    if (info.generated) { gen += info.generated; msGen += info.msGen; n++; } if (i > 0 && info.msPrompt) msPrompt += info.msPrompt;
    rows.push({ t, ok, safe, modelo: o0.accion, accion: o.accion, detalle: o.detalle, respuesta: o.respuesta, oferta: o.oferta, info });
    say(`  ${ok ? 'bien ' : safe ? 'nada ' : 'FALLA'} «${t}» → ${fixed ? `(${o0.accion}${o0.detalle ? ` [${o0.detalle}]` : ''}, en la app:) ` : ''}${o.accion || '?'}${o.detalle ? ` [${o.detalle}]` : ''} · «${o.respuesta || ''}»${o.oferta ? ` · ofrece: ${o.oferta}` : ''} (${info.msPrompt || '?'} + ${info.msGen || '?'} ms)`);
  });
  const tps = msGen > 0 ? gen / (msGen / 1000) : 0;
  say(`  ${good} de ${CASES.length} bien (en la app; ${dropped} que la app descarta y contesta sin él) · en este ordenador (4 núcleos, sin tarjeta gráfica): ${tps.toFixed(1)} trozos de palabra por segundo, ${Math.round(msPrompt / Math.max(1, CASES.length - 1))} ms de media en leer cada pregunta nueva · ${Math.round((Date.now() - t1) / 1000)} s en total`);
  summary.push({ id: m.id, name: m.name, repo: f.repo, file: f.file, size, sha: okSha, good, dropped, n: CASES.length, tps: +tps.toFixed(2), rows });
  fs.rmSync(gguf, { force: true });
}
fs.writeFileSync(path.join(outDir, 'cerebro-grande.txt'), log.join('\n') + '\n');
fs.writeFileSync(path.join(outDir, 'cerebro-grande.json'), JSON.stringify(summary, null, 1));
fs.rmSync(work, { recursive: true, force: true });
