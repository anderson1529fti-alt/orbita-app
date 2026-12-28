// Pruebas en el emulador (6.2 · Órbita sin Capacitor ni vista web, con las mezclas largas): instala la app recién, y encima de las versiones publicadas
// (la 3.9 y la 5.3), le pone música, la maneja (por dentro, preguntándole a Android desde la página de arranque con las
// herramientas de depuración del WebView, y por fuera, con los botones de Android) y guarda capturas y registros en salida/.
import { execSync, spawnSync, spawn } from 'node:child_process';
import fs from 'node:fs';
import zlib from 'node:zlib';

const OUT = 'salida'; fs.mkdirSync(OUT, { recursive: true });
const PKG = JSON.parse(fs.readFileSync('capacitor.config.json', 'utf8')).appId;
const VER = JSON.parse(fs.readFileSync('package.json', 'utf8')).version.split('.').slice(0, 2).join('.');
const res = [], log = (...a) => { const s = a.join(' '); console.log(s); fs.appendFileSync(`${OUT}/pasos.txt`, s + '\n'); };
const sleep = ms => new Promise(r => setTimeout(r, ms));
// si la prueba se atasca (el emulador de GitHub a veces se queda colgado), se guarda lo que haya y se termina
let logsSaved = false;
function finish(why) {
  if (!logsSaved) { try { saveLogs(); } catch {} }
  try {
    if (why) log('\nLA PRUEBA SE CORTÓ: ' + why);
    fs.writeFileSync(`${OUT}/resultado.json`, JSON.stringify(res, null, 1));
    log(`\n${res.filter(r => r.ok).length} de ${res.length} bien`);
  } catch {}
  process.exit(0);
}
// (8.1 final · 104: con todo lo de la 8.1 y la 8.2 ya no llegaba a lo último —la compilada como la que se publica—; 8.2 beta 2: 110, con «Convertir a…», y el job 135;
//  8.2 beta 3: 120, con las tres versiones de cada remix y «Otra versión» de la convertida, y el job 145;
//  8.2 beta 4: lo mismo, con los tres pasos, «Que lo haga Nova» y el retoque por secciones: unos 5 minutos más)
//  8.4 beta 11: la mascota Nova (en el emulador se dibuja sin tarjeta gráfica y va más lento): 145
//  8.4 beta 13: la mascota con «Por turnos» y la conversación (la 229 ya iba por 136): 155, y el job 185
//  8.4 beta 14: la 230 se cortó en «Modo claro» (con la mascota dibujándose sin tarjeta gráfica en Inicio todo el rato, con
//  «Por turnos», todo iba un 20 % más lento): la mascota, apagada hasta su parte; y el karaoke 3.0: 165, y el job 195
setTimeout(() => finish('pasó de 165 minutos'), 165 * 60000).unref();
// 8.4 beta 14 · solo algunas partes (SECCIONES=mascota,conversacion,karaoke…), sobre la recién instalada (sin las versiones
// de antes): para probar enseguida lo nuevo. Sin SECCIONES, la prueba entera de siempre.
const SECCIONES = (process.env.SECCIONES || '').split(',').map(x => x.trim()).filter(Boolean);
// la pantalla en crudo (sin PNG: así se puede comparar aquí mismo, píxel a píxel)
const grab = () => {
  const r = spawnSync('adb', ['exec-out', 'screencap'], { maxBuffer: 64e6 }); const b = r.stdout;
  if (!b || b.length < 16) return null;
  const w = b.readUInt32LE(0), h = b.readUInt32LE(4), hdr = b.length - w * h * 4;
  return hdr === 12 || hdr === 16 ? { w, h, d: b.subarray(hdr) } : null;
};
// cuánto se parecen dos pantallas en un recuadro (en fracciones): por píxel y en bloques de 12 (lo que se ve de lejos)
const vdiff = (A, B, box) => {
  if (!A || !B || A.w !== B.w || A.h !== B.h) return null;
  const x0 = Math.round(box[0] * A.w), y0 = Math.round(box[1] * A.h), x1 = Math.round(box[2] * A.w), y1 = Math.round(box[3] * A.h), BS = 12;
  let s = 0, n = 0, la = 0, lb = 0;
  for (let y = y0; y < y1; y += 2) for (let x = x0; x < x1; x += 2) { const i = (y * A.w + x) * 4; for (let c = 0; c < 3; c++) { s += Math.abs(A.d[i + c] - B.d[i + c]); la += A.d[i + c]; lb += B.d[i + c]; n++; } }
  let sb = 0, nb = 0;
  for (let by = y0; by + BS <= y1; by += BS) for (let bx = x0; bx + BS <= x1; bx += BS) {
    const a = [0, 0, 0], b = [0, 0, 0];
    for (let y = by; y < by + BS; y++) for (let x = bx; x < bx + BS; x++) { const i = (y * A.w + x) * 4; for (let c = 0; c < 3; c++) { a[c] += A.d[i + c]; b[c] += B.d[i + c]; } }
    for (let c = 0; c < 3; c++) sb += Math.abs(a[c] - b[c]) / (BS * BS);
    nb += 3;
  }
  return { px: +(s / n).toFixed(2), blk: +(sb / nb).toFixed(2), luzA: +(la / n).toFixed(1), luzB: +(lb / n).toFixed(1) };
};
function saveLogs() {
  logsSaved = true;
  fs.writeFileSync(`${OUT}/logcat.txt`, adb('logcat -d -v time *:W').split('\n').slice(-6000).join('\n'));
  fs.writeFileSync(`${OUT}/logcat-app.txt`, adb('logcat -d -v time').split('\n').filter(l => /orbita|Orbita|Nova|Media3|MediaSess|AndroidRuntime|Capacitor\/Console|chromium/i.test(l)).slice(-4000).join('\n'));
  fs.writeFileSync(`${OUT}/cierres.txt`, adb('logcat -d -b crash'));
  fs.writeFileSync(`${OUT}/sesion.txt`, session());
}
let adbFails = 0;
const adb = (c, o = {}) => { if (adbFails > 12) finish('el emulador dejó de contestar'); try { const r = execSync('adb ' + c, { encoding: 'utf8', timeout: 45000, stdio: ['ignore', 'pipe', 'pipe'], maxBuffer: 64e6, ...o }); adbFails = 0; return r; } catch (e) { if (e.killed || /ETIMEDOUT|offline|no devices|device '[^']*' not found/.test(String(e.message) + e.stderr)) adbFails++; return 'ERR ' + (e.stdout || '') + (e.stderr || e.message); } };
const sh = c => adb(`shell "${c.replace(/"/g, '\\"')}"`);
// (igual, pero sin que el ordenador toque lo que lleva «$» o «*»: eso, para el móvil)
const shTal = c => adb(`shell '${c.replace(/'/g, `'\\''`)}'`);
let shotN = 0;
const shot = name => { const f = `${OUT}/${String(++shotN).padStart(2, '0')}-${name}.png`; const r = spawnSync('adb', ['exec-out', 'screencap', '-p'], { maxBuffer: 64e6 }); if (r.stdout && r.stdout.length > 1000) fs.writeFileSync(f, r.stdout); return f; };
// (alguna vez el emulador se reinicia solo a mitad —prueba 383—: lo que falle después no es de la app, y se dice al lado)
let encendido = '';
const arranque = () => { const m = String(sh('cat /proc/sys/kernel/random/boot_id')).trim(); return /^[0-9a-f-]{36}$/.test(m) ? m : ''; };
const check = (name, ok, info = '') => { if (ok) encendido ||= arranque(); else if (encendido && arranque() !== encendido) info = '(OJO: el emulador se ha reiniciado solo o no contesta) ' + info; res.push({ name, ok: !!ok, info: String(info).slice(0, 600) }); log((ok ? 'ok    ' : 'FALLA ') + '· ' + name + (info !== '' ? ' · ' + String(info).slice(0, 600) : '')); };
// (8.2 beta 2 · si el teclado de Android se ha quedado abierto, se apunta de quién es y se cierra con «atrás» —con el
//  teclado abierto, «atrás» solo cierra el teclado—. En la prueba 182 tapaba la mitad de abajo del Estudio y sus toques
//  caían en él; Órbita no lo había pedido)
const teclado = () => {
  const w = sh('dumpsys window InputMethod'), d = sh('dumpsys input_method');
  const si = (/isOnScreen=true/.test(w) && /isVisible=true/.test(w)) || /mInputShown=true/.test(d);
  return { si, quien: ((d.match(/mCurFocusedWindowName=[^\n]*/) || d.match(/mCurClient=[^\n]*/) || [''])[0]).trim().slice(0, 220) };
};
const sinTeclado = async (donde) => {
  const t = teclado(); if (!t.si) return false;
  sh('input keyevent KEYCODE_BACK'); await sleep(900);
  log(`  (el teclado estaba abierto ${donde}: ${t.quien || '?'}; cerrado con «atrás»: ${!teclado().si})`);
  return true;
};
// (8.4 beta 14 · un aviso de Android «… no responde» de OTRA app, encima de todo: en la prueba 235 el Pixel Launcher se
//  colgó al arrancar el emulador —antes de que la prueba pida que esos avisos no salgan— y su aviso se quedó encima toda la
//  prueba, así que «atrás» y los toques de verdad iban al aviso y no a Órbita. Se cierra como «Cerrar app» (la app de Android
//  vuelve a abrirse sola). Si la que no responde es Órbita, no se toca: solo se apunta)
const focoAndroid = () => ((sh('dumpsys window | grep -m1 mCurrentFocus').match(/\{[^}]*\}/) || [''])[0]).slice(0, 140);
const sinAvisoAnr = async (donde) => {
  const m = focoAndroid().match(/Application Not Responding: ([\w.:]+)/);
  if (!m) return false;
  if (m[1].split(':')[0] === PKG) { log(`  (¡ÓRBITA NO RESPONDE ${donde}! su aviso de Android está encima)`); return true; }
  sh('am broadcast -a android.intent.action.CLOSE_SYSTEM_DIALOGS'); await sleep(1500);
  log(`  (había un aviso de Android «${m[1]} no responde» encima ${donde}; cerrado: ${!/Application Not Responding/.test(focoAndroid())})`);
  return true;
};

// lo que va diciendo Android, guardado sobre la marcha (si el emulador se cae a mitad, al final ya no se le puede preguntar)
try { const fd = fs.openSync(`${OUT}/logcat-vivo.txt`, 'w'); const lc = spawn('adb', ['logcat', '-v', 'time', '*:W'], { stdio: ['ignore', fd, 'ignore'] }); lc.unref(); } catch {}

// cómo van la memoria del emulador (en el ordenador) y la de la app (y su tarjeta gráfica), cada 20 s, sobre la marcha:
// si el emulador se cae, queda escrito hasta dónde llegó
try {
  const fd1 = fs.openSync(`${OUT}/memoria-emulador.txt`, 'w');
  spawn('sh', ['-c', 'while true; do echo "$(date +%T) $(ps -eo rss=,vsz=,pcpu=,comm= | grep -i qemu | head -n 2 | tr "\\n" " ")"; sleep 20; done'], { stdio: ['ignore', fd1, 'ignore'], detached: true }).unref();
} catch {}
const memApp = () => { try { const fd2 = fs.openSync(`${OUT}/memoria-app.txt`, 'a'); spawn('adb', ['shell', `while true; do date +%T; dumpsys meminfo ${PKG} | grep -E "TOTAL|Native Heap|Graphics|GL mtrack|EGL mtrack|Dalvik Heap" | head -n 8; dumpsys gfxinfo ${PKG} | grep -iE "Total GPU memory|Total CPU memory|Pipeline|Caches" | head -n 6; sleep 20; done`], { stdio: ['ignore', fd2, 'ignore'], detached: true }).unref(); } catch {} };

// ---- el WebView por dentro (Chrome DevTools Protocol)
let ws = null, msgId = 0, cdpFails = 0; const pending = new Map();
function cdpLost() {
  if (++cdpFails < 3) return;
  check('la app sigue abierta y se puede manejar', false, 'arriba: ' + sh('dumpsys activity activities | grep -m1 topResumedActivity').trim().slice(0, 160) + ' · ' + crashText().slice(0, 1200));
  finish('la app dejó de contestar');
}
async function cdpConnect() {
  if (ws) { try { ws.close(); } catch {} ws = null; }
  for (let k = 0; k < 40; k++) {
    const pid = sh(`pidof ${PKG}`).trim().split(/\s+/)[0];
    if (pid && /^\d+$/.test(pid)) {
      adb(`forward tcp:9222 localabstract:webview_devtools_remote_${pid}`);
      try {
        const list = await (await fetch('http://127.0.0.1:9222/json')).json();
        // (6.1 · la página escondida de las pruebas; en las versiones de antes, la vista web de Capacitor)
        const page = list.find(p => p.type === 'page' && /localhost\/index\.html\?pruebas/.test(p.url)) || list.find(p => p.type === 'page' && /localhost|capacitor/.test(p.url) && !/migrar\.html/.test(p.url)) || list.find(p => p.type === 'page' && !/migrar\.html/.test(p.url));
        if (page) {
          ws = new WebSocket(page.webSocketDebuggerUrl);
          await new Promise((ok, no) => { ws.onopen = ok; ws.onerror = () => no(new Error('ws')); });
          ws.onmessage = e => { const m = JSON.parse(e.data); const p = pending.get(m.id); if (p) { pending.delete(m.id); p(m); } };
          return true;
        }
      } catch {}
    }
    await sleep(1500);
  }
  return false;
}
const cdp = (method, params = {}) => new Promise((ok, no) => { const id = ++msgId; pending.set(id, ok); try { ws.send(JSON.stringify({ id, method, params })); } catch (e) { no(e); } setTimeout(() => { if (pending.delete(id)) ok({ error: { message: 'sin respuesta' } }); }, 20000); });
async function js(expr, retry = true) {
  if (!ws || ws.readyState !== 1) { if (!(await cdpConnect())) { cdpLost(); return { __err: 'sin conexión con el WebView' }; } }
  let r;
  try { r = await cdp('Runtime.evaluate', { expression: `(async () => { ${expr} })()`, awaitPromise: true, returnByValue: true }); } catch (e) { r = { error: { message: String(e && e.message || e) } }; }
  if (r.error && retry) {
    log('  (el WebView no contesta: ' + r.error.message + '; reconecto)');
    if ((js.dumps = (js.dumps || 0) + 1) <= 2) {
      try { const pid = sh(`pidof ${PKG}`).trim().split(/\s+/)[0]; if (pid) fs.writeFileSync(`${OUT}/hilos-${js.dumps}.txt`, adb(`shell debuggerd -j ${pid}`).slice(0, 400000)); } catch {}
    }
    if (!(await cdpConnect())) {
      const gone = /not found|no devices|offline|ERR/.test(adb('get-state'));
      if (gone) { check('el emulador sigue encendido (se cerró él solo; la app no se había cerrado)', false, crashText().slice(0, 1500)); finish('el emulador se cerró'); }
      cdpLost();
      return { __err: 'sin conexión con el WebView' };
    }
    cdpFails = 0;
    return js(expr, false);
  }
  if (r.error) return { __err: r.error.message };
  cdpFails = 0;
  if (r.result && r.result.exceptionDetails) return { __err: (r.result.exceptionDetails.exception || {}).description || r.result.exceptionDetails.text };
  return r.result && r.result.result ? r.result.result.value : undefined;
}
// (las versiones de antes, con su parte web) la arranca otra vez con el modo de pruebas y sin sus pantallas de bienvenida
async function webStart(reload, ver = VER) {
  if (!(await cdpConnect())) return false;
  await cdp('Page.enable');
  await cdp('Page.addScriptToEvaluateOnNewDocument', { source: `window.ORBITA_DEBUG = true; try { for (const [k, v] of Object.entries({ onboarded: true, newsSeen: '${ver}', devWelcomeDone: true, intros: false, lastUpdateCheck: Date.now() + 864e5 })) localStorage.setItem('orbita:' + k, JSON.stringify(v)); if (localStorage.getItem('orbita:alarm') == null) localStorage.setItem('orbita:alarm', JSON.stringify({ on: false, h: ${(new Date().getUTCHours() + 6) % 24}, m: 0 })); if (localStorage.getItem('orbita:nativeUi') == null && !localStorage.getItem('pruebaDeFabrica')) localStorage.setItem('orbita:nativeUi', 'false'); } catch (e) {}` });
  if (reload) { await cdp('Page.reload'); await sleep(9000); }
  return true;
}
const session = () => sh('dumpsys media_session');
const sessState = () => { const d = session(); const i = d.indexOf(PKG); if (i < 0) return 'sin sesión'; const part = d.slice(i, i + 3000); const st = (part.match(/state=PlaybackState \{state=(\w+)\((\d+)\)|state=PlaybackState \{state=(\d+)/) || []); const md = (part.match(/metadata: size=\d+, description=([^\n]*)/) || [])[1] || ''; return `estado ${st[1] || st[3] || '?'}${st[2] ? '(' + st[2] + ')' : ''} · activa ${/active=true/.test(part)} · ${md.trim()}`; };
const playing = () => /state=(PLAYING\(3\)|3[,}])/.test((() => { const d = session(); const i = d.indexOf(PKG); return i < 0 ? '' : d.slice(i, i + 3000); })());
const alive = () => /^\d+/.test(sh(`pidof ${PKG}`).trim());
const fgService = () => { const d = sh(`dumpsys activity services ${PKG}`); return /isForeground=true/.test(d) ? 'en primer plano' : /ServiceRecord/.test(d) ? 'servicio sin primer plano' : 'sin servicio'; };
// ---- lo que hay en pantalla según Android (también ve las pantallas nativas de Compose)
function ui(again = 3) {
  // (9.0 · el de antes, fuera: con la pantalla moviéndose sin parar, Android a veces se rinde y se leía el de otra pantalla)
  sh('rm -f /sdcard/ui.xml; uiautomator dump /sdcard/ui.xml');
  const x = sh('cat /sdcard/ui.xml'), out = [];
  if (again > 1 && !x.includes('<node')) return ui(again - 1);
  // el emulador de pruebas va justo: si sale «tal app no responde» (del sistema, no de Órbita), «Esperar» y se mira otra vez
  if (again > 0 && /isn&apos;t responding|isn't responding|no responde/.test(x)) { const m = x.match(/text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"/); log('  (aviso del sistema del emulador: ' + (x.match(/text="([^"]*respond[^"]*)"/) || [])[1] + ')'); if (m) sh(`input tap ${(+m[1] + +m[3]) / 2} ${(+m[2] + +m[4]) / 2}`); else sh('input keyevent KEYCODE_ENTER'); execSync('sleep 2'); return ui(again - 1); }
  ui.last = x;
  const inWeb = [];
  for (const m of x.matchAll(/<node [^>]*?(\/?)>|<\/node>/g)) {
    if (m[0] === '</node>') { inWeb.pop(); continue; }
    const g = k => { const r = m[0].match(new RegExp(' ' + k + '="([^"]*)"')); return r ? r[1].replace(/&amp;/g, '&').replace(/&quot;/g, '"').replace(/&#(\d+);/g, (_, n) => String.fromCodePoint(+n)) : ''; };
    const b = (g('bounds').match(/\d+/g) || []).map(Number), cls = g('class');
    const web = !!inWeb[inWeb.length - 1] || cls === 'android.webkit.WebView';
    if (b.length === 4) out.push({ text: g('text'), desc: g('content-desc'), cls, b, web, id: g('resource-id') });
    if (!m[1]) inWeb.push(web);
  }
  return out;
}
const find = (nodes, text) => nodes.find(n => n.text === text) || nodes.find(n => n.text.startsWith(text));
const center = n => [Math.round((n.b[0] + n.b[2]) / 2), Math.round((n.b[1] + n.b[3]) / 2)];
const tap = (x, y) => sh(`input tap ${Math.round(x)} ${Math.round(y)}`);
// cómo ha ido la última animación al abrir, del registro de Android: sus tiempos y, detrás, lo que hizo (9.0: «estreno»)
const leeEntrada = () => {
  const t = adb('logcat -d -v brief -s Orbita:I').split('\n').filter(x => x.includes('entrada {')).pop() || '';
  try { const x = t.slice(t.indexOf('{')), k = x.indexOf('} {'), r = JSON.parse(k < 0 ? x : x.slice(0, k + 1)); if (k >= 0) r.estreno = JSON.parse(x.slice(k + 2)); return r; } catch (e) { return null; }
};
// (lee un png de la pantalla: RGBA de 8 bits, sin entrelazar)
const pngLee = (file) => {
  const b = fs.readFileSync(file); let o = 8, w = 0, h = 0, ct = 6; const idat = [];
  while (o < b.length) { const n = b.readUInt32BE(o), ty = b.toString('ascii', o + 4, o + 8), d = b.subarray(o + 8, o + 8 + n); if (ty === 'IHDR') { w = d.readUInt32BE(0); h = d.readUInt32BE(4); ct = d[9]; } else if (ty === 'IDAT') idat.push(d); else if (ty === 'IEND') break; o += 12 + n; }
  const bpp = ct === 6 ? 4 : 3, st = w * bpp, raw = zlib.inflateSync(Buffer.concat(idat)), px = Buffer.alloc(st * h);
  for (let y = 0; y < h; y++) { const f = raw[y * (st + 1)], src = y * (st + 1) + 1, dst = y * st;
    for (let x = 0; x < st; x++) { const a = x >= bpp ? px[dst + x - bpp] : 0, up = y ? px[dst - st + x] : 0, c = y && x >= bpp ? px[dst - st + x - bpp] : 0; let v = raw[src + x];
      if (f === 1) v += a; else if (f === 2) v += up; else if (f === 3) v += (a + up) >> 1; else if (f === 4) { const p = a + up - c, pa = Math.abs(p - a), pb = Math.abs(p - up), pc = Math.abs(p - c); v += pa <= pb && pa <= pc ? a : pb <= pc ? up : c; }
      px[dst + x] = v & 255; } }
  return { w, h, at: (x, y) => { const i = y * st + x * bpp; return [px[i], px[i + 1], px[i + 2]]; } };
};
// (9.0) la hora grande de la franja de y0 a y1 (clara, sobre un fondo oscuro): sus cifras, de izquierda a derecha. Entera si la última es tan alta como las demás (cortada acaba en «…»: tres puntos abajo)
const horaEntera = (file, y0, y1) => { try { const p = pngLee(file), g = []; let c = null; for (let x = 0; x < p.w; x++) { let a = -1, b = -1; for (let y = Math.round(y0); y < Math.min(p.h, y1); y++) { const [r, v, z] = p.at(x, y); if (Math.max(r, v, z) > 190) { if (a < 0) a = y; b = y; } } if (a >= 0) { if (!c) g.push(c = { x0: x, a, b }); c.x1 = x; c.a = Math.min(c.a, a); c.b = Math.max(c.b, b); } else c = null; } const alto = g.map(k => k.b - k.a + 1), mx = Math.max(...alto); return { ok: g.length >= 3 && alto[alto.length - 1] > mx * 0.75 && g[0].x0 > 20 && g[g.length - 1].x1 < p.w - 20, alto, de: g[0].x0, a: g[g.length - 1].x1 }; } catch (e) { return { ok: false, err: String(e.message || e) }; } };
// (8.4 beta 15) lo que varía una franja de la pantalla (de y0 a y1, en px): un color liso da casi 0
const variaFranja = (file, y0, y1) => { try { const p = pngLee(file); let n = 0, m = 0, m2 = 0; for (let y = Math.max(0, Math.round(y0)); y < Math.min(p.h, y1); y += 2) for (let x = 0; x < p.w; x += 2) { const [r, g, b] = p.at(x, y); const v = (r + g + b) / 3; n++; m += v; m2 += v * v; } if (!n) return -1; m /= n; return Math.round(Math.sqrt(Math.max(0, m2 / n - m * m)) * 10) / 10; } catch (e) { return -2; } };
// (9.0 beta 5 · lo que cambia el color, de media, de un lado a otro de la raya y: deslizando una pestaña, si lo oscuro de su título empieza donde ella y no detrás de la hora, se ve el corte)
const corteEn = (file, y) => { try { const p = pngLee(file); let s = 0, n = 0; for (let x = 20; x < p.w; x += 20) { const a = p.at(x, y - 4), b = p.at(x, y + 4); s += Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) + Math.abs(a[2] - b[2]); n++; } return Math.round(s / n * 10) / 10; } catch (e) { return -1; } };
async function tapText(text, wait = 1200) { const n = find(ui(), text); if (!n) { log('  (no encuentro en pantalla: ' + text + ')'); return false; } tap(...center(n)); await sleep(wait); return true; }
const titlesOnScreen = nodes => nodes.filter(n => SONGS.includes(n.text)).sort((a, b) => a.b[1] - b.b[1]).map(n => n.text);
const SONGS = ['Luz de las siete', 'Faros', 'Pulso', 'Marea lenta', 'Viernes 23:59', 'Domingo', 'Andén 3', 'Lámpara de escritorio'];
const gfx = () => { const d = adb(`shell dumpsys gfxinfo ${PKG}`); const t = (d.match(/Total frames rendered: (\d+)/) || [])[1], j = (d.match(/Janky frames: (\d+) \(([\d.]+)%\)/) || []), p90 = (d.match(/90th percentile: (\d+)ms/) || [])[1], p99 = (d.match(/99th percentile: (\d+)ms/) || [])[1]; return `${t} fotogramas · lentos ${j[1]} (${j[2]} %) · p90 ${p90} ms · p99 ${p99} ms`; };

// los cierres por error DE ÓRBITA (las herramientas del propio emulador, como la que mira la pantalla, también se caen a veces: no cuentan)
const crashText = () => {
  const blocks = []; let cur = null;
  for (const l of adb('logcat -d -b crash').split('\n')) { if (/FATAL EXCEPTION|\*\*\* \*\*\* \*\*\*|beginning of crash/.test(l)) { cur = []; blocks.push(cur); } if (cur) cur.push(l); }
  return blocks.map(b => b.join('\n')).filter(b => b.includes(PKG)).join('\n');
};
const crashes = () => (crashText() ? 1 : 0);

try {
  // ---- música de prueba
  fs.mkdirSync('musica', { recursive: true });
  const songs = [['Luz de las siete', 'Kora', 'Amanecer', 220], ['Faros', 'Banda Sur', 'Costa', 277], ['Pulso', 'Kora', 'Amanecer', 330], ['Marea lenta', 'Los Rayos', 'Mar', 196], ['Viernes 23:59', 'Neón Norte', 'Ciudad', 392], ['Domingo', 'Aurora Sur', 'Casa', 262]];
  songs.forEach(([t, a, al, f], i) => execSync(`ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=${f}:duration=40" -f lavfi -i "sine=frequency=${f * 1.5}:duration=40" -filter_complex "[0][1]amix=inputs=2,tremolo=f=2:d=0.7,volume=0.5" -ac 2 -ar 44100 -b:a 128k -metadata title="${t}" -metadata artist="${a}" -metadata album="${al}" musica/c${i + 1}.mp3`));
  // dos de ellas llevan portada dentro (para probar las portadas en la lista)
  for (const [i, col] of [[1, '0x1e90ff'], [4, '0xff7a18']]) {
    execSync(`ffmpeg -loglevel error -y -f lavfi -i "testsrc2=s=600x600:r=1" -frames:v 1 -vf "drawbox=x=0:y=0:w=600:h=600:color=${col}@0.55:t=fill" musica/p${i}.png`);
    execSync(`ffmpeg -loglevel error -y -i musica/c${i}.mp3 -i musica/p${i}.png -map 0:a -map 1:v -c:a copy -c:v mjpeg -id3v2_version 3 -metadata:s:v title="Album cover" -metadata:s:v comment="Cover (front)" -disposition:v attached_pic musica/k${i}.mp3`);
    fs.renameSync(`musica/k${i}.mp3`, `musica/c${i}.mp3`);
  }
  // (recién encendido, el emulador puede no tener aún puesta su memoria: lo que se le pasa entonces desaparece al ponerla. Se le pasa
  //  de nuevo lo que falte, hasta que estén todas donde Android las busca)
  const lleva = async () => { for (let k = 0; k < 12; k++) { const hay = sh('ls /storage/emulated/0/Music'), falta = songs.map((_, i) => `c${i + 1}.mp3`).filter(c => !hay.includes(c)); if (!falta.length) return true; if (k) await sleep(3000); sh('mkdir -p /sdcard/Music'); for (const c of falta) adb(`push musica/${c} /sdcard/Music/${c}`); } return false; };
  await lleva();
  sh('content call --uri content://media --method scan_volume --arg external_primary');
  for (let i = 1; i <= songs.length; i++) sh(`am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/c${i}.mp3`);
  await sleep(4000);
  // (a veces el emulador tarda en apuntar alguna canción: se le vuelve a pedir hasta que estén todas)
  const inStore = () => sh('content query --uri content://media/external/audio/media --projection title').split('\n').filter(l => /title=/.test(l)).length;
  for (let k = 0; k < 6 && inStore() < songs.length; k++) { await lleva(); sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(5000); }
  if (inStore() < songs.length) {
    log('  (el emulador no apunta las canciones: se reinicia su almacén de música y se vuelve a pedir)');
    for (const pk of ['com.google.android.providers.media.module', 'com.android.providers.media.module']) sh(`am force-stop ${pk}`);
    await sleep(3000);
    for (let k = 0; k < 8 && inStore() < songs.length; k++) { await lleva(); sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(6000); }
  }
  log('música en el emulador:', inStore(), 'canciones');

  // que los avisos de «no responde» del propio emulador no tapen la pantalla
  sh('settings put global hide_error_dialogs 1'); sh('settings put secure anr_show_background 0');
  // (y el que ya estuviera encima de antes —del arranque del emulador— se cierra)
  await sinAvisoAnr('al empezar la prueba');
  // ================= 5.4 · Órbita sin la parte web =================
  const APK = 'android/app/build/outputs/apk/debug/app-debug.apk';
  // las versiones publicadas (las de GitHub tal cual; solo firmadas con la clave de las pruebas y con la depuración del
  // WebView encendida, para poder ponerles datos por dentro): la 3.9, la que tiene todo el mundo, y la 5.3, la última beta
  const OLD = [['3.9', 'pruebas-antes/v3.9.38.apk'], ['5.3', 'pruebas-antes/v5.3.56.apk']];
  const NI = `return await Capacitor.Plugins.OrbitaUi.natInfo();`;
  const until = async (expr, ms = 8000) => { const t0 = Date.now(); while (Date.now() - t0 < ms) { if (await js(expr) === true) return true; await sleep(500); } return false; };
  const grants = () => { for (const p of ['READ_MEDIA_AUDIO', 'POST_NOTIFICATIONS']) sh(`pm grant ${PKG} android.permission.${p}`); sh(`pm revoke ${PKG} android.permission.RECORD_AUDIO`); };
  // (la memoria de la app, en MB —PSS—, y cuánto tarda en salir su primer fotograma)
  const pss = () => { const d = sh(`dumpsys meminfo ${PKG}`); const m = d.match(/TOTAL PSS:\s+(\d+)/) || d.match(/\n\s*TOTAL\s+(\d+)/); return m ? Math.round(+m[1] / 1024) : -1; };
  const startW = () => { const st = sh(`am start -W -n ${PKG}/.MainActivity`); return +((st.match(/TotalTime: (\d+)/) || [])[1] || -1); };
  const meter = { };
  const U = (type, o = {}) => js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: '${type}', o: ${JSON.stringify(o)} }); return 1;`).catch(() => null);
  // 9.0 · dónde está algo (lo dice Android, en píxeles de la pantalla), y tocarlo de verdad en cuanto se ve y está quieto
  const medio = r => r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null;
  const sitio9 = async id => { const s = await js(NI).catch(() => null); return s && s.rects && s.rects[id] || null; };
  const seVe = r => !!r && r[2] > 8 && r[3] > 8 && medio(r)[1] > 70 && medio(r)[1] < 2330 && medio(r)[0] > 4 && medio(r)[0] < 1076;
  // (lo de una pantalla que ha quedado debajo de la barra de abajo está en su sitio, pero al tocarlo se tocaría la barra)
  const bajoLaBarra = async (id, r) => { if (/^(tab|bar|dock)/.test(id)) return false; const s = await js(NI).catch(() => null); const R = (s || {}).rects || {}, b = R['bar-cancion'] || R['bar-track']; return !!r && !!b && !(s.dos && s.dos.on) && (s.wins || []).length === 0 && medio(r)[1] > b[1] - 12; };
  const toca = async (id, ms = 6000) => {
    if (await bajoLaBarra(id, await sitio9(id))) { sh('input swipe 540 1500 540 1150 600'); await sleep(1300); }
    // (el tiempo, desde aquí, y dos intentos por lo menos: el emulador puede tardar más de un segundo en cada respuesta)
    const t = Date.now();
    for (let q = 0; q < 2 || Date.now() - t < ms; q++) {
      const a = await sitio9(id);
      if (seVe(a)) { await sleep(250); const b = await sitio9(id); if (seVe(b) && Math.abs(a[0] - b[0]) + Math.abs(a[1] - b[1]) < 6) { tap(...medio(b)); return true; } }
      await sleep(300);
    }
    return false;
  };
  // 9.0 beta 4 · el Estudio es una lista larga en la que solo está hecho lo que se ve: baja (y, si se acaba, sube) hasta dejar «id» a «top» puntos de
  // arriba. Con el dedo por el borde de la derecha: un poco más adentro están las asas, y moverían su trozo. (La lista de una hoja, solo hacia abajo:
  // arriba del todo, seguir bajando el dedo la cerraría)
  const enLista = async (id, top = 420, lista = 'cab-lista', x = 1066) => {
    let baja = true, antes = '';
    for (let k = 0; k < 22; k++) {
      const R = ((await js(NI).catch(() => null)) || {}).rects || {}, L = R[lista], r = R[id]; if (!L) return false;
      const a = Math.max(150, L[1] + 40), b = Math.min(2300, L[1] + L[3] - 40), cabe = b - a;
      const ve = Object.keys(R).filter(n => n !== lista && R[n][1] >= L[1] && R[n][1] < L[1] + L[3]).sort().map(n => n + Math.round(R[n][1] / 8)).join(), quieta = ve === antes; antes = ve;
      let d = r ? Math.round(r[1] - top) : 0;
      if (r && Math.abs(d) < 110) return true;
      // (en una punta de la lista ya no puede ir más allá: si se ve, vale)
      if (r && quieta) return seVe(r);
      if (!r) { if (quieta) { if (!baja || lista !== 'cab-lista') return false; baja = false; } d = (baja ? 1 : -1) * 900; }
      d = Math.sign(d) * Math.min(Math.abs(d), cabe);
      sh(`input swipe ${x} ${d > 0 ? b : a} ${x} ${(d > 0 ? b : a) - d} 900`); await sleep(1100);
    }
    return false;
  };
  // (un archivo de musica/ se comparte con Órbita, como desde cualquier otra app: al teléfono, a su almacén de música y «Compartir». Dice si ha entrado)
  const comparte = async (archivo, titulo) => {
    sh('mkdir -p /sdcard/Download'); adb(`push musica/${archivo} /sdcard/Download/${archivo}`);
    sh(`am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Download/${archivo}`);
    let id = null;
    for (let k = 0; k < 6 && !id; k++) {
      id = (sh('content query --uri content://media/external/audio/media --projection _id:title').match(new RegExp(`_id=(\\d+), title=${titulo}(?:\\s|$)`)) || [])[1];
      if (!id) { sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(4000); }
    }
    if (!id) return false;
    const own = (await js(NI)).own;
    sh(`am start -a android.intent.action.SEND -t audio/mpeg --eu android.intent.extra.STREAM content://media/external/audio/media/${id} --grant-read-uri-permission -n ${PKG}/.MainActivity`);
    const ok = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.own >= ${own + 1};`, 30000); await sleep(1500);
    // (si ya lo había visto en el teléfono, entra sin sumar una más)
    return ok || !!((((await js(NI)) || {}).nueve || {}).ids || {})[titulo];
  };
  // (la hoja del remix, solo hacia arriba: hacia abajo se cierra)
  const enHoja = async (id, top = 900) => {
    for (let k = 0; k < 6; k++) { const r = await sitio9(id); if (!r) return false; const d = Math.round(r[1] - top); if (d < 120) return true; sh(`input swipe 540 1900 540 ${1900 - Math.min(1100, d)} 900`); await sleep(1100); }
    return true;
  };
  // (9.0 beta 5 · escribir con el teclado de verdad: en el emulador cada tecla puede tardar dos o tres segundos en llegar, así que se espera a que esté todo)
  //  (y luego se mira otra vez: si ya estaba todo y falta algo, es que el campo se ha cerrado solo mientras se escribía)
  //  (de tres en tres letras: «input text» las manda todas con la hora de la primera, y Android tira las que llevan más de diez segundos esperando)
  const escribe = async (texto, donde, ms = 60000) => {
    const esta = (t, ms) => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.${donde} === ${JSON.stringify(t)};`, ms);
    for (let k = 0; k < texto.length; k += 3) {
      const va = texto.slice(0, k + 3); adb(`shell "input text ${texto.slice(k, k + 3).replace(/ /g, '%s')}"`, { timeout: 60000 });
      if (!await esta(va, ms)) { log(`  (escribiendo «${texto}» se ha quedado en «${va}»)`); return false; }
    }
    await sleep(1500); const v = await js(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return String(s.${donde});`).catch(() => texto);
    if (v !== texto) log(`  OJO: «${texto}» ya estaba escrito y ha quedado «${v}»`);
    return v === texto;
  };
  // (un dedo que llega entero: con la app ocupada, «input swipe» espera a que atienda el primer toque, para entonces se le ha pasado el tiempo y lo levanta sin
  //  haberlo movido. Aquí cada movimiento va por su cuenta y espera a que la app lo haya atendido)
  const dedo = (x1, y1, x2, y2, n = 8) => { const va = (q, k) => `input motionevent ${q} ${Math.round(x1 + (x2 - x1) * k / n)} ${Math.round(y1 + (y2 - y1) * k / n)}`; sh([va('DOWN', 0), ...[...Array(n)].map((_, i) => va('MOVE', i + 1)), va('UP', n)].join('; ')); };
  // (9.0 beta 5 · una opción del menú «⋮» de una canción: la hoja se desliza si no cabe entera)
  const delMenu = async id => {
    for (let k = 0; k < 6; k++) {
      const s = (await js(NI).catch(() => null)) || {}, r = (s.wins || []).includes('more') ? (s.rects || {})[id] : null;
      if (!r) { await sleep(600); continue; }
      if (r[1] + r[3] < 2300) return toca(id);
      sh('input swipe 540 1900 540 1250 700'); await sleep(1000);
    }
    return false;
  };
  // (el número con el que empieza un texto: «1.204 canciones · 3 h» → 1204)
  const numero = t => +(((String(t || '').match(/^\s*([\d.]+)/) || [])[1] || '0').replace(/\./g, ''));
  // (el Estudio, listo: abierto, sin nada a medias y con su remix montado)
  const CABINA = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`;
  // (una tarjeta, por su título, arriba a la izquierda: en medio puede haber mandos)
  const tocaTitulo = async (id, ms = 6000) => {
    const t = Date.now();
    while (Date.now() - t < ms) {
      const a = await sitio9(id);
      if (a && a[2] > 8 && a[1] > 140 && a[1] < 2000) { await sleep(250); const b = await sitio9(id); if (b && Math.abs(a[1] - b[1]) < 6) { tap(b[0] + b[2] * .3, b[1] + 64); return true; } }
      await sleep(300);
    }
    return false;
  };
  // 9.0 · «Ajustes» son siete apartados: abre uno y baja hasta lo que se busca (a «desde» puntos de arriba)
  const bajaAj = y => js(`return await Capacitor.Plugins.OrbitaUi.natScroll({ name: 'ajustes', y: ${Math.max(0, Math.round(y))} });`).catch(e => ({ err: String(e) }));
  const ajusta = async (sec, ancla = '', desde = 130) => {
    await U('ajustesAbre', { sec });
    const ok = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'ajustes' && s.ajSec === ${JSON.stringify(sec)} && s.ajListo === true;`, 20000);
    await sleep(700);
    const p = ((await js(NI).catch(() => null)) || {}).ajPos || {};
    if (ancla && p[ancla] !== undefined) { await bajaAj(p[ancla] - desde); await sleep(1100); }
    return { ok, y: ancla ? p[ancla] : 0, p };
  };
  const SIETE = ['asp', 'nov', 'son', 'des', 'ini', 'cop', 'app'];
  // (sin nada abierto encima)
  const despeja = async () => { for (const w of (((await js(NI).catch(() => null)) || {}).wins || [])) { await U(w === 'np' ? 'np-close' : 'winClose', { id: w }); await sleep(900); } };
  // (lo que se ve de un recuadro de «Ajustes», aunque sea más alto que la pantalla: hasta «n» fotos bajando)
  const recorreAj = async (nombre, n = 9) => {
    let y = 0, max = 0, k = 1;
    for (; k <= n; k++) { const r = await bajaAj(y); await sleep(900); shot(`${nombre}-${k}`); max = r && r.max || 0; if (!r || r.err || r.y >= max - 1) break; y = r.y + 620; }
    return { fotos: k, max: Math.round(max) };
  };

  // ---- lo de cada clase, en la parte web de una versión de antes (como lo guardaba ella): una canción importada con su
  //      audio (40 s) y sus dos portadas, una grabación de «Tu voz», una letra, un deseo, un análisis con números de los de
  //      «Float32Array», unas cuantas escuchas de los últimos días (para «Tú», «Para ti hoy», las listas de Nova y «Tu año») y
  //      un ajuste con letras raras
  const SEED = `
    const o = window.__orbita, dev = o.state.tracks.filter(t => t.dev).slice(0, 6);
    const db = await new Promise((res, rej) => { const r = indexedDB.open('orbita'); r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
    const wav = n => { const sr = 8000, b = new ArrayBuffer(44 + n * 2), v = new DataView(b); const w = (o, s) => { for (let i = 0; i < s.length; i++) v.setUint8(o + i, s.charCodeAt(i)); };
      w(0, 'RIFF'); v.setUint32(4, 36 + n * 2, true); w(8, 'WAVE'); w(12, 'fmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true); v.setUint32(24, sr, true); v.setUint32(28, sr * 2, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true); w(36, 'data'); v.setUint32(40, n * 2, true);
      for (let i = 0; i < n; i++) v.setInt16(44 + i * 2, Math.round(8000 * Math.sin(i / 7)), true); return b; };
    const img = async c => { const cv = new OffscreenCanvas(64, 64), g = cv.getContext('2d'); g.fillStyle = c; g.fillRect(0, 0, 64, 64); g.fillStyle = '#fff'; g.fillRect(8, 8, 20, 20); return await cv.convertToBlob({ type: 'image/png' }); };
    const put = async (s, v, k) => { const t = db.transaction(s, 'readwrite'); k === undefined ? t.objectStore(s).put(v) : t.objectStore(s).put(v, k); await new Promise((res, rej) => { t.oncomplete = res; t.onerror = () => rej(t.error); }); };
    const names = [...db.objectStoreNames], now = Date.now();
    if (names.includes('tracks')) await put('tracks', { id: 'prueba-imp-1', title: 'Prueba importada ñ', artist: 'Órbita · prueba', album: '', duration: 40, addedAt: now, liked: true, plays: 2, cover: await img('#c0f'), thumb: await img('#0cf'), mine: true, hours: Array.from({ length: 24 }, (_, i) => i % 3) });
    if (names.includes('audio')) await put('audio', new File([wav(320000)], 'prueba ñ.wav', { type: 'audio/wav', lastModified: 1700000000000 }), 'prueba-imp-1');
    if (names.includes('voice')) await put('voice', { id: 'prueba-voz-1', slot: 'saludo', name: 'Hola', createdAt: now, blob: new Blob([wav(8000)], { type: 'audio/wav' }) });
    if (names.includes('lyrics')) await put('lyrics', { id: 'prueba-imp-1', text: '[00:01.00] Hola 😀', src: 'manual', at: now });
    if (names.includes('wishlist')) await put('wishlist', { id: 'prueba-deseo-1', title: 'Una que quiero', artist: 'Alguien', at: now });
    if (names.includes('analysis')) await put('analysis', { id: 'prueba-imp-1', v: 4, bpm: 120.5, grid: new Float32Array([0.5, 1, 1.5, 0.1]), gain: -3.2 });
    let ev = 0;
    if (names.includes('events')) {
      for (let i = 0; i < 3; i++) { await put('events', { ts: now + i, id: 'prueba-imp-1', sec: 3, pct: 1, skip: false, hour: 12, dow: 1, src: 'library', title: 'Prueba importada ñ', artist: 'Órbita · prueba' }); ev++; }
      if (dev.length) await new Promise((res, rej) => { const tx = db.transaction('events', 'readwrite'), st = tx.objectStore('events');
        for (let i = 0; i < 64; i++) { const t = dev[(i * 5) % dev.length], at = Math.round(now - 3.6e5 - i * 6.7 * 3.6e6), dt = new Date(at), skip = i % 9 === 4;
          st.add({ ts: at, id: t.id, sec: skip ? 7 : 95 + (i % 5) * 20, pct: skip ? 0.04 : 1, skip, hour: dt.getHours(), dow: dt.getDay(), src: 'library', title: t.title, artist: t.artist, net: false }); ev++; }
        tx.oncomplete = res; tx.onerror = () => rej(tx.error); });
    }
    localStorage.setItem('orbita:pruebaMigra', JSON.stringify({ a: 1, b: [1, 2, 3], c: 'ñ€😀', d: null }));
    db.close();
    return { names, version: db.version, dev: dev.length, ev };`;

  // ---- lo de la parte web (lo que dejó la versión de antes) y lo de Android, en la misma forma: cada archivo por su
  //      tamaño, tipo y huella. Todo lo de antes tiene que estar en Android tal cual; Android puede tener más (lo suyo).
  const CANON = `
    const sort = v => Array.isArray(v) ? v.map(sort) : v && typeof v === 'object' ? Object.keys(v).sort().reduce((o, k) => (o[k] = sort(v[k]), o), {}) : v;
    const hex = b => [...new Uint8Array(b)].map(x => x.toString(16).padStart(2, '0')).join('');
    const TYPED = ['Int8Array', 'Uint8Array', 'Uint8ClampedArray', 'Int16Array', 'Uint16Array', 'Int32Array', 'Uint32Array', 'Float32Array', 'Float64Array'];
    const webWalk = async v => {
      if (v instanceof Blob) { const o = { $blob: '*', type: v.type || '', size: v.size, sha: hex(await crypto.subtle.digest('SHA-256', await v.arrayBuffer())) }; if (v instanceof File) { o.name = v.name; o.lastModified = v.lastModified; } return o; }
      if (Array.isArray(v)) { const a = []; for (const x of v) a.push(await webWalk(x)); return a; }
      if (v && typeof v === 'object') {
        if (v instanceof Date) return { $date: v.getTime() };
        if (v instanceof ArrayBuffer) return { $typed: 'ArrayBuffer', v: Array.from(new Uint8Array(v)) };
        if (v instanceof DataView) return { $typed: 'DataView', v: Array.from(new Uint8Array(v.buffer, v.byteOffset, v.byteLength)) };
        if (ArrayBuffer.isView(v)) return { $typed: TYPED.find(t => v instanceof window[t]) || 'Uint8Array', v: Array.from(v) };
        if (v instanceof Map) return { $map: await webWalk([...v.entries()]) };
        if (v instanceof Set) return { $set: await webWalk([...v.values()]) };
        const o = {}; for (const k of Object.keys(v)) { if (v[k] !== undefined && typeof v[k] !== 'function') o[k] = await webWalk(v[k]); } return o;
      }
      if (typeof v === 'number' && !isFinite(v)) return { $num: String(v) };
      return v;
    };
    const P = Capacitor.Plugins.OrbitaUi, hashes = {};
    const natWalk = async v => {
      if (Array.isArray(v)) { const a = []; for (const x of v) a.push(await natWalk(x)); return a; }
      if (v && typeof v === 'object') {
        if (typeof v.$blob === 'string') { const h = hashes[v.$blob] || (hashes[v.$blob] = await P.dataDump({ kind: 'hash', rel: v.$blob })); const o = { ...v, $blob: '*', sha: h.sha }; if (h.size !== v.size) o.sizeEnDisco = h.size; return o; }
        const o = {}; for (const k of Object.keys(v)) o[k] = await natWalk(v[k]); return o;
      }
      return v;
    };`;
  const BOTH = `${CANON}
    const dbs = indexedDB.databases ? await indexedDB.databases() : [{ name: 'orbita' }];
    const db = dbs.some(d => d && d.name === 'orbita') ? await new Promise((res, rej) => { const r = indexedDB.open('orbita'); r.onupgradeneeded = () => { try { r.transaction.abort(); } catch (e) {} }; r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); }) : null;
    const req = r => new Promise((res, rej) => { r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
    const web = { kv: {}, stores: {}, events: [] }, nat = { kv: {}, stores: {}, events: [] };
    for (let i = 0; i < localStorage.length; i++) { const k = localStorage.key(i); if (k && k.startsWith('orbita:')) web.kv[k.slice(7)] = localStorage.getItem(k); }
    if (db) for (const s of db.objectStoreNames) {
      const t = db.transaction(s), os = t.objectStore(s); const [keys, vals] = await Promise.all([req(os.getAllKeys()), req(os.getAll())]);
      const list = []; for (let i = 0; i < keys.length; i++) list.push([keys[i], JSON.stringify(sort(await webWalk(vals[i])))]);
      if (s === 'events') web.events = list; else web.stores[s] = list;
    }
    if (db) db.close();
    for (const [k, v] of (await P.dataDump({ kind: 'kv' })).items) if (!k.startsWith('_')) nat.kv[k] = v;
    for (const s of Object.keys(web.stores)) {
      const list = []; let after = null;
      while (true) { const r = await P.dataDump({ kind: 'rec', store: s, after, limit: 300 }); for (const [k, v] of r.items) list.push([k, JSON.stringify(sort(await natWalk(JSON.parse(v))))]); if (r.items.length < 300) break; after = r.items[r.items.length - 1][0]; }
      nat.stores[s] = list;
    }
    { let after = 0; while (true) { const r = await P.dataDump({ kind: 'ev', after, limit: 2000 }); for (const [n, v] of r.items) nat.events.push([n, JSON.stringify(sort(await natWalk(JSON.parse(v))))]); if (r.items.length < 2000) break; after = r.items[r.items.length - 1][0]; } }
    return { web, nat };`;
  // (lo que Android reescribe solo al abrirse y mientras está abierta: la sesión, lo nuevo ya visto, la última vez que
  //  miró si hay versión nueva…; y el análisis de cómo suena cada canción, que puede rehacer)
  const VOLATIL = new Set(['diag', 'session', 'naSeq', 'baseOpen', 'nuiOpen', 'brainOpen', 'earOpen', 'vizOpen', 'lyOpen', 'ytOpen', 'lastUpdateCheck', 'recAt', 'brainAt', 'newsSeen', 'onboarded',
    'recSeen', 'recList', 'recBanA', 'dzArt', 'lastView',
    // (8.1 · «Para ti hoy» elige por tu gusto: la mezcla del día que hizo la versión de antes se rehace al abrir)
    'daily']);
  const compareData = async () => {
    const both = await js(BOTH);
    const W = both && both.web, N = both && both.nat, bad = [], moved = [], extra = [];
    if (!W || !N) { bad.push('sin datos para comparar: ' + JSON.stringify(both).slice(0, 300)); return { bad, moved, extra, n: null }; }
    for (const k of Object.keys(W.kv)) { if (!(k in N.kv)) bad.push('falta el ajuste ' + k); else if (N.kv[k] !== W.kv[k]) (VOLATIL.has(k) ? moved : bad).push('ajuste ' + k + (VOLATIL.has(k) ? '' : ' · antes ' + W.kv[k].slice(0, 120) + ' · android ' + N.kv[k].slice(0, 120))); }
    for (const k of Object.keys(N.kv)) if (!(k in W.kv)) extra.push(k);
    for (const s of Object.keys(W.stores)) {
      const wm = new Map(W.stores[s].map(([k, v]) => [typeof k === 'string' ? k : '#' + JSON.stringify(k), v])), nm = new Map(N.stores[s].map(([k, v]) => [k, v]));
      // (6.2 · una canción que el motor de antes oyó con la app dormida justo antes de actualizar: Android le suma esa
      //  escucha al abrir y la vuelve a guardar; eso es lo correcto. Solo se aceptan esos contadores y las claves vacías)
      //  (y si la de antes no había acabado de mirar las portadas de la música del móvil, Android sigue por donde iba)
      const COUNT = new Set(['plays', 'lastPlayed', 'prevPlayed', 'listenSec', 'hours', 'skips', 'artChecked']);
      const sameBut = (a, b) => { try { const f = x => { const o = JSON.parse(x); for (const q of Object.keys(o)) if (o[q] === null || COUNT.has(q)) delete o[q]; return JSON.stringify(o); }; return f(a) === f(b); } catch (e) { return false; } };
      for (const [k, v] of wm) { if (!nm.has(k)) bad.push(s + ': falta ' + k); else if (nm.get(k) !== v) (s === 'analysis' || (s === 'tracks' && sameBut(v, nm.get(k))) ? moved : bad).push(s + ': distinto ' + k + (s === 'analysis' ? '' : s === 'tracks' && sameBut(v, nm.get(k)) ? ' (una escucha más)' : ' · antes ' + v.slice(0, 160) + ' · android ' + nm.get(k).slice(0, 160))); }
      if (nm.size > wm.size) extra.push(s + ' +' + (nm.size - wm.size));
    }
    if (N.events.length < W.events.length) bad.push('escuchas: ' + W.events.length + ' antes, ' + N.events.length + ' en Android');
    for (let i = 0; i < Math.min(W.events.length, N.events.length); i++) if (W.events[i][1] !== N.events[i][1]) { bad.push('escucha ' + i + ' distinta · antes ' + W.events[i][1].slice(0, 160) + ' · android ' + N.events[i][1].slice(0, 160)); break; }
    const n = { ajustes: Object.keys(W.kv).length, almacenes: Object.fromEntries(Object.entries(W.stores).map(([s, l]) => [s, l.length])), escuchas: W.events.length,
      archivos: Object.values(W.stores).flat().filter(([, v]) => v.includes('"$blob"')).length };
    return { bad, moved, extra, n };
  };

  // ================= 1 · recién instalada (quien la instala por primera vez) =================
  const OCHO = ['gota', 'luz', 'funda', 'letras', 'planeta', 'onda', 'barras', 'amanecer'];
  const fresh = async () => {
    log('\n== recién instalada');
    adb(`uninstall ${PKG}`);
    const inst = adb(`install -r -g ${APK}`, { timeout: 240000 });
    check('la 6.2 se instala (recién, sin nada de antes)', /Success/.test(inst), inst.trim().split('\n').pop());
    grants(); adb('logcat -c'); adb('logcat -b crash -c');
    const tt = startW();
    // (9.0 · la animación de entrada: una de las ocho, al azar; unas capturas mientras sale)
    for (let k = 0; k < 4; k++) { await sleep(700); shot('nueva-entrada-' + (k + 1)); }
    await sleep(2500); shot('nueva-arranque');
    let up = await cdpConnect();
    // (el emulador, saturado con la vista web escondida de las pruebas, a veces la da por congelada y la cierra: otra vez, y se apunta)
    if (!sh('dumpsys activity activities | grep -m1 topResumedActivity').includes(PKG + '/')) { log('  (OJO: Android la ha cerrado al estrenarla: ' + (adb('logcat -d -v brief').split('\n').filter(x => /ANR in|Input dispatching timed out|am_anr/.test(x)).slice(-2).join(' | ') || 'sin aviso') + ' · se abre otra vez)'); startW(); await sleep(4000); up = await cdpConnect(); }
    const ok = up && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 40000);
    await sleep(2500);
    const s = await js(NI); shot('nueva-bienvenida');
    const page = await js(`return { url: location.href, web: typeof window.__orbita };`);
    check('recién instalada: arranca Android solo (sin Capacitor ni vista web), no hay nada que pasar y sale la bienvenida', ok && !!s && s.on && s.ready && s.shown && s.host === 'propio' && s.migra === 'hecho' && (s.wins || []).includes('onb') && !!page && page.web === 'undefined',
      JSON.stringify({ tt, host: s && s.host, migra: s && [s.migra, s.migraDetail], wins: s && s.wins, page, log: s && s.log && s.log.slice(-5) }));
    // (6.1 · la animación de entrada la dibuja Android: cuándo empezó, cuándo se fue y cuántos fotogramas pintó)
    const it = s && s.introT;
    const es = s && s.estreno || {};
    log('  la entrada que ha tocado: ' + JSON.stringify(es));
    check('recién instalada: sale una de las ocho animaciones de entrada (hecha por Android) y se va sola', !!s && s.intro === 'hecho' && !!it && it.start >= 0 && it.gone > it.start && !it.fast && it.frames > 3 && OCHO.includes(es.id),
      JSON.stringify({ intro: s && s.intro, tiempos: it, estreno: es, topCut: s && s.topCut }));
    // (8.1 · la dibuja el procesador en su hilo, sin esperar a lo que Órbita dibuja debajo, y lo pesado de debajo espera a
    //  que haya entrado. 8.2 · Aquí solo se mira eso: lo fluida que va no se puede medir en esta vuelta, recién instalada en
    //  modo de pruebas y con la prueba haciendo fotos a la vez —cada foto para el emulador entero—; se mide en la compilada
    //  como la que se publica, abierta sin fotos (más abajo, «la animación de entrada va fluida…»))
    if (it) log(`  la entrada: ${it.frames} fotogramas, ${it.f1} en su primer segundo, el hueco más largo ${it.gap} ms, dibujada por «${it.how}», lo de debajo a los ${it.calm} ms · cada fotograma: ${JSON.stringify(it.coste)}`);
    check('recién instalada: la animación de entrada se dibuja en su propio hilo y lo pesado de debajo espera a que haya empezado', !!it && it.how === 'cpu' && it.calm > it.start,
      JSON.stringify(it));
    // (8.1 final · lo que le cuesta al procesador dibujar cada fotograma, sin la pantalla: en este emulador, pasar cada
    //  fotograma a la pantalla tarda cientos de ms —no tiene gráfica de verdad— y eso no dice nada de un móvil)
    try {
      await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'introBanco', o: { n: 40 } }); return 1;`);
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!s.introBanco && s.introBanco.n >= 0 && (s.introBanco.n > 0 || !!s.introBanco.err);`, 60000);
      const bq = ((await js(NI).catch(() => null)) || {}).introBanco;
      log('  dibujar la entrada sin pasar por la pantalla: ' + JSON.stringify(bq));
      meter.introBanco = bq;
      check('dibujar cada fotograma de las ocho animaciones de entrada le cuesta al procesador menos de 16 ms de media (sin la pantalla del emulador)', !!bq && bq.n >= 30 && bq.cpu > 0 && bq.cpu < 16 && Object.keys(bq.por || {}).length === 8, JSON.stringify(bq));
    } catch (e) { check('la medida del dibujo de la entrada terminó', false, e && e.stack || e); }
    log('  la vista web del emulador: ' + (sh('dumpsys webviewupdate').match(/Current WebView package[^\n]*/) || ['?'])[0].trim() + ' · lo que tapa la barra de arriba: ' + (s && s.topCut) + ' px');
    meter.fresh = { tt, mb: pss() };
    log('  recién instalada: primer fotograma en ' + tt + ' ms · memoria ' + meter.fresh.mb + ' MB');
    check('sin cierres por error al estrenarla', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= 2 · encima de una versión publicada (la 3.9 y la 5.3) =================
  const upgrade = async (v, file) => {
    log(`\n== encima de la ${v} publicada`);
    if (!fs.existsSync(file)) { check(`la ${v} publicada está para probar a instalar encima`, false, 'no se pudo bajar de GitHub: ' + file); return null; }
    adb(`uninstall ${PKG}`);
    const i0 = adb(`install -r -g ${file}`, { timeout: 240000 });
    if (!/Success/.test(i0)) { check(`la ${v} publicada se instala (para probar a instalar encima)`, false, i0.trim().split('\n').pop()); return null; }
    grants(); adb('logcat -c'); adb('logcat -b crash -c');
    const ttOld = startW(); await sleep(10000);
    if (!(await webStart(true, v))) { check(`la ${v} publicada se puede manejar por dentro (depuración del WebView)`, false); return null; }
    const r0 = await until(`const o = window.__orbita; return !!o && o.state.ready === true && o.state.tracks.filter(t => t.dev).length >= ${songs.length};`, 90000);
    if (!r0) { check(`la ${v} publicada arranca y ve la música del emulador`, false, JSON.stringify(await js(`const o = window.__orbita; return o ? { ready: o.state.ready, dev: o.state.tracks.filter(t => t.dev).length } : 'sin __orbita';`))); return null; }
    // lo que guarda ella misma: una canción que te gusta (su botón de siempre) y un rato de música
    const sd = await js(SEED);
    log(`  la ${v}: lo puesto en su parte web: ` + JSON.stringify(sd));
    const lk = await js(`location.hash = '#biblioteca'; await new Promise(r => setTimeout(r, 1500)); const b = document.querySelector('#libRows [data-act="like"]') || document.querySelector('#view-biblioteca [data-act="like"]'); if (!b) return 'sin botón'; b.click(); await new Promise(r => setTimeout(r, 900)); return window.__orbita.state.tracks.filter(t => t.liked).length;`);
    await js(`const o = window.__orbita, ids = o.state.tracks.filter(t => t.dev).slice(0, 3).map(t => t.id); o.playQueue(ids, 0); return 1;`).catch(() => null); await sleep(7000);
    await js(`const o = window.__orbita; try { o.next(); } catch (e) {} return 1;`).catch(() => null); await sleep(4000);
    await js(`const o = window.__orbita; try { if (!o.act().paused) o.togglePlay(); } catch (e) {} return 1;`).catch(() => null); sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(1500);
    // (otra vez abierta: así lee lo puesto, como la vería quien la usa)
    await js(`location.reload(); return 1;`).catch(() => null); await sleep(8000); await cdpConnect();
    await until(`const o = window.__orbita; return !!o && o.state.ready === true && o.state.tracks.filter(t => t.dev).length >= ${songs.length};`, 60000);
    await js(`location.hash = '#biblioteca'; return 1;`).catch(() => null); await sleep(3000);
    const before = await js(`const o = window.__orbita, own = o.state.tracks.filter(t => !t.demo), dev = o.state.tracks.filter(t => t.dev);
      return { songs: own.length, ids: dev.slice(0, 6).map(t => t.id), titles: dev.slice(0, 6).map(t => t.title), all: own.map(t => t.id), arts: own.filter(t => t.thumb || t.cover).length,
        liked: o.state.tracks.filter(t => t.liked).length, imp: own.some(t => t.id === 'prueba-imp-1'), meta: (document.querySelector('#libMeta') || {}).textContent || '', dev: ((document.querySelector('#devBox .d-text span') || {}).textContent || '').trim() };`);
    shot(`antes-${v}-musica`);
    check(`la ${v} publicada: con su música, la canción importada y la que te gusta (lo que se va a pasar)`, !!before && before.songs >= songs.length + 1 && before.imp && before.liked >= 1, JSON.stringify({ before, like: lk }));
    // (quieta: nada escribiéndose —un análisis de canción a medias, una escucha—)
    await js(`location.hash = '#inicio'; return 1;`).catch(() => null);
    const COUNTS = `const db = await new Promise((res, rej) => { const r = indexedDB.open('orbita'); r.onsuccess = () => res(r.result); r.onerror = () => rej(r.error); });
      const out = {}; for (const s of db.objectStoreNames) out[s] = await new Promise((res, rej) => { const q = db.transaction(s).objectStore(s).count(); q.onsuccess = () => res(q.result); q.onerror = () => rej(q.error); }); db.close(); return JSON.stringify(out);`;
    let c0 = await js(COUNTS);
    for (let k = 0; k < 8; k++) { await sleep(4000); const c1 = await js(COUNTS); if (c1 === c0) break; c0 = c1; }
    const mbOld = pss();
    // ---- la 6.2, encima (como la instala cualquiera: sin desinstalar)
    sh(`am force-stop ${PKG}`); await sleep(1500);
    const i1 = adb(`install -r -g ${APK}`, { timeout: 240000 });
    check(`la 6.2 se instala encima de la ${v} (sin desinstalar)`, /Success/.test(i1), i1.trim().split('\n').pop());
    grants(); adb('logcat -b crash -c');
    const t0 = Date.now(); const tt = startW();
    await sleep(3000);
    const up = await cdpConnect();
    const ok = up && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 120000);
    const readyMs = Date.now() - t0;
    await sleep(2500); shot(`encima-${v}-ahora`);
    // (9.0 · lo nuevo se cuenta al acabar la animación de entrada, y sin tarjeta gráfica tarda más en acabar)
    await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(), e = s.estreno || {}; return e.fase === '' && (s.wins || []).includes('news');`, 30000);
    const s1 = await js(NI);
    check(`encima de la ${v}: arranca Android solo, pasa tus datos y enseña «Ahora»`, ok && !!s1 && s1.on && s1.ready && s1.shown && s1.migra === 'hecho' && s1.screen === 'inicio',
      JSON.stringify({ tt, readyMs, migra: s1 && [s1.migra, s1.migraDetail], wins: s1 && s1.wins, log: s1 && s1.log && s1.log.slice(-6) }));
    check(`encima de la ${v}: Nova cuenta una vez lo nuevo de la 6.2`, !!s1 && (s1.wins || []).includes('news'), JSON.stringify(s1 && s1.wins));
    await sleep(800); shot(`encima-${v}-novedades`);
    await U('winClose', { id: 'news' }); await sleep(1000);
    // ---- todo lo de antes, en Android tal cual
    const cmp = await compareData();
    log(`  encima de la ${v}: lo de antes: ` + JSON.stringify(cmp.n) + (cmp.moved.length ? ' · rehecho por Android al abrir: ' + cmp.moved.join(', ') : '') + (cmp.extra.length ? ' · solo en Android: ' + cmp.extra.join(', ') : ''));
    check(`encima de la ${v}: todo lo que guardaba está en Android tal cual (cada ajuste, cada registro, cada escucha y cada archivo, con su huella)`, cmp.bad.length === 0 && !!cmp.n && cmp.n.escuchas >= 67 && cmp.n.archivos >= 4, cmp.bad.slice(0, 12).join(' · ').slice(0, 1500) || JSON.stringify(cmp.n));
    // ---- y Android lo entiende: las mismas canciones (y la importada), sus portadas y la que te gustaba, en favoritas
    await U('tab', { view: 'biblioteca' }); await sleep(2500); shot(`encima-${v}-musica`);
    const s2 = await js(NI);
    check(`encima de la ${v}: las mismas canciones (también la importada) y la que te gustaba sigue en favoritas`, !!s2 && !!before && s2.own === before.songs && s2.likedN >= before.liked,
      JSON.stringify({ antes: before && [before.songs, before.liked, before.meta], android: s2 && [s2.own, s2.likedN, s2.musica] }));
    await U('tab', { view: 'inicio' }); await sleep(8000);
    const mbNew = pss();
    meter[v] = { ttOld, mbOld, tt, readyMs, mbNew };
    log(`  la ${v} (con su parte web): primer fotograma ${ttOld} ms, memoria ${mbOld} MB · la 6.2 encima: primer fotograma ${tt} ms, lista (con el traspaso) en ${readyMs} ms, memoria ${mbNew} MB`);
    check(`sin cierres por error al instalarla encima de la ${v}`, crashes() === 0, crashText().slice(0, 1500));
    return before;
  };

  // ================= 3 · la Órbita nativa, con lo que traía la 5.3 =================
  const natTests = async before => {
    log('\n== la Órbita nativa, con lo que traía la 5.3');
    memApp();
    const s1 = await js(NI);
    // «Ahora», «Mis listas» y «Tú», hechos por Android con tus escuchas de antes
    const hn = await js(`return await Capacitor.Plugins.OrbitaUi.natHome();`).catch(e => ({ err: String(e) }));
    shot('nativa-ahora');
    const fuN = hn && hn.fundas ? hn.fundas.length : 0;
    check('«Inicio», la nueva: el día, la frase, Nova en su tocadiscos y «Para ti hoy» en fundas, con tus escuchas de antes', !!hn && !hn.err && !!hn.top && !!hn.top.day && !!hn.top.frag && !!hn.dj && hn.diseno === 'nueva' && fuN >= 2,
      JSON.stringify({ err: hn && hn.err, day: hn && hn.top && hn.top.day, frase: hn && hn.top && hn.top.frag, diseno: hn && hn.diseno, plato: hn && hn.plato, fundas: hn && hn.fundas }));
    await U('tab', { view: 'listas' }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'listas' && ((s.listas || {}).nova || []).length > 0;`, 8000); await sleep(1500); shot('nativa-listas');
    const pl = ((await js(NI).catch(() => null)) || {}).listas || {};
    await U('tab', { view: 'tu' }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'tu' && !!s.tu && s.tu.clave !== '?';`, 10000); await sleep(1500); shot('nativa-tu');
    const sT = (await js(NI).catch(() => null)) || {}, pt = sT.tu || {}, esc = (sT.memoria || {}).cuantas || 0;
    // (las escuchas de antes son de los últimos días: «Tú» entra en este mes o, el día 1, en el de antes)
    check('«Listas» y «Tú», con tus escuchas de antes (las listas de Nova; el mes, su frase y tus canciones)', (pl.nova || []).length >= 2 && esc >= 67 && pt.vacio === false && /^\d{4}-\d\d$/.test(pt.clave || '') && pt.sec > 60 && (pt.temas || []).length >= 1 && (pt.tira || []).length >= 6 && /canci/.test(pt.frase || ''),
      JSON.stringify({ listas: pl, esc, tu: pt }));
    await U('tab', { view: 'inicio' }); await sleep(800);
    // 8.1 · la cinta de titulares se mueve (con su propio reloj, como en la web) y los interruptores de Inicio de Ajustes
    // la quitan de verdad. 9.0 · La cinta viene apagada: aquí se enciende, se mira que ande y se vuelve a apagar
    try {
      const HN = `return await Capacitor.Plugins.OrbitaUi.natHome();`;
      const off = (o) => !!o && (o.off === 1 || o.off === true);
      const h0 = (await js(HN).catch(() => null)) || {};
      check('9.0: la cinta de titulares viene apagada (Inicio, más limpia)', off(h0.tick), JSON.stringify(h0.tick && h0.tick.off));
      await U('pref', { key: 'lkTicker', v: true });
      await sleep(2500);
      const c1 = ((await js(HN).catch(() => null)) || {}).cinta || {};
      await sleep(2500);
      const c2 = ((await js(HN).catch(() => null)) || {}).cinta || {};
      const adv = c2.w > 0 ? ((c2.x - (c1.x || 0)) % c2.w + c2.w) % c2.w : 0;
      shot('cinta-se-mueve');
      check('la cinta de titulares de Inicio se mueve (sola, sin tocar nada)', adv > 8, JSON.stringify({ c1, c2, adv }));
      for (const key of ['lkTicker', 'lkForYou']) await U('pref', { key, v: false });
      await sleep(1500);
      const h3 = (await js(HN).catch(() => null)) || {};
      await sleep(600); shot('inicio-sin-cinta-ni-para-ti');
      check('«Cinta de titulares» y «Para ti hoy» de Ajustes se quitan de Inicio', off(h3.tick) && !(h3.fundas || []).length,
        JSON.stringify({ tick: h3.tick && h3.tick.off, fundas: (h3.fundas || []).length }));
      await U('pref', { key: 'lkForYou', v: true });
      await sleep(1500);
      const h4 = (await js(HN).catch(() => null)) || {};
      check('… y «Para ti hoy» vuelve al encenderla', off(h4.tick) && (h4.fundas || []).length >= 2, JSON.stringify({ tick: h4.tick && h4.tick.off, fundas: (h4.fundas || []).length }));
      log('  «Para ti hoy» por tu gusto: ' + JSON.stringify((h4.fundas || []).map(f => f.t + ' · ' + f.s)).slice(0, 900));
    } catch (e) { check('la prueba de la cinta y los interruptores de Inicio terminó', false, e && e.stack || e); }
    // el cerebro de comprensión, ya en Android y sin la parte web: el mismo que se instala desde Ajustes (puesto en su
    // carpeta), arranca, prepara sus ejemplos, entiende las frases de prueba y Nova hace lo que le dices con tus palabras
    {
      const UU = (type, o = {}) => js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: '${type}', o: ${JSON.stringify(o)} }); return 1;`).catch(() => null);
      const D = 'pruebas/cerebro', nbFiles = ['tokenizer.json', 'modelo.onnx'];
      if (nbFiles.every(f => fs.existsSync(`${D}/${f}`) && fs.statSync(`${D}/${f}`).size > 1000)) {
        sh('mkdir -p /data/local/tmp/cerebro');
        for (const f of nbFiles) adb(`push ${D}/${f} /data/local/tmp/cerebro/${f}`, { timeout: 240000 });
        sh(`run-as ${PKG} mkdir -p files/nova-cerebro-pequeno`);
        for (const f of nbFiles) adb(`shell "cat /data/local/tmp/cerebro/${f} | run-as ${PKG} sh -c 'cat > files/nova-cerebro-pequeno/${f}'"`, { timeout: 240000 });
        const nbSt = { repo: 'Xenova/multilingual-e5-small', file: 'onnx/model_quantized.onnx', label: 'multilingual-e5-small', by: 'Microsoft (intfloat)', lic: 'MIT', prefix: 'query: ', mb: 135, ts: Date.now(), where: 'nativo' };
        const t0 = Date.now();
        await UU('nbSet', { st: nbSt });
        const nbUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nb && s.nb.ready && s.nb.cal);`, 300000);
        const s1 = await js(NI).then(s => s && s.nb).catch(() => null);
        check('el cerebro de comprensión arranca en Android y prepara sus ejemplos (nada de la parte web)', nbUp && !!s1 && s1.dim === 384 && s1.intents > 40, JSON.stringify({ ...(s1 || {}), out: undefined, s: Math.round((Date.now() - t0) / 1000) }));
        if (nbUp) {
          await UU('nbCheck');
          const ckOk = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nb && s.nb.check && s.nb.check.n > 0 && s.nb.check.eng === 'android' && Date.now() - s.nb.check.ts < 120000);`, 120000);
          const ck = await js(NI).then(s => s && s.nb && s.nb.check).catch(() => null);
          check('entiende las frases de prueba de «Ajustes» (al menos 35 de 44)', ckOk && !!ck && ck.n === 44 && ck.ok >= 35, JSON.stringify(ck));
          // una conversación de verdad: con una canción sonando, «esta canción es un temazo» → la guarda en favoritas
          // (una frase de «me gusta» que el cerebro tenga clara: si duda, Nova pregunta o hace otra cosa, como siempre)
          const cands = ['me encanta esta, guárdala', 'qué pasada de canción, me flipa', 'me mola un montón esta', 'esta canción es un temazo'];
          await UU('nbClassify', { texts: cands });
          await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nb && s.nb.out && s.nb.out.length >= ${cands.length});`, 30000);
          const outs = await js(NI).then(s => s.nb.out).catch(() => []);
          const phrase = ((outs || []).find(x => x.ok && x.i === 'me_gusta') || {}).t || cands[0];
          await UU('tab', { view: 'inicio' }); await UU('playAny'); await sleep(1500);
          await UU('hAsk', { text: phrase }); await sleep(3500);
          let cv = await js(NI).catch(() => null);
          if (cv && !cv.liked && /confirm/.test(cv.nb.offer || '')) { await UU('hAsk', { text: 'sí' }); await sleep(2500); cv = await js(NI).catch(() => null); }
          check('Nova entiende «' + phrase + '» y la guarda en favoritas', !!cv && cv.liked === true, JSON.stringify(cv && { liked: cv.liked, last: cv.nb.last, chat: cv.chat, entendido: outs }));
          // «estoy reventado» → lo siente y ofrece algo tranquilo → «vale» → la mezcla
          await UU('hAsk', { text: 'estoy reventado de trabajar' }); await sleep(3500);
          const cv1 = await js(NI).catch(() => null);
          await UU('hAsk', { text: 'vale' }); await sleep(5000);
          const cv2 = await js(NI).catch(() => null);
          check('«estoy reventado de trabajar» → Nova ofrece algo tranquilo → «vale» → lo pone', !!cv1 && /req/.test(cv1.nb.offer || '') && !!cv2 && cv2.mixReq === 'algo tranquilo', JSON.stringify({ oferta: cv1 && cv1.nb.offer, dijo: cv1 && cv1.chat.slice(-1), mezcla: cv2 && cv2.mixReq, last: cv1 && cv1.nb.last }));
          shot('nativa-cerebro-charla');
          sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
        }
      } else log('  (sin el cerebro de prueba: no se ha podido bajar)');
    }
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'tab', o: { view: 'inicio' } }); return 1;`).catch(() => null); await sleep(800);
    // «Girar la ruleta»: sale una canción y se queda la radio puesta
    // (con todo quieto: lo de antes —la mezcla que se pidió charlando— ya puesto y Nova callada)
    await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.speaking;`, 15000); await sleep(1500);
    const tR = Date.now();
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'hTap', o: { k: '#btnRoulette' } }); return 1;`).catch(() => null);
    const rl = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing && s.source === 'radio' && !(s.nueve || {}).gira;`, 20000);
    const rlMs = Date.now() - tR;
    await sleep(1200); shot('nativa-ruleta');
    check('«Girar la ruleta» en «Ahora»: sale una canción y suena la radio', rl, JSON.stringify(await js(NI).then(s => s && { ms: rlMs, playing: s.playing, source: s.source, now: s.now, home: s.home, log: s.log.slice(-4) })));
    // la letra (pegada, con tiempos): en «Ahora suena», sincronizada con lo que suena
    await U('lyTest'); await sleep(1500);
    await U('test-seek', { pos: 2.5 }); await sleep(2500); shot('nativa-letra');
    const ly = await js(NI).then(s => s && s.ly).catch(() => null);
    check('la letra en «Ahora suena» (pegada con tiempos): sincronizada con lo que suena', !!ly && ly.open && ly.synced && ly.idx >= 1, JSON.stringify(ly));
    await U('lyOff'); await sleep(400);
    // el visualizador: en «Ahora suena» y a pantalla completa (lo mueve la música)
    await U('vizNP', { on: true }); await sleep(2500); shot('nativa-visual');
    const vz1 = await js(NI).then(s => s && s.viz).catch(() => null);
    await U('vizFull'); await sleep(2500); shot('nativa-visual-completo');
    const vz2 = await js(NI).then(s => s && s.viz).catch(() => null);
    check('el visualizador en «Ahora suena» y a pantalla completa', !!vz1 && vz1.active === 'vizNP' && !!vz2 && vz2.active === 'vizFS' && vz2.frames > vz1.frames, JSON.stringify({ np: vz1, completo: vz2 }));
    await U('winClose', { id: 'viz' }); await U('vizNP', { on: false }); await U('winClose', { id: 'np' }); await sleep(800);
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    // «Tu año en Órbita»: sus tarjetas y la imagen para compartir
    await U('recapOpen'); await sleep(2500); shot('nativa-tu-año-1');
    await U('recapGo', { i: 1 }); await sleep(1500); shot('nativa-tu-año-2');
    const rc0 = await js(NI).then(s => s && s.rc).catch(() => null);
    if (rc0 && rc0.n > 0) { await U('recapGo', { i: rc0.n - 1 }); }
    const rcImg = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.rc && (s.rc.img || s.rc.err));`, 15000);
    await sleep(800); shot('nativa-tu-año-fin');
    const rc1 = await js(NI).then(s => s && s.rc).catch(() => null);
    check('«Tu año en Órbita» hecho por Android: sus tarjetas y la imagen para compartir', !!rc0 && rc0.open && rc0.n >= 5 && rcImg && !!rc1 && rc1.img, JSON.stringify({ antes: rc0, fin: rc1 }));
    await U('recapClose'); await sleep(800);
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    // «Buscar» (9.0 beta 5 · una sola búsqueda): lo de internet (avances de Deezer) y las emisoras que se llaman así, a la vez; y las
    // radios de un género, en su hoja
    const BU = () => js(NI).then(s => (s && s.buscar) || {}).catch(() => ({}));
    await U('tab', { view: 'buscar' }); await sleep(1500); shot('nativa-buscar-vacia');
    await U('buscarRun', { q: 'Rosalía' });
    let bOn = {}; for (let k = 0; k < 30; k++) { await sleep(1000); bOn = await BU(); if ((bOn.online > 0 || bOn.onErr) && (bOn.emisoras >= 0 || bOn.eErr)) break; }
    await sleep(2000); shot('nativa-buscar-todo');
    await U('buscarTab', { tab: 'youtube' }); await sleep(1500); shot('nativa-buscar-youtube');
    await U('buscarEscribe', { q: '' }); await sleep(800);
    await U('buscarGenero', { id: '' });
    let bR = {}; const radios = async n => { for (let k = 0; k < n; k++) { await sleep(1000); bR = await BU(); if (bR.radios > 0 || bR.rErr) break; } }; await radios(25);
    // (el directorio de radios a veces no contesta un rato: otra vez, como haría quien lo usa)
    for (let r = 0; r < 2 && !(bR.radios > 0); r++) { log('  radios: ' + (bR.rErr || 'nada') + ' · otra vez'); await sleep(10000); await toca('genero-otra', 3000); await radios(30); }
    await sleep(3000); shot('nativa-buscar-radios');
    // (6.0 · y la pantalla lo enseña: ni buscando emisoras con la lista ya llegada, ni vacía)
    if (bR.radios > 0) { const s = await js(NI).catch(() => null), g0 = await sitio9('genero-0'); check('«Buscar»: la hoja de un género enseña las emisoras que han llegado (no se queda buscándolas)', !!s && (s.wins || []).includes('genero') && seVe(g0), JSON.stringify({ wins: s && s.wins, g0, nombres: bR.rNames })); }
    await U('winClose', { id: 'genero' }); await sleep(900);
    const rbDown = !(bR.radios > 0) && /error 5\d\d/.test(bR.rErr || '');
    if (rbDown) log('  (el directorio de radios —radio-browser.info— no ha contestado en toda la prueba: error de su servidor; Órbita lo dice y sigue)');
    check('«Buscar» hecho por Android: canciones de internet (avances) y radios' + (rbDown ? ' (las radios, sin poder probar: su directorio daba error de servidor)' : ''), bOn.online > 0 && (bR.radios > 0 || rbDown) && crashes() === 0, JSON.stringify({ canciones: bOn, radios: bR }));
    // «Tu voz», hecho por Android: una toma de prueba (medio segundo de silencio, un segundo de tono y otro medio) se guarda
    // recortada como en la web (sin el silencio de los lados) y suena como voz de DJ
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'tab', o: { view: 'voz' } }); return 1;`).catch(() => null); await sleep(1500); shot('nativa-voz');
    const vz0 = await js(NI).then(s => s && s.voz).catch(() => null);
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'vozTest', o: {} }); return 1;`).catch(() => null);
    let vz = null; for (let k = 0; k < 20; k++) { await sleep(700); vz = await js(NI).then(s => s && s.voz).catch(() => null); if (vz && vz0 && vz.n > vz0.n) break; }
    await sleep(800); shot('nativa-voz-toma');
    const lt = vz && vz.last;
    check('«Tu voz» hecho por Android: una toma subida se guarda recortada (sin el silencio de los lados) y con su forma', !!lt && vz.n > (vz0 ? vz0.n : 0) && Math.abs(lt.start - 0.44) < 0.08 && Math.abs(lt.end - 1.68) < 0.1 && Math.abs(lt.duration - 2) < 0.1 && lt.peaks === 18, JSON.stringify({ antes: vz0, ahora: vz }));
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'vozPlay', o: {} }); return 1;`).catch(() => null);
    const vsp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.speaking === true;`, 6000);
    check('y suena como tu voz de DJ (con la música más baja)', vsp, '');
    // 6.2 · las mezclas largas: cómo planea Nova el paso de una de 120 BPM a otra, con y sin la opción
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'mzPrueba', o: {} }); return 1;`).catch(() => null); await sleep(500);
    const mz = await js(NI).then(s => s && s.mz).catch(() => null);
    // (9.0 · el cambio es una partitura que escribe Nova y toca el motor. Con ritmo y tono parecidos, de DJ, a la velocidad de
    //  la otra; sin la opción, más corta; con ritmos muy distintos, o si los tonos chocan, el eco)
    const mzOk = !!mz && !!mz.on && mz.on.style === 2 && mz.on.xf > 50 && Math.abs(Math.abs(mz.on.rate) - 120 / 112) < 0.01 && mz.on.filas > 2 &&
      mz.off.style === 2 && mz.off.xf <= 16 && Math.abs(mz.off.rate - mz.on.rate) < 0.001 && mz.lejos.style === 3 && mz.choque.style === 3;
    check('«Mezclas largas»: con ritmo y tono parecidos, Nova mezcla 32 compases cuadrando el ritmo sin cambiar el tono; sin la opción, más corta; si no casan, con eco', mzOk, JSON.stringify(mz && { on: mz.on, off: mz.off, lejos: mz.lejos, choque: mz.choque }));
    // 6.2 · el orden de las mezclas por tono, ritmo y energía: en el móvil, rápido y sin perder ninguna
    const mo = mz && mz.orden;
    check('El orden de las mezclas casa las canciones de tono (40 de prueba) y ordena tu biblioteca sin perder ninguna', !!mo && mo.todas && mo.ahora < mo.antes / 2 && mo.ms < 1500 && mo.libOk && !mo.fallo && mo.lib >= 2, JSON.stringify(mo));
    await sleep(2500);
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'vozDel', o: {} }); return 1;`).catch(() => null);
    // 9.0 · «Ajustes», hecho por Android: las siete tarjetas y sus siete apartados, abiertos y recorridos enteros (al final de todo)
    const ajustes = async () => {
      log('\n== Ajustes');
      await U('tab', { view: 'ajustes' }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'ajustes';`, 8000); await sleep(1800);
      const sa = await js(NI); shot('nativa-ajustes-1');
      try { const pid = sh(`pidof ${PKG}`).trim().split(/\s+/)[0]; if (pid) { const fd = fs.openSync(`${OUT}/logcat-ajustes.txt`, 'w'); const lc = spawn('adb', ['logcat', '-v', 'time', '--pid=' + pid], { stdio: ['ignore', fd, 'ignore'] }); lc.unref(); } } catch {}
      const aj = {};
      for (const sec of SIETE) {
        const x = await ajusta(sec); shot('nativa-ajustes-' + sec);
        const r = await bajaAj(99999); await sleep(900); shot('nativa-ajustes-' + sec + '-abajo');
        aj[sec] = { ok: x.ok, max: r && Math.round(r.max || 0), err: r && r.err, cosas: Object.keys(x.p).length };
      }
      await U('ajustesCierra'); await sleep(1500); shot('nativa-ajustes-cerrados');
      const sz = await js(NI);
      log('  ajustes: ' + JSON.stringify(aj));
      check('«Ajustes» hecho por Android: se abre, y sus siete apartados se abren, se llenan y se recorren enteros', !!sa && sa.screen === 'ajustes' && SIETE.every(k => aj[k].ok && !aj[k].err && aj[k].cosas >= 3) && ['asp', 'nov', 'son', 'des'].every(k => aj[k].max > 200) && !!sz && sz.ajSec === '' && crashes() === 0,
        JSON.stringify({ screen: sa && sa.screen, aj, sec: sz && sz.ajSec, log: sa && sa.log && sa.log.slice(-4) }));
    };
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'tab', o: { view: 'biblioteca' } }); return 1;`).catch(() => null);
    await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'biblioteca';`, 5000); await sleep(1200); shot('nativa-musica');
    check('las mismas canciones que tenía la 5.3 (también la importada, y sus 4 de prueba)', !!s1 && !!before && s1.own === before.songs && s1.demos === 4, JSON.stringify({ antes: before && before.songs, android: s1 && [s1.own, s1.demos, s1.songs] }));
    // (las portadas que pide la lista al verse: aquí, todas de una vez)
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'needCovers', o: { ids: ${JSON.stringify(before ? before.all : [])} } }); return 1;`).catch(() => null);
    const cv = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.covers >= ${before ? before.arts : 1} && s.covers > 0;`, 15000);
    check('y sus portadas (de sus archivos, ya en Android)', cv, JSON.stringify({ antes: before && before.arts, android: await js(NI).then(s => s && s.covers) }));
    // tocar una canción: suena, con el motor de siempre, y sigue la lista sola
    const ids = before ? before.ids : [];
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'play', o: { ids: ${JSON.stringify(ids)}, index: 0 } }); return 1;`);
    const p1 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing && s.now === ${JSON.stringify(ids[0] || '')};`, 10000);
    await sleep(3000); const sA = await js(NI); await sleep(2500); const sB = await js(NI);
    const pa = sA && sA.pos && +sA.pos.pos, pb = sB && sB.pos && +sB.pos.pos;
    shot('nativa-suena');
    check('tocar una canción la pone a sonar (el motor avanza) y Android sabe cuál es', p1 && pb > pa + 1 && sessState().includes('PLAYING'), JSON.stringify({ now: sB && sB.now, pos: [pa, pb], sesion: sessState().slice(0, 120), log: sB && sB.log && sB.log.slice(-4) }));
    // la barra de abajo nativa: dice lo que suena, y sus botones (tocados de verdad) hacen lo de siempre
    const sb = await js(NI);
    check('la barra de abajo es de Android y dice lo que suena (con el fondo de siempre detrás)', !!sb && sb.baseLive && sb.barTitle === (before.titles[0] || '') && sb.barPlaying, JSON.stringify(sb && { baseLive: sb.baseLive, barTitle: sb.barTitle, antes: before.titles[0], playing: sb.barPlaying }));
    // (dónde está cada botón: lo dice Android, en píxeles de la pantalla)
    const at = (s, n) => { const r = s && s.rects && s.rects[n]; return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    shot('nativa-barra');
    const playXY = at(sb, 'bar-toggle'), nextXY = at(sb, 'bar-next');
    if (playXY) tap(...playXY); const pz = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.barPlaying === false;`, 5000);
    if (playXY) tap(...playXY); const pp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.barPlaying === true;`, 5000);
    check('su play (tocado de verdad) pausa, y otra vez vuelve a sonar', pz && pp, JSON.stringify({ pz, pp, playXY }));
    const q0 = (await js(NI)).qi; if (nextXY) tap(...nextXY); const nn = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.qi === ${q0 + 1};`, 6000);
    check('«siguiente» (tocado de verdad) pasa a la siguiente', nn, JSON.stringify({ antes: q0, ahora: (await js(NI)).qi, nextXY }));
    // «Mi música» dice lo mismo que la de siempre (cuántas, cuánto duran, la música del móvil)
    const sm = await js(NI);
    // (si la 5.3 aún estaba buscando las canciones del móvil, lo que vale es lo de Android ya terminado)
    const mu = (sm || {}).musica || {}, devOk = mu.permiso === 'granted' && (mu.delMovil === numero(before.dev) || (/^Buscando canciones/.test(before.dev || '') && mu.delMovil > 0));
    check('«Música» cuenta lo mismo que la 5.3 (cuántas canciones y las del móvil)', mu.n === numero(before.meta) && mu.n > 0 && devOk, JSON.stringify({ antes: [before.meta, before.dev], android: { n: mu.n, seg: mu.seg, delMovil: mu.delMovil, permiso: mu.permiso, buscando: mu.buscando } }));
    // el reproductor a pantalla completa: se abre tocando la canción de la barra, dice lo mismo y se cierra con «Cerrar»
    const trXY = at(await js(NI), 'bar-track'); if (trXY) tap(...trXY);
    const npUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('np') && s.npP > 0.99;`, 6000);
    await sleep(1500); shot('nativa-reproductor');
    // 6.2 · el menú «⋮»: se abre, «Visualizador» deja elegir el estilo del pequeño (tocando su muestra) y la velocidad
    // cambia de verdad lo rápido que avanza la canción (sin pararla)
    {
      const moXY = at(await js(NI), 'np-more'); if (moXY) tap(...moXY);
      const moUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('more');`, 5000);
      await sleep(700); shot('nativa-menu-cancion');
      const vzXY = await delMenu('menu-viz');
      const vzUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('miniviz') && !s.wins.includes('more');`, 5000);
      await sleep(900); shot('nativa-visualizador-estilos');
      const onXY = await toca('miniviz-ondas');
      const vzOn = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.miniViz === 'ondas';`, 4000);
      await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'win-close', o: { id: 'miniviz' } }); return 1;`).catch(() => null);
      await sleep(900); shot('nativa-reproductor-ondas');
      check('el menú «⋮» de la canción se abre y «Visualizador» cambia el estilo del pequeño', moUp && vzUp && vzOn, JSON.stringify({ moUp, vzUp, vzOn, moXY, vzXY, onXY }));
      // la velocidad: a 1,5× la canción avanza más deprisa (y sigue sonando); luego, a la normal
      const rate = async () => { const a = await js(NI); await sleep(3000); const b = await js(NI); return a && b && a.pos && b.pos && b.pos.playing ? (+b.pos.pos - +a.pos.pos) / 3 : -1; };
      // (desde el segundo 3, para que no se acabe la canción a mitad: las de prueba duran 40 s)
      await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'seek', o: { pos: 3 } }); return 1;`).catch(() => null);
      await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'speed', o: { v: 1.5 } }); return 1;`).catch(() => null);
      await sleep(600); const r15 = await rate(); const a15 = await js(NI).catch(() => null);
      await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'speed', o: { v: 1 } }); return 1;`).catch(() => null);
      // (8.1 final · otra vez desde el segundo 3: en la prueba 181, a 1,5× la canción llegó a su final mientras se medía la
      //  normal y volvió a empezar —el avance salió negativo—, aunque Android decía bien las dos velocidades)
      await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'seek', o: { pos: 3 } }); return 1;`).catch(() => null);
      await sleep(600); const r1 = await rate(); const a1 = await js(NI).catch(() => null);
      // (lo que vale es la velocidad que Android dice que lleva el sonido: medirla con el reloj del emulador no es fiable,
      //  da de 1,04 a 1,65 veces con el mismo código; la medida se apunta, y que siga sonando sí se comprueba)
      const k = r1 > 0 ? r15 / r1 : -1;
      const sOk = !!a15 && Math.abs(a15.speedReal - 1.5) < 0.01 && !!a1 && Math.abs(a1.speedReal - 1) < 0.01 && r15 > 0 && r1 > 0;
      check('la velocidad del menú: Android pone el sonido a 1,5× (sin pararlo) y vuelve a la normal', sOk, JSON.stringify({ real15: a15 && a15.speedReal, real1: a1 && a1.speedReal, err: a15 && a15.speedErr, r15, r1, k }));
    }
    const sn = await js(NI);
    const clXY = at(sn, 'np-close'); if (clXY) tap(...clXY);
    const npGone = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.wins.includes('np');`, 6000);
    check('«Ahora suena» a pantalla completa: se abre desde la barra y se cierra con «Cerrar»', npUp && npGone, JSON.stringify({ npUp, npGone, trXY, clXY, wins: sn && sn.wins }));
    // 6.2 · y se cierra bajándolo con el dedo (sobre lo de dentro, que antes se quedaba el gesto)
    {
      await U('np-open');
      const up2 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('np') && s.npP > 0.99;`, 6000);
      await sleep(900); shot('nativa-reproductor-barra-visual');
      const dn = await js(NI).catch(() => null); const H = dn && dn.dens ? Math.round((dn.webH || 2200)) : 2200;
      // (el emulador, a veces, no llega a pasar el deslizamiento a la app: se queda del todo abierto, npP 1; se repite una vez)
      let gone2 = false, intentos = 0;
      while (!gone2 && intentos < 2) { intentos++; sh('input swipe 540 1250 540 2250 650'); gone2 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.wins.includes('np');`, 5000); }
      check('el reproductor se cierra bajándolo con el dedo', up2 && gone2, JSON.stringify({ up2, gone2, intentos, H, npP: (await js(NI).catch(() => null) || {}).npP }));
      // (si se quedó abierto, se cierra con «Cerrar»: que no tape la barra en lo que sigue)
      if (!gone2) { await U('np-close'); await sleep(1200); }
    }
    // el temporizador para dormir: se abre desde el reproductor (9.0 · ya no está en la barra), «15 min» lo pone y se quita
    await U('np-open'); await sleep(2000); const slXY = await toca('np-dormir');
    const slUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('sleep');`, 5000);
    await sleep(800); shot('nativa-dormir');
    const s15 = await toca('sleep-15');
    const slOn = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.sleep === '15' && !s.wins.includes('sleep');`, 5000);
    await U('np-close'); await sleep(1200);
    await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'sleep', o: { v: 'off' } }); return 1;`).catch(() => null);
    const slOff = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.sleep === '';`, 4000);
    check('el temporizador para dormir: se abre desde el reproductor, «15 min» lo pone y se quita', slUp && slOn && slOff, JSON.stringify({ slUp, slOn, slOff, slXY, s15 }));
    // al final de la canción, la siguiente (la sigue el motor solo)
    // (con la duración ya sabida: las canciones de prueba duran 40 s y puede que una acabe de empezar)
    let s2 = null; for (let k = 0; k < 12; k++) { s2 = await js(NI).catch(() => null); if (s2 && s2.pos && +s2.pos.dur > 8 && +s2.pos.pos < +s2.pos.dur - 8) break; await sleep(500); }
    const qN = s2 ? s2.qi : (await js(NI)).qi;
    { const d2 = s2 && s2.pos ? +s2.pos.dur : 0; if (d2 > 8) await js(`await Capacitor.Plugins.OrbitaUi.natUi({ type: 'test-seek', o: { pos: ${Math.max(0, d2 - 4)} } }); return 1;`).catch(() => null); }
    const nx = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.qi === ${qN + 1};`, 20000);
    check('al acabar, la siguiente de la lista (el motor sigue solo y Android lo sabe)', nx, JSON.stringify(await js(NI).then(s => s && { qi: s.qi, now: s.now, log: s.log.slice(-5) })));
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(1000);
    check('sin cierres por error en la Órbita nativa', crashes() === 0, crashText().slice(0, 1500));
    return ajustes;
  };

  // ================= 4 · la voz propia de Nova (Piper), en Android =================
  const vozPropia = async () => {
    log('\n== la voz propia de Nova');
    const VD = 'pruebas/voz-propia', vk = 'es_ES-sharvard-medium', vf = [`${vk}.onnx`, `${vk}.onnx.json`];
    if (!vf.every(f => fs.existsSync(`${VD}/${f}`) && fs.statSync(`${VD}/${f}`).size > 1000)) { check('la voz propia de prueba está (la de Piper que se baja desde «Ajustes»)', false, 'no se pudo bajar'); return; }
    // (la misma que se baja desde «Ajustes», puesta en su carpeta)
    sh('mkdir -p /data/local/tmp/voz');
    for (const f of vf) adb(`push ${VD}/${f} /data/local/tmp/voz/${f}`, { timeout: 240000 });
    sh(`run-as ${PKG} mkdir -p files/nova-voz`);
    for (const f of vf) adb(`shell "cat /data/local/tmp/voz/${f} | run-as ${PKG} sh -c 'cat > files/nova-voz/${f}'"`, { timeout: 240000 });
    await U('nvSet', { st: { key: vk, speaker: 1, label: 'Sharvard · mujer', accent: 'España', mb: 77, heavy: false, ts: Date.now() } });
    // (carga la voz, como al abrir la app con ella puesta: la primera vez tarda)
    const tl = Date.now();
    const loaded = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nv && (s.nv.ready || s.nv.fails > 0));`, 90000);
    log('  voz propia: cargada en ' + Math.round((Date.now() - tl) / 100) / 10 + ' s · ' + JSON.stringify(await js(NI).then(s => s && s.nv).catch(() => null)));
    void loaded;
    // (con música sonando: Nova habla por encima, con la música más baja)
    await U('tab', { view: 'inicio' }); await U('playAny'); await sleep(2500);
    const t0 = Date.now();
    await U('nvSay', { text: 'Hola, soy Nova. Esta es mi voz propia, y ahora la pone Android, sin la parte web.' });
    const said = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nv && s.nv.said >= 1);`, 120000);
    const nv = await js(NI).then(s => s && s.nv).catch(() => null);
    shot('nativa-voz-propia');
    check('la voz propia de Nova (Piper) habla en Android: carga la voz y dice la frase entera, sin pasarse a la del sistema', said && !!nv && nv.ready && !nv.fb && nv.fails === 0, JSON.stringify({ ...(nv || {}), s: Math.round((Date.now() - t0) / 1000) }));
    await U('nvSay', { text: 'Y esta segunda frase ya va con la voz cargada, así que empieza enseguida.' });
    const said2 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nv && s.nv.said >= 2);`, 60000);
    const nv2 = await js(NI).then(s => s && s.nv).catch(() => null);
    check('y la siguiente frase, ya con la voz cargada, también (lo que tarda en empezar, aquí al lado)', said2 && !!nv2 && !nv2.fb, JSON.stringify(nv2));
    // en «Ajustes › Nova › Su voz», pone cuál es (en pausa: con música, la pantalla no se queda quieta y Android no la lee)
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    const av = await ajusta('nov', 'voz.cual', 260); shot('nativa-ajustes-voz-propia');
    const avT = ui().map(q => q.text || q.desc).filter(Boolean);
    check('Ajustes › Nova › «Su voz» dice qué voz tiene puesta (Sharvard)', av.ok && avT.some(t => /Sharvard/.test(t)), JSON.stringify({ ok: av.ok, y: av.y, texto: avT.slice(0, 24) }));
    await U('tab', { view: 'inicio' }); await sleep(800);
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    // sus fonemas: Android saca lo mismo que el ordenador de las pruebas con el mismo código (que se comparó, frase a frase,
    // con lo que sacaba espeak en la parte web)
    const REF = 'pruebas/fonemas-ref.json';
    if (fs.existsSync(REF)) {
      const ref = JSON.parse(fs.readFileSync(REF, 'utf8'));
      for (const [acc, latam] of [['es', false], ['es-419', true]]) {
        const r = ref[acc]; if (!r) continue;
        await U('g2p', { texts: r.texts, latam });
        await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return (s.g2p || []).length >= ${r.texts.length};`, 60000);
        const got = await js(NI).then(s => s && s.g2p).catch(() => []) || [];
        let same = 0, espeak = 0; const diff = [];
        r.texts.forEach((t, i) => { if (got[i] === r.jvm[i]) same++; else if (diff.length < 6) diff.push(t + ' → ' + got[i] + ' ≠ ' + r.jvm[i]); if (r.espeak && String(got[i] || '').replace(/\|/g, '').normalize('NFD') === r.espeak[i]) espeak++; });
        check(`los fonemas (${latam ? 'Latinoamérica' : 'España'}): Android saca lo mismo que el ordenador de las pruebas (${r.texts.length} frases)`, same === r.texts.length,
          `iguales ${same} de ${r.texts.length} · igual que espeak: ${espeak} · ${diff.join(' | ')}`.slice(0, 1500));
      }
    } else log('  (sin la referencia de los fonemas)');
    check('sin cierres por error con la voz propia', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= NOVA Voice Studio fase C · la voz HD (Kokoro): la app se la baja sola, habla con ella y sus muestras =================
  const vozHD = async () => {
    log('\n== NOVA Voice Studio (fase C): la voz HD');
    const NV = async () => { const s = await js(NI).catch(() => null); return s && s.nv; };
    const VE = async () => { const s = await js(NI).catch(() => null); return s && s.ve; };
    const t0 = Date.now();
    await U('nvInstall', { key: 'kokoro-ef_dora', speaker: 0 });
    // (se baja el modelo y el paquete de voces de GitHub, unos 196 MB; luego la carga y mide lo rápida que va)
    const got = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nv && s.nv.key === 'kokoro-ef_dora' && !s.nv.dl && (s.nv.ready || s.nv.fails > 0));`, 420000);
    await sleep(4000);
    const nv = await NV();
    const files = sh(`run-as ${PKG} ls -l files/nova-voz`);
    meter.vozHD = { s: Math.round((Date.now() - t0) / 1000), rtf: nv && nv.rtf, threads: nv && nv.threads };
    log('  voz HD: ' + meter.vozHD.s + ' s · ' + JSON.stringify(nv) + '\n' + files);
    check('la voz HD (Kokoro, Dora) se baja sola desde «Cambiar de voz», se carga y se queda puesta', got && !!nv && nv.hd === true && nv.ready === true && nv.fails === 0, JSON.stringify(nv));
    check('se guardan el modelo y las 3 voces HD en español y (8.2 beta 8) sus 3 mezclas, sin la de Piper ni el paquete entero', /kokoro-v1\.0\.fp16\.onnx/.test(files) && /kokoro-ef_dora\.bin/.test(files) && /kokoro-em_alex\.bin/.test(files) && /kokoro-em_santa\.bin/.test(files) && /kokoro-mx_luna\.bin/.test(files) && /kokoro-mx_vera\.bin/.test(files) && /kokoro-mx_mateo\.bin/.test(files) && !/\.part|voices-v1|sharvard/.test(files), files.slice(0, 800));
    if (!(nv && nv.ready)) return;
    // hablar con ella, con música: con un estilo, entera y sin pasarse a la voz del sistema (y el estilo, en «Automático»)
    await U('vozEstilo', { id: 'auto' }); await sleep(500);
    await U('tab', { view: 'inicio' }); await U('playAny'); await sleep(2500);
    // (acaba cuando lo ha dicho con su voz, o cuando no estuvo a tiempo y lo pasó a la voz del sistema)
    // (8.2 beta 2 · y lo último dicho tiene que ser esta frase, con su estilo [w]: con la música sonando, Nova puede decir
    //  algo suyo justo antes o después —en la prueba 182, con Cinematic— y entonces lo último no era esta frase)
    const say = async (o, w = o.estilo) => {
      const v0 = (await VE()) || {}; const n0 = v0.said || 0; const l0 = JSON.stringify(v0.last || {}); const t1 = Date.now();
      await U('nvSay', o);
      const es = w ? ` && !!s.ve.last && s.ve.last.estilo === ${JSON.stringify(w)}` : '';
      const ok = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.ve && (s.ve.said >= ${n0 + 1} || (s.ve.last && s.ve.last.fb && JSON.stringify(s.ve.last) !== ${JSON.stringify(l0)}))${es});`, 150000);
      const v = await VE();
      return { ok, last: v && v.last, s: Math.round((Date.now() - t1) / 100) / 10 };
    };
    const FH = { text: 'Hola, soy Nova, y esta es mi voz HD. Ahora suena «Marea lenta», de Los Rayos.', kind: 'siguiente', estilo: 'radio' };
    const a1 = await say(FH);
    shot('voz-hd-hablando');
    const lenta = !!a1.last && a1.last.fb === 'lenta';
    // (en el emulador la voz HD tiene un solo núcleo y va lenta: si la frase nueva no está a tiempo, la dice la voz del sistema
    // en vez de quedarse callada; en un móvil con más núcleos va con la HD)
    check('Nova habla con la voz HD y un estilo (Radio): con su voz o, si aquí no está a tiempo, sin quedarse callada (con la del sistema)', a1.ok && !!a1.last && a1.last.estilo === 'radio' && (a1.last.fb === '' || lenta), JSON.stringify(a1));
    // lo que se hizo se guarda: la misma frase otra vez (como la presentación de una canción, que se prepara mientras suena la
    // anterior) ya va con la voz HD y al momento
    await sleep(lenta ? 45000 : 2000);
    const a1b = await say(FH);
    log('  la misma frase, ya hecha: empieza en ' + (a1b.last && a1b.last.firstMs) + ' ms');
    check('lo preparado suena con la voz HD y al momento (como las presentaciones de las canciones)', a1b.ok && !!a1b.last && a1b.last.fb === '' && a1b.last.firstMs < 1500, JSON.stringify(a1b));
    const a2 = await say({ text: 'Claro. Te pongo algo tranquilo para descansar un rato.', kind: 'chat' }, 'studio');
    log('  con la voz HD, en el chat: empieza en ' + (a2.last && a2.last.firstMs) + ' ms');
    check('y en el chat, con Studio (con la voz HD, o con la del sistema si aquí no está a tiempo)', a2.ok && !!a2.last && a2.last.estilo === 'studio' && (a2.last.fb === '' || a2.last.fb === 'lenta'), JSON.stringify(a2));
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    if (((await js(NI).catch(() => ({}))).wins || []).includes('np')) { await U('np-close'); await sleep(1200); }
    // las muestras: la misma frase de la fase A con cada estilo y sin efectos, con la voz HD
    const FR = 'Esto es Órbita FM. Ahora suena «Marea lenta», de Los Rayos. ¿Te gusta? [pausa] ¡Seguimos con la fiesta!';
    const ids = ['studio', 'radio', 'dj', 'cine', 'firma', 'natural'];
    const tm = Date.now();
    for (const id of ids) await U('vozMuestra', { text: FR, estilo: id, name: 'nova-hd-' + id });
    const listo = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.ve && s.ve.muestras && s.ve.muestras.filter(m => /^nova-hd-/.test(m.name)).length >= ${ids.length});`, 420000);
    const ms = (((await VE()) || {}).muestras || []).filter(m => /^nova-hd-/.test(m.name));
    const by = Object.fromEntries(ms.map(m => [m.estilo, m]));
    meter.vozHD.muestras = Math.round((Date.now() - tm) / 1000);
    log('  muestras HD (' + meter.vozHD.muestras + ' s): ' + JSON.stringify(ms));
    check('las muestras con la voz HD salen (los 5 estilos y sin efectos) y ninguna pasa del techo', listo && ids.every(i => by[i] && by[i].ok && by[i].own && by[i].pico <= -0.9), JSON.stringify(ids.map(i => by[i] && [i, by[i].ok, by[i].err || '', by[i].pico, by[i].dur, by[i].ms])));
    fs.mkdirSync(`${OUT}/voz-estudio`, { recursive: true });
    for (const id of ids) { try { adb(`pull /sdcard/Android/data/${PKG}/files/muestras/nova-hd-${id}.wav ${OUT}/voz-estudio/nova-hd-${id}.wav`, { timeout: 60000 }); } catch (e) { } }
    meter.vozHD.rtf = ((await NV()) || {}).rtf;
    meter.vozHD.mb = memDump('voz-hd');
    log('  memoria con la voz HD cargada: ' + meter.vozHD.mb + ' MB · ' + JSON.stringify(meter.vozHD));
    // (8.2 beta 8 · una voz mezclada, Luna: ya está calculada, así que se pone sin bajar nada y habla con ella)
    try {
      const tl = Date.now();
      await U('nvInstall', { key: 'kokoro-mx_luna', speaker: 0 });
      const gl = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nv && s.nv.key === 'kokoro-mx_luna' && !s.nv.dl && (s.nv.ready || s.nv.fails > 0));`, 180000);
      // (al ponerla, mide lo rápida que va y saluda con ella: en el emulador, con un solo núcleo, eso ocupa la voz un buen rato;
      //  en la prueba 191 la muestra se pidió antes y su trozo no salió en 30 s. Se espera a que acabe la medida)
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nv && s.nv.rtf > 0);`, 240000);
      await sleep(20000);
      const nl = await NV();
      await U('vozMuestra', { text: FR, estilo: 'natural', name: 'nova-hd-luna' });
      const ml = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.ve && s.ve.muestras && s.ve.muestras.some(m => m.name === 'nova-hd-luna'));`, 240000);
      const mu = ((((await VE()) || {}).muestras) || []).find(m => m.name === 'nova-hd-luna') || {};
      try { adb(`pull /sdcard/Android/data/${PKG}/files/muestras/nova-hd-luna.wav ${OUT}/voz-estudio/nova-hd-luna.wav`, { timeout: 60000 }); } catch (e) { }
      log('  voz mezclada Luna: ' + Math.round((Date.now() - tl) / 1000) + ' s · ' + JSON.stringify(nl) + ' · ' + JSON.stringify(mu));
      check('8.2 beta 8: la voz HD mezclada «Luna» se pone sin volver a bajar nada, se carga y habla (su muestra sale bien)',
        gl && !!nl && nl.hd === true && nl.ready === true && nl.fails === 0 && ml && mu.ok && mu.own && mu.pico <= -0.9, JSON.stringify({ gl, nl, mu }));
    } catch (e) { check('la prueba de la voz mezclada terminó', false, e && e.stack || e); }
    check('sin cierres por error con la voz HD', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= 5 · lo que llega de fuera: compartir, el widget, «atrás» y una ventana nueva =================
  const extras = async () => {
    log('\n== compartir, el widget, «atrás» y una ventana nueva');
    // un texto compartido con Órbita desde otra app: lo busca en «Buscar»
    sh(`am start -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'Rosalía Malamente' -n ${PKG}/.MainActivity`);
    const bq = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'buscar' && !!s.buscar && (s.buscar.online > 0 || !!s.buscar.onErr);`, 30000);
    await sleep(1500); shot('compartir-texto');
    const sb = await js(NI);
    check('un texto compartido con Órbita lo busca en «Buscar» (lo atiende Android)', bq, JSON.stringify(sb && { screen: sb.screen, buscar: sb.buscar, log: sb.log.slice(-4) }));
    // una canción compartida desde otra app (el gestor de archivos, WhatsApp…): a tu música
    const own0 = (await js(NI)).own;
    const mid = (sh('content query --uri content://media/external/audio/media --projection _id:title').match(/_id=(\d+), title=Faros/) || [])[1];
    if (mid) {
      sh(`am start -a android.intent.action.SEND -t audio/mpeg --eu android.intent.extra.STREAM content://media/external/audio/media/${mid} --grant-read-uri-permission -n ${PKG}/.MainActivity`);
      const imp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.own === ${own0 + 1};`, 30000);
      await sleep(1500); shot('compartir-cancion');
      const si = await js(NI);
      check('una canción compartida desde otra app llega a tu música (la importa Android)', imp, JSON.stringify(si && { antes: own0, ahora: si.own, screen: si.screen, toast: si.toast, log: si.log.slice(-4) }));
    } else check('una canción compartida desde otra app llega a tu música (la importa Android)', false, 'sin el número de «Faros» en el almacén del emulador');
    // el botón de reproducir del widget (lo que llega cuando la app está abierta): pausa y vuelve a sonar
    await U('tab', { view: 'inicio' }); await U('playAny'); await sleep(3000);
    const w0 = (await js(NI)).playing;
    sh(`am start -n ${PKG}/.MainActivity --es orbita_widget_action toggle`);
    const w1 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing === false;`, 8000);
    sh(`am start -n ${PKG}/.MainActivity --es orbita_widget_action toggle`);
    const w2 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing === true;`, 8000);
    const wp = sh(`run-as ${PKG} cat shared_prefs/orbita_widget.xml`);
    check('el botón del widget pausa y vuelve a poner la música, y el widget sabe lo que suena', w0 && w1 && w2 && /name="title"/.test(wp), JSON.stringify({ w0, w1, w2, widget: wp.replace(/\s+/g, ' ').slice(0, 300) }));
    // «atrás» del móvil: cierra lo de encima, luego vuelve a la pantalla de antes, y desde «Ahora» sale de la app (la música sigue)
    // (con toda la música en la cola: las canciones de prueba duran 40 s)
    await U('playIds', { ids: (before && before.ids) || [] }); await sleep(2000);
    await U('np-open'); await sleep(1800);
    sh('input keyevent KEYCODE_BACK'); await sleep(1800);
    const b1 = await js(NI);
    await U('tab', { view: 'listas' }); await sleep(1500);
    sh('input keyevent KEYCODE_BACK'); await sleep(1800);
    const b2 = await js(NI);
    // (como la app de siempre: «atrás» va por las pantallas que se han visto y, al final, sale)
    let top = '', presses = 0; const seen = [];
    for (; presses < 30; presses++) {
      sh('input keyevent KEYCODE_BACK'); await sleep(2200);
      top = sh('dumpsys activity activities | grep -m1 topResumedActivity').trim();
      if (!top.includes(PKG + '/')) { presses++; break; }
      seen.push(await js(NI).then(x => x && x.screen).catch(() => '?'));
    }
    const playingOut = sessState().includes('PLAYING');
    shot('atras-fuera');
    check('«atrás» del móvil: cierra «Ahora suena», vuelve por las pantallas de antes y al final sale de la app con la música sonando', !!b1 && !(b1.wins || []).includes('np') && !!b2 && b2.screen === 'inicio' && !top.includes(PKG + '/') && playingOut,
      JSON.stringify({ b1: b1 && b1.wins, b2: b2 && b2.screen, luego: seen, veces: presses, top: top.slice(-90), sesion: sessState().slice(0, 100) }));
    // (8.1 · otra vez desde su icono, con la música sonando: la animación de entrada sale aunque Órbita ya estuviera en
    //  marcha, y debajo se pone como estaba)
    sh(`am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${PKG}/.MainActivity`);
    for (let k = 0; k < 3; k++) { await sleep(600); shot('icono-entrada-' + (k + 1)); }
    await sleep(1500); await cdpConnect();
    const wi = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.intro === 'hecho' && s.ready && s.shown;`, 15000);
    await sleep(800); shot('icono-dentro');
    const sw = await js(NI).catch(() => null); const iw = sw && sw.introT;
    if (iw) log(`  desde el icono: ${iw.frames} fotogramas, ${iw.f1} en su primer segundo, el hueco más largo ${iw.gap} ms, lo de debajo a los ${iw.calm} ms, se fue a los ${iw.gone} ms · cada fotograma: ${JSON.stringify(iw.coste)}`);
    check('al volver a abrir Órbita desde su icono con la música sonando, sale la animación de entrada y debajo está como estaba', wi && !!iw && iw.warm === true && iw.frames > 3 && iw.gone > iw.start && OCHO.includes((sw.estreno || {}).id) && !!sw && sw.screen === 'inicio' && sessState().includes('PLAYING'),
      JSON.stringify({ wi, intro: sw && sw.intro, estreno: sw && sw.estreno, tiempos: iw, screen: sw && sw.screen, sesion: sessState().slice(0, 80) }));
    // (y abierta por otra cosa —aquí, sin «desde el icono»— con Órbita en marcha, no sale: se ve enseguida)
    for (let q = 0; q < 8; q++) { sh('input keyevent KEYCODE_BACK'); await sleep(2000); if (!sh('dumpsys activity activities | grep -m1 topResumedActivity').includes(PKG + '/')) break; }
    sh(`am start -n ${PKG}/.MainActivity`); await sleep(3500); await cdpConnect();
    { let sx = null; for (let q = 0; q < 4 && !(sx && sx.intro); q++) { if (q) await sleep(1500); sx = await js(NI).catch(() => null); }
      check('abierta por otra cosa con Órbita en marcha (no desde su icono), sin animación de entrada', !!sx && sx.intro === 'no' && sx.ready && sx.shown, JSON.stringify({ intro: sx && sx.intro, screen: sx && sx.screen, err: sx && sx.__err })); }
    // Android cierra la pantalla de Órbita (con la app en segundo plano y la música sonando: pasa en móviles con poca
    // memoria) y luego se vuelve a abrir: se ve como estaba y la música sigue
    const s0 = await js(NI).catch(() => null); const scr0 = s0 && s0.screen;
    // (Android cierra la de ahora y abre otra en el mismo proceso)
    sh('input keyevent KEYCODE_HOME'); await sleep(2500);
    const alive1 = alive(), playing1 = sessState().includes('PLAYING');
    sh(`am start -n ${PKG}/.MainActivity --activity-clear-task`); await sleep(5000);
    const acts = sh(`dumpsys activity activities | grep -c 'ActivityRecord.*${PKG}/.MainActivity'`).trim();
    await cdpConnect();
    const nw = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready && s.shown && s.baseLive;`, 15000);
    await sleep(1500); shot('ventana-nueva');
    const rn = await js(NI);
    const otra = !!s0 && !!rn && rn.act !== s0.act && rn.reattaches > s0.reattaches;
    check('si Android cierra la pantalla de Órbita con la música sonando y se vuelve a abrir, se ve como estaba y la música sigue', otra && alive1 && playing1 && nw && rn.screen === scr0 && sessState().includes('PLAYING') && !!rn.barTitle,
      JSON.stringify({ otraPantalla: otra, cerrada: acts, proceso: alive1, sonaba: playing1, nw, antes: scr0, screen: rn && rn.screen, bar: rn && rn.barTitle, log: rn && rn.log && rn.log.slice(-4) }));
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    check('sin cierres por error con lo que llega de fuera', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= la memoria, con la 6.2 compilada como la que se publica =================
  // (lo de arriba es la compilación de pruebas —debug—, que gasta bastante más que la de verdad; las de antes sí son
  //  las publicadas: así se compara lo mismo con lo mismo. Y también la segunda vez que se abre, ya sin traspaso)
  const memDump = name => { const d = sh(`dumpsys meminfo ${PKG}`); try { fs.writeFileSync(`${OUT}/meminfo-${name}.txt`, d); } catch {} const m = d.match(/TOTAL PSS:\s+(\d+)/) || d.match(/\n\s*TOTAL\s+(\d+)/); return m ? Math.round(+m[1] / 1024) : -1; };
  // ================= 6.2 · «Tu Órbita»: los temas, el modo negro puro, el editor y «Mis temas» (con una foto de cada uno) =================
  const temas = async () => {
    log('\n== Tu Órbita: los temas');
    const L = async () => { const s = await js(NI).catch(() => null); return s && s.look; };
    const near = (a, b, d = 1.5) => Math.abs(((a - b) % 360 + 540) % 360 - 180) <= d;
    await U('playAny'); await sleep(2500);
    // (lo que pone cada tema: tono, intensidad, segundo color, tinte de los fondos, fondo, esquinas, letra y cristal)
    const WANT = {
      obsidian: [262, .55, -28, .6, 'quieto', .55, 'limpia', false], aurora: [158, .95, 105, 1, 'aurora', 1, 'orbita', false],
      cyberpunk: [322, 1, -140, 1, 'quieto', .18, 'retro', false], minimal: [215, .3, -12, .25, 'quieto', .55, 'limpia', false],
      glass: [198, .75, 62, .8, 'portada', 1, 'limpia', true], crimson: [352, .9, 28, 1, 'aurora', 1, 'orbita', false],
      ocean: [192, .95, 38, 1, 'aurora', 1, 'limpia', false], monochrome: [0, 0, 0, 0, 'quieto', .18, 'limpia', false]
    };
    const bad = [];
    for (const id of ['orbita', 'portada', 'obsidian', 'aurora', 'cyberpunk', 'minimal', 'glass', 'crimson', 'ocean', 'monochrome']) {
      await U('estilo', { id }); await sleep(900);
      const l = await L();
      const w = WANT[id];
      const ok = !!l && l.style === id && (id === 'orbita' ? (l.theme === 'auto' && l.d2 === -45 && l.nh === -1 && !l.glass && l.bg === 'aurora' && l.round === 1 && l.titles === 'orbita')
        : id === 'portada' ? (l.theme === 'cover' && near(l.nh, l.h) && Math.abs(l.ns - 1) < .011 && l.bg === 'portada' && !l.glass && l.round === 1 && l.titles === 'orbita' && !l.black)
        : (l.theme === 'tema' && near(l.h, w[0]) && Math.abs(l.s - w[1]) < .011 && Math.abs(l.d2 - w[2]) < .6 && near(l.nh, w[0]) && Math.abs(l.ns - w[3]) < .011 &&
           l.bg === w[4] && Math.abs(l.round - w[5]) < .01 && l.titles === w[6] && l.glass === w[7] && l.black === (w[4] === 'negro')));
      if (!ok) bad.push({ id, l });
      log(`  tema ${id}: ` + JSON.stringify(l));
      await U('tab', { view: 'inicio' }); await sleep(2200); shot(`tema-${id}-ahora`);
      await U('np-open'); await sleep(2200); shot(`tema-${id}-reproductor`);
      await U('np-close'); await sleep(1000);
    }
    check('«Tu Órbita»: los 10 temas (con el de la portada) se ponen con su color, su segundo color, su fondo, sus esquinas, su letra y su cristal', bad.length === 0, JSON.stringify(bad).slice(0, 1500));
    // el modo «Negro puro»: fondo negro del todo (con el tema Aurora, que tiene luces)
    await U('estilo', { id: 'aurora' }); await U('estiloModo', { v: 'negro' }); await sleep(1500);
    const ln = await L();
    await U('tab', { view: 'inicio' }); await sleep(2200); shot('tema-negro-puro-ahora');
    await U('np-open'); await sleep(2200); shot('tema-negro-puro-reproductor'); await U('np-close'); await sleep(1000);
    await U('estiloModo', { v: 'oscuro' }); await sleep(800);
    const lo = await L();
    check('el modo «Negro puro» pone el fondo negro y se quita', !!ln && ln.amoled && ln.black && ln.mode === 'negro' && ln.style === 'aurora' && !!lo && !lo.amoled && !lo.black && lo.mode === 'oscuro', JSON.stringify({ ln, lo }));
    // Ajustes › Aspecto: los temas con su muestra, tu color y «Guardar mi tema»
    await U('estilo', { id: 'orbita' }); await sleep(600);
    const aT = await ajusta('asp', 'tema.lista'); shot('temas-ajustes-1');
    // tu color: un naranja con el segundo color azul, fondos de su color y cristal; se guarda con un nombre
    await U('estiloColor', { h: 28, s: .9 }); await U('estiloColor', { h2: 205 }); await U('estiloTinte', { v: 'color' }); await U('estiloCristal', { on: true }); await sleep(1200);
    const le = await L();
    const aC = await ajusta('asp', 'color.lista'); const guarda = aC.p['tema.guarda']; shot('temas-editor-1'); const aC2 = await ajusta('asp', 'color.tuyo'); shot('temas-editor-2');
    await U('estiloGuardar', { name: 'Prueba naranja' }); await sleep(900);
    const lg = await L();
    await U('estilo', { id: 'ocean' }); await sleep(700);
    await U('estiloMio', { name: 'Prueba naranja' }); await sleep(1000);
    const lm = await L();
    const aM = await ajusta('asp', 'tema.lista', 330); shot('temas-mis-temas');
    check('Ajustes › Aspecto tiene los temas, tu color (con su segundo color y sus fondos) y «Guardar mi tema»', aT.ok && aT.y !== undefined && aC.y !== undefined && aC2.y !== undefined && guarda !== undefined && aM.p['tema.guarda'] === undefined, JSON.stringify({ tema: aT.y, color: aC.y, tuyo: aC2.y, guarda, yaGuardado: aM.p['tema.guarda'] }));
    await U('tab', { view: 'inicio' }); await sleep(2200); shot('tema-mio-ahora');
    await U('estiloBorrar', { name: 'Prueba naranja' }); await sleep(700);
    const lb = await L();
    const edOk = !!le && le.theme === 'tema' && near(le.h, 28) && Math.abs(le.s - .9) < .011 && near(le.h + le.d2, 205) && near(le.nh, 28) && le.ns === 1 && le.glass && le.style === '' &&
      !!lg && lg.mine === 1 && /^m\d+/.test(lg.style) && !!lm && near(lm.h, 28) && near(lm.h + lm.d2, 205) && lm.glass && lm.style === lg.style && !!lb && lb.mine === 0;
    check('«Crea el tuyo»: el editor cambia los colores, el tinte y el cristal; se guarda con un nombre en «Mis temas», se vuelve a poner y se borra', edOk, JSON.stringify({ le, lg, lm, lb }));
    // «Según la portada»: con los dos colores de la canción (se apunta lo que da; las de prueba pueden no traer portada)
    await U('estiloTema', { id: 'cover' }); await sleep(2500);
    const lc = await L();
    log('  según la portada: ' + JSON.stringify(lc));
    await U('tab', { view: 'inicio' }); await sleep(2200); shot('tema-portada-ahora');
    await U('np-open'); await sleep(2200); shot('tema-portada-reproductor'); await U('np-close'); await sleep(1000);
    // y de vuelta al de siempre
    await U('estilo', { id: 'orbita' }); await sleep(1000);
    const lf = await L();
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    check('«Órbita» vuelve al aspecto de siempre (y sin cierres por error con los temas)', !!lf && lf.style === 'orbita' && lf.theme === 'auto' && lf.d2 === -45 && lf.nh === -1 && !lf.glass && !lf.amoled && lc && lc.theme === 'cover' && crashes() === 0,
      JSON.stringify({ lf, lc, crash: crashText().slice(0, 600) }));
  };

  // ================= 6.2 beta 4 · «Crear un remix» (DJ Nova Remix) =================
  let rxId = null;
  const remix = async () => {
    log('\n== DJ Nova Remix');
    const at = (s, n) => { const r = s && s.rects && s.rects[n]; return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const R = async () => { const s = await js(NI).catch(() => null); return s && s.remix; };
    const ids = ((before && before.ids) || []).slice(0, 3);
    // desde el menú «⋮» de la canción que suena: «Crear un remix» abre la ventana con esa canción ya elegida
    await U('tab', { view: 'inicio' }); await sleep(800);
    if (ids.length) await U('playIds', { ids }); else await U('playAny');
    await sleep(2500);
    const now = (await js(NI).catch(() => ({}))).now;
    await U('np-open'); await sleep(2200);
    const moXY = at(await js(NI), 'np-more'); if (moXY) tap(...moXY);
    const moUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('more');`, 5000);
    await sleep(700); shot('remix-menu');
    const rxXY = await delMenu('menu-remix');
    const rxUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('remix') && !s.wins.includes('more');`, 5000);
    // (9.0 beta 4 · se abre en las parejas de esa canción: las busca en ese momento)
    const duoUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const d = (s.remix || {}).duo || {}; return d.buscando === false && (d.cartas || []).length > 0;`, 30000);
    await sleep(1600); shot('remix-ventana');
    const r0 = await R(); const d0 = (r0 || {}).duo || {}; const k0 = d0.cartas || [];
    log('  parejas de la que suena: ' + JSON.stringify(k0));
    check('el menú «⋮» tiene «Crear un remix» y abre su hoja con la canción que suena: en todas las cartas está ella, cada una con su motivo, y al final ella sola', moUp && rxUp && duoUp && !!r0 && r0.open && d0.fase === 1 && r0.picked.includes(now) &&
      k0.every(c => c.ids.includes(now) && !!c.porque) && k0[k0.length - 1].ids.length === 1,
      JSON.stringify({ moUp, rxUp, duoUp, moXY, rxXY, now, picked: r0 && r0.picked, duo: d0 }));
    // tres canciones (las de la prueba: 40 s cada una) y a hacerlo
    // (8.2 · el remix dura lo que elijas, de 5 a 20 min; en el emulador se hace muy despacio: aquí, de 2 min)
    await U('remixOpts', { minPrueba: 2 });
    await U('remixPick', ids.length >= 3 ? { ids } : { n: 3 }); await sleep(1200); shot('remix-elegidas');
    const t0 = Date.now();
    await U('remixStart'); await sleep(2500); shot('remix-haciendo');
    const r1 = await R();
    let mid = false;
    const done = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 300000);
    const secs = Math.round((Date.now() - t0) / 1000);
    await sleep(1500); shot('remix-listo');
    const r2 = await R();
    log('  remix: ' + JSON.stringify(r2 && { step: r2.step, result: r2.result, title: r2.title, dur: r2.dur, err: r2.err, warn: r2.warn, ms: r2.ms, voces: r2.voices, portada: r2.cover, portadaErr: r2.coverErr, pantalla: r2.coverUi, s: secs }));
    log('  plan: ' + (r2 && r2.info || '').slice(0, 1500));
    meter.remix = { s: secs, ms: r2 && r2.ms, dur: r2 && r2.dur };
    rxId = r2 && r2.result || null;
    mid = !!r1 && r1.busy;
    check('el remix lleva la firma de Nova: «NOVA» sobre su sintonía al empezar y «Remixed by NOVA» sobre su cierre al acabar', !!r2 && /\[firma\]/.test(r2.voices || '') && /\[cierre\] Remixed by/.test(r2.voices || '') && !/Esto ha sido/.test(r2.voices || ''),
      JSON.stringify(r2 && { voces: r2.voices }));
    check('«Crear un remix» con 3 canciones: se hace (con su progreso) y se guarda como «DJ Nova Remix · …» en tu música, con su portada',
      done && mid && !!r2 && !!r2.result && !r2.err && r2.dur > 20 && /^DJ .+ Remix · .+ × .+ × .+/.test(r2.title || '') && r2.cover > 1000,
      JSON.stringify({ done, mid, secs, r1: r1 && { busy: r1.busy, step: r1.step, prog: r1.prog }, r2: r2 && { result: r2.result, title: r2.title, dur: r2.dur, err: r2.err, cover: r2.cover, coverErr: r2.coverErr } }));
    // 8.2 beta 1 · Nova QC (en «¡Tu remix está listo!») y su voz con el estilo DJ
    const q2 = (() => { try { return JSON.parse(r2 && r2.qc || '{}'); } catch (e) { return {}; } })();
    log('  Nova QC: ' + (r2 && r2.qc) + ' · ' + (r2 && r2.qcText) + ' · estilos de voz: ' + (r2 && r2.vozEstilos));
    check('8.2: «¡Tu remix está listo!» lleva Nova QC (lo que dura frente a lo pedido, su voz sobre quien canta, efectos sobre la voz…) y su voz va con el estilo DJ',
      !!r2 && q2.dura > 1.5 && q2.dura < 2.6 && q2.pide === 2 && typeof q2.sobreVoz === 'number' && typeof q2.efectosSobreVoz === 'number' && /QC: dura/.test(r2.qcText || '') && /DJ/.test(r2.vozEstilos || ''),
      JSON.stringify(r2 && { qc: r2.qc, qcText: r2.qcText, estilos: r2.vozEstilos }));
    // 8.2 beta 3 · Nova QC completo: tres versiones, elige una (y guarda la segunda para «Otra versión»), con lo creativo
    log('  Nova QC, lo creativo: ' + (r2 && r2.qcCrea));
    check('8.2 beta 3: Nova hace tres versiones, se queda con una (lo dice, con su nota creativa) y guarda la segunda para «Otra versión»',
      !!r2 && q2.versiones === 3 && q2.elegida >= 1 && q2.elegida <= 3 && !!q2.creativa && typeof q2.creativa.puntos === 'number' && Array.isArray(q2.correcciones) && Array.isArray(q2.pruebas) &&
      /He hecho 3 versiones y me quedo con la [123]\.ª/.test(r2.qcCrea || '') && r2.haySegunda === true && r2.segunda === q2.segunda && r2.seed === q2.semilla,
      JSON.stringify(r2 && { versiones: q2.versiones, elegida: q2.elegida, semilla: q2.semilla, segunda: q2.segunda, puntos: q2.puntos, final: q2.final, por: q2.por, correcciones: q2.correcciones, pruebas: q2.pruebas, msQC: q2.msQC, crea: r2.qcCrea, haySegunda: r2.haySegunda, seed: r2.seed }));
    // «Escuchar»: suena el remix, con la hoja abierta (la aguja va por su línea), y su portada en el reproductor
    await toca('remix-escuchar'); await sleep(3000);
    let sp = await js(NI).catch(() => null);
    if (!(sp && sp.now === (r2 && r2.result))) { log('  («Escuchar» no se ha tocado bien: se pone con la orden)'); await U('remixPlay'); await sleep(3000); sp = await js(NI).catch(() => null); }
    shot('remix-escuchando');
    await U('remixClose'); await sleep(700);
    await U('np-open'); await sleep(2500); shot('remix-sonando');
    const cu = (await R() || {}).coverUi;
    log('  portada del remix sonando: ' + JSON.stringify(cu));
    // (la portada la pide la pantalla y la carga Android: también después de que Android vuelva a abrir la pantalla, como
    //  en «ventana nueva», más arriba)
    check('la portada del remix se ve en el reproductor (también con la pantalla vuelta a abrir por Android)', !!cu && cu.ui && cu.bar && cu.cachedL, JSON.stringify(cu));
    await U('np-close'); await sleep(800);
    check('«Escuchar» pone el remix sin cerrar su hoja', !!sp && !!r2 && sp.now === r2.result && sp.playing === true && (sp.wins || []).includes('remix'), JSON.stringify(sp && { now: sp.now, playing: sp.playing, wins: sp.wins }));
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    // ===== 7.0 beta 1 · Remix 2.0: el plan, las opciones, «otra versión» y el estilo pedido a Nova
    const pj = (r) => { try { return JSON.parse(r && r.info || '{}'); } catch (e) { return {}; } };
    const ri = pj(r2);
    // (8.2 · por secciones: si las canciones no dan para lo que dura, alguna vuelve en otra de sus partes: más de 3 trozos, de 3 canciones)
    check('Remix 2.0: el plan lleva el estilo, el tono de cada canción (8A…) y lo que dura cada una (8.2: alguna puede volver en otra de sus partes); hasta 15 canciones',
      ri.style === 'fiesta' && (ri.songs || []).length >= 3 && new Set((ri.songs || []).map(x => x.id)).size === 3 && (ri.songs || []).every(x => /^(\d{1,2}[AB]|\?)$/.test(x.key) && x.secs > 5) && !!r2.opts && r2.opts.max === 15,
      JSON.stringify({ style: ri.style, songs: (ri.songs || []).map(x => [x.key, x.keyOut, x.secs]), trans: ri.trans, opts: r2 && r2.opts }));
    // «Otra versión» con «Larga» y «Reguetón»: sin volver a escuchar las canciones, otro remix en la biblioteca
    await U('remixOpen'); await sleep(900);
    await U('remixOpts', { dur: '8', style: 'regueton', names: true }); await sleep(900);
    const ro = await R();
    await U('remixOther'); await sleep(400);
    const rMid = await R(); await sleep(1500); shot('remix-otra-haciendo');
    const done2 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 360000);
    await sleep(1500); shot('remix-otra-lista');
    const r3 = await R(); const ri3 = pj(r3);
    log('  otra versión: ' + JSON.stringify(r3 && { result: r3.result, title: r3.title, dur: r3.dur, err: r3.err, ms: r3.ms, seed: r3.seed, heard: r3.heard, voces: r3.voices, medio: rMid && rMid.step }));
    log('  plan: ' + (r3 && r3.info || '').slice(0, 1500));
    meter.remixOtra = { ms: r3 && r3.ms, dur: r3 && r3.dur };
    check('Remix 2.0: «Otra versión» (8 min y reguetón) hace otro remix sin volver a escuchar las canciones, y Nova dice sus nombres (8.2: con el estilo Radio)',
      done2 && !!ro && ro.opts.dur === '8' && ro.opts.style === 'regueton' && /Radio/.test(r3 && r3.vozEstilos || '') && !!r3 && !!r3.result && !r3.err && r3.result !== (r2 && r2.result) && / \(otra versión\)$/.test(r3.title || '') &&
      ri3.style === 'regueton' && r3.seed !== 0 && r3.heard >= 3 && !!rMid && !/Escuchando/.test(rMid.step || '') && /(Ahora suena|Y ahora|Con ustedes|Sigue la fiesta con|Llega|Que suene|Subid el volumen|Seguimos con|Sigue sonando|Os dejo con|Para seguir|Y ahora, tranquilos): [^:]/.test(r3.voices || ''),
      JSON.stringify({ done2, ro: ro && ro.opts, r3: r3 && { result: r3.result, title: r3.title, err: r3.err, seed: r3.seed, heard: r3.heard }, medio: rMid && rMid.step, style: ri3.style, trans: ri3.trans }));
    // pidiéndoselo a Nova: «hazme un remix chill» → lo dice y abre la ventana con ese estilo
    await U('remixAgain'); await U('remixClose'); await sleep(500);
    await U('hAsk', { text: 'hazme un remix chill' }); await sleep(2500);
    const sn = await js(NI).catch(() => null);
    shot('remix-pedido-a-nova');
    check('«hazme un remix chill» a Nova abre «Crear un remix» con el estilo «Chill» (sin meter el propio remix que suena)', !!sn && (sn.wins || []).includes('remix') && !!sn.remix && !(sn.remix.picked || []).includes(r2 && r2.result) && sn.remix.opts && sn.remix.opts.style === 'chill',
      JSON.stringify(sn && { wins: sn.wins, picked: sn.remix && sn.remix.picked, opts: sn.remix && sn.remix.opts, chat: (sn.chat || []).slice(-2) }));
    await U('remixOpts', { dur: 'normal', style: 'fiesta', names: true, perso: '', pide: '' });
    // (8.2 beta 1) lo que dura, con tus palabras: «un remix de 20 minutos»
    await U('remixOpts', { pide: 'un remix de 20 minutos' }); await sleep(500);
    const o20 = ((await R()) || {}).opts || {};
    check('8.2: «un remix de 20 minutos», con tus palabras, elige 20 min (las opciones: 5, 8, 12 y 20 min)', o20.dur === '20' && /20 minutos/.test(o20.entiende || ''), JSON.stringify(o20));
    await U('remixOpts', { dur: '5', pide: '' });
    await U('remixClose'); await sleep(600);
    // (8.0 fase 5) pedírselo con tus palabras: «convierte esta pop en techno melódico y mantén la voz»
    try {
      await U('hAsk', { text: 'convierte esta pop en techno melódico y mantén la voz' }); await sleep(2500);
      const sp5 = await js(NI).catch(() => null);
      await sleep(600); shot('remix-pide-techno');
      const o5 = sp5 && sp5.remix && sp5.remix.opts || {};
      // (8.2 beta 2 · «techno melódico» es ya el género Melodic Techno, y «convierte…» lo dice: «Convertir en Melodic Techno»)
      check('«convierte esta pop en techno melódico y mantén la voz»: Nova abre «Crear un remix» con Melodic Techno y su banda, y entiende «convertir» y «con la voz»',
        !!sp5 && (sp5.wins || []).includes('remix') && o5.perso === 'melodic' && o5.banda === true && o5.minNeed === 1 && /Convertir en Melodic Techno/.test(o5.entiende || '') && /con la voz/.test(o5.entiende || ''),
        JSON.stringify(sp5 && { wins: sp5.wins, opts: o5, chat: (sp5.chat || []).slice(-2) }));
      // 8.2 beta 2 · «Convierte esta canción en…»: con un género y su banda basta una canción, que se convierte entera
      // (una de las de la prueba, con su pulso a 120: la importada de la versión web no tiene ritmo)
      await U('remixPick', { titles: ['Pulso'], n: 1 }); await U('remixPaso', { n: 2, mas: false }); await sleep(1200); shot('remix-convertir');
      const rc0 = await R();
      const tc0 = Date.now();
      await U('remixStart'); await sleep(2500); shot('remix-convirtiendo');
      const rc1 = await R();
      const cdone = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 300000);
      await sleep(1500); shot('remix-convertida');
      const rc2 = await R(); const ric = pj(rc2);
      log('  convertida: ' + JSON.stringify(rc2 && { result: rc2.result, title: rc2.title, dur: rc2.dur, err: rc2.err, ms: rc2.ms, conv: rc2.conv, s: Math.round((Date.now() - tc0) / 1000) }));
      log('  plan: ' + (rc2 && rc2.info || '').slice(0, 900));
      meter.convierte = { s: Math.round((Date.now() - tc0) / 1000), ms: rc2 && rc2.ms, dur: rc2 && rc2.dur };
      check('8.2 beta 2: con una canción y Melodic Techno, «Convertir a Melodic Techno» la convierte entera con la banda de Nova (su intro, su batería, su bajo y sus acordes) y la guarda como «… (Melodic Techno · DJ Nova Remix)»',
        cdone && !!rc0 && rc0.picked.length === 1 && rc0.accion === 'Convertir a Melodic Techno' && !!rc1 && rc1.busy && rc1.conv === 'Melodic Techno' &&
        !!rc2 && !!rc2.result && !rc2.err && rc2.conv === 'Melodic Techno' && /\(Melodic Techno · DJ .+ Remix\)$/.test(rc2.title || '') &&
        ric.banda === true && ric.convierte === true && ric.genero === 'melodic' && (ric.nBanda || 0) >= 4 && (ric.songs || []).length === 1 && rc2.dur > 30 && rc2.dur < 100,
        JSON.stringify({ cdone, rc0: rc0 && { picked: rc0.picked, accion: rc0.accion, opts: rc0.opts }, paso: rc1 && { busy: rc1.busy, step: rc1.step, conv: rc1.conv }, rc2: rc2 && { result: rc2.result, title: rc2.title, dur: rc2.dur, err: rc2.err, conv: rc2.conv }, plan: { banda: ric.banda, convierte: ric.convierte, genero: ric.genero, nBanda: ric.nBanda, songs: (ric.songs || []).length } }));
      // 8.2 beta 3 · la convertida: sus tres versiones, probadas en corto (la entrada y un drop, de verdad: con el
      // descodificador de Android); y «Otra versión», con lo mismo, da la segunda sin rehacer nada (ni escuchar ni diseñar)
      const qc2 = (() => { try { return JSON.parse(rc2 && rc2.qc || '{}'); } catch (e) { return {}; } })();
      log('  Nova QC de la convertida: ' + (rc2 && rc2.qcCrea) + ' · pruebas ' + JSON.stringify(qc2.pruebas) + ' · ' + qc2.msQC + ' ms (pruebas ' + qc2.msPruebas + ' ms)');
      check('8.2 beta 3: la convertida, con sus tres versiones probadas en corto (de verdad, con el descodificador de Android)',
        !!rc2 && qc2.versiones === 3 && (qc2.pruebas || []).length >= 1 && (qc2.pruebas || []).every(x => x.antes > -70 && x.despues > -70 && x.nota >= 0 && x.nota <= 1) &&
        /La he probado en corto/.test(rc2.qcCrea || '') && rc2.haySegunda === true,
        JSON.stringify(rc2 && { versiones: qc2.versiones, elegida: qc2.elegida, segunda: qc2.segunda, pruebas: qc2.pruebas, correcciones: qc2.correcciones, crea: rc2.qcCrea, msQC: qc2.msQC, msPruebas: qc2.msPruebas }));
      const tc3 = Date.now();
      await U('remixOther'); await sleep(400);
      const rcMid = await R(); await sleep(1500); shot('remix-convertida-otra');
      const cdone3 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 300000);
      await sleep(1500);
      const rc3 = await R();
      const qc3 = (() => { try { return JSON.parse(rc3 && rc3.qc || '{}'); } catch (e) { return {}; } })();
      log('  otra versión de la convertida: ' + JSON.stringify(rc3 && { result: rc3.result, title: rc3.title, dur: rc3.dur, err: rc3.err, seed: rc3.seed, crea: rc3.qcCrea, medio: rcMid && rcMid.step, s: Math.round((Date.now() - tc3) / 1000) }));
      check('8.2 beta 3: «Otra versión» de la convertida es la segunda de las tres que probó (sin escucharla ni diseñar otra vez), y lo dice',
        cdone3 && !!rc3 && !!rc3.result && !rc3.err && rc3.result !== rc2.result && /\(Melodic Techno · DJ .+ Remix, otra versión\)$/.test(rc3.title || '') &&
        rc3.seed === rc2.segunda && qc3.otra === true && qc3.versiones === 3 && /Es la segunda de las 3 versiones que probé/.test(rc3.qcCrea || '') && rc3.haySegunda === false &&
        !!rcMid && !/Escuchando|Diseñando|Probando/.test(rcMid.step || ''),
        JSON.stringify({ cdone3, medio: rcMid && rcMid.step, rc3: rc3 && { result: rc3.result, title: rc3.title, err: rc3.err, seed: rc3.seed, haySegunda: rc3.haySegunda, crea: rc3.qcCrea }, segunda: rc2 && rc2.segunda }));
      await U('remixAgain'); await sleep(400);
      await U('remixOpts', { perso: 'hiphop' }); await sleep(600);
      const o6 = ((await R()) || {}).opts || {};
      await sleep(500); shot('remix-personalidad');
      check('en «Crear un remix» se elige la personalidad de Nova (Hip-Hop)', o6.perso === 'hiphop', JSON.stringify(o6));
    } catch (e) { check('la prueba de pedirlo con tus palabras terminó', false, e && e.stack || e); }
    // ===== 8.2 beta 4 · «Crear un remix» en tres pasos, «Que lo haga Nova» (el productor), su línea y el retoque por secciones
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      const vis = (s, n) => { const r = rect(s, n); return !!r && r[1] > 60 && r[1] < 2340 && r[3] > 4; };
      // (en la ventana del remix solo se desliza hacia arriba)
      const seeUp = async (n, top = 700) => {
        for (let k = 0; k < 3; k++) {
          const r = rect(await js(NI), n); if (!r) return false;
          const dy = Math.round(r[1] - top); if (dy < 120) return true;
          sh(`input swipe 540 1900 540 ${1900 - Math.min(1000, dy)} 900`); await sleep(1100);
        }
        return true;
      };
      const DONE = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`;
      // paso 1: tus canciones, con «Que lo haga Nova» arriba; «Siguiente» (abajo, siempre a la vista) lleva al paso 2
      await U('remixAgain'); await U('remixOpts', { dur: '5', style: 'fiesta', names: true, perso: '', pide: '', banda: true }); await U('remixOpen'); await sleep(1200);
      await U('remixPick', ids.length >= 3 ? { ids } : { n: 3 }); await sleep(1000); shot('rx4-paso1');
      const s1 = await js(NI).catch(() => ({})); const q1 = s1.remix || {};
      const sigXY = at(s1, 'remix-siguiente'); if (sigXY && sigXY[1] > 80 && sigXY[1] < 2340) tap(...sigXY); else await U('remixPaso', { n: 2 });
      await sleep(1300); shot('rx4-paso2');
      const s2 = await js(NI).catch(() => ({})); const q2 = s2.remix || {};
      // una tarjeta (Deep House: chill, con su banda) y la voz de Nova (poco, con la voz Cinematic)
      const tjXY = at(s2, 'remix-tarjeta-deep'); if (tjXY && tjXY[1] > 80 && tjXY[1] < 1950) tap(...tjXY); else await U('remixTarjeta', { id: 'deep' });
      await sleep(700); await U('remixHabla', { v: 'poco' }); await U('remixVozRx', { v: 'cine' }); await sleep(800); shot('rx4-tarjeta');
      const q3 = (await R()) || {};
      await U('remixPaso', { n: 2, mas: true }); await sleep(900); await seeUp('remix-opciones'); await sleep(700); shot('rx4-mas-opciones');
      const s4 = await js(NI).catch(() => ({})); const q4 = s4.remix || {};
      check('8.2 beta 4: «Crear un remix» en tres pasos: tus canciones (con «Que lo haga Nova» arriba), cómo lo quieres (tarjetas con su dibujo, lo que dura y la voz de Nova; lo demás, en «Más opciones») y crear',
        q1.paso === 1 && !!rect(s1, 'remix-nova-panel') && !!rect(s1, 'remix-pasos') && vis(s1, 'remix-siguiente') && q2.paso === 2 && !!rect(s2, 'remix-tarjeta-festival') && !!rect(s2, 'remix-habla') &&
        q3.tarjeta === 'deep' && !!q3.opts && q3.opts.perso === 'deep' && q3.opts.style === 'chill' && q3.habla === 'poco' && q3.vozRx === 'cine' && q4.masOpc === true && !!rect(s4, 'remix-opciones'),
        JSON.stringify({ q1: { paso: q1.paso, picked: (q1.picked || []).length }, sigXY, q2: { paso: q2.paso }, tjXY, q3: { tarjeta: q3.tarjeta, opts: q3.opts, habla: q3.habla, vozRx: q3.vozRx }, q4: { masOpc: q4.masOpc } }));
      // (y la ventana, larga y bajada, no se mete bajo la barra de arriba —la hora, la batería— ni bajo la raya de gestos)
      // (9.0 beta 4 · la hoja llega hasta abajo del todo; lo que no puede quedar bajo la raya son sus botones)
      const vw = rect(s4, 'ventana'), vc = rect(s4, 'remix-crear'), vBajo = (s4.webY || 0) + (s4.webH || 0) - (s4.inset || 0) * (s4.dens || 1);
      check('8.2 beta 4: la hoja larga (con «Más opciones» abierto y bajada) no queda bajo la barra de arriba, ni sus botones bajo la raya de gestos',
        !!vw && vw[1] >= (s4.topCut || 0) && !!vc && vc[1] > vw[1] && vc[1] + vc[3] <= vBajo + 1, JSON.stringify({ ventana: vw, crear: vc, topCut: s4.topCut, inset: s4.inset, dens: s4.dens, webH: s4.webH, webY: s4.webY }));
      await U('remixHabla', { v: 'mucho' }); await U('remixVozRx', { v: 'auto' }); await U('remixPaso', { n: 1, mas: false });
      await U('remixOpts', { dur: '5', style: 'fiesta', names: true, perso: '', pide: '', banda: true });
      // «Que lo haga Nova» desde el menú «⋮» de una canción: con ella sola y «para correr», Nova lo hace todo (y con «Cuánto habla: Nada», sin hablar)
      await U('remixAgain'); await U('remixPick', { titles: ['Pulso'], n: 1 }); const pulso = (((await R()) || {}).picked || [])[0];
      await U('remixAgain'); await U('remixClose'); await sleep(500);
      await U('remixMenu', { id: pulso }); await sleep(1300); shot('rx4-menu-nova');
      const nvXY = await delMenu('menu-nova');
      const nvUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('remix') && !s.wins.includes('more');`, 5000);
      if (!nvUp) { await U('win-close', { id: 'more' }); await U('remixOpenNova', { id: pulso }); }
      await sleep(1100); shot('rx4-nova');
      const n0 = (await R()) || {};
      await U('remixHabla', { v: 'nada' });
      const tn = Date.now();
      await U('remixNova', { frase: 'para correr' }); await sleep(2500);
      // (mientras: lo que entiende de la canción y la línea del remix, que se dibuja y se enciende)
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && (!r.busy || (!!r.linea && r.linea.n > 0 && r.rprog > 0.1));`, 300000);
      await sleep(800); shot('rx4-nova-haciendo');
      const nMid = (await R()) || {};
      const ndone = await until(DONE, 360000);
      await sleep(1500); shot('rx4-nova-listo');
      const n1 = (await R()) || {};
      meter.productor = { s: Math.round((Date.now() - tn) / 1000), ms: n1.ms, dur: n1.dur };
      log('  productor: ' + JSON.stringify({ result: n1.result, title: n1.title, err: n1.err, conv: n1.conv, perso: n1.opts && n1.opts.perso, entiendo: nMid.entiendo, linea: n1.linea, ficha: n1.ficha, proyecto: n1.proyecto, voces: n1.voices, s: meter.productor.s }));
      log('  Nova QC del productor: ' + (n1.qcCrea || ''));
      // (8.3 · con «menos es más» la banda no toca encima de su estribillo: con esta canción corta, «Intro → Estribillo»)
      check('8.2 beta 4: «Que lo haga Nova» (en el menú «⋮» de cada canción): con una canción y «para correr», lo hace todo ella: entiende la canción, elige un género de fiesta (con su banda), dibuja la línea del remix y lo hace',
        nvXY && nvUp && n0.paso === 1 && n0.novaFoco === true && (n0.picked || []).length === 1 && n0.picked[0] === pulso && ndone && !!n1.result && !n1.err && n1.auto === true &&
        (nMid.entiendo || []).length >= 1 && /BPM/.test((nMid.entiendo || [])[0] || '') && ['festival', 'edm', 'house'].includes(n1.opts && n1.opts.perso) && !!n1.conv &&
        !!n1.linea && n1.linea.n >= 2 && !!n1.ficha && /^Intro/.test(n1.ficha.forma || '') && !!n1.ficha.genero && n1.ficha.puntos >= 0 &&
        !!n1.proyecto && n1.proyecto.auto === true && n1.proyecto.modo === 'qc' && n1.tieneProyecto === true,
        JSON.stringify({ nvXY, nvUp, n0: { paso: n0.paso, foco: n0.novaFoco, picked: n0.picked }, pulso, mid: { entiendo: nMid.entiendo, linea: nMid.linea && nMid.linea.n, rprog: nMid.rprog, step: nMid.step },
          n1: { result: n1.result, title: n1.title, err: n1.err, auto: n1.auto, conv: n1.conv, opts: n1.opts, linea: n1.linea, ficha: n1.ficha, proyecto: n1.proyecto, tiene: n1.tieneProyecto } }));
      check('8.2 beta 4: con «Cuánto habla: Nada», Nova no habla en ese remix', n1.voices === 'sin voz (nada)' && n1.proyecto && n1.proyecto.habla === 'nada', JSON.stringify({ voces: n1.voices, proyecto: n1.proyecto }));
      await U('remixHabla', { v: 'mucho' });
      // el retoque por secciones: toca un drop de la línea y «Otro drop»: Nova lo rehace con ese cambio, sin tocar lo demás
      const secs0 = (n1.linea && n1.linea.secs) || [];
      // (8.3 · con «menos es más» la banda no toca los drops de la canción: la línea dice sus partes —estribillo, estrofa…—)
      let kd = secs0.findIndex(x => x.k === 'drop'); for (const k of ['estribillo', 'ritmo', 'estrofa']) if (kd < 0) kd = secs0.findIndex(x => x.k === k);
      if (kd < 0) kd = secs0.findIndex((x, i) => i > 0 && x.k !== 'final');
      await U('remixSel', { k: kd >= 0 ? kd : 0 }); await sleep(800); await seeUp('remix-retoque', 1000); await sleep(700); shot('rx4-retoque');
      const tr = Date.now();
      await U('remixRetoca', kd >= 0 ? { k: kd, que: 'otro' } : { kind: 'ritmo', que: 'otro' }); await sleep(2500);
      const rMid = (await R()) || {};
      const rdone = await until(DONE, 360000);
      await sleep(1500); shot('rx4-retocado');
      const n2 = (await R()) || {};
      const secs2 = (n2.linea && n2.linea.secs) || [];
      const igual = secs0.length > 0 && JSON.stringify(secs0.map(x => [x.k, x.j0, x.j1])) === JSON.stringify(secs2.map(x => [x.k, x.j0, x.j1]));
      meter.retoque = { s: Math.round((Date.now() - tr) / 1000), ms: n2.ms };
      log('  retoque: ' + JSON.stringify({ result: n2.result, title: n2.title, err: n2.err, retocado: n2.retocado, crea: n2.qcCrea, proyecto: n2.proyecto, antes: n2.antes, igual, medio: rMid.step, s: meter.retoque.s }));
      check('8.2 beta 4 (8.3): el remix se retoca por secciones: «Otro drop» u «Otra variante» en su línea y Nova lo rehace (otra variante de su banda o, donde no toca, un arpegio o un filtro), sin tocar lo demás (la misma línea), y lo guarda como «… (retocado)»',
        rdone && !!n2.result && !n2.err && n2.result !== n1.result && / \(retocado\)$/.test(n2.title || '') && /He cambiado mi banda|arpegio que casa|filtro que se abre/.test(n2.retocado || '') &&
        !!n2.proyecto && n2.proyecto.retoques === 1 && igual && /Lo he retocado como me pediste/.test(n2.qcCrea || '') && n2.antes === n1.result && !/Escuchando|Diseñando tres/.test(rMid.step || ''),
        JSON.stringify({ rdone, kd, medio: rMid.step, n2: { result: n2.result, title: n2.title, err: n2.err, retocado: n2.retocado, proyecto: n2.proyecto, antes: n2.antes, crea: n2.qcCrea }, igual, secs0, secs2 }));
      // «Quitar el de antes» lo borra; y el retocado se vuelve a abrir desde su menú «⋮»: «Retocar por secciones»
      await U('remixQuitaAntes'); await sleep(900);
      const n3 = (await R()) || {};
      await U('remixClose'); await sleep(500);
      await U('remixMenu', { id: n2.result }); await sleep(1300); shot('rx4-menu-retocar');
      const rtXY = await delMenu('menu-retocar');
      const rtUp = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('remix') && !s.wins.includes('more');`, 5000);
      await sleep(1300); shot('rx4-proyecto');
      const n4 = (await R()) || {};
      check('8.2 beta 4: «Quitar el de antes» lo borra, y el remix retocado se vuelve a abrir desde su menú «⋮» («Retocar por secciones») con su línea y su proyecto',
        n3.antes === '' && rtXY && rtUp && n4.result === n2.result && !!n4.proyecto && n4.proyecto.retoques === 1 && !!n4.linea && n4.linea.n === secs2.length && n4.paso === 3,
        JSON.stringify({ antes: n3.antes, rtXY, rtUp, n4: { result: n4.result, proyecto: n4.proyecto, linea: n4.linea && n4.linea.n, paso: n4.paso } }));
      await U('remixAgain'); await U('remixClose'); await sleep(500);
    } catch (e) { check('la prueba de la 8.2 beta 4 terminó', false, e && e.stack || e); }
    // ===== 8.2 beta 5 · el Estudio desde cualquier canción (con una sola, y se añaden más dentro) y «Que lo haga Nova» del todo sola
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      const CAB = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`;
      await U('remixAgain'); await U('remixPick', { titles: ['Pulso'], n: 2 }); const dos = (((await R()) || {}).picked || []).slice(0, 2);
      await U('remixAgain'); await U('remixClose'); await sleep(500);
      await U('remixMenu', { id: dos[0] }); await sleep(1300); shot('est83-menu');
      const esXY = await delMenu('menu-estudio'); if (!esXY) { await U('win-close', { id: 'more' }); await U('cabOpen', { ids: [dos[0]] }); }
      const up1 = await until(CAB, 90000);
      await sleep(1500); shot('est83-una');
      const c1 = ((await js(NI).catch(() => ({}))) || {}).cabina || {};
      // (9.0 beta 4 · «Añadir canciones», al final de la lista, abre tu música: se toca una y «Añadir»)
      await enLista('cab-anadir', 1300); await toca('cab-anadir');
      let eli = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.rects || {})['cab-anadir-lista'];`, 8000);
      if (!eli) { await U('cabAnadir', { on: true }); await sleep(1200); eli = !!(await sitio9('cab-anadir-lista')); }
      await sleep(1200); await enLista('cab-anadir-' + dos[1], 1100, 'cab-anadir-lista'); const tE = await toca('cab-anadir-' + dos[1], 4000); await sleep(900); shot('est83-anadir');
      const sA = await js(NI).catch(() => ({})); const tL = tE && await toca('cab-anadir-listo', 4000); await sleep(1500);
      if (!tL) { log('  (no se ha podido tocar su fila: se añade con la orden)'); await U('cabAnadir', { on: false }); await U('cabAdd', { id: dos[1] }); await sleep(1500); }
      const up2 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan && c.ids.length === 2;`, 90000);
      await sleep(1000); shot('est83-dos');
      const c2 = ((await js(NI).catch(() => ({}))) || {}).cabina || {};
      check('8.2 beta 5: «Abrir en el Estudio» en el menú «⋮» de una canción abre el Estudio con ella sola, y dentro se añaden más',
        esXY && up1 && (c1.ids || []).length === 1 && c1.ids[0] === dos[0] && !c1.err && eli && !!rect(sA, 'cab-anadir-lista') && up2 && (c2.ids || []).length === 2 && c2.ids[1] === dos[1] && !c2.err,
        JSON.stringify({ esXY, up1, c1: { ids: c1.ids, err: c1.err, total: c1.total }, eli, tE, tL, lista: rect(sA, 'cab-anadir-lista'), up2, c2: { ids: c2.ids, err: c2.err, total: c2.total } }));
      await U('cabClose'); await sleep(800);
      // «Que lo haga Nova» sin elegir ninguna canción: las elige ella y lo hace todo (con una entrada que no es la de antes y
      // sus efectos elegidos)
      await U('remixAgain'); await U('remixOpts', { dur: '5', style: 'fiesta', names: true, perso: '', pide: '', banda: true }); await U('remixOpen'); await sleep(1000);
      const tz = Date.now();
      await U('remixNova', { frase: '' }); await sleep(2500);
      const z0 = (await R()) || {};
      const zdone = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 420000);
      await sleep(1500); shot('est83-nova-sola');
      const z1 = (await R()) || {};
      const inf = (() => { try { return JSON.parse(z1.info || '{}'); } catch (e) { return {}; } })();
      meter.novaSola = { s: Math.round((Date.now() - tz) / 1000), ms: z1.ms };
      log('  Nova sola: ' + JSON.stringify({ picked: z0.picked, result: z1.result, title: z1.title, err: z1.err, perso: z1.opts && z1.opts.perso, entrada: inf.entrada, recetas: inf.recetas, ficha: z1.ficha, voces: z1.voices, s: meter.novaSola.s }));
      check('8.2 beta 5: «Que lo haga Nova» sin elegir canciones: las elige ella y lo hace todo, con una entrada nueva (no el bombo solo) que dice su ficha',
        (z0.picked || []).length >= 1 && zdone && !!z1.result && !z1.err && z1.auto === true && !!inf.entrada && inf.entrada !== 'bombo' && !!z1.ficha && !!z1.ficha.entrada,
        JSON.stringify({ picked: z0.picked, zdone, result: z1.result, err: z1.err, auto: z1.auto, entrada: inf.entrada, recetas: inf.recetas, ficha: z1.ficha }));
      await U('remixAgain'); await U('remixClose'); await sleep(500);
    } catch (e) { check('la prueba de la 8.2 beta 5 terminó', false, e && e.stack || e); }
    // ===== 8.2 beta 6 · los géneros latinos: su tarjeta (Salsa) y «Que lo haga Nova» con «conviértela en bachata»
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      await U('remixAgain'); await U('remixOpts', { dur: '5', style: 'fiesta', names: true, perso: '', pide: '', banda: true }); await U('remixOpen'); await sleep(1000);
      await U('remixPick', { n: 1 }); await sleep(800);
      await U('remixPaso', { n: 2 }); await sleep(1200);
      // (la tarjeta de Salsa va más abajo: se baja hasta ella, como haría quien la busca)
      let sl = await js(NI).catch(() => ({})); let r = rect(sl, 'remix-tarjeta-salsa');
      for (let k = 0; k < 4 && (!r || r[1] + r[3] > 1900); k++) { sh('input swipe 540 1700 540 1000 900'); await sleep(1100); sl = await js(NI).catch(() => ({})); r = rect(sl, 'remix-tarjeta-salsa'); }
      shot('lat86-tarjetas');
      if (r && r[1] > 80 && r[1] + r[3] < 2000) tap(Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)); else await U('remixTarjeta', { id: 'salsa' });
      await sleep(900); shot('lat86-salsa');
      const t1 = (await R()) || {};
      check('8.2 beta 6: la tarjeta «Salsa» (con su dibujo) elige la salsa con su banda; también están Cumbia, Bachata y Dembow',
        !!r && t1.tarjeta === 'salsa' && !!t1.opts && t1.opts.perso === 'salsa' && !!rect(sl, 'remix-tarjeta-cumbia') && !!rect(sl, 'remix-tarjeta-bachata') && !!rect(sl, 'remix-tarjeta-dembow'),
        JSON.stringify({ r, tarjeta: t1.tarjeta, opts: t1.opts, otras: ['cumbia', 'bachata', 'dembow'].map(x => !!rect(sl, 'remix-tarjeta-' + x)) }));
      // «Que lo haga Nova» con tus palabras: una canción, a bachata, con su banda
      await U('remixAgain'); await U('remixOpts', { dur: '5', style: 'fiesta', names: true, perso: '', pide: '', banda: true }); await U('remixOpen'); await sleep(1000);
      await U('remixPick', { n: 1 }); await sleep(800);
      const tz = Date.now();
      await U('remixNova', { frase: 'conviértela en bachata' }); await sleep(2500);
      const bdone = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 420000);
      await sleep(1500); shot('lat86-bachata');
      const b1 = (await R()) || {};
      const inf = (() => { try { return JSON.parse(b1.info || '{}'); } catch (e) { return {}; } })();
      meter.bachata = { s: Math.round((Date.now() - tz) / 1000), ms: b1.ms };
      log('  bachata: ' + JSON.stringify({ result: b1.result, title: b1.title, err: b1.err, perso: b1.opts && b1.opts.perso, banda: inf.banda, genero: inf.genero, entrada: inf.entrada, ficha: b1.ficha, voces: b1.voices, s: meter.bachata.s }));
      check('8.2 beta 6: «Que lo haga Nova» con «conviértela en bachata»: la hace Bachata, con su banda, y su ficha lo dice',
        bdone && !!b1.result && !b1.err && !!b1.opts && b1.opts.perso === 'bachata' && inf.banda === true && inf.genero === 'bachata' && !!b1.ficha && JSON.stringify(b1.ficha).includes('Bachata'),
        JSON.stringify({ bdone, result: b1.result, err: b1.err, perso: b1.opts && b1.opts.perso, banda: inf.banda, genero: inf.genero, ficha: b1.ficha }));
      await U('remixAgain'); await U('remixClose'); await sleep(500);
    } catch (e) { check('la prueba de la 8.2 beta 6 terminó', false, e && e.stack || e); }
    // ===== 8.2 beta 7 · los efectos de mesa de DJ: su familia en el Estudio, y se añade uno (el scratch) a una canción
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      const fxl = (c, id) => { try { return JSON.parse(((c && c.fx) || {})[id] || '[]'); } catch (e) { return null; } };
      const tapR = async (n) => { const r = rect(await js(NI), n); if (!r || r[1] < 80 || r[1] + r[3] > 2330) return false; tap(Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)); return true; };
      const CAB = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`;
      await U('remixAgain'); await U('remixPick', { n: 1 }); const una = (((await R()) || {}).picked || []).slice(0, 1);
      await U('remixAgain'); await U('remixClose'); await sleep(500);
      await U('cabOpen', { ids: una });
      const up = await until(CAB, 90000); await sleep(1200);
      const W = 's:' + una[0];
      await U('cabSel', { sel: W }); await sleep(900);
      await U('cabAbre', { que: 'fx', on: true }); await U('cabFxPick', { where: W, fam: 'dj' }); await sleep(1000);
      // (la lista de la familia «Mesa de DJ»: se baja hasta ella, con el scratch a la vista)
      await enLista('cab-fx-tipo-scratch', 1300); await sleep(500);
      const sl = await js(NI).catch(() => ({}));
      shot('mesa87-lista');
      const ids = ['filtro_dj', 'flanger', 'phaser', 'espiral', 'helice', 'ruido', 'tono', 'rebobinado', 'scratch'];
      const vistos = ids.filter(x => !!rect(sl, 'cab-fx-tipo-' + x));
      const chip = !!rect(sl, 'cab-fx-fams') && (sl.cabina || {}).fxFam === 'dj';
      const ts = await tapR('cab-fx-tipo-scratch'); await sleep(1300);
      let c1 = ((await js(NI).catch(() => ({}))) || {}).cabina || {};
      if (!(fxl(c1, una[0]) || []).some(x => x.t === 'scratch')) { await U('cabFxAdd', { where: W, t: 'scratch' }); await sleep(1000); c1 = ((await js(NI).catch(() => ({}))) || {}).cabina || {}; }
      const up2 = await until(CAB, 60000); await sleep(800); shot('mesa87-scratch');
      c1 = ((await js(NI).catch(() => ({}))) || {}).cabina || {};
      const f1 = fxl(c1, una[0]) || [];
      check('8.2 beta 7: en el Estudio está la familia «Mesa de DJ» con sus 9 efectos, y el scratch se añade a una canción',
        up && chip && vistos.length === ids.length && f1.length === 1 && f1[0].t === 'scratch' && up2 && !c1.err,
        JSON.stringify({ up, chip, vistos, ts, fx: f1, up2, err: c1.err }));
      await U('cabClose'); await sleep(800);
    } catch (e) { check('la prueba de la 8.2 beta 7 terminó', false, e && e.stack || e); }
    // ===== 8.2 beta 8 · la voz natural: en el remix (paso 2), si Nova aún no tiene la voz HD, se ofrece bajarla a un toque
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      await U('remixAgain'); await U('remixOpts', { dur: '5', style: 'fiesta', names: true, perso: '', pide: '', banda: true }); await U('remixOpen'); await sleep(1000);
      await U('remixHabla', { v: 'mucho' }); await U('remixPick', { n: 1 }); await sleep(800);
      await U('remixPaso', { n: 2 }); await sleep(1200);
      let sl = await js(NI).catch(() => ({})); let r = rect(sl, 'remix-voz-hd');
      for (let k = 0; k < 7; k++) { const q = rect(sl, 'remix-voz-hd') || rect(sl, 'remix-vozrx'); if (q && q[1] >= 300 && q[1] + q[3] <= 1900) break; const d = q ? Math.max(-1100, Math.min(1100, q[1] - 1100)) : 800; sh(`input swipe 540 1500 540 ${1500 - d} 1500`); await sleep(1300); sl = await js(NI).catch(() => ({})); }
      r = rect(sl, 'remix-voz-hd'); shot('voz88-remix');
      // (8.3 · y arriba, lo que recomienda Nova para esa canción: género y estilo, con un botón «Usar»)
      const RC = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.rects && s.rects['remix-recom']);`;
      await U('remixPaso', { n: 1 }); await sleep(900); await U('remixPaso', { n: 2 }); await sleep(900);
      const rc = await until(RC, 60000); await sleep(800); shot('mm83-recom');
      const sr = await js(NI).catch(() => ({}));
      check('8.3: en el paso 2, Nova recomienda un género y un estilo para tus canciones', rc && !!rect(sr, 'remix-recom'), JSON.stringify({ rc, r: rect(sr, 'remix-recom') }));
      const hd = !!(sl.nv && sl.nv.hd);
      check('8.2 beta 8: en el remix (paso 2), si Nova no tiene la voz HD, se ofrece bajarla a un toque (y si ya la tiene, no)',
        !!rect(sl, 'remix-vozrx') && (hd ? !r : !!r), JSON.stringify({ hd, r, vozrx: rect(sl, 'remix-vozrx'), nv: sl.nv && { key: sl.nv.key, hd: sl.nv.hd } }));
      await U('remixAgain'); await U('remixClose'); await sleep(500);
    } catch (e) { check('la prueba de la 8.2 beta 8 terminó', false, e && e.stack || e); }
    await U('remixOpts', { dur: 'normal', style: 'fiesta', names: true, perso: '', pide: '', banda: true });
    await U('remixClose'); await sleep(600);
    // 9.0 · el botón «Remix» de Inicio abre «Crear un remix»
    await U('tab', { view: 'inicio' }); await sleep(1500); shot('inicio-remix');
    { const t = await toca('inicio-remix'); const ab = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('remix');`, 6000); await sleep(900); shot('remix-desde-inicio');
      check('el botón «Remix» de Inicio se ve sin bajar y abre «Crear un remix»', t && ab, JSON.stringify({ t, ab }));
      await U('remixClose'); await sleep(600); }
    check('sin cierres por error con el remix', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= 7.0 beta 2 · la Cabina de DJ =================
  // (tres de las canciones de prueba que van a 120: con «Domingo», que va a 108, Nova solo deja pasos cortos)
  const tresA120 = async () => { const m = (((await js(NI).catch(() => null)) || {}).nueve || {}).ids || {}, l = ['Faros', 'Pulso', 'Marea lenta'].map(t => m[t]).filter(Boolean); return l.length === 3 ? l : ((before && before.ids) || []).slice(0, 3); };
  const cabina = async () => {
    log('\n== Cabina de DJ');
    const rect = (s, n) => s && s.rects && s.rects[n] || null;
    const at = (s, n) => { const r = rect(s, n); return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const C = async () => { const s = await js(NI).catch(() => null); return s && s.cabina; };
    // (solo si se ve en la pantalla: lo de más abajo, sin deslizar, no se toca)
    const tapAt = async (n) => { const xy = at(await js(NI), n); if (!xy || xy[1] < 80 || xy[1] > 2330) return false; tap(...xy); return true; };
    const see = (n, top) => enLista(n, top);
    const pj = (c) => (c && c.plan) || {};
    const ids = await tresA120();
    // desde «Crear un remix»: tres canciones y «Montarlo yo en el Estudio»
    await U('remixAgain'); await U('remixOpen'); await sleep(900);
    await U('remixPick', ids.length >= 3 ? { ids } : { n: 3 }); await sleep(900);
    await sinTeclado('en «Crear un remix»');
    // (el botón queda abajo de la ventana: si no se ve, se abre igual que con él)
    await enHoja('remix-cabina', 1700); const tapped = await tapAt('remix-cabina'); if (!tapped) await U('cabOpen');
    log('  «Montarlo yo en el Estudio» tocado: ' + tapped);
    const upQ = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`;
    let up = await until(upQ, 150000);
    // (8.2 beta 2 · y si al abrirse el Estudio está el teclado, se cierra; si con eso se cerrase el Estudio, se vuelve a abrir)
    if (await sinTeclado('al abrir el Estudio')) { await sleep(600); if (!(await until(upQ, 1500))) { await U('cabOpen'); up = await until(upQ, 150000); } }
    // (de partida, en el orden de Nova)
    await U('cabAuto'); await sleep(1500); shot('cabina-arriba');
    const c0 = await C(); const p0 = pj(c0);
    log('  cabina: ' + JSON.stringify(c0 && { ids: c0.ids, marks: c0.marks, total: c0.total, trozos: c0.trozos, err: c0.err, plan: (JSON.stringify(c0.plan) || '').slice(0, 900) }));
    check('«Montarlo yo en el Estudio» enseña las canciones con su ritmo, su tono, lo que dura y si casan (verde, amarilla o roja)',
      up && !!c0 && c0.ids.length === 3 && (p0.songs || []).length === 3 && (c0.marks || []).length === 2 && (p0.songs || []).every(x => /^(\d{1,2}[AB]|\?)$/.test(x.key) && x.bpm > 40) && c0.total > 20,
      JSON.stringify({ up, tapped, c0: c0 && { ids: c0.ids, marks: c0.marks, total: c0.total, err: c0.err, busy: c0.busy, open: c0.open } }));
    // (9.0 beta 4 · lo que es de todo el remix va plegado al final: la órbita de los tonos se abre tocándola)
    await see('cab-s-tonos', 900); const tR = await tapAt('cab-s-tonos'); await sleep(900); if (!(await sitio9('cab-rueda'))) { await U('cabAbre', { que: 'tonos', on: true }); await sleep(900); }
    await see('cab-rueda', 420); await sleep(700); shot('cabina-rueda');
    check('9.0 beta 4: lo que es de todo el remix va plegado, y al tocar «La órbita de los tonos» se abre', tR && !!(await sitio9('cab-rueda')), JSON.stringify({ tR, rueda: await sitio9('cab-rueda') }));
    await U('cabAbre', { que: 'tonos', on: false });
    // mover una canción con el dedo, por su asa: la primera, debajo de la segunda; «Deshacer» la devuelve, y «Nova las ordena» también
    await see('cab-c-0', 520); await sleep(500);
    const lleva9 = async (a, b) => {
      const s = await js(NI).catch(() => null), x = at(s, 'cab-asa-' + a), y = at(s, 'cab-asa-' + b); if (!x || !y) return false;
      const z = y[1] + (b > a ? 40 : -40), n = 8; sh(`input motionevent DOWN ${x[0]} ${x[1]}`); await sleep(350);
      for (let k = 1; k <= n; k++) { sh(`input motionevent MOVE ${x[0]} ${Math.round(x[1] + (z - x[1]) * k / n)}`); await sleep(120); }
      await sleep(900); shot('cabina-llevando'); sh(`input motionevent UP ${x[0]} ${z}`); await sleep(1500);
      // (aquí cada fotograma puede tardar medio segundo, y el trozo baja a su sitio antes de cambiar)
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.cabina.ids.join() !== ${JSON.stringify(((s && s.cabina && s.cabina.ids) || []).join())};`, 5000); return true;
    };
    const tA = await lleva9(0, 1);
    const c1 = await C(); shot('cabina-movida');
    const tD = await tapAt('cab-deshacer'); await sleep(1300); const c1b = await C();
    // (varios órdenes pueden casar igual de bien, y si ya va en uno de esos no lo toca: se la pide desde uno que case peor. Lo que sigue va con el que deje; las marcas: 0 casan, 1 con ajuste, 2 chocan)
    const choca9 = c => ((c && c.marks) || []).reduce((a, b) => a + b, 0); let c1c = null;
    for (const [i, j] of [[0, 1], [1, 2], [0, 1], [1, 2], [0, 1]]) { await U('cabLleva', { i, j }); await sleep(900); c1c = await C(); if (choca9(c1c) > choca9(c0)) break; }
    await see('cab-ordena', 700); const tO = await tapAt('cab-ordena'); await sleep(1500); if (!tO) { await U('cabAuto'); await sleep(1000); }
    const c2 = await C(), va9 = (c2 && c2.ids) || [];
    check('9.0 beta 4: en el Estudio un trozo se lleva con el dedo a otro sitio, y «Deshacer» lo devuelve al suyo',
      tA && !!c1 && c1.ids[0] === c0.ids[1] && c1.ids[1] === c0.ids[0] && (pj(c1).songs || [])[0]?.id === c0.ids[1] && c1.puede === true && tD && !!c1b && c1b.ids.join() === c0.ids.join(),
      JSON.stringify({ tA, antes: c0 && c0.ids, llevada: c1 && c1.ids, tD, deshecho: c1b && c1b.ids }));
    check('«Nova las ordena» las pone en un orden que casa tan bien como el suyo', !!c1c && !!c2 && va9.slice().sort().join() === c0.ids.slice().sort().join() && choca9(c2) <= choca9(c0) && (choca9(c1c) <= choca9(c0) || va9.join() !== c1c.ids.join()),
      JSON.stringify({ suyo: [c0.ids, c0.marks], antes: c1c && [c1c.ids, c1c.marks], tO, nova: c2 && [c2.ids, c2.marks] }));
    // el trozo de la segunda: empieza en el compás 4 (así hay sitio para un paso largo) y se acorta arrastrando su final
    await U('cabSeg', { i: 1, body: 4, len: 12 }); await sleep(600);
    await see('cab-c-1', 900); await tapAt('cab-c-1'); await sleep(900);
    await see('cab-c-1', 420); await sleep(700);
    const c3 = await C(); const s3 = await js(NI);
    const tz = (c3 && c3.trozos && c3.trozos[1]) || [0, 0, 1];
    const ro = rect(s3, 'cab-onda'); const dens = s3.dens || 2.625;
    let dragged = false;
    if (ro && tz[2] > 0) {
      const pad = 15 * dens, bw = (ro[2] - 2 * pad) / tz[2];
      const xe = ro[0] + pad + (tz[0] + tz[1]) * bw + 5 * dens, y = ro[1] + ro[3] / 2;
      sh(`input swipe ${Math.round(xe)} ${Math.round(y)} ${Math.round(xe - 3.6 * bw)} ${Math.round(y)} 900`); dragged = true; await sleep(1400);
    }
    shot('cabina-trozo');
    const c4 = await C(); const tz4 = (c4 && c4.trozos && c4.trozos[1]) || [];
    check('el trozo de una canción se elige (desde el compás 4) y se cambia arrastrando su final en la onda',
      tz[0] === 4 && tz[1] === 12 && dragged && tz4[0] === 4 && tz4[1] >= 8 && tz4[1] <= 10 && (c4?.segs || []).includes(va9[1]),
      JSON.stringify({ antes: tz, despues: tz4, onda: ro, segs: c4 && c4.segs }));
    // el paso de la 1 a la 2: «Filtro» y luego «Personalizado», moviendo una curva con el dedo
    await U('cabSel', { sel: '' }); await sleep(600);
    await see('cab-t-0', 900); await tapAt('cab-t-0'); await sleep(900);
    await see('cab-t-0', 420); await sleep(500);
    await tapAt('cab-tipo-filtro'); await sleep(1000);
    const c5 = await C(); shot('cabina-paso');
    await see('cab-t-0', 420); await tapAt('cab-tipo-personal'); await sleep(1200);
    await see('cab-curvas-0', 520); await sleep(500);
    const s6 = await js(NI); const rc = rect(s6, 'cab-curvas-0');
    if (rc) sh(`input swipe ${Math.round(rc[0] + rc[2] / 2)} ${Math.round(rc[1] + rc[3] * 0.3)} ${Math.round(rc[0] + rc[2] / 2)} ${Math.round(rc[1] + rc[3] - 4)} 900`);
    await sleep(1500);
    // (a veces el emulador suelta el dedo antes de llegar abajo: un segundo intento, como haría cualquiera)
    { const cx = await C(); const cvx = (cx && cx.curvas && cx.curvas[0]) || []; if (rc && !(cvx[2] < 0.15)) { sh(`input swipe ${Math.round(rc[0] + rc[2] / 2)} ${Math.round(rc[1] + rc[3] * 0.5)} ${Math.round(rc[0] + rc[2] / 2)} ${Math.round(rc[1] + rc[3] - 4)} 1200`); await sleep(1500); } }
    shot('cabina-personalizado');
    const c6 = await C(); const tr5 = (pj(c5).trans || [])[0] || {}, tr6 = (pj(c6).trans || [])[0] || {};
    const cv = (c6 && c6.curvas && c6.curvas[0]) || [];
    check('el paso se elige («Filtro») y en «Personalizado» sus curvas se mueven con el dedo (el volumen de la que se va, a cero en medio)',
      tr5.t === 'filtro' && tr6.t === 'personal' && tr6.curvas === true && cv.length === 40 && cv[2] < 0.15 && cv[0] > 0.9,
      JSON.stringify({ filtro: tr5, personal: tr6, curva: cv.slice(0, 5), rect: rc }));
    // escuchar el paso: se hace solo ese trozo y suena
    await see('cab-escuchar', 1300); await tapAt('cab-escuchar');
    const pvOn = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!s.cabina && s.cabina.pv.state === 'sonando';`, 90000);
    await sleep(2500); shot('cabina-escuchando');
    const c7 = await C(); const ply = (await js(NI).catch(() => ({}))).playing;
    await U('cabStop'); await sleep(600);
    check('«Escuchar el paso» hace solo ese paso (unos 30 s) y lo pone, con la música de Órbita en pausa',
      pvOn && !!c7?.pv && c7.pv.dur > 8 && c7.pv.dur < 75 && c7.pv.pos > 0.5 && ply !== true, JSON.stringify({ pvOn, pv: c7 && c7.pv, playing: ply }));
    // guardar el proyecto, cerrar y volver a abrirlo desde «Crear un remix»
    await tapAt('cab-guardar'); await sleep(900);
    const c8 = await C();
    await U('cabClose'); await sleep(1000);
    // (los guardados van en su fila, a la derecha de «Montarlo yo en el Estudio»: se pasa con el dedo)
    await U('remixAgain'); await U('remixOpen'); await sleep(1500); await enHoja('remix-proyectos', 1700);
    for (let k = 0; k < 4; k++) { const r = await sitio9('remix-proy-0'), f = await sitio9('remix-proyectos'); if (!r || !f || r[0] + r[2] / 2 < 900) break; const y = Math.round(f[1] + f[3] / 2); sh(`input swipe 900 ${y} 420 ${y} 700`); await sleep(1000); }
    shot('cabina-proyectos');
    const pr = await tapAt('remix-proy-0');
    const back = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`, 60000);
    await sleep(800);
    const c9 = await C(); const tr9 = (pj(c9).trans || [])[0] || {};
    check('el proyecto se guarda y se vuelve a abrir desde «Crear un remix» tal cual (orden, trozo y paso)',
      !!c8 && c8.projects.length >= 1 && !!c8.proj && pr && back && (c9?.ids || []).join() === va9.join() && tr9.t === 'personal' && (c9?.trozos?.[1] || [])[0] === 4 && c9?.proj === c8.proj,
      JSON.stringify({ guardado: c8 && { proj: c8.proj, projects: c8.projects }, pr, back, abierto: c9 && { ids: c9.ids, proj: c9.proj, trozos: c9.trozos, paso: tr9 } }));
    // hacer el remix con lo de la Cabina
    await tapAt('cab-hacer'); await sleep(2500);
    const done = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 360000);
    await sleep(1500); shot('cabina-remix-listo');
    const r1 = (await js(NI).catch(() => ({}))).remix || {}; let ri = {}; try { ri = JSON.parse(r1.info || '{}'); } catch (e) { }
    log('  remix de la cabina: ' + JSON.stringify({ result: r1.result, title: r1.title, dur: r1.dur, err: r1.err, ms: r1.ms }) + ' · ' + (r1.info || '').slice(0, 900));
    check('«Hacer el remix» hace el remix con lo de la Cabina: tu orden, tu trozo y tu paso «personalizado»',
      done && !!r1.result && !r1.err && (ri.songs || []).map(x => x.id).join() === va9.join() && ((ri.trans || [])[0] || {}).t === 'personal' && ((ri.songs || [])[1] || {}).body === 4,
      JSON.stringify({ done, r: { result: r1.result, err: r1.err }, orden: (ri.songs || []).map(x => x.id), trans: ri.trans }));
    // «Retocar en la Cabina» lo abre tal cual; y pedírselo a Nova
    await U('remixClose'); await sleep(500);
    await U('hAsk', { text: 'abre la cabina' }); await sleep(2500);
    const sn = await js(NI).catch(() => null);
    check('«abre la cabina» a Nova abre la Cabina como estaba', !!sn && (sn.wins || []).includes('cabina'), JSON.stringify(sn && { wins: sn.wins, chat: (sn.chat || []).slice(-2) }));
    await U('cabClose'); await sleep(500);
    await U('cabRetocar'); 
    const rt = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`, 60000);
    const c10 = await C();
    // (9.0 beta 4 · como se hizo en el Estudio, se abre como lo dejaste: solo es tuyo el paso que cambiaste)
    const tipos = l => (l || []).map(x => x.t).join();
    check('«Retocar en el Estudio» abre el remix hecho, como lo dejaste: el mismo orden y los mismos pasos', rt && !!c10 && c10.ids.join() === va9.join() && c10.own.includes(va9[0] + '>' + va9[1]) && tipos(pj(c10).trans) === tipos(ri.trans),
      JSON.stringify(c10 && { ids: c10.ids, own: c10.own, pasos: tipos(pj(c10).trans), hecho: tipos(ri.trans) }));
    // con el modo claro
    await U('estilo', { id: 'orbita' }); await U('estiloModo', { v: 'claro' }); await sleep(1800);
    await U('cabSel', { sel: 't:0' }); await sleep(900); await see('cab-t-0', 420); await sleep(700); shot('cabina-claro');
    await U('cabAbre', { que: 'tonos', on: true }); await sleep(700); await see('cab-rueda', 420); await sleep(700); shot('cabina-claro-tonos');
    await U('estiloModo', { v: 'oscuro' }); await sleep(1000);
    // borrar el proyecto
    await U('cabClose'); await sleep(400);
    const before2 = ((await C()) || {}).projects || [];
    await U('cabDel', { id: (before2[0] || {}).id || '' }); await sleep(400);
    const after2 = ((await C()) || {}).projects || [];
    check('un proyecto se borra', before2.length >= 1 && after2.length === before2.length - 1, JSON.stringify({ antes: before2.length, despues: after2.length }));
    await U('remixAgain'); await U('remixClose'); await sleep(500);
    check('sin cierres por error con la Cabina', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= 9.0 beta 4 · el remix: las parejas que propone Nova, las partes en otro orden y el Estudio, trozo a trozo =================
  // (las canciones de la prueba son un tono de 40 s: con una sola parte no hay a dónde volver. Esta se hace aquí, a su ritmo y con sus partes —intro de 8 compases,
  //  estrofa 16, estribillo 16, estrofa 16, estribillo 16 y final 8— y entra en Órbita compartiéndola)
  const conPartes = async (titulo, bpm, est, cor, bajo) => {
    const q = 60 / bpm, c = 4 * q, f = titulo.toLowerCase().replace(/ /g, '-') + '.mp3';
    const notas = (l, v) => l.map(h => `${v}*sin(2*PI*${h}*t)`).join('+'), bombo = v => `${v}*sin(2*PI*(45*mod(t,${q})+90*(1-exp(-30*mod(t,${q})))/30))*exp(-12*mod(t,${q}))`;
    const a = notas(est, 0.05) + '+' + bombo(0.5);
    const b = notas(cor, 0.08) + '+' + bombo(0.9) + `+0.2*sgn(sin(2*PI*${bajo}*t))*exp(-6*mod(t,${q}))+0.15*(2*random(0)-1)*exp(-60*mod(t+${q / 2},${q}))`;
    const segs = [[8, notas(est, 0.05)], [16, a], [16, b], [16, a], [16, b], [8, `(1-t/${8 * c})*(${notas(est, 0.05)})`]];
    execSync(`ffmpeg -loglevel error -y ${segs.map(([n, e]) => `-f lavfi -i "aevalsrc='${e}':s=44100:d=${(n * c).toFixed(6)}"`).join(' ')} -filter_complex "[0][1][2][3][4][5]concat=n=6:v=0:a=1,volume=0.9" -ac 2 -ar 44100 -b:a 128k -metadata title="${titulo}" -metadata artist="Prueba ${titulo.slice(-1)}" -metadata album="Con partes" musica/${f}`);
    return await comparte(f, titulo);
  };
  const remix9 = async () => {
    log('\n== El remix de la 9.0 beta 4');
    const R = async () => { const s = await js(NI).catch(() => null); return (s && s.remix) || {}; };
    const D = async () => (await R()).duo || {};
    const C = async () => { const s = await js(NI).catch(() => null); return (s && s.cabina) || {}; };
    const hasta = (que, ms) => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix || {}, d = r.duo || {}, c = s.cabina || {}; return ${que};`, ms);
    const par = c => c.ids.slice().sort().join('+');
    const suyas = {};
    try {
      const llegan = [await conPartes('Marea A', 120, [220, 261.63, 329.63], [174.61, 220, 261.63], 87.31), await conPartes('Marea B', 124, [174.61, 220, 261.63], [220, 261.63, 329.63], 110)];
      await U('win-close', { id: 'saber' }); await despeja(); await U('cabClose'); await U('remixAgain'); await U('remixClose'); await U('remixModo', { m: 'remix' }); await sleep(800);
      { const m = (((await js(NI).catch(() => null)) || {}).nueve || {}).ids || {}; suyas.a = m['Marea A']; suyas.b = m['Marea B']; }
      check('9.0 beta 4: las dos canciones con partes de la prueba entran en Órbita', llegan[0] && llegan[1] && !!suyas.a && !!suyas.b, JSON.stringify({ llegan, suyas }));

      // 1 · desde Inicio: Nova ya trae las parejas pensadas, cada una con su motivo
      await U('tab', { view: 'inicio' }); await sleep(1500);
      const tI = await toca('inicio-remix'); if (!tI) await U('remixOpen');
      const hay = await hasta(`s.wins.includes('remix') && d.buscando === false && (d.cartas || []).length > 1 && (d.oye || 0) === 0`, 150000); await sleep(1800); shot('rx9-cartas');
      const s0 = (await js(NI).catch(() => null)) || {}, V = s0.rects || {}, r0 = s0.remix || {}, d0 = r0.duo || {}, k0 = d0.cartas || [];
      log('  parejas: ' + JSON.stringify(k0) + ' · ' + d0.parejas);
      check('9.0 beta 4: al abrir el remix desde Inicio, Nova trae parejas de tus canciones ya pensadas: ninguna repetida, cada una con su motivo, y la de delante es la que se haría',
        hay && d0.fase === 1 && k0.length > 1 && k0.every(c => c.ids.length === 2 && c.ids[0] !== c.ids[1] && !!c.porque) && new Set(k0.map(par)).size === k0.length && (r0.picked || []).join() === k0[0].ids.join() && (k0[0].casan || !k0.some(c => c.casan)),
        JSON.stringify({ tI, hay, duo: d0, picked: r0.picked }));
      check('9.0 beta 4: la carta de delante y sus botones caben en la pantalla sin deslizar', ['remix-duo-0', 'remix-duo-1', 'remix-porque', 'remix-otras', 'remix-elijo', 'remix-siguiente'].every(n => seVe(V[n])),
        JSON.stringify(Object.fromEntries(['remix-duo-0', 'remix-duo-1', 'remix-porque', 'remix-otras', 'remix-elijo', 'remix-siguiente'].map(n => [n, V[n] || null]))));

      // 2 · se pasan con el dedo; tocar una canción la cambia por otra que case; «Otras» trae más
      const m0 = V['remix-mazo'], y0 = m0 ? Math.round(m0[1] + m0[3] * 0.45) : 0;
      if (m0) { sh(`input swipe ${Math.round(m0[0] + m0[2] * 0.78)} ${y0} ${Math.round(m0[0] + m0[2] * 0.2)} ${y0} 350`); await hasta('d.va === 1', 5000); await sleep(1300); }
      const r1 = await R(), d1 = r1.duo || {}, c1 = (d1.cartas || [])[1] || { ids: [] }; shot('rx9-otra-carta');
      check('9.0 beta 4: las cartas se pasan con el dedo, y el remix se haría con la que queda delante', d1.va === 1 && c1.ids.length === 2 && (r1.picked || []).join() === c1.ids.join(), JSON.stringify({ mazo: m0, va: d1.va, picked: r1.picked, carta: c1 }));
      const tC = await toca('remix-duo-1'); await hasta(`d.cambios > ${d1.cambios || 0}`, 15000); await sleep(1500); shot('rx9-cambiada');
      const r2 = await R(), d2 = r2.duo || {}, c2 = (d2.cartas || [])[d1.va || 0] || { ids: [] };
      check('9.0 beta 4: al tocar una canción de la carta, Nova la cambia por otra que casa, y la otra se queda en su sitio',
        tC && d2.cambios === (d1.cambios || 0) + 1 && c2.ids[0] === c1.ids[0] && !!c2.ids[1] && c2.ids[1] !== c1.ids[1] && !!c2.porque && c2.casan === true && (r2.picked || []).join() === c2.ids.join(), JSON.stringify({ tC, antes: c1, luego: c2, cambios: [d1.cambios, d2.cambios], picked: r2.picked }));
      const vistas = new Set([...k0, ...(d2.cartas || [])].map(par));
      const tO = await toca('remix-otras'); await hasta(`d.buscando === false && d.n !== ${d2.n}`, 30000); await sleep(1600); shot('rx9-otras');
      const d3 = await D(), k3 = d3.cartas || [];
      check('9.0 beta 4: «Otras» trae parejas que aún no habías visto', tO && d3.n !== d2.n && d3.va === 0 && k3.length > 0 && k3.some(c => !vistas.has(par(c))), JSON.stringify({ tO, n: [d2.n, d3.n], va: d3.va, cartas: k3 }));

      // 3 · «Elegir yo»: las dos de la prueba, tocándolas en la lista; al dar a «Listo», su carta queda delante
      const tE = await toca('remix-elijo'); await hasta('d.fase === 2 && d.fichas > 0', 8000); await sleep(1200); shot('rx9-elegir-yo');
      const marca9 = async id => { const n = 'remix-c-' + id; return (await toca(n, 1500)) || ((await enLista(n, 1100, 'remix-lista')) && (await toca(n))); };
      const mA = await marca9(suyas.a); await hasta('d.casan > 0', 60000); await sleep(1200); shot('rx9-elegir-yo-casan'); const dA = await D();
      const mB = await marca9(suyas.b); await sleep(900); shot('rx9-elegir-yo-dos'); const dB = await D();
      const tL = await toca('remix-listo'); await hasta('d.fase === 1', 5000); await sleep(1500); shot('rx9-la-tuya');
      const r4 = await R(), d4 = r4.duo || {}, c4 = (d4.cartas || [])[0] || { ids: [] };
      check('9.0 beta 4: «Elegir yo»: al marcar una, Nova dice cuáles casan con ella; con las dos marcadas y «Listo», la tuya queda delante de las demás',
        tE && !!mA && (dA.casan || 0) > 0 && !!mB && (dB.mias || []).join() === [suyas.a, suyas.b].join() && tL && d4.fase === 1 && c4.tuya === true && c4.ids.join() === [suyas.a, suyas.b].join() && (r4.picked || []).join() === c4.ids.join() && (d4.cartas || []).length > 1,
        JSON.stringify({ tE, mA, casan: dA.casan, mB, mias: dB.mias, tL, fase: d4.fase, carta: c4, picked: r4.picked }));

      // 4 · el remix: con dos canciones con partes, las alterna, vuelve a las dos y no sigue el orden de sus partes. Y se oye mientras lo hace
      await U('remixOpts', { minPrueba: 2.5 });
      const tS = await toca('remix-siguiente'); await hasta('d.fase === 3', 5000); await sleep(1300); shot('rx9-como');
      const t0 = Date.now(); const tH = await toca('remix-crear'); if (!tH) await U('remixStart');
      const v = { estados: [], fases: [], linea: 0, sono: -1, max: 0, toca: false }; let fin = false, fotoL = false, fotoS = false;
      while (Date.now() - t0 < 900000) {
        const r = await R(), d = r.duo || {}, p = r.previa || {}, e = p.estado || '';
        if (d.fase && v.fases[v.fases.length - 1] !== d.fase) v.fases.push(d.fase);
        if (r.busy) {
          if (e && v.estados[v.estados.length - 1] !== e) v.estados.push(e);
          v.linea = Math.max(v.linea, (r.linea || {}).n || 0);
          if (!fotoL && v.linea > 0 && (r.rprog || 0) > 0.15) { fotoL = true; await sleep(700); shot('rx9-haciendo'); }
          if (e === 'lista' && !v.toca) v.toca = await toca('mezcla-previa', 2500);
          if (e === 'sonando') { if (v.sono < 0) v.sono = Math.round((Date.now() - t0) / 1000); v.max = Math.max(v.max, p.seg || 0); if (!fotoS && v.max > 3) { fotoS = true; shot('rx9-suena-haciendo'); } }
        } else if (r.result || r.err) { fin = true; break; }
        await sleep(900);
      }
      const secs = Math.round((Date.now() - t0) / 1000); await sleep(1800); shot('rx9-listo');
      const s5 = (await js(NI).catch(() => null)) || {}, r5 = s5.remix || {}; let i5 = {}; try { i5 = JSON.parse(r5.info || '{}'); } catch (e) { }
      const tr = i5.songs || [];
      log('  remix: ' + JSON.stringify({ secs, result: r5.result, title: r5.title, dur: r5.dur, err: r5.err, ms: r5.ms, v, trozos: tr.map(x => [x.id === suyas.a ? 'A' : x.id === suyas.b ? 'B' : x.id, x.body, x.len]), pasos: (i5.trans || []).map(x => x.t), efectos: i5.novaFx }));
      meter.remix9 = { s: secs, dur: r5.dur };
      check('9.0 beta 4: el remix de dos canciones con partes las alterna, vuelve a las dos y cambia de orden sus partes (una de más adelante suena antes que otra de más atrás)',
        fin && !!r5.result && !r5.err && tr.length >= 4 && tr.every((x, i) => !i || x.id !== tr[i - 1].id) && [suyas.a, suyas.b].every(q => tr.filter(x => x.id === q).length >= 2) && tr.some((x, i) => tr.slice(0, i).some(y => y.id === x.id && y.body > x.body)),
        JSON.stringify({ fin, secs, result: r5.result, err: r5.err, trozos: tr.map(x => [x.id, x.body, x.len]) }));
      check('9.0 beta 4: mientras hace el remix se ve su línea y se puede oír; al acabar sigue la buena, guardada, desde donde iba',
        tH && v.fases.includes(4) && v.linea >= 4 && v.sono > 0 && v.sono < secs && v.max > 1 && (r5.duo || {}).fase === 5 && s5.now === r5.result && s5.playing === true && ((s5.pos || {}).pos || 0) >= v.max - 4,
        JSON.stringify({ tS, tH, v, secs, fase: (r5.duo || {}).fase, now: s5.now, playing: s5.playing, pos: s5.pos }));
      if (s5.playing) { await U('toggle'); await sleep(600); }

      // 5 · «Retocar en el Estudio»: se abre tal cual, trozo a trozo; «Que salga otra vez», «Deshacer» y «Que lo monte Nova»
      await enHoja('remix-retocar', 1700); await sleep(500); shot('rx9-listo-abajo'); const tR = await toca('remix-retocar'); if (!tR) await U('cabRetocar');
      const up = await until(CABINA, 120000); await sleep(1500); shot('rx9-estudio');
      const e0 = await C(), de = id => (id || '').split('~')[0];
      check('9.0 beta 4: «Retocar en el Estudio» abre el remix tal cual, trozo a trozo, con las canciones que vuelven',
        up && (e0.ids || []).length === tr.length && e0.ids.every((x, i) => de(x) === tr[i].id) && new Set(e0.ids).size === e0.ids.length && e0.canciones === 2 && (e0.trozos || []).every((t, i) => t[0] === tr[i].body && t[1] === tr[i].len),
        JSON.stringify({ tR, up, ids: e0.ids, canciones: e0.canciones, trozos: e0.trozos }));
      await U('cabSel', { sel: 's:' + (e0.ids || [])[1] }); await sleep(900); await enLista('cab-otra-vez', 1200); await sleep(500); shot('rx9-estudio-trozo');
      const tV = await toca('cab-otra-vez'); if (!tV) await U('cabOtraVez', { i: 1 }); await until(CABINA, 60000); await sleep(1300); const e1 = await C(); shot('rx9-estudio-otra-vez');
      const tX = await toca('cab-deshacer'); if (!tX) await U('cabDeshacer'); await until(CABINA, 60000); await sleep(1300); const e2 = await C();
      check('9.0 beta 4: «Que salga otra vez» repite el trozo justo detrás, y «Deshacer» lo quita',
        (e1.ids || []).length === tr.length + 1 && de(e1.ids[2]) === de(e0.ids[1]) && !e0.ids.includes(e1.ids[2]) && (e2.ids || []).join() === e0.ids.join(), JSON.stringify({ tV, tX, antes: e0.ids, otra: e1.ids, luego: e2.ids }));
      await enLista('cab-monta', 700); await sleep(500); const tM = await toca('cab-monta'); if (!tM) await U('cabMonta');
      await hasta(`c.montando === false && c.semilla !== ${e2.semilla} && !c.busy && !!c.plan`, 120000); await sleep(1800); shot('rx9-estudio-montado');
      const e3 = await C(), p3 = e3.plan || {};
      check('9.0 beta 4: «Que lo monte Nova», en el Estudio, monta otro remix con las mismas canciones, y se puede deshacer',
        e3.montando === false && e3.semilla !== e2.semilla && (e3.ids || []).length >= 2 && new Set(e3.ids.map(de)).size === 2 && (p3.songs || []).length === e3.ids.length && e3.puede === true, JSON.stringify({ tM, semilla: [e2.semilla, e3.semilla], ids: e3.ids, puede: e3.puede, err: e3.err }));

      // 6 · y al cerrarlo todo no queda nada suyo en la pantalla
      await U('cabClose'); await sleep(500); await U('remixClose'); await despeja(); await sleep(1200);
      const q = Object.keys((((await js(NI).catch(() => null)) || {}).rects) || {}).filter(n => /^(remix|cab|mashup|mezcla)-/.test(n));
      check('9.0 beta 4: al cerrar el remix y el Estudio no queda nada suyo en la pantalla', q.length === 0, JSON.stringify(q));
      if (r5.result) await U('del', { id: r5.result });
    } catch (e) { check('la prueba del remix de la 9.0 beta 4 terminó', false, e && e.stack || e); }
    // (como estaba: sin las dos canciones de aquí, que las demás partes no esperan)
    await U('remixOpts', { minPrueba: 2 }); await U('remixAgain'); await U('remixClose'); await U('cabClose');
    for (const id of [suyas.a, suyas.b]) if (id) await U('del', { id });
    await sleep(600);
    check('sin cierres por error con el remix de la 9.0 beta 4', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= 7.0 beta 3 · voces separadas =================
  // ================= 8.3 beta 3 · el karaoke: Nova le quita la voz a una canción (después de voces(): con el separador ya bajado) y suena con su letra =================
  const karaoke = async () => {
    log('\n== Karaoke');
    const R = async () => { const s = await js(NI).catch(() => null); return s && s.remix; };
    try {
      const KI = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.karaoke || {};`;
      const K = async () => (await js(KI).catch(() => ({}))) || {};
      // (una canción de verdad: recién instalada, por partes, las primeras son las de muestra, que no se pueden cantar)
      await U('remixAgain'); await U('remixPick', { n: 30 }); const todas = (((await R()) || {}).picked || []); const una = [todas.find(x => !/^demo/.test(x)) || todas[0]].filter(Boolean);
      await U('remixAgain'); await U('remixClose'); await sleep(500);
      await U('karaokeBorrar'); await sleep(500);
      await U('karaokeAbrir', { id: una[0] }); await sleep(2500);
      shot('kar83-separando');
      const k0 = await K();
      const SUENA = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; return k.sonando && k.pos > 1 || k.estado === 'error';`;
      const ok1 = await until(SUENA, 400000); await sleep(1500);
      const k1 = await K(); shot('kar83-cantando');
      await sleep(2500); const k2 = await K();
      check('8.3 beta 3: el karaoke le quita la voz a la canción y empieza a sonar (y avanza)',
        ok1 && k1.sonando && k1.estado !== 'error' && k2.pos > k1.pos + 1 && k0.abierta,
        JSON.stringify({ una, k0: { estado: k0.estado, abierta: k0.abierta }, k1: { estado: k1.estado, prog: k1.prog, pos: k1.pos, letra: k1.letra, lineas: k1.lineas, dur: k1.dur, err: k1.err }, pos2: k2.pos }));
      await U('karaokeGuia', { g: 'toda' }); await U('karaokeTono', { t: 2 }); await sleep(2500);
      const k3 = await K(); shot('kar83-tono');
      check('8.3 beta 3: voz guía «Toda» y dos semitonos arriba, y sigue sonando',
        k3.guia === 'toda' && k3.tono === 2 && k3.sonando && k3.pos > k2.pos, JSON.stringify({ guia: k3.guia, tono: k3.tono, sonando: k3.sonando, pos: k3.pos, esperando: k3.esperando }));
      await U('karaokePlay'); await sleep(1200); const k4 = await K(); await sleep(1500); const k5 = await K();
      check('8.3 beta 3: «Pausa» la para (no avanza)', !k4.sonando && Math.abs(k5.pos - k4.pos) < 0.3, JSON.stringify({ p4: k4.pos, p5: k5.pos, s4: k4.sonando }));
      { await U('karaokePlay'); await sleep(1800); const a0 = (await K()).sonando; sh('su 0 am broadcast -a android.media.AUDIO_BECOMING_NOISY'); await sleep(2000); const a1 = await K(); check('9.0 repaso: al quitar los auriculares, el karaoke se calla', a0 && !a1.sonando, JSON.stringify({ a0, luego: a1.sonando, toast: ((await js(NI).catch(() => null)) || {}).toast })); }
      // (que acabe de separar, para guardarla)
      const LISTO = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; return k.estado === 'listo' || k.estado === 'error';`;
      await U('karaokePlay'); await until(LISTO, 400000); const k6 = await K();
      await U('karaokeGuia', { g: 'no' }); await U('karaokeTono', { t: 0 });
      await U('karaokeCerrar'); await sleep(1200); const k7 = await K();
      check('8.3 beta 3: al cerrar el karaoke se para el sonido (y la canción queda guardada)', !k7.abierta && !k7.sonando && k6.estado === 'listo' && k7.guardadas >= 1,
        JSON.stringify({ estado: k6.estado, sepMs: k6.sepMs, sepSecs: k6.sepSecs, abierta: k7.abierta, sonando: k7.sonando, guardadas: k7.guardadas }));
      await U('karaokeAbrir', { id: una[0] }); await sleep(800);
      const ok8 = await until(SUENA, 20000); const k8 = await K(); shot('kar83-guardada');
      check('8.3 beta 3: la segunda vez con la misma canción suena al momento (ya estaba sin voz)', ok8 && k8.deCache && k8.sonando, JSON.stringify({ deCache: k8.deCache, sonando: k8.sonando, estado: k8.estado }));
      // 9.0 beta 5 · cada salto (y cada vuelta de «Practicar») estrena salida de sonido y suelta la vieja, donde otro hilo puede estar escribiendo
      // (de ocho en ocho, sin esperar a que se pinte la pantalla entre medias: de uno en uno el emulador solo daba 45 en medio minuto y no caía ni la versión con el fallo)
      let saltos = 0; for (let v = 0; v < 4 && !crashText(); v++) saltos += Number(await js(`const P = Capacitor.Plugins.OrbitaUi; let n = 0; const t0 = Date.now(); while (n < 160 && Date.now() - t0 < 8000) { await Promise.all(Array.from({ length: 8 }, () => P.natUi({ type: 'karaokeSeek', o: { s: 2 + (n++ * 7) % 24 } }))); await new Promise(r => setTimeout(r, 10 + (n % 6) * 9)); } return n;`).catch(() => 0)) || 0;
      await sleep(1500); const kS = await K(); await sleep(1500); const kS2 = await K(); const caidaS = crashText();
      check('9.0 beta 5: ir de un lado a otro de la canción muchas veces seguidas no cierra la app, y sigue sonando desde el último sitio', saltos > 60 && !caidaS && kS.sonando && kS2.pos > kS.pos + .8, JSON.stringify({ saltos, sonando: kS.sonando, pos: kS.pos, pos2: kS2.pos, caida: String(caidaS || '').slice(0, 300) }));
      // 8.4 beta 7 · con nota (el micrófono de prueba «canta» la canción: el emulador no tiene a nadie cantando, y las
      // canciones de prueba no tienen voz que separar, así que el «cantante» es la música en mono y se la canta igual)
      // (si otra parte dejó «Con nota» puesto con el micrófono de verdad, primero se quita: el de prueba solo entra al ponerlo)
      await U('karaokeNota', { on: false }); await sleep(300); await U('karaokeNota', { on: true, prueba: 'musica' }); await U('karaokeNivel', { n: 1 }); await sleep(400);
      await U('karaokeSeek', { s: 0 }); await sleep(6000); shot('kar84-nota-cantando');
      // (9.0 · hacer la foto deja al emulador, que dibuja sin tarjeta gráfica, un par de segundos sin medir: se mira cuando ya ha vuelto a oír)
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return ((s.karaoke || {}).nota || {}).vivo > 0;`, 8000);
      const k9 = await K();
      const FIN = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; return k.acabado && !!k.nota && !k.nota.calificando && k.nota.resultado && k.nota.resultado.nota !== undefined;`;
      const okF = await until(FIN, 90000); await sleep(1000); const k10 = await K(); shot('kar84-nota-final');
      const n9 = k9.nota || {}, n10 = k10.nota || {}, rr = n10.resultado || {};
      log('  nota: ' + JSON.stringify({ cantando: n9, final: n10 }));
      check('8.4 beta 7: con nota, te escucha mientras cantas y, al acabar, te da tu nota (cantándola igual: afinación alta) y la guarda como tu mejor nota',
        okF && n9.on && n9.oyendo && n9.micSecs > 2 && n9.medidas > 100 && n9.vivo > 0 && k10.acabado && rr.nota >= 50 && rr.afinacion >= 0.85 && n10.mejor === rr.nota && n10.record,
        JSON.stringify({ okF, cantando: { on: n9.on, oyendo: n9.oyendo, micSecs: n9.micSecs, medidas: n9.medidas, vivo: n9.vivo }, final: { acabado: k10.acabado, resultado: rr, mejor: n10.mejor, record: n10.record, err: n10.err } }));
      // 8.4 beta 9 · nota a nota mientras cantas (¡Perfecto!, Bien…), el desglose al acabar, el historial y el récord por nivel
      const vv = n10.vivas || {};
      check('8.4 beta 9: nota a nota mientras cantas («¡Perfecto!», «Bien»…) y, al acabar, cuántas de cada, en Normal, con tu historial',
        (vv.perfectas + vv.buenas) > 0 && rr.nivel === 1 && (rr.perfectas + rr.buenas) > 0 && rr.base >= 0 && n10.hist >= 1 && n10.micModo === 'prueba',
        JSON.stringify({ vivas: vv, nivel: rr.nivel, perfectas: rr.perfectas, buenas: rr.buenas, casi: rr.casi, falladas: rr.falladas, racha: rr.racha, base: rr.base, extra: rr.extra, hist: n10.hist, micModo: n10.micModo, retraso: n10.retraso }));
      await U('karaokeNivel', { n: 2 }); await sleep(300); const k11 = await K();
      await U('karaokeNivel', { n: 1 }); await sleep(300); const k12 = await K();
      check('8.4 beta 9: el récord va por nivel (en Difícil aún no hay; en Normal sigue el tuyo)',
        (k11.nota || {}).nivel === 2 && (k11.nota || {}).mejor === -1 && (k12.nota || {}).nivel === 1 && (k12.nota || {}).mejor === rr.nota,
        JSON.stringify({ dificil: { nivel: (k11.nota || {}).nivel, mejor: (k11.nota || {}).mejor }, normal: { nivel: (k12.nota || {}).nivel, mejor: (k12.nota || {}).mejor } }));
      // 8.4 beta 10 · «Grabarme»: tu voz (la del «cantante» de prueba) con la música, a m4a; escucharla y guardarla en tu música
      await U('karaokeNota', { on: false, prueba: false }); await sleep(300);
      await U('karaokeGrabar', { on: true, prueba: 'musica' }); await sleep(400);
      // (la canción ya acabó: «play» la empieza otra vez desde el principio)
      await U('karaokePlay'); await sleep(5000); const kg0 = await K(); shot('kar84b10-grabando');
      const TOMA = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; const a = k.actuacion || {}; return k.acabado && ['guardada', 'corta', 'error'].includes(a.estado);`;
      const okT = await until(TOMA, 150000); await sleep(1000); const kg1 = await K(); shot('kar84b10-actuacion');
      const a1 = kg1.actuacion || {};
      await U('actuacionEscuchar'); await sleep(2500); const a2 = (await K()).actuacion || {}; await U('actuacionEscuchar'); await sleep(300);
      const a3 = (await K()).actuacion || {};   // (9.0 · se guarda sola)
      const lib = (await js(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ids || s.lib || null;`).catch(() => null));
      log('  actuación: ' + JSON.stringify({ grabando: kg0.actuacion, lista: a1, sonando: a2.oyendo, guardada: a3 }));
      check('8.4 beta 10: «Grabarme» graba tu voz mientras cantas y, al acabar, la junta con la música (m4a), la guarda sola en tu música y se puede escuchar',
        okT && kg0.grabar && kg0.sonando && (kg0.actuacion || {}).grabado > 2 && a1.estado === 'guardada' && a1.seg > 10 && a1.bytes > 100000 && a1.ganancia > 0 && a2.oyendo && a3.estado === 'guardada' && !!a3.guardada,
        JSON.stringify({ okT, grabar: kg0.grabar, sonando: kg0.sonando, grabando: kg0.actuacion, a1, oyendo: a2.oyendo, a3, lib: lib && String(lib).slice(0, 80) }));
      await U('karaokeGrabar', { on: false, prueba: false }); await sleep(300);
      // 8.4 beta 10 · la letra sacada escuchando (Whisper): se baja el «oído» de Nova y entiende una voz de prueba en español
      await U('whisperBajar'); const tw0 = Date.now();
      const WB = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const w = (s.karaoke || {}).whisper || {}; return w.lista === true || (w.modelo === '' && !!w.err);`;
      const okW = await until(WB, 900000); const w1 = (await K()).whisper || {}; const wdl = Math.round((Date.now() - tw0) / 1000);
      log('  whisper descarga: ' + JSON.stringify({ okW, s: wdl, w1 }));
      check('8.4 beta 10: el oído de Nova (Whisper, 215 MB) se descarga y se comprueba que está entero', okW && w1.lista === true && w1.modelo === 'lista', JSON.stringify({ s: wdl, w1 }));
      if (w1.lista) {
        adb(`push pruebas/mezcla/voz-prueba.wav /data/local/tmp/voz-prueba.wav`, { timeout: 60000 });
        adb(`shell "cat /data/local/tmp/voz-prueba.wav | run-as ${PKG} sh -c 'cat > files/voz-prueba.wav'"`, { timeout: 60000 });
        const tw1 = Date.now();
        await U('whisperPrueba', { wav: 'voz-prueba.wav', idioma: '' });
        const WP = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const w = (s.karaoke || {}).whisper || {}; return ['hecha', 'nada', 'error'].includes(w.estado);`;
        const okP = await until(WP, 400000); const w2 = (await K()).whisper || {};
        const txt = String(w2.texto || '').toLowerCase();
        const pal = ['noche', 'ciudad', 'bailamos', 'sol', 'música', 'ritmo', 'corazón', 'canción', 'manos', 'juntos', 'luna'].filter(x => txt.includes(x));
        log('  whisper prueba: ' + JSON.stringify({ okP, s: Math.round((Date.now() - tw1) / 1000), w2 }));
        check('8.4 beta 10: Nova saca la letra escuchando una voz en español (con sus tiempos), sin internet',
          okP && w2.estado === 'hecha' && w2.idioma === 'es' && pal.length >= 6 && w2.frases >= 5, JSON.stringify({ estado: w2.estado, idioma: w2.idioma, frases: w2.frases, ms: w2.ms, pal, texto: w2.texto, err: w2.ultErr }));
        // y en el karaoke, con la canción que suena (las de prueba no tienen voz: vale que no entienda nada, no que falle)
        await U('karaokeSacarLetra'); await sleep(3000); shot('kar84b10-escuchando');
        const okK = await until(WP, 400000); await sleep(1500); const kk = await K(); const w3 = kk.whisper || {}; shot('kar84b10-letra');
        check('8.4 beta 10: «Sacar la letra escuchando» en el karaoke escucha su voz separada y acaba (con letra o sin entender nada, sin fallar)',
          okK && (w3.estado === 'nada' || (w3.estado === 'hecha' && kk.fuenteLetra === 'nova' && kk.letra === 'sync')), JSON.stringify({ estado: w3.estado, frases: w3.frases, ms: w3.ms, texto: w3.texto, err: w3.ultErr, letra: kk.letra, fuente: kk.fuenteLetra }));
      }
      // ================= 8.4 beta 14 · karaoke 3.0: con una letra con tiempos (las canciones de prueba no traen), con nota y con Nova =================
      try {
        const S = async () => (await js(NI).catch(() => null)) || {};
        const rect = (s, n) => s && s.rects && s.rects[n] || null;
        const V = k => (k && k.v3) || {};
        // (sin el karaoke abierto con su canción ya sin voz no se sigue: girar la pantalla con la app en otra cosa no es lo que se prueba)
        { const k = await K(); if (!k.abierta || k.estado !== 'listo') throw new Error('el karaoke no está abierto con la canción lista: ' + JSON.stringify({ abierta: k.abierta, estado: k.estado, id: k.id })); }
        await U('mascota', { on: true }); await sleep(400);
        const LRC = ['[00:04.00] La noche es joven y la luna brilla', '[00:08.00] Bailamos hasta que salga el sol', '[00:12.00] No pares la música',
          '[00:15.00] Que suene otra vez', '[00:26.00] Siente el ritmo en el corazón', '[00:30.00] Esta canción es para ti', '[00:34.00] Levanta las manos'].join('\n');
        await U('karaokeLetraPrueba', { lrc: LRC });
        const okL = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; return k.letra === 'sync' && k.lineas === 7;`, 15000);
        // (y la cuadra con lo que se sabe de su voz, en su hilo)
        await sleep(2500);
        const q0 = await K(); const tq = V(q0).tiempos || [];
        const T = i => (typeof tq[i] === 'number' ? tq[i] : [4, 8, 12, 15, 26, 30, 34][i]);
        log('  karaoke 3.0, letra: ' + JSON.stringify({ letra: q0.letra, lineas: q0.lineas, fuente: q0.fuenteLetra, ajuste: q0.letraAjuste, movidos: V(q0).versosMovidos, tiempos: tq }));
        check('8.4 beta 14: una letra con tiempos (como pegada en «Editar») entra en el karaoke abierto, con sus 7 versos en orden',
          okL && q0.letra === 'sync' && q0.lineas === 7 && q0.fuenteLetra === 'manual' && tq.length === 7 && tq.every((x, i) => i === 0 || x > tq[i - 1]),
          JSON.stringify({ okL, letra: q0.letra, lineas: q0.lineas, fuente: q0.fuenteLetra, tiempos: tq }));
        // desde el principio y con nota (el «cantante» de prueba); la nota, ya sonando, para que no salga un momento la nota de la vez de antes
        { const k = await K(); if (k.acabado || !k.empezado) await U('karaokePlay'); else { await U('karaokeSeek', { s: 0 }); await sleep(300); if (!(await K()).sonando) await U('karaokePlay'); } }
        await U('karaokeNota', { on: true, prueba: 'musica' }); await U('karaokeNivel', { n: 1 }); await sleep(300);
        const hasta = async (p, ms = 25000) => { const t1 = Date.now(); let k = await K(); while (Date.now() - t1 < ms && !(k.pos >= p) && !k.acabado) { await sleep(120); k = await K(); } return k; };
        // la cuenta 3-2-1 de Nova antes del primer verso
        let c0 = null;
        for (let v0 = 0; v0 < 3 && !c0 && T(0) >= 3.2; v0++) {
          // (si el emulador iba tan lento que ya había pasado, otra vez desde el principio)
          if (v0) { await U('karaokeSeek', { s: 0 }); await sleep(200); if (!(await K()).sonando) await U('karaokePlay'); }
          const t1 = Date.now(); while (Date.now() - t1 < 15000) { const k = await K(); const v = V(k); if (v.cuenta > 0 && k.sonando) { c0 = { cuenta: v.cuenta, hueco: v.hueco, pos: k.pos, cuentas: v.cuentas, foco: v.foco }; shot('kar3-cuenta'); break; } if (k.pos > T(0) + 0.5) break; await sleep(120); }
        }
        // el primer verso: grande, llenándose de color palabra a palabra, con Nova pequeña bailando abajo
        await hasta(T(0) + 1.3); const s1 = await S(); shot('kar3-letra'); const k1 = s1.karaoke || {};
        check('8.4 beta 14: la letra manda: el verso de ahora en medio, Nova en el escenario y abajo solo el tiempo y los botones; la pantalla no se apaga',
          k1.sonando && V(k1).verso >= 0 && [V(k1).verso + 1, V(k1).verso + 2].includes(V(k1).foco) && !!rect(s1, 'escenario-nova') && !!rect(s1, 'kar-play') && !!rect(s1, 'kar-tiempo') && V(k1).encendida === true,
          JSON.stringify({ sonando: k1.sonando, pos: k1.pos, verso: V(k1).verso, foco: V(k1).foco, nova: rect(s1, 'escenario-nova'), play: rect(s1, 'kar-play'), tiempo: rect(s1, 'kar-tiempo'), encendida: V(k1).encendida }));
        // «Opciones»: todo lo demás en un panel; «Atrás» lo cierra (sin cerrar el karaoke)
        await U('karaokeOpciones', { on: true }); await sleep(900); const so = await S(); shot('kar3-opciones'); const ko = so.karaoke || {};
        await sinAvisoAnr('en el karaoke');
        sh('input keyevent KEYCODE_BACK'); await sleep(900); const sb = await S(); const kb = sb.karaoke || {};
        // (si «atrás» no llegó, se apunta qué tenía Android delante y se cierra a mano, para que lo demás se pueda probar)
        const focoO = V(kb).opciones === false ? '' : focoAndroid(); if (focoO) { await U('karaokeOpciones', { on: false }); await sleep(500); }
        check('8.4 beta 14: «Opciones» abre un panel con lo demás (voz guía, nota, nivel, grabar, tono, letra, practicar, velocidad, a lo ancho) y «Atrás» lo cierra sin cerrar el karaoke',
          V(ko).opciones === true && ['kar-opciones-panel', 'kar-guia', 'kar-nota', 'kar-nivel', 'kar-grabar', 'kar-velocidad', 'kar-girar', 'kar-practicar-op'].every(n => !!rect(so, n)) && V(kb).opciones === false && (sb.wins || []).includes('karaoke') && kb.abierta,
          JSON.stringify({ opciones: V(ko).opciones, panel: rect(so, 'kar-opciones-panel'), velocidad: rect(so, 'kar-velocidad'), girar: rect(so, 'kar-girar'), trasAtras: V(kb).opciones, wins: sb.wins, abierta: kb.abierta, foco: focoO || undefined }));
        // «A lo ancho»: la letra gigante y Nova al lado
        const o0 = (await S()).orient;
        await U('karaokeGirar', { on: true });
        let sg = null; { const t1 = Date.now(); while (Date.now() - t1 < 15000) { await sleep(700); const s = await S(); if (s.orient === 2 && V(s.karaoke).girada) { sg = s; break; } } }
        await sleep(1800); sg = (await S()) || sg; shot('kar3-a-lo-ancho'); const kgr = (sg && sg.karaoke) || {};
        check('8.4 beta 14: «A lo ancho» gira la pantalla: la letra gigante y Nova al lado, y la canción sigue',
          !!sg && sg.orient === 2 && V(kgr).girada === true && !!rect(sg, 'escenario-nova') && kgr.sonando, JSON.stringify({ orient: sg && sg.orient, girada: V(kgr).girada, nova: rect(sg, 'escenario-nova'), sonando: kgr.sonando, pos: kgr.pos }));
        await U('karaokeGirar', { on: false });
        { const t1 = Date.now(); while (Date.now() - t1 < 15000) { await sleep(700); const s = await S(); if (s.orient === o0 && V(s.karaoke).girada === false) break; } }
        await sleep(1200);
        // (si girar tardó tanto que ya pasó el rato sin voz, se vuelve a él)
        { const k = await K(); if (k.pos > T(4) - 6) { await U('karaokeSeek', { s: Math.max(T(3) + 1, T(4) - 9) }); await sleep(500); if (!(await K()).sonando) await U('karaokePlay'); } }
        // el rato sin voz entre versos: Nova sale encima del verso que viene y, al final, cuenta 3-2-1
        let kh = null; { const t1 = Date.now(); while (Date.now() - t1 < 30000) { const k = await K(); const v = V(k); if (k.pos > T(3) + 0.5 && v.hueco > 2.5) { kh = k; break; } if (k.pos > T(4) || k.acabado) break; await sleep(150); } }
        await sleep(900); const sr = await S(); shot('kar3-nova-rato');
        // (8.4 beta 15 · en la prueba completa la foto tardó tanto que, al acabar, la cuenta ya había pasado: si ya va por ella o
        //  más allá, se vuelve un poco atrás dentro del mismo rato sin voz, para verla)
        { const k = await K(); if (k.pos > T(4) - 3.2 && !k.acabado) { await U('karaokeSeek', { s: T(4) - 5.5 }); await sleep(300); if (!(await K()).sonando) await U('karaokePlay'); } }
        const cs = { vista: 0, cuentas: 0, foco: -1, pos: 0 };
        { const t1 = Date.now(); while (Date.now() - t1 < 20000) { const k = await K(); const v = V(k); if (k.pos > T(3) && v.cuenta > 0) { if (!cs.vista) shot('kar3-cuenta-verso'); cs.vista = Math.max(cs.vista, v.cuenta); } cs.cuentas = Math.max(cs.cuentas, v.cuentas || 0); if (v.hueco > 0) cs.foco = v.foco; cs.pos = k.pos; if (k.pos > T(4) + 0.4 || k.acabado) break; await sleep(150); } }
        check('8.4 beta 14: en un rato sin voz entre versos se ve el verso que viene y Nova cuenta 3-2-1 antes de que entre (y también antes del primero)',
          (!!c0 || T(0) < 3.2) && !!kh && V(kh).foco === 5 && !!rect(sr, 'escenario-nova') && cs.vista > 0 && cs.cuentas >= 2,
          JSON.stringify({ intro: c0, hueco: kh && { pos: kh.pos, hueco: V(kh).hueco, foco: V(kh).foco }, nova: rect(sr, 'escenario-nova'), cs, tiempos: tq }));
        // modo práctica: el verso de ahora una y otra vez, más lento y en su tono, con su nota en cada vuelta
        await U('karaokePracticar', { i: 4 }); await sleep(500); const p0 = V(await K()).practica || {};
        await U('karaokeVelocidad', { v: 0.8 });
        let p1 = {}; { const t1 = Date.now(); while (Date.now() - t1 < 40000) { await sleep(400); const p = V(await K()).practica || {}; p1 = p; if (p.vueltas >= 2 && p.nota >= 0) break; } }
        const sp = await S(); shot('kar3-practica');
        await U('karaokePracticaMover', { d: 1 }); await sleep(500); const p2 = V(await K()).practica || {};
        await U('karaokePracticaAlargar', { d: 1 }); await sleep(500); const p3 = V(await K()).practica || {};
        await sinAvisoAnr('en el karaoke');
        sh('input keyevent KEYCODE_BACK'); await sleep(900); const sq = await S(); const kq = sq.karaoke || {}; const p4 = V(kq).practica || {};
        const focoP = p4.on ? focoAndroid() : ''; if (focoP) { await U('karaokePracticaSalir'); await sleep(500); }
        log('  práctica: ' + JSON.stringify({ p0, p1, p2, p3, p4 }));
        check('8.4 beta 14: «Practicar» repite un verso (al 80 %, en su tono) con su nota en cada vuelta; ‹ › cambia de verso, «+ verso» alarga y «Atrás» vuelve a la canción a su velocidad',
          p0.on && p0.a === 4 && p0.b === 4 && p1.on && p1.vueltas >= 2 && Math.abs(p1.vel - 0.8) < 0.01 && p1.nota >= 0 && p1.desde < T(4) && p1.hasta > T(4) && !!rect(sp, 'kar-practica')
            && p2.a === 5 && p2.b === 5 && p3.a === 5 && p3.b === 6 && !p4.on && Math.abs(p4.vel - 1) < 0.01 && kq.abierta && kq.sonando,
          JSON.stringify({ p0, p1, p2: { a: p2.a, b: p2.b }, p3: { a: p3.a, b: p3.b }, p4: { on: p4.on, vel: p4.vel }, abierta: kq.abierta, sonando: kq.sonando, foco: focoP || undefined }));
        // al acabar: Nova te da tu nota (sube contando, estrellas, su frase) y tu mejor momento
        const FIN3 = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; return k.acabado && !!k.nota && !k.nota.calificando && !!k.nota.resultado && k.nota.resultado.nota !== undefined;`;
        const okF3 = await until(FIN3, 70000); await sleep(3000); const sf = await S(); shot('kar3-nota-final'); const kf = sf.karaoke || {}; const vf = V(kf); const rf3 = (kf.nota || {}).resultado || {};
        log('  karaoke 3.0, final: ' + JSON.stringify({ nota: rf3.nota, mejorMomento: vf.mejorMomento, peorMomento: vf.peorMomento, conHora: vf.conHora, golpes: vf.golpes, cuentas: vf.cuentas }));
        check('8.4 beta 14: al acabar, Nova te da tu nota (con estrellas y su frase) y te dice tu mejor momento para escucharlo',
          okF3 && rf3.nota >= 0 && !!rect(sf, 'kar-nota-final') && !!rect(sf, 'kar-nota-numero') && !!rect(sf, 'kar-nota-datos') && typeof (vf.mejorMomento || {}).verso === 'number' && !!rect(sf, 'kar-mejor-momento'),
          JSON.stringify({ okF3, nota: rf3.nota, final: rect(sf, 'kar-nota-final'), numero: rect(sf, 'kar-nota-numero'), datos: rect(sf, 'kar-nota-datos'), mejor: vf.mejorMomento, momento: rect(sf, 'kar-mejor-momento') }));
      } catch (e) { check('la prueba del karaoke 3.0 (8.4 beta 14) terminó', false, e && e.stack || e); }
      await U('karaokeNota', { on: false, prueba: false }); await U('mascota', { on: false }); await sleep(400);
      await U('karaokeCerrar'); await sleep(800);
    } catch (e) { check('la prueba del karaoke (8.3 beta 3) terminó', false, e && e.stack || e); }
    await U('remixClose'); await sleep(400);
  };
  // 8.4 · la mezcla de DJ: de 2 a 5 canciones casi enteras, unidas como una DJ (orden, pasos en su frase y trucos)
  const mezcla = async () => {
    log('\n== Mezcla de DJ');
    const R = async () => { const s = await js(NI).catch(() => null); return s && s.remix; };
    try {
      await U('remixAgain'); await U('remixOpen'); await sleep(900);
      await U('remixModo', { m: 'mezcla' }); await sleep(700);
      await U('remixPick', { n: 3 }); await sleep(1800); shot('mez84-elegir');
      const r0 = (await R()) || {};
      check('8.4: la mezcla de DJ se hace con las 3 canciones que se le dan',
        r0.modo === 'mezcla' && (r0.picked || []).length === 3, JSON.stringify({ modo: r0.modo, picked: r0.picked }));
      const t0 = Date.now();
      await U('mezclaCrear'); await sleep(2500); shot('mez84-haciendo');
      const r1 = (await R()) || {};
      // (8.4 beta 4) mientras se hace, empieza a sonar en cuanto va lo bastante por delante
      let done = false; const pv = { estados: [], sonoEn: -1, max: 0, lista: -1, esperas: 0 }; let shotPv = false;
      while (Date.now() - t0 < 400000) {
        const s = await js(NI).catch(() => null); const r = s && s.remix;
        if (r && r.busy && r.previa) {
          const e = r.previa.estado; if (e && pv.estados[pv.estados.length - 1] !== e) pv.estados.push(e);
          // (sola si no sonaba nada; si sonaba otra canción, con «Escuchar ya»)
          if (e === 'lista' && !pv.toca) { pv.toca = true; await U('previaPlay'); }
          if (e === 'sonando' && pv.sonoEn < 0) pv.sonoEn = Math.round((Date.now() - t0) / 1000);
          pv.max = Math.max(pv.max, r.previa.seg || 0); pv.lista = r.previa.listaEn; pv.esperas = r.previa.esperas;
          if (e === 'sonando' && !shotPv && (r.previa.seg || 0) > 3) { shotPv = true; shot('mez84b4-sonando'); }
        }
        if (r && !r.busy && (!!r.result || !!r.err)) { done = true; break; }
        await sleep(700);
      }
      const secs = Math.round((Date.now() - t0) / 1000);
      const sAfter = (await js(NI).catch(() => null)) || {};
      await sleep(1500); shot('mez84-lista');
      const r2 = (await R()) || {};
      const s3 = (await js(NI).catch(() => null)) || {};
      log('  previa: ' + JSON.stringify({ pv, secs, despues: r2.previa, now: s3.now, playing: s3.playing, pos: s3.pos }));
      check('8.4 beta 4: la mezcla de DJ empieza a sonar antes de acabar de hacerse, y al acabar sigue la buena (guardada) desde donde iba',
        pv.sonoEn > 0 && pv.sonoEn < secs - 5 && pv.max > 3 && (r2.previa || {}).estado === '' && s3.now === r2.result && s3.playing === true && ((s3.pos || {}).pos || 0) >= pv.max - 4,
        JSON.stringify({ pv, secs, despues: r2.previa, now: s3.now, result: r2.result, playing: s3.playing, pos: s3.pos, inmediato: { now: sAfter.now, pos: sAfter.pos } }));
      if (s3.playing) { await U('toggle'); await sleep(600); }
      log('  mezcla: ' + JSON.stringify({ result: r2.result, title: r2.title, dur: r2.dur, err: r2.err, mezcla: r2.mezcla, ms: r2.ms, s: secs }));
      log('  plan: ' + (r2.info || '').slice(0, 1200));
      meter.mezcla = { s: secs, dur: r2.dur };
      const mz = r2.mezcla || {};
      check('8.4: la mezcla de DJ se hace (con su progreso) y se guarda como «Mezcla de … · A × B × C», con sus 2 pasos',
        done && r1.busy && !!r2.result && !r2.err && /^Mezcla de .+ · .+ × .+ × .+/.test(r2.title || '') && mz.n === 3 && (mz.pasos || []).length === 2 && r2.dur > 45,
        JSON.stringify({ done, busy: r1.busy, step: r1.step, secs, result: r2.result, title: r2.title, dur: r2.dur, err: r2.err, mezcla: mz }));
    } catch (e) { check('la prueba de la mezcla de DJ (8.4) terminó', false, e && e.stack || e); }
    await U('remixModo', { m: 'remix' }); await U('remixAgain'); await U('remixClose'); await sleep(400);
  };
  // 8.4 beta 6 · el mashup: la voz de una sobre la música de otra (después del karaoke: la primera ya está separada)
  const mashup = async () => {
    log('\n== Mashup');
    const R = async () => { const s = await js(NI).catch(() => null); return s && s.remix; };
    const espera = async (ms) => {
      const t0 = Date.now(); let done = false; let r1 = null;
      while (Date.now() - t0 < ms) {
        const r = await R();
        if (r && r.busy && !r1) r1 = r;
        if (r && !r.busy && (!!r.result || !!r.err)) { done = true; break; }
        await sleep(1000);
      }
      return { done, r1, secs: Math.round((Date.now() - t0) / 1000) };
    };
    try {
      await U('remixAgain'); await U('remixOpen'); await sleep(900);
      await U('remixModo', { m: 'mashup' }); await sleep(700);
      await U('remixPick', { n: 3 }); await sleep(1800); shot('mash84-elegir');
      const r0 = (await R()) || {}; const h0 = ((await js(NI).catch(() => ({}))) || {}).rects || {};
      // (9.0 beta 4 · en medio de la carta, el botón que las cambia de sitio)
      const tM = await toca('mashup-cambiar', 4000); await sleep(1300); shot('mash84-cambiadas'); if (!tM) { await U('mashupCambiar'); await sleep(400); } const r0b = (await R()) || {};
      await U('mashupCambiar'); await sleep(400);
      check('8.4 beta 6: «Mashup» se elige en la hoja, lleva solo dos (la voz y la música) y el botón de en medio les da la vuelta',
        r0.modo === 'mashup' && (r0.picked || []).length === 2 && !!h0['remix-duo-0'] && !!h0['remix-duo-1'] && tM && (r0b.picked || [])[0] === (r0.picked || [])[1] && (r0b.picked || [])[1] === (r0.picked || [])[0] && (r0.mashup || {}).voces === true,
        JSON.stringify({ modo: r0.modo, picked: r0.picked, tM, cambiadas: r0b.picked, voces: (r0.mashup || {}).voces }));
      await U('mashupCrear'); await sleep(2500); shot('mash84-haciendo');
      const w1 = await espera(600000);
      await sleep(1500); shot('mash84-listo');
      const r2 = (await R()) || {};
      const m2 = r2.mashup || {}; const pl = m2.plan || {};
      log('  mashup: ' + JSON.stringify({ result: r2.result, title: r2.title, dur: r2.dur, err: r2.err, secs: w1.secs, sepMs: m2.sepMs, deCache: m2.deCache, texto: m2.texto, plan: pl }));
      meter.mashup = { s: w1.secs, sepMs: m2.sepMs, dur: r2.dur };
      check('8.4 beta 6: el mashup se hace (separa, planea y mezcla) y se guarda como «Mashup · A × B», con su plan en palabras',
        w1.done && !!(w1.r1 || {}).busy && !!r2.result && !r2.err && /^Mashup · .+ × .+/.test(r2.title || '') && r2.dur > 25 && pl.rate > 0.8 && pl.rate < 1.25 && (m2.texto || '').startsWith('La voz de') && m2.deCache >= (SECCIONES.length ? 0 : 1),
        JSON.stringify({ done: w1.done, busy: (w1.r1 || {}).busy, step: (w1.r1 || {}).step, secs: w1.secs, result: r2.result, title: r2.title, dur: r2.dur, err: r2.err, deCache: m2.deCache, plan: pl }));
      const s3 = (await js(NI).catch(() => null)) || {};
      if (s3.playing) { await U('toggle'); await sleep(600); }
      // «Otra versión»: al revés (las dos ya separadas: al momento)
      const first = r2.result;
      await U('remixOther'); await sleep(1500);
      const w2 = await espera(240000);
      const r4 = (await R()) || {}; const m4 = r4.mashup || {};
      check('8.4 beta 6: «Otra versión» del mashup cambia los papeles y, ya separadas, se hace enseguida',
        w2.done && !!r4.result && r4.result !== first && !r4.err && (r4.picked || [])[0] === (r2.picked || [])[1] && m4.deCache === 2 && /^Mashup · .+ × .+/.test(r4.title || ''),
        JSON.stringify({ done: w2.done, secs: w2.secs, result: r4.result, title: r4.title, err: r4.err, picked: r4.picked, antes: r2.picked, deCache: m4.deCache, sepMs: m4.sepMs }));
      const s5 = (await js(NI).catch(() => null)) || {};
      if (s5.playing) { await U('toggle'); await sleep(600); }
    } catch (e) { check('la prueba del mashup (8.4 beta 6) terminó', false, e && e.stack || e); }
    await U('remixModo', { m: 'remix' }); await U('remixAgain'); await U('remixClose'); await sleep(400);
  };
  // 8.4 beta 8 · la copia de seguridad completa: con los remixes (su sonido, su portada y su proyecto) y los proyectos del Estudio
  const copia = async () => {
    log('\n== Copia de seguridad completa');
    const C = async () => { const s = await js(NI).catch(() => null); return s && s.copia; };
    const esperaC = async (ms) => { const t0 = Date.now(); await sleep(800); while (Date.now() - t0 < ms) { const c = await C(); if (c && !c.busy) return c; await sleep(700); } return await C(); };
    try {
      // (un proyecto del Estudio guardado, para que vaya en la copia)
      await U('remixOpen'); await sleep(700); await U('remixPick', { n: 2 }); await sleep(900); await U('remixClose'); await sleep(400);
      await U('cabOpen'); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open;`, 60000); await sleep(1500);
      await U('cabSave'); await sleep(800); await U('cabClose'); await sleep(800);
      await ajusta('cop', 'hacer.copia'); shot('copia84-ajustes');
      const c0 = (await C()) || {}; const rx = (c0.remixes || []).filter(r => r.bytes > 0); const est0 = c0.estudio || [];
      await U('copiaHacer', { prueba: true }); const c1 = (await esperaC(180000)) || {}; const i1 = c1.info || {};
      const suma = rx.reduce((a, r) => a + r.bytes, 0);
      log('  copia: ' + JSON.stringify({ remixes: rx, estudio: est0, info: i1 }));
      check('8.4 beta 8: la copia de seguridad lleva tus remixes con su sonido (y sus portadas y proyectos) y tus proyectos del Estudio',
        rx.length >= 2 && est0.length >= 1 && i1.hecha === true && i1.remixes === rx.length && i1.bytes > suma && i1.proyectosEstudio === est0.length,
        JSON.stringify({ remixes: rx.length, suma, info: i1, estudio: est0.length }));
      // como en un móvil nuevo: sin un remix (ni su proyecto) y sin un proyecto del Estudio; se restaura la copia
      const quita = rx.find(r => r.proyecto) || rx[0];
      await U('copiaPruebaQuita', { id: quita.id }); await sleep(600);
      if (est0.length) { await U('cabDel', { id: est0[0] }); await sleep(600); }
      const c2 = (await C()) || {};
      const fuera = !(c2.remixes || []).some(r => r.id === quita.id) && (c2.estudio || []).length === Math.max(0, est0.length - 1);
      await U('copiaRestaurar', { prueba: true }); const c3 = (await esperaC(180000)) || {}; const i3 = c3.info || {};
      const vuelto = (c3.remixes || []).find(r => r.id === quita.id) || {};
      log('  restaurada: ' + JSON.stringify({ quita, vuelto, info: i3, estudio: c3.estudio }));
      check('8.4 beta 8: al restaurarla vuelven el remix que faltaba (su sonido entero, su portada y su proyecto) y el proyecto del Estudio, sin duplicar nada',
        fuera && i3.restaurada === true && i3.remixes === 1 && vuelto.bytes === quita.bytes && vuelto.portada === quita.portada && vuelto.proyecto === quita.proyecto &&
        (c3.remixes || []).length === (c0.remixes || []).length && i3.listas === 0 && i3.proyectosEstudio === (est0.length ? 1 : 0) && JSON.stringify([...(c3.estudio || [])].sort()) === JSON.stringify([...est0].sort()),
        JSON.stringify({ fuera, info: i3, quita, vuelto, antes: (c0.remixes || []).length, ahora: (c3.remixes || []).length, est0, est3: c3.estudio }));
      await U('playIds', { ids: [quita.id] }); await sleep(4000);
      const s4 = (await js(NI).catch(() => null)) || {}; const p4 = s4.pos || {};
      check('8.4 beta 8: el remix restaurado suena', s4.now === quita.id && s4.playing && p4.pos > 1, JSON.stringify({ now: s4.now, playing: s4.playing, pos: p4.pos }));
      if (s4.playing) { await U('toggle'); await sleep(600); }
      shot('copia84-restaurada');
    } catch (e) { check('la prueba de la copia de seguridad (8.4 beta 8) terminó', false, e && e.stack || e); }
  };
  const voces = async () => {
    log('\n== Voces separadas');
    const rect = (s, n) => s && s.rects && s.rects[n] || null;
    const at = (s, n) => { const r = rect(s, n); return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const tapAt = async (n) => { const xy = at(await js(NI), n); if (!xy || xy[1] < 80 || xy[1] > 2330) return false; tap(...xy); return true; };
    const see = (n, top) => enLista(n, top);
    const all = async () => (await js(NI).catch(() => null)) || {};
    const V = async () => (await all()).voces;
    const C = async () => (await all()).cabina;
    const pj = (x) => { try { return typeof x === 'string' ? JSON.parse(x || '{}') : (x || {}); } catch (e) { return {}; } };
    const ids = await tresA120();
    // (en la ventana del remix solo se desliza hacia arriba: hacia abajo se cierra)
    const seeUp = async (n, top = 700) => {
      for (let k = 0; k < 3; k++) {
        const r = rect(await js(NI), n); if (!r) return false;
        const dy = Math.round(r[1] - top); if (dy < 120) return true;
        const d = Math.min(1100, dy);
        sh(`input swipe 540 1950 540 ${1950 - d} 900`); await sleep(1100);
      }
      return true;
    };
    // (si el remix no acaba a tiempo, se para: que no siga ocupando el emulador en lo de después)
    const stopRemix = async () => { await U('remixCancel'); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!s.remix && !s.remix.busy;`, 60000); };
    // (el reproductor, cerrado: la ventana del remix va encima de todo)
    if (((await all()).wins || []).includes('np')) { await U('np-close'); await sleep(1200); }
    // (mientras hace un remix: la memoria más alta, cada 2 s)
    const busyMem = async (ms) => {
      const t0 = Date.now(); let top = -1, ok = false;
      while (Date.now() - t0 < ms) {
        const r = (await all()).remix;
        if (r && !r.busy && (r.result || r.err)) { ok = true; break; }
        top = Math.max(top, pss()); await sleep(2000);
      }
      return { ok, top, s: Math.round((Date.now() - t0) / 1000) };
    };
    // «Crear un remix»: sin el separador, la tarjeta para descargarlo
    await U('remixAgain'); await U('remixOpen'); await sleep(900);
    await U('remixPick', ids.length >= 3 ? { ids } : { n: 3 }); await U('remixPaso', { n: 2, mas: true }); await sleep(900);
    await seeUp('remix-voces'); await sleep(700); shot('remix-voces-descargar');
    const v0 = await V();
    log('  antes: ' + JSON.stringify(v0));
    // descargarlo desde la app (de GitHub; si el emulador no tiene internet, se pone a mano para seguir probando)
    const tb = await tapAt('remix-voces-bajar');
    const st0 = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const v = s.voces; return !!v && v.state !== '';`, 5000);
    if (!st0) { log('  (el botón no se ha tocado bien: se descarga con la orden)'); await U('vocesBajar'); }
    const t0 = Date.now();
    await sleep(4000); shot('remix-voces-bajando');
    const got = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const v = s.voces; return !!v && (v.ready === true || (v.state === '' && !!v.err));`, 360000);
    const v1 = await V(); const dls = Math.round((Date.now() - t0) / 1000);
    log('  descarga: ' + JSON.stringify({ tocado: tb, empezo: st0, got, s: dls, v1 }));
    meter.vocesBajar = { s: dls, ok: !!v1 && v1.ready };
    check('el separador de voces se descarga desde la app (30 MB, de GitHub) y se comprueba que está entero',
      got && !!v1 && v1.ready === true && v1.state === 'lista' && v1.bytes > 29000000 && /github\.com/.test(v1.from || ''), JSON.stringify({ tb, got, s: dls, v1 }));
    if (!(v1 && v1.ready)) {
      const F = 'pruebas/voces/UVR_MDXNET_1_9703.onnx';
      if (fs.existsSync(F) && fs.statSync(F).size > 29000000) {
        adb(`push ${F} /data/local/tmp/voces.onnx`, { timeout: 240000 });
        sh(`run-as ${PKG} mkdir -p files/nova-voces`);
        adb(`shell "cat /data/local/tmp/voces.onnx | run-as ${PKG} sh -c 'cat > files/nova-voces/UVR_MDXNET_1_9703.onnx'"`, { timeout: 240000 });
        await U('vocesMirar'); await sleep(800);
        log('  (puesto a mano: ' + JSON.stringify(await V()) + ')');
      } else log('  (sin el separador de prueba: ' + F + ')');
    }
    const v2 = await V();
    if (!(v2 && v2.ready)) { check('voces separadas: hay separador para seguir probando', false, JSON.stringify(v2)); return; }
    await U('vocesOn', { on: true }); await U('remixPaso', { n: 2, mas: true }); await sleep(800);
    await seeUp('remix-voces'); await sleep(700); shot('remix-voces');
    // un remix de Nova con voces separadas (la fiesta: quita la voz de la que se va en algún paso o hace un mashup)
    await U('remixOpts', { dur: 'normal', style: 'fiesta', names: true }); await sleep(500);
    const m0 = pss();
    await U('remixStart'); await sleep(1500);
    const b1 = await busyMem(600000); if (!b1.ok) await stopRemix();
    await sleep(1200); shot('remix-voces-listo');
    const r1 = (await all()).remix || {}; const i1 = pj(r1.info); const vr1 = await V();
    log('  remix con voces: ' + JSON.stringify({ result: r1.result, err: r1.err, dur: r1.dur, ms: r1.ms, step: r1.step, mem: [m0, b1.top], s: b1.s, voces: vr1 }));
    log('  plan: ' + (r1.info || '').slice(0, 1500));
    const sep1 = (i1.trans || []).filter(x => x.sep).length + (i1.songs || []).filter(x => x.inst).length;
    meter.remixVoces = { s: b1.s, ms: r1.ms, memAntes: m0, memMax: b1.top, sep: sep1, runs: vr1 && vr1.runs, sepMs: vr1 && vr1.ms, secs: vr1 && vr1.secs };
    check('un remix de Nova con voces separadas se hace bien (con el separador encendido y sin fallos al separar)',
      b1.ok && !!r1.result && !r1.err && i1.stems === true && (sep1 === 0 || (vr1.runs > 0 && !vr1.lastErr)),
      JSON.stringify({ b1, r: { result: r1.result, err: r1.err }, stems: i1.stems, trans: i1.trans, voces: vr1 }));
    // la Cabina: el mashup, quitar la voz de la que se va, la curva de la voz y una canción sin voz
    await U('remixClose'); await sleep(500);
    await U('cabOpen', ids.length >= 3 ? { ids } : {});
    const up = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`, 150000);
    await sleep(1200); shot('cabina-voces-arriba');
    const c0 = await C();
    // (las dos últimas, desde el compás 4: así caben un mashup y un fundido de varios compases)
    await U('cabSeg', { i: 1, body: 4, len: 12 }); await U('cabSeg', { i: 2, body: 4, len: 8 }); await sleep(500);
    await U('cabTrans', { i: 0, t: 'mashup' }); await sleep(700);
    await U('cabSel', { sel: 't:0' }); await sleep(900);
    await see('cab-t-0', 420); await sleep(700); shot('cabina-mashup');
    const c1 = await C(); const t1 = (pj(c1 && c1.plan).trans || [])[0] || {};
    check('en la Cabina, el paso «Mashup» se elige (con el separador puesto) y separa las voces',
      up && t1.t === 'mashup' && t1.sep === true && pj(c1.plan).stems === true && c1.sepSecs > 3, JSON.stringify({ up, paso: t1, sepSecs: c1 && c1.sepSecs, err: c1 && c1.err }));
    await U('cabTrans', { i: 1, t: 'fundido' }); await U('cabVoz', { i: 1, v: 1 }); await sleep(700);
    await U('cabSel', { sel: 't:1' }); await sleep(900);
    await see('cab-voz', 700); await sleep(700); shot('cabina-voz-quita');
    const c2 = await C(); const t2 = (pj(c2 && c2.plan).trans || [])[1] || {};
    await U('cabTrans', { i: 1, t: 'personal' }); await U('cabCurveKind', { k: 3 }); await sleep(400);
    await U('cabCurve', { i: 1, c: 6, k: 2, v: 0 }); await U('cabCurve', { i: 1, c: 6, k: 3, v: 0 }); await sleep(900);
    await see('cab-curvas-0', 520); await sleep(700); shot('cabina-voz-curva');
    const c3 = await C(); const t3 = (pj(c3 && c3.plan).trans || [])[1] || {}; const cv3 = (c3 && c3.curvas && c3.curvas[1]) || [];
    check('en un fundido se quita la voz de la que se va, y en «Personalizado» se mueve la curva de su voz',
      t2.t === 'fundido' && t2.quita === true && t2.sep === true && t3.t === 'personal' && t3.sep === true && cv3.length === 40 && cv3[32] < 0.05 && cv3[0] > 0.9,
      JSON.stringify({ fundido: t2, personal: t3, voz: cv3.slice(30, 40), kind: c3 && c3.curveKind }));
    await U('cabSinVoz', { i: 2, on: true }); await sleep(700);
    const id2 = ((pj((await C()).plan).songs || [])[2] || {}).id || '';
    await U('cabSel', { sel: 's:' + id2 }); await sleep(900);
    await see('cab-voz-cancion', 1300); await sleep(700); shot('cabina-sinvoz');
    const c4 = await C(); const s4 = (pj(c4 && c4.plan).songs || [])[2] || {};
    check('una canción se queda sin su voz (solo su música)', s4.inst === true && (c4.noVoz || []).includes(id2), JSON.stringify({ song: s4, noVoz: c4 && c4.noVoz }));
    // (9.0 beta 4) un efecto, solo en su voz o solo en su música: se elige tocándolo, y Nova las separa
    const id0 = ((pj((await C()).plan).songs || [])[0] || {}).id || '', W0 = 's:' + id0, fxl = (c) => { try { return JSON.parse(((c && c.fx) || {})[id0] || '[]'); } catch (e) { return []; } };
    await U('cabSel', { sel: W0 }); await U('cabAbre', { que: 'fx', on: true }); await U('cabFxAdd', { where: W0, t: 'ping_pong' }); await U('cabFxPick', { where: '' }); await sleep(1200);
    const hE = await see('cab-fx-en-0', 1100); await sleep(500); const rE = rect(await js(NI), 'cab-fx-en-0');
    if (rE) { tap(rE[0] + rE[2] / 2, rE[1] + rE[3] / 2); await sleep(1100); } shot('cabina-efecto-en-su-voz');
    const e1 = await C(); if (rE) { tap(rE[0] + rE[2] * .84, rE[1] + rE[3] / 2); await sleep(1100); }
    const e2 = await C(); await U('cabFxDel', { where: W0, k: 0 }); await sleep(700); const e3 = await C();
    check('9.0 beta 4: un efecto se pone solo en su voz o solo en su música, y entonces Nova las separa',
      hE && (fxl(e1)[0] || {}).t === 'ping_pong' && (fxl(e1)[0] || {}).en === 'voz' && (fxl(e2)[0] || {}).en === 'base' && e1.sepSecs > e3.sepSecs + 1 && fxl(e3).length === 0,
      JSON.stringify({ hE, rE, enVoz: fxl(e1), enBase: fxl(e2), secs: [e1 && e1.sepSecs, e2 && e2.sepSecs, e3 && e3.sepSecs] }));
    await U('cabAbre', { que: 'fx', on: false });
    // escuchar el mashup (se separa también al escucharlo; en el emulador, unas 6 tandas de 35–40 s)
    await U('cabSel', { sel: 't:0' }); await sleep(600);
    await U('cabListen', { i: 0 }); await sleep(1200); shot('cabina-mashup-preparando');
    const pv = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!s.cabina && s.cabina.pv.state === 'sonando';`, 360000);
    await sleep(2500); shot('cabina-mashup-sonando');
    const c5 = await C();
    await U('cabStop'); await sleep(600);
    check('«Escuchar el paso» del mashup separa las voces y lo pone', pv && !!c5 && c5.pvSep === true && c5.pv.dur > 8 && c5.pv.pos > 0.5, JSON.stringify({ pv, pvSep: c5 && c5.pvSep, p: c5 && c5.pv }));
    // hacer el remix con todo eso
    await U('cabMake'); await sleep(1500);
    // (en el emulador separar es muy lento: unos 40 s por cada 6 s de sonido; en un móvil, unos pocos segundos)
    const b2 = await busyMem(1080000); if (!b2.ok) await stopRemix();
    await sleep(1200); shot('cabina-voces-remix');
    const r2 = (await all()).remix || {}; const i2 = pj(r2.info); const vr2 = await V();
    log('  remix de la cabina con voces: ' + JSON.stringify({ result: r2.result, err: r2.err, dur: r2.dur, ms: r2.ms, mem: b2.top, s: b2.s, voces: vr2 }));
    log('  plan: ' + (r2.info || '').slice(0, 1500));
    meter.cabinaVoces = { s: b2.s, ms: r2.ms, memMax: b2.top, runs: vr2 && vr2.runs, sepMs: vr2 && vr2.ms, secs: vr2 && vr2.secs };
    check('«Hacer el remix» con el mashup, la voz quitada y la canción sin voz: se hace y separa las voces',
      b2.ok && !!r2.result && !r2.err && ((i2.trans || [])[0] || {}).t === 'mashup' && ((i2.trans || [])[1] || {}).sep === true && ((i2.songs || [])[2] || {}).inst === true && vr2.runs > 0 && !vr2.lastErr,
      JSON.stringify({ b2, r: { result: r2.result, err: r2.err }, trans: i2.trans, voces: vr2 }));
    // apagarlo: los remix vuelven a ser como siempre
    await U('remixClose'); await sleep(400);
    if (((await all()).wins || []).includes('np')) { await U('np-close'); await sleep(1000); }
    await U('vocesOn', { on: false }); await sleep(500);
    const v9 = await V();
    check('«Voces separadas: No» lo apaga (y se recuerda)', !!v9 && v9.on === false && v9.ready === true, JSON.stringify(v9));
    check('sin cierres por error con las voces separadas', crashes() === 0, crashText().slice(0, 1500));
  };

  // ================= 8.0 fase 6 · las 4 pistas =================
  // (en el emulador separar es muy lento —unos 80 s por tanda de 11,5 s y pista—: se prueba la descarga, el plan con
  // pasos por pistas y volúmenes, y escuchar una pista sola, que separa de verdad con el modelo de la batería)
  const pistas = async () => {
    log('\n== Las 4 pistas');
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      const all = async () => (await js(NI).catch(() => null)) || {};
      const P = async () => (await all()).pistas;
      const C = async () => (await all()).cabina;
      const pj = (x) => { try { return typeof x === 'string' ? JSON.parse(x || '{}') : (x || {}); } catch (e) { return {}; } };
      const see = (n, top) => enLista(n, top);
      const seeUp = async (n, top = 700) => {
        for (let k = 0; k < 3; k++) {
          const r = rect(await js(NI), n); if (!r) return false;
          const dy = Math.round(r[1] - top); if (dy < 120) return true;
          sh(`input swipe 540 1950 540 ${1950 - Math.min(1100, dy)} 900`); await sleep(1100);
        }
        return true;
      };
      const v = (await all()).voces;
      if (!(v && v.ready)) { check('las 4 pistas: hace falta el separador de voces para probarlas', false, JSON.stringify(v)); return; }
      await U('vocesOn', { on: true }); await sleep(400);
      if (((await all()).wins || []).includes('np')) { await U('np-close'); await sleep(1000); }
      // «Crear un remix»: la tarjeta para descargar el separador de pistas (debajo de las voces)
      await U('win-close', { id: 'saber' }); await U('cabClose'); await U('remixAgain'); await U('remixOpen'); await sleep(900);
      await U('remixPick', { n: 3 }); await U('remixPaso', { n: 2, mas: true }); await sleep(900);
      await seeUp('remix-pistas'); await sleep(700); shot('remix-pistas-descargar');
      const p0 = await P();
      log('  antes: ' + JSON.stringify(p0));
      // descargarlo desde la app (de GitHub; si no puede, se pone a mano para seguir probando)
      const t0 = Date.now();
      await U('pistasBajar'); await sleep(4000); shot('remix-pistas-bajando');
      const got = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const v = s.pistas; return !!v && (v.ready === true || (v.state === '' && !!v.err));`, 480000);
      const p1 = await P(); const dls = Math.round((Date.now() - t0) / 1000);
      meter.pistasBajar = { s: dls, ok: !!p1 && p1.ready };
      check('el separador de pistas se descarga desde la app (60 MB, de GitHub) y se comprueba que está entero',
        got && !!p1 && p1.ready === true && p1.state === 'lista' && p1.bytes > 59000000, JSON.stringify({ got, s: dls, p1 }));
      if (!(p1 && p1.ready)) {
        sh(`run-as ${PKG} mkdir -p files/nova-pistas`);
        for (const f of ['kuielab_a_drums.onnx', 'kuielab_a_bass.onnx']) {
          const F = 'pruebas/pistas/' + f;
          if (fs.existsSync(F) && fs.statSync(F).size > 29000000) {
            adb(`push ${F} /data/local/tmp/${f}`, { timeout: 240000 });
            adb(`shell "cat /data/local/tmp/${f} | run-as ${PKG} sh -c 'cat > files/nova-pistas/${f}'"`, { timeout: 240000 });
          } else log('  (sin el modelo de prueba: ' + F + ')');
        }
        await U('pistasMirar'); await sleep(800);
        log('  (puesto a mano: ' + JSON.stringify(await P()) + ')');
      }
      const p2 = await P();
      if (!(p2 && p2.ready)) { check('las 4 pistas: hay separador para seguir probando', false, JSON.stringify(p2)); return; }
      await U('pistasOn', { on: true }); await U('remixPaso', { n: 2, mas: true }); await sleep(800);
      await seeUp('remix-pistas'); await sleep(700); shot('remix-pistas');
      check('«Las 4 pistas» se enciende y Nova las puede usar', (await P()).usable === true, JSON.stringify(await P()));
      // el Estudio: un fundido de 8 compases (Nova lo hace por pistas), el volumen de las pistas de una canción y escuchar su batería
      await U('remixClose'); await sleep(400);
      await U('remixOpts', { dur: 'normal', style: 'fiesta' }); await sleep(300);
      await U('cabOpen');
      const READY = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`;
      const up = await until(READY, 150000); await sleep(1200);
      await U('cabSeg', { i: 0, body: 4, len: 16 }); await U('cabSeg', { i: 1, body: 8, len: 12 }); await sleep(400);
      await U('cabTrans', { i: 0, t: 'fundido', x: 8 }); await sleep(900);
      const c1 = await C(); const pl1 = pj(c1 && c1.plan); const t1 = (pl1.trans || [])[0] || {};
      await U('cabAbre', { que: 'voces', on: true }); await see('cab-s-voces', 900); await see('cab-pistas', 700); await sleep(700); shot('estudio-pistas');
      check('en el Estudio, un fundido de 8 compases va por pistas (la nueva entra por su batería y se cambian los bajos)',
        up && pl1.pistas === true && t1.t === 'fundido' && t1.pistas === true && c1.pasosPistas >= 1 && c1.sepPistas === true && c1.sepEst > 0 && (pl1.necesita & 6) === 6,
        JSON.stringify({ up, paso: t1, pistas: pl1.pistas, pasos: c1 && c1.pasosPistas, sepPistas: c1 && c1.sepPistas, est: c1 && c1.sepEst, secs: c1 && c1.sepSecs, necesita: pl1.necesita }));
      // el volumen de las pistas de la segunda: sin su batería y con el bajo flojo
      await U('cabNivel', { i: 1, k: 1, v: 0 }); await U('cabNivel', { i: 1, k: 2, v: 0.5 }); await sleep(800);
      const c2 = await C(); const pl2 = pj(c2 && c2.plan); const s2 = (pl2.songs || [])[1] || {};
      await U('cabSel', { sel: 's:' + (s2.id || '') }); await sleep(900);
      await see('cab-nivel-0', 900); await sleep(700); shot('estudio-pistas-cancion');
      check('el volumen de las pistas de una canción: sin batería y con el bajo flojo (se ve en el plan y en el Estudio)',
        Array.isArray(s2.pistas) && s2.pistas[1] === 0 && s2.pistas[2] === 0.5 && s2.pistas[0] === 1 && !!(c2.niveles || {})[s2.id],
        JSON.stringify({ song: s2.id, pistas: s2.pistas, niveles: c2 && c2.niveles }));
      // escuchar su batería sola: separa de verdad (el modelo de la batería en el móvil) y la pone
      const m0 = pss(); let top = m0;
      await U('cabPista', { i: 1, k: 1 }); await sleep(1500); shot('estudio-pista-separando');
      const tP = Date.now(); let ok = false;
      while (Date.now() - tP < 420000) {
        const c = await C();
        if (c && c.pv && c.pv.state === 'sonando') { ok = true; break; }
        if (c && c.pistaPv === '' && c.pv.state === '') break;
        top = Math.max(top, pss()); await sleep(2000);
      }
      await sleep(2500); shot('estudio-pista-sonando');
      const c3 = await C(); const p3 = await P();
      await U('cabStop'); await sleep(600);
      meter.pistaSola = { s: Math.round((Date.now() - tP) / 1000), memAntes: m0, memMax: top, bat: p3 && p3.bat, ms: p3 && p3.ms };
      check('«Escúchalas»: la batería de una canción, sola (separada en el móvil con el modelo de la batería)',
        ok && !!c3 && c3.pv.dur > 4 && c3.pv.pos > 0.5 && !!p3 && p3.bat > 0 && !p3.lastErr,
        JSON.stringify({ ok, pv: c3 && c3.pv, pistas: p3, mem: [m0, top] }));
      // y si se quitan los cambios, la canción vuelve a ir entera
      await U('cabNivel', { i: 1, k: 1, v: 1 }); await U('cabNivel', { i: 1, k: 2, v: 1 }); await sleep(700);
      const c4 = await C(); const s4 = (pj(c4 && c4.plan).songs || [])[1] || {};
      check('con sus pistas otra vez enteras, la canción va como siempre', s4.pistas === null && !(c4.niveles || {})[s4.id], JSON.stringify({ pistas: s4.pistas, niveles: c4 && c4.niveles }));
      await U('cabClose'); await sleep(500);
      // apagarlo: sin pasos por pistas
      await U('pistasOn', { on: false }); await sleep(500);
      const p9 = await P();
      check('«Las 4 pistas: No» lo apaga (y se recuerda)', !!p9 && p9.on === false && p9.ready === true && p9.usable === false, JSON.stringify(p9));
      await U('vocesOn', { on: false }); await sleep(300);
      check('sin cierres por error con las 4 pistas', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('las 4 pistas: la prueba sigue sin fallar', false, String(e && e.stack || e)); }
  };

  // ================= 6.2 beta 5 · «Tu Órbita» › Diseño: Inicio, el reproductor y el paso entre canciones (con fotos) =================
  const disenos = async () => {
    log('\n== Tu Órbita: los diseños');
    // (sin nada abierto encima de Inicio que haya quedado de antes: si no, no se ve lo que se prueba)
    const quedaban = (((await js(NI).catch(() => null)) || {}).wins || []);
    for (const w of quedaban) { await U(w === 'np' ? 'np-close' : 'winClose', { id: w }); await sleep(900); }
    if (quedaban.length) log('  (cerradas antes de empezar: ' + quedaban.join(', ') + ')');
    const at = (s, n) => { const r = s && s.rects && s.rects[n]; return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const rect = (s, n) => s && s.rects && s.rects[n] || null;
    const D = async () => { const s = await js(NI).catch(() => null); return s && s.diseno; };
    // (con algo que tenga portada delante, el remix si se hizo, y otras detrás para pasar de una a otra)
    const ids = ((before && before.ids) || []).slice(0, 4);
    const q = rxId ? [rxId, ...ids] : ids;
    if (q.length) await U('playIds', { ids: q }); else await U('playAny');
    await sleep(2500);
    const d0 = await D();
    check('lo que viene puesto: la Inicio nueva, el reproductor «Clásico» y la canción entra deslizándose', !!d0 && d0.home === 'nueva' && d0.np === 'clasico' && d0.paso === 'deslizar', JSON.stringify(d0));
    // en Ajustes: «Inicio › Diseño» y «Aspecto › El reproductor», con sus muestras
    const aI = await ajusta('ini', 'dis.diseno'); shot('diseno-ajustes-inicio');
    const aN = await ajusta('asp', 'repro.diseno'); shot('diseno-ajustes-reproductor');
    check('Ajustes tiene el diseño de Inicio, el del reproductor y «Al cambiar de canción»', aI.ok && aN.ok && aI.y !== undefined && aN.y !== undefined && aN.p['repro.paso'] !== undefined, JSON.stringify({ ini: aI.y, repro: aN.y, paso: aN.p['repro.paso'] }));
    // Inicio: la nueva y «Más limpia»
    const home = {};
    for (const v of ['limpia', 'nueva']) {
      await U('disenoInicio', { v }); await U('tab', { view: 'inicio' }); await sleep(1400);
      // (8.2 · desde arriba del todo, como se ve al llegar)
      for (let k = 0; k < 2; k++) { sh('input swipe 540 1250 540 2150 250'); await sleep(400); }
      await sleep(1600);
      shot(`diseno-inicio-${v}`);
      const s = await js(NI).catch(() => null);
      home[v] = { d: s && s.diseno && s.diseno.home, escena: rect(s, 'escena'), play: rect(s, 'inicio-play'), pide: rect(s, 'inicio-pide'), mas: rect(s, 'inicio-mas'), ruleta: rect(s, 'inicio-ruleta') };
      if (v === 'limpia') {
        // el botón grande pausa y vuelve a poner
        const p0 = s && s.playing; const xy = at(s, 'inicio-play'); if (xy) tap(...xy); await sleep(1500);
        const p1 = (await js(NI).catch(() => ({}))).playing; if (xy) tap(...xy); await sleep(1500);
        const p2 = (await js(NI).catch(() => ({}))).playing;
        home[v].toggle = [p0, p1, p2];
        // y «+» abre lo demás que hace Nova
        home[v].abre = await toca('inicio-mas') && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('mas');`, 5000);
        await sleep(1300); shot('diseno-inicio-limpia-mas'); await U('winClose', { id: 'mas' }); await sleep(1200);
      }
    }
    log('  inicio: ' + JSON.stringify(home));
    check('Inicio «Más limpia»: Nova, la canción con su botón (que pausa y vuelve a poner) y «+» con lo demás', home.limpia.d === 'limpia' && !!home.limpia.escena && !!home.limpia.play && home.limpia.toggle && home.limpia.toggle[0] === true && home.limpia.toggle[1] === false && home.limpia.toggle[2] === true && home.limpia.abre === true, JSON.stringify(home.limpia));
    check('Inicio «Nueva»: Nova en su tocadiscos, la barra para pedir y los cuatro botones, sin bajar', home.nueva.d === 'nueva' && !!home.nueva.escena && seVe(home.nueva.pide) && seVe(home.nueva.ruleta), JSON.stringify(home.nueva));
    // el reproductor: los cuatro diseños (con la canción sonando)
    const np = {};
    for (const v of ['clasico', 'sangre', 'vinilo', 'compacto']) {
      await U('disenoNp', { v }); await sleep(400);
      await U('np-open'); await sleep(2600);
      shot(`diseno-reproductor-${v}`);
      const s = await js(NI).catch(() => null);
      np[v] = { d: s && s.diseno && s.diseno.np, toggle: rect(s, 'np-toggle'), close: rect(s, 'np-close'), npP: s && s.npP };
      await U('np-close'); await sleep(1300);
    }
    log('  reproductor: ' + JSON.stringify(np));
    const ty = v => (np[v].toggle || [0, 0])[1];
    check('el reproductor «Portada a sangre», «Vinilo» y «Compacto» se ponen (y con «Compacto» los botones quedan más arriba)',
      ['sangre', 'vinilo', 'compacto'].every(v => np[v].d === v && !!np[v].toggle && np[v].npP > 0.99) && ty('compacto') > 0 && ty('compacto') < ty('clasico') - 200, JSON.stringify(np));
    // lo que se mueve, a cámara lenta (las animaciones de Android, 8 veces más lentas) para verlo a mitad
    sh('settings put global animator_duration_scale 8'); await sleep(800);
    await U('disenoNp', { v: 'sangre' }); await sleep(300);
    await U('np-open'); await sleep(1300); shot('diseno-sangre-abriendose'); await sleep(3500);
    await U('disenoNp', { v: 'clasico' }); await sleep(800);
    const pasos = {};
    for (const v of ['deslizar', 'fundido', 'zoom']) {
      await U('disenoPaso', { v }); await sleep(500);
      const a = (await js(NI).catch(() => ({}))).now;
      await U('next'); await sleep(v === 'fundido' ? 1500 : 1200); shot(`paso-${v}`);
      await sleep(5000);
      const b = (await js(NI).catch(() => ({}))).now;
      pasos[v] = { d: (await D() || {}).paso, cambia: !!a && !!b && a !== b };
    }
    await U('np-close'); await sleep(3500);
    sh('settings put global animator_duration_scale 1'); await sleep(800);
    log('  pasos: ' + JSON.stringify(pasos));
    check('«Al cambiar de canción»: deslizar, fundido y zoom se ponen y la canción cambia', ['deslizar', 'fundido', 'zoom'].every(v => pasos[v].d === v && pasos[v].cambia), JSON.stringify(pasos));
    // el vinilo y el Inicio «Más limpia» juntos, con el paso de zoom (para ver que conviven), y de vuelta a lo de siempre
    await U('disenoInicio', { v: 'limpia' }); await U('disenoNp', { v: 'vinilo' }); await sleep(500);
    await U('tab', { view: 'inicio' }); await sleep(1500); await U('next'); await sleep(2500); shot('diseno-limpia-tras-cambiar');
    await U('np-open'); await sleep(2200); await U('next'); await sleep(2500); shot('diseno-vinilo-tras-cambiar'); await U('np-close'); await sleep(1200);
    await U('disenoInicio', { v: 'nueva' }); await U('disenoNp', { v: 'clasico' }); await U('disenoPaso', { v: 'deslizar' }); await sleep(800);
    const df = await D();
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    check('vuelve a lo de siempre (y sin cierres por error con los diseños)', !!df && df.home === 'nueva' && df.np === 'clasico' && df.paso === 'deslizar' && crashes() === 0, JSON.stringify({ df, crash: crashText().slice(0, 800) }));
  };

  // ================= 6.2 beta 6 · «Tu forma de usarla»: pestañas, gestos, tamaño, lo que se ve y las animaciones =================
  const uso = async () => {
    log('\n== Tu forma de usarla');
    const at = (s, n) => { const r = s && s.rects && s.rects[n]; return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const rect = (s, n) => s && s.rects && s.rects[n] || null;
    const S = async () => { const s = await js(NI).catch(() => null); return s && s.uso; };
    const now = async () => (await js(NI).catch(() => ({}))).now;
    const npOpen = async () => { const s = await js(NI).catch(() => null); return !!s && (s.wins || []).includes('np') && s.npP > 0.5; };
    const u0 = await S();
    check('lo que viene puesto es lo de siempre (las pestañas en su orden, con la del karaoke, los gestos de siempre, botones normales, la información de siempre y animaciones normales)',
      !!u0 && u0.tabs.join(',') === 'inicio,buscar,biblioteca,karaoke,listas,tu' && u0.lados === 'cambiar' && u0.doble === 'megusta' && u0.arriba === 'abrir' && u0.abajo === 'cerrar' && !u0.big && u0.anim === 'full' && !u0.intense &&
      u0.info.time && u0.info.qual && u0.info.src && !u0.info.next, JSON.stringify(u0));
    const ids = ((before && before.ids) || []).slice(0, 5);
    if (ids.length) await U('playIds', { ids }); else await U('playAny');
    await sleep(2500);
    // en Ajustes
    const donde = {}; let n = 0;
    for (const [sec, m] of [['ini', 'tabs.lista'], ['ini', 'gestos.lados'], ['ini', 'gestos.tam'], ['asp', 'repro.ve'], ['asp', 'mueve.anim']]) { const a = await ajusta(sec, m); donde[m] = a.y; shot('uso-ajustes-' + (++n)); }
    check('Ajustes tiene cómo la usas (pestañas, gestos, tamaño, información y animaciones)', Object.values(donde).every(y => y !== undefined), JSON.stringify(donde));
    // las pestañas: «Música» la primera y «Listas» oculta; tocar la primera lleva a «Mi música»
    await U('usoTabs', { order: ['biblioteca', 'inicio', 'buscar', 'karaoke', 'listas', 'tu'], hide: ['listas'] }); await sleep(1500);
    const s1 = await js(NI).catch(() => null);
    const x = k => (rect(s1, 'tab-' + k) || [-1])[0];
    const labels = (() => { try { const y0 = (rect(s1, 'tab-inicio') || [0, 0])[1]; return ui().filter(q => ['Ahora', 'Buscar', 'Música', 'Karaoke', 'Listas', 'Tú'].includes(q.text) && q.b[1] >= y0 - 10).sort((a, b) => a.b[0] - b.b[0]).map(q => q.text); } catch { return []; } })();
    shot('uso-pestanas');
    const mxy = at(s1, 'tab-biblioteca'); if (mxy) tap(...mxy); await sleep(1500);
    const scr = (await js(NI).catch(() => ({}))).screen;
    log('  pestañas: ' + JSON.stringify({ tabs: s1 && s1.uso && s1.uso.tabs, x: ['biblioteca', 'inicio', 'buscar', 'tu'].map(x), labels, scr }));
    check('las pestañas se cambian de orden y se ocultan (y la que va primera lleva a su pantalla)', !!s1 && s1.uso.tabs.join(',') === 'biblioteca,inicio,buscar,karaoke,tu' && x('biblioteca') < x('inicio') && x('inicio') < x('buscar') && x('buscar') < x('tu') && scr === 'biblioteca',
      JSON.stringify({ tabs: s1 && s1.uso && s1.uso.tabs, labels, scr }));
    await U('usoTabs', { order: ['inicio', 'buscar', 'biblioteca', 'karaoke', 'listas', 'tu'], hide: [] }); await U('tab', { view: 'inicio' }); await sleep(1500);
    // los gestos: deslizar la canción en la barra (con «Nada» no cambia; con «Cambiar», sí)
    const s2 = await js(NI).catch(() => null);
    const bt = rect(s2, 'bar-track'); const by = bt ? Math.round(bt[1] + bt[3] / 2) : 0;
    const g = {};
    await U('usoGesto', { k: 'gLados', v: 'nada' }); await sleep(600);
    // (desde el principio de la cola: si la canción de prueba, de 40 s, se acaba mientras mira, parece que el gesto la cambió)
    if (ids.length > 1) { await U('playIds', { ids }); await sleep(1500); }
    let a = await now(); if (by) sh(`input swipe 900 ${by} 250 ${by} 300`); await sleep(1800); g.ladosNada = a === await now();
    await U('usoGesto', { k: 'gLados', v: 'cambiar' }); await sleep(600);
    a = await now(); if (by) sh(`input swipe 900 ${by} 250 ${by} 300`); await sleep(1800); g.ladosCambia = a !== await now();
    // (7.0 beta 5 · en el emulador, el dedo simulado a veces no llega: se repite una vez antes de darlo por malo)
    if (!g.ladosCambia && by) { await sleep(800); a = await now(); sh(`input swipe 900 ${by} 200 ${by} 400`); await sleep(2200); g.ladosCambia = a !== await now(); g.repetido = true; }
    // subir la barra con el dedo: con «Nada», no abre; con «Abre el reproductor», sí
    // (9.0 · desde el título: la barra es más fina y, un poco por encima de sus botones, ya es la pantalla)
    const uy = by;
    await U('usoGesto', { k: 'gArriba', v: 'nada' }); await sleep(600);
    if (uy) sh(`input swipe 540 ${uy} 540 ${uy - 900} 500`); await sleep(1800); g.arribaNada = !(await npOpen());
    await U('np-close'); await sleep(800);
    await U('usoGesto', { k: 'gArriba', v: 'abrir' }); await sleep(600);
    if (uy) sh(`input swipe 540 ${uy} 540 ${uy - 900} 500`); await sleep(1800); g.arribaAbre = await npOpen();
    // (8.4 beta 15 · como al deslizar la canción: el dedo simulado a veces no llega; se repite una vez antes de darlo por malo)
    if (!g.arribaAbre && uy) { await sleep(800); sh(`input swipe 540 ${uy} 540 ${uy - 900} 600`); await sleep(2200); g.arribaAbre = await npOpen(); g.arribaRepetido = true; }
    // bajar el reproductor: con «Nada», se queda; con «Lo cierra», se cierra
    await U('np-open'); await sleep(1800);
    await U('usoGesto', { k: 'gAbajo', v: 'nada' }); await sleep(600);
    dedo(540, 1250, 540, 2250); await sleep(1800); g.abajoNada = await npOpen();
    await U('usoGesto', { k: 'gAbajo', v: 'cerrar' }); await sleep(600);
    shot('uso-bajar-antes');
    // (se cierra con su animación: si el emulador va cargado tarda más, así que se espera hasta 5 s a que se vaya)
    const cerrado = async () => { for (let k = 0; k < 10; k++) { if (!(await npOpen())) return true; await sleep(500); } return false; };
    dedo(540, 1250, 540, 2250); await sleep(800); g.abajoCierra = await cerrado();
    // (por si acaso, otra vez y desde la portada, antes de darlo por malo)
    if (!g.abajoCierra) {
      const sb = await js(NI).catch(() => null); g.trasBajar = sb && { wins: sb.wins, npP: sb.npP };
      await sleep(800); dedo(540, 900, 540, 2200); await sleep(800); g.abajoCierra = await cerrado(); g.abajoRepetido = true;
      if (!g.abajoCierra) { const sc = await js(NI).catch(() => null); g.trasRepetir = sc && { wins: sc.wins, npP: sc.npP }; shot('uso-bajar-no-cierra'); }
    }
    await U('np-close'); await sleep(800);
    // (los dos toques no se pueden hacer bien desde la prueba: se mira que se guarda)
    await U('usoGesto', { k: 'gDoble', v: 'pausa' }); await sleep(400); g.doble = (await S() || {}).doble; await U('usoGesto', { k: 'gDoble', v: 'megusta' });
    log('  gestos: ' + JSON.stringify(g));
    check('los gestos: deslizar la canción, subir la barra y bajar el reproductor hacen lo elegido (o nada); los dos toques se guardan', g.ladosNada && g.ladosCambia && g.arribaNada && g.arribaAbre && g.abajoNada && g.abajoCierra && g.doble === 'pausa', JSON.stringify(g));
    // el tamaño de los controles
    await U('np-open'); await sleep(2200);
    const t0 = rect(await js(NI).catch(() => null), 'np-toggle');
    await U('np-close'); await sleep(1000);
    await U('usoTamano', { v: 'grande' }); await sleep(800);
    await U('np-open'); await sleep(2200); shot('uso-grande-reproductor');
    const t1 = rect(await js(NI).catch(() => null), 'np-toggle');
    await U('np-close'); await sleep(1000);
    await U('tab', { view: 'inicio' }); await sleep(1500); shot('uso-grande-ahora');
    const b1 = rect(await js(NI).catch(() => null), 'bar-toggle');
    await U('usoTamano', { v: 'normal' }); await sleep(800);
    const b0 = rect(await js(NI).catch(() => null), 'bar-toggle');
    check('«Grande»: los botones del reproductor y de la barra crecen (y vuelven a su tamaño)', !!t0 && !!t1 && t1[2] > t0[2] * 1.15 && !!b0 && !!b1 && b1[2] > b0[2] * 1.08, JSON.stringify({ t0, t1, b0, b1 }));
    // lo que se ve: sin tiempo, calidad ni de dónde viene; con la siguiente canción
    for (const [k, on] of [['time', false], ['qual', false], ['src', false], ['next', true]]) await U('usoInfo', { k, on });
    // (desde la primera de la cola: con la última sonando no hay siguiente que enseñar)
    if (ids.length > 1) { await U('playIds', { ids }); await sleep(1500); }
    await sleep(800);
    await U('np-open'); await sleep(2200); shot('uso-info-reproductor');
    const s3 = await js(NI).catch(() => null);
    const nxt = rect(s3, 'np-next');
    const leeUi = () => { try { return ui().map(q => q.text).filter(Boolean); } catch { return []; } }, txt = leeUi();
    await U('np-close'); await sleep(1500); shot('uso-info-barra');
    // (9.0 beta 5 · en el reproductor la siguiente se ve siempre, asomando por abajo: la opción la pone también en la barra)
    const enBarra = leeUi(), noTime = !txt.some(q => /^\d+:\d\d$/.test(q)), hasNext = !enBarra.length || enBarra.some(q => /^Después, /.test(q));
    log('  lo que se ve: ' + JSON.stringify({ info: s3 && s3.uso && s3.uso.info, nxt, noTime, hasNext, txt: txt.slice(0, 40) }));
    check('«Información que se ve»: se quitan el tiempo, la calidad y de dónde viene, y la siguiente canción sale en la barra', !!s3 && noTime && hasNext && !s3.uso.info.time && !s3.uso.info.qual && !s3.uso.info.src && s3.uso.info.next && !!nxt, JSON.stringify({ info: s3 && s3.uso && s3.uso.info, nxt, noTime, hasNext }));
    for (const [k, on] of [['time', true], ['qual', true], ['src', true], ['next', false]]) await U('usoInfo', { k, on });
    // las animaciones: «Intensas» (con fotos: partículas y ondas), «Suaves» y «Ninguna»
    await U('usoAnim', { v: 'intense' }); await sleep(800);
    await U('tab', { view: 'inicio' }); await sleep(2500); shot('uso-intensas-ahora');
    await U('tab', { view: 'biblioteca' }); await sleep(2500); shot('uso-intensas-musica');
    await U('np-open'); await sleep(2500); shot('uso-intensas-reproductor'); await U('np-close'); await sleep(1000);
    const ui1 = await S();
    await U('usoAnim', { v: 'soft' }); await sleep(600); const ui2 = await S();
    await U('usoAnim', { v: 'lite' }); await sleep(600); const ui3 = await S();
    await U('usoAnim', { v: 'full' }); await sleep(600); const uf = await S();
    await U('tab', { view: 'inicio' }); await sleep(800);
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    // 8.1 · con las animaciones del móvil quitadas, Órbita las respeta (nada se mueve) y en Ajustes sale «Animar Órbita
    //  aunque el móvil no anime»: con ella, sus animaciones vuelven (las pantallas usan la escala de Órbita)
    sh('settings put global animator_duration_scale 0'); await sleep(1200);
    await U('pref', { key: 'animSys', v: false });
    const ys = (await ajusta('asp', 'mueve.sistema', 420)).y; if (ys !== undefined) shot('uso-movil-sin-animaciones');
    const q0 = await S();
    await U('pref', { key: 'animSys', v: true }); await sleep(1200);
    const q1 = await S(); if (ys !== undefined) shot('uso-animar-igualmente');
    await U('pref', { key: 'animSys', v: false }); await sleep(300);
    sh('settings put global animator_duration_scale 1'); await sleep(1200);
    const q2 = await S();
    await U('tab', { view: 'inicio' }); await sleep(800);
    check('con las animaciones del móvil quitadas, Ajustes ofrece «Animar Órbita aunque el móvil no anime» y con ella Órbita se anima', ys !== undefined && !!q0 && q0.quitadas === true && q0.escala === 0 &&
      !!q1 && q1.quitadas === false && q1.animSys === true && q1.escala === 1 && q1.escalaPropia === true && !!q2 && q2.quitadas === false && q2.animSys === false && q2.escala === 1, JSON.stringify({ ys, q0, q1, q2 }));
    check('las animaciones: intensas, suaves, ninguna y normales se ponen', !!ui1 && ui1.anim === 'intense' && ui1.intense && !!ui2 && ui2.anim === 'soft' && !!ui3 && ui3.anim === 'lite' && !!uf && uf.anim === 'full', JSON.stringify({ ui1: ui1 && ui1.anim, ui2: ui2 && ui2.anim, ui3: ui3 && ui3.anim }));
    check('vuelve a lo de siempre (y sin cierres por error con «Tu forma de usarla»)', !!uf && uf.tabs.join(',') === 'inicio,buscar,biblioteca,karaoke,listas,tu' && uf.lados === 'cambiar' && uf.doble === 'megusta' && uf.arriba === 'abrir' && uf.abajo === 'cerrar' && !uf.big &&
      uf.info.time && uf.info.qual && uf.info.src && !uf.info.next && crashes() === 0, JSON.stringify({ uf, crash: crashText().slice(0, 800) }));
  };

  // ================= 6.2 beta 7 · dos columnas: el móvil en horizontal y una tablet =================
  const columnas = async () => {
    log('\n== Dos columnas (el móvil en horizontal y una tablet)');
    const D = async () => { const s = await js(NI).catch(() => null); return s && !s.__err && s.dos ? s : null; };
    const rect = (s, n) => s && s.rects && s.rects[n] || null;
    const at = (s, n) => { const r = rect(s, n); return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const ready = async () => { await sleep(1500); await cdpConnect(); return await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 40000); };
    const brief = s => s && { dos: s.dos, hostW: s.hostW, hostX: s.hostX, orient: s.orient, screen: s.screen, wins: s.wins, dock: rect(s, 'dock'), tg: rect(s, 'np-toggle'), tabTu: rect(s, 'tab-tu') };
    const accel = sh('settings get system accelerometer_rotation').trim();
    const s0 = await D();
    check('en vertical, como siempre (una columna)', !!s0 && s0.dos.on === false, JSON.stringify(brief(s0)));
    const ids = ((before && before.ids) || []).slice(0, 5);
    if (ids.length) await U('playIds', { ids }); else await U('playAny');
    await sleep(2500);
    await U('tab', { view: 'inicio' }); await sleep(800);
    // el móvil en horizontal
    sh('settings put system accelerometer_rotation 0'); sh('settings put system user_rotation 1');
    await sleep(3500); await ready(); await sleep(1500);
    const s1 = await D();
    shot('columnas-movil-ahora');
    const dk = rect(s1, 'dock'), tg = rect(s1, 'np-toggle'), tu = rect(s1, 'tab-tu');
    const inDock = !!dk && !!tg && tg[0] >= dk[0] - 2;
    const leftOk = !!s1 && !!dk && s1.hostX + s1.hostW <= dk[0] + 3 && !!tu && tu[0] + tu[2] <= dk[0] + 3;
    log('  en horizontal: ' + JSON.stringify(brief(s1)));
    check('con el móvil en horizontal, dos columnas: la pantalla y las pestañas a la izquierda y el reproductor a la derecha', !!s1 && s1.orient === 2 && s1.dos.on === true && inDock && leftOk, JSON.stringify(brief(s1)));
    // el botón grande del reproductor de la derecha pausa y vuelve a poner la música; las pestañas cambian de pantalla
    const g = {};
    g.p0 = !!(s1 && s1.playing);
    const txy = at(s1, 'np-toggle'); if (txy) tap(...txy); await sleep(1500);
    g.p1 = !!((await D()) || {}).playing;
    if (txy) tap(...txy); await sleep(1500);
    g.p2 = !!((await D()) || {}).playing;
    const mxy = at(s1, 'tab-biblioteca'); if (mxy) tap(...mxy); await sleep(1800);
    g.scr = ((await D()) || {}).screen;
    shot('columnas-movil-musica');
    await U('np-open'); await sleep(1500);
    const s2 = await D(); g.wins = s2 && s2.wins;
    shot('columnas-movil-np-open');
    log('  tocar: ' + JSON.stringify(g));
    check('en dos columnas: el reproductor de la derecha se toca (pausa y vuelve), las pestañas van, y «abrir el reproductor» no tapa nada', g.p0 !== g.p1 && g.p1 !== g.p2 && g.scr === 'biblioteca' && !!s2 && !(s2.wins || []).includes('np'), JSON.stringify(g));
    // (9.0 · el karaoke y Ajustes, a la izquierda)
    await U('tab', { view: 'karaoke' }); await sleep(2500); shot('columnas-movil-karaoke');
    await ajusta('asp', 'color.lista'); shot('columnas-movil-ajustes'); await U('ajustesCierra'); await sleep(900); await U('tab', { view: 'inicio' }); await sleep(900);
    // «Una columna» (en «Tu forma de usarla»): en horizontal, como en vertical
    await U('usoColumnas', { v: 'una' }); await sleep(1800);
    const s2b = await D(); shot('columnas-movil-una');
    await U('usoColumnas', { v: 'dos' }); await sleep(1800);
    const s2c = await D();
    check('«Una columna» deja el horizontal como en vertical, y «Dos columnas» lo vuelve a poner', !!s2b && s2b.dos.on === false && !!s2b.uso && s2b.uso.columnas === false && s2b.hostW > (s1 ? s1.hostW : 0) && !!s2c && s2c.dos.on === true && s2c.uso.columnas === true,
      JSON.stringify({ una: brief(s2b), dos: brief(s2c) }));
    // una tablet (1280 × 800), tumbada y de pie
    sh('wm size 1600x2560'); sh('wm density 320');
    await sleep(4500); await ready(); await U('tab', { view: 'inicio' }); await sleep(2500);
    const s3 = await D();
    shot('columnas-tablet-ahora');
    await U('tab', { view: 'biblioteca' }); await sleep(2000); shot('columnas-tablet-musica');
    await U('tab', { view: 'karaoke' }); await sleep(2500); shot('columnas-tablet-karaoke');
    await U('tab', { view: 'ajustes' }); await sleep(2000); shot('columnas-tablet-ajustes'); await ajusta('nov'); shot('columnas-tablet-ajustes-nova'); await U('ajustesCierra'); await sleep(900);
    await U('disenoNp', { v: 'sangre' }); await sleep(1800); shot('columnas-tablet-sangre');
    await U('disenoNp', { v: 'clasico' }); await sleep(600);
    log('  tablet tumbada: ' + JSON.stringify(brief(s3)));
    sh('settings put system user_rotation 0');
    await sleep(3500); await ready(); await U('tab', { view: 'inicio' }); await sleep(2000);
    const s4 = await D();
    shot('columnas-tablet-de-pie');
    log('  tablet de pie: ' + JSON.stringify(brief(s4)));
    check('en una tablet tumbada, dos columnas (y de pie, una, como siempre)', !!s3 && s3.dos.on === true && s3.dos.w > 1100 && s3.dos.rightW >= 400 && !!s4 && s4.dos.on === false, JSON.stringify({ s3: brief(s3), s4: brief(s4) }));
    // vuelve el móvil de siempre: una columna, y el reproductor se abre encima
    sh('wm size reset'); sh('wm density reset'); sh('settings put system user_rotation 0'); if (/^[01]$/.test(accel)) sh('settings put system accelerometer_rotation ' + accel);
    await sleep(4500); await ready(); await U('tab', { view: 'inicio' }); await sleep(1500);
    await U('np-open'); await sleep(2200);
    const s5 = await D();
    shot('columnas-vuelta-np');
    await U('np-close'); await sleep(1200);
    const s6 = await D();
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(600);
    log('  de vuelta: ' + JSON.stringify({ s5: brief(s5), npP: s5 && s5.npP, w6: s6 && s6.wins }));
    check('vuelve a una columna: el reproductor se abre encima y se cierra (y sin cierres por error al girar)', !!s5 && s5.dos.on === false && (s5.wins || []).includes('np') && s5.npP > 0.5 && !!s6 && !(s6.wins || []).includes('np') && crashes() === 0,
      JSON.stringify({ s5: brief(s5), crash: crashText().slice(0, 800) }));
  };

  // ================= 6.2 beta 8 · el modo claro =================
  const claro = async () => {
    log('\n== Modo claro');
    const L = async () => { const s = await js(NI).catch(() => null); return s && s.look ? Object.assign({}, s.look, { bgBase: s.bgBase }) : null; };
    const lum = c => { const v = Number(c) >>> 0; const r = (v >>> 16) & 255, g = (v >>> 8) & 255, b = v & 255; return (0.2126 * r + 0.7152 * g + 0.0722 * b) / 255; };
    const at = (s, n) => { const r = s && s.rects && s.rects[n]; return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
    const ids = ((before && before.ids) || []).slice(0, 5);
    if (ids.length) await U('playIds', { ids }); else await U('playAny');
    await sleep(2000);
    await U('estilo', { id: 'orbita' }); await U('estiloModo', { v: 'claro' }); await sleep(1500);
    const l1 = await L();
    await U('tab', { view: 'inicio' }); await sleep(2200); shot('claro-ahora');
    await U('tab', { view: 'biblioteca' }); await sleep(1800); shot('claro-musica');
    await U('tab', { view: 'buscar' }); await sleep(1500); shot('claro-buscar');
    await U('tab', { view: 'tu' }); await sleep(1500); shot('claro-tu');
    await U('tab', { view: 'karaoke' }); await sleep(2500); shot('claro-karaoke');
    await U('tab', { view: 'ajustes' }); await sleep(1600); shot('claro-ajustes');
    await ajusta('asp', 'color.modo', 420); shot('claro-ajustes-aspecto'); await ajusta('son'); shot('claro-ajustes-sonido'); await U('ajustesCierra'); await sleep(900);
    await U('tab', { view: 'inicio' }); await sleep(800);
    await U('np-open'); await sleep(2500); shot('claro-reproductor');
    const mxy = at(await js(NI).catch(() => null), 'np-more'); if (mxy) { tap(...mxy); await sleep(1200); shot('claro-menu'); await U('winClose', { id: 'more' }); await sleep(800); }
    await U('lyTest'); await sleep(1500); await U('test-seek', { pos: 2.5 }); await sleep(2200); shot('claro-letra');
    await U('lyOff'); await sleep(600);
    await U('np-close'); await sleep(1000);
    // los diseños: Inicio «Más limpia», y el reproductor con la portada a sangre
    await U('disenoInicio', { v: 'limpia' }); await U('tab', { view: 'inicio' }); await sleep(2000); shot('claro-inicio-limpia');
    await U('disenoInicio', { v: 'nueva' }); await sleep(400);
    await U('hojaAbre', { id: 'mas' }); await sleep(1800); shot('claro-hoja-mas'); await U('winClose', { id: 'mas' }); await sleep(900);
    await U('hojaAbre', { id: 'mezcladj' }); await sleep(3500); shot('claro-hoja-mezcla-dj'); await U('winClose', { id: 'mezcladj' }); await sleep(900);
    await U('disenoNp', { v: 'sangre' }); await U('np-open'); await sleep(2500); shot('claro-reproductor-sangre'); await U('np-close'); await sleep(1000);
    await U('disenoNp', { v: 'clasico' }); await sleep(400);
    // con un tema teñido (Ocean) y con el de la portada
    await U('estilo', { id: 'ocean' }); await sleep(1500);
    const l2 = await L();
    await U('tab', { view: 'inicio' }); await sleep(2000); shot('claro-tema-ocean-ahora');
    await U('np-open'); await sleep(2200); shot('claro-tema-ocean-reproductor'); await U('np-close'); await sleep(1000);
    await U('estilo', { id: 'portada' }); await sleep(1500); await U('tab', { view: 'biblioteca' }); await sleep(2000); shot('claro-tema-portada-musica');
    await U('estilo', { id: 'orbita' }); await sleep(800);
    // y se vuelve al oscuro
    await U('estiloModo', { v: 'oscuro' }); await sleep(1500);
    await U('tab', { view: 'inicio' }); await sleep(1500);
    const l3 = await L();
    shot('claro-vuelta-oscuro');
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(600);
    log('  modo claro: ' + JSON.stringify({ l1, l2, l3, lum: [l1 && lum(l1.bgBase), l2 && lum(l2.bgBase), l3 && lum(l3.bgBase)] }));
    check('el modo claro pone el fondo claro (con el tema de siempre y con uno teñido)', !!l1 && l1.light === true && l1.mode === 'claro' && lum(l1.bgBase) > 0.8 && !!l2 && l2.light === true && l2.style === 'ocean' && lum(l2.bgBase) > 0.8,
      JSON.stringify({ l1, l2 }));
    check('se vuelve al oscuro (y sin cierres por error con el modo claro)', !!l3 && l3.light === false && l3.mode === 'oscuro' && lum(l3.bgBase) < 0.1 && crashes() === 0, JSON.stringify({ l3, crash: crashText().slice(0, 800) }));
  };

  const memReal = async () => {
    const REL = 'pruebas-antes/nueva-release.apk';
    log('\n== memoria con la 6.2 compilada como la que se publica');
    if (!fs.existsSync(REL)) { log('  (no está la compilación de verdad: sin esta medida)'); return; }
    const m = {};
    const ready = async () => { await sleep(3000); return !!(await cdpConnect()) && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 120000); };
    const settle = async () => { await U('winClose', { id: 'onb' }); await U('winClose', { id: 'news' }); await U('tab', { view: 'inicio' }); await sleep(15000); };
    const again = async name => { sh(`am force-stop ${PKG}`); await sleep(1500); startW(); const ok = await ready(); await settle(); return ok ? memDump(name) : -1; };
    // recién instalada
    adb(`uninstall ${PKG}`);
    const i0 = adb(`install -r -g ${REL}`, { timeout: 240000 }); grants();
    startW(); const ok0 = /Success/.test(i0) && await ready(); await settle();
    check('la 6.2 compilada como la que se publica arranca (para medir la memoria de verdad)', ok0, i0.trim().split('\n').pop());
    if (!ok0) return;
    m.fresh = memDump('real-recien');
    // (5.5 · con la letra del móvil un poco más grande, como viene en muchos Xiaomi: la letra de Órbita crece como antes)
    sh('settings put system font_scale 1.1'); sh(`am force-stop ${PKG}`); await sleep(1500); startW(); await ready(); await settle(); shot('letra-grande-ahora');
    await U('tab', { view: 'buscar' }); await sleep(1500); shot('letra-grande-buscar'); await U('tab', { view: 'inicio' });
    sh('settings put system font_scale 1.0');
    m.freshOtraVez = await again('real-recien-otra-vez');
    // (6.1 · y como la que instalas tú: sin la página escondida de las pruebas, que no existe en la que se publica; sin
    //  tocar nada, con «Ahora» a la vista)
    sh(`am force-stop ${PKG}`); await sleep(1500);
    { const st = sh(`am start -W -n ${PKG}/.MainActivity --ez orbita_sin_pruebas true`); m.ttSinPruebas = +((st.match(/TotalTime: (\d+)/) || [])[1] || -1); }
    await sleep(25000); m.sinPruebas = memDump('real-sin-pruebas'); shot('real-sin-pruebas');
    // (8.2 · la animación de entrada como la ve quien la usa: compilada como la que se publica, sin la página escondida de las
    //  pruebas —que arranca una vista web justo mientras entra— y sin fotos —cada foto para el emulador entero—. Desde cero
    //  y luego otra vez desde su icono. Sus tiempos, del registro de Android)
    const entradaLog = leeEntrada;
    const ef = entradaLog();
    // (8.2 beta 2 · como la de antes: se cierra con «atrás» —la pantalla se cierra y Órbita sigue en marcha— y se abre desde
    //  su icono. Si solo se sale al inicio del móvil, Órbita vuelve tal cual, sin la animación, como las demás apps)
    for (let q = 0; q < 8; q++) { sh('input keyevent KEYCODE_BACK'); await sleep(2000); if (!sh('dumpsys activity activities | grep -m1 topResumedActivity').includes(PKG + '/')) break; }
    await sleep(1000); adb('logcat -c');
    sh(`am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${PKG}/.MainActivity`); let et = null;
    for (let q = 0; q < 14 && !et; q++) { await sleep(2000); et = entradaLog(); }
    const verE = e => e ? `${e.frames} fotogramas, ${e.f1} en su primer segundo, el hueco más largo ${e.gap} ms, lo de debajo a los ${e.calm} ms, se fue a los ${e.gone} ms · cada fotograma: ${JSON.stringify(e.coste)}` : 'sin datos';
    log('  la entrada en la compilada como la que se publica, sin la página de las pruebas ni fotos: desde cero ' + verE(ef) + ' · otra vez desde su icono ' + verE(et));
    m.entrada = { fria: ef && [ef.frames, ef.f1, ef.gap], icono: et && [et.frames, et.f1, et.gap] };
    // (8.1 final · lo fluida que va se apunta, no se comprueba: en este emulador, pasar cada fotograma a la pantalla tarda
    //  cientos de ms —no tiene gráfica de verdad—; lo que cuesta dibujarla se mide aparte, sin la pantalla)
    check('la animación de entrada sale y se va sola en la compilada como la que se publica (abierta desde cero, sin fotos ni la página de las pruebas)',
      !!ef && ef.how === 'cpu' && ef.frames > 5 && ef.gone > ef.start, JSON.stringify(ef));
    check('otra vez desde su icono (cerrada con «atrás», con Órbita en marcha), en la compilada como la que se publica, la animación de entrada sale',
      !!et && et.warm === true && et.frames > 5, JSON.stringify(et));
    // encima de la 5.3 publicada (con sus datos de prueba)
    const old = OLD.find(o => o[0] === '5.3');
    if (old && fs.existsSync(old[1])) {
      adb(`uninstall ${PKG}`);
      const i1 = adb(`install -r -g ${old[1]}`, { timeout: 240000 }); grants();
      startW(); await sleep(10000);
      if (/Success/.test(i1) && await webStart(true, '5.3')) {
        await until(`const o = window.__orbita; return !!o && o.state.ready === true && o.state.tracks.filter(t => t.dev).length >= ${songs.length};`, 90000);
        await js(SEED).catch(() => null); await js(`location.hash = '#inicio'; return 1;`).catch(() => null); await sleep(15000);
        m.old53 = memDump('real-5.3');
        sh(`am force-stop ${PKG}`); await sleep(1500);
        adb(`install -r -g ${REL}`, { timeout: 240000 }); grants();
        startW(); if (await ready()) { await settle(); m.encima53 = memDump('real-encima-5.3'); m.encima53OtraVez = await again('real-encima-5.3-otra-vez'); }
      }
    }
    meter.real = m;
    log('  memoria (MB, compilada como la que se publica): ' + JSON.stringify(m));
    check('sin cierres por error con la 6.2 compilada como la que se publica', crashes() === 0, crashText().slice(0, 1500));
  };

  // 7.0 beta 4 · lo que Nova sabe de ti, el cerebro pequeño (lo nuevo y más formas de pedir) y dos cosas a la vez
  const saber = async () => {
    log('\n— lo que sé de ti y los cerebros (7.0 beta 4)');
    try {
      await U('win-close', { id: 'np' }); await U('tab', { view: 'inicio' }); await sleep(800);
      const ask = async (text, ms = 2500) => { await U('hAsk', { text }); await sleep(ms); };
      await ask('me llamo Anderson');
      await ask('recuerda que mañana tengo un examen de mates');
      await ask('trabajo de enfermero');
      await ask('vivo en Lima');
      let s = await js(NI).catch(() => null); let sb = s && s.saber;
      check('Nova recuerda tu nombre y lo que le cuentas («me llamo…», «recuerda que…», «trabajo de…», «vivo en…»)', !!sb && sb.name === 'Anderson' && sb.facts.some(f => /examen de mates/.test(f.t)) && sb.facts.some(f => f.k === 'trabajo' && /enfermero/.test(f.t)) && sb.facts.some(f => f.k === 'vive' && /Lima/.test(f.t)),
        JSON.stringify({ sb, chat: s && s.chat }));
      const today = sb && sb.diary && sb.diary[sb.diary.length - 1];
      check('el diario de hoy apunta cuántas veces y de qué habéis hablado (no las frases)', !!today && today.n >= 4 && today.t.includes('estudios') && today.t.includes('cosas de ti'), JSON.stringify(sb && sb.diary));
      check('lo que sabe de ti, en corto, para el cerebro grande', !!sb && /Se llama Anderson/.test(sb.ctx) && /examen de mates/.test(sb.ctx) && /vive en Lima/.test(sb.ctx), sb && sb.ctx);
      await ask('¿cómo me llamo?');
      s = await js(NI).catch(() => null);
      check('«¿cómo me llamo?» → lo sabe', !!s && /Anderson/.test(((s.chat || []).slice(-1)[0] || {}).text || ''), JSON.stringify(s && s.chat.slice(-2)));
      // el cerebro pequeño: lo nuevo y más formas de pedir
      const cands = ['móntame una remezcla con mis canciones', 'quiero ir a la cabina de DJ', 'apúntate que odio madrugar', 'ponle más volumen', 'qué rola tan buena'];
      const want = ['remix', 'cabina', 'recordar', 'subir_vol', 'me_gusta'];
      const st0 = await js(NI).catch(() => null);
      if (st0 && st0.nb && st0.nb.ready) {
        await U('nbClassify', { texts: cands });
        await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.nb && s.nb.out && s.nb.out.length >= ${cands.length});`, 30000);
        const outs = await js(NI).then(s => s.nb.out).catch(() => []);
        const hits = cands.filter((c, i) => (outs || []).some(x => x.t === c && x.ok && x.i === want[i]));
        check('el cerebro pequeño entiende lo nuevo («remezcla», «la cabina», «apúntate que…») y más formas de pedir (al menos 4 de 5)', hits.length >= 4, JSON.stringify(outs));
      } else log('  (sin el cerebro pequeño: no se prueba lo suyo)');
      // dos cosas a la vez
      await ask('pon todas mis canciones', 5000);
      const s0 = await js(NI).catch(() => null);
      await ask('sáltate esta y luego pon pausa', 5000);
      const s1 = await js(NI).catch(() => null);
      check('dos cosas a la vez: «sáltate esta y luego pon pausa» pasa a la siguiente y luego para', !!s0 && !!s1 && s0.playing && s1.qi === s0.qi + 1 && !s1.playing,
        JSON.stringify({ antes: s0 && [s0.qi, s0.playing, s0.now], despues: s1 && [s1.qi, s1.playing, s1.now], chat: s1 && s1.chat.slice(-3) }));
      // «¿qué sabes de mí?» → lo cuenta y abre la ventana
      await ask('¿qué sabes de mí?', 3500);
      s = await js(NI).catch(() => null);
      check('«¿qué sabes de mí?» → lo cuenta y abre «Lo que sé de ti»', !!s && s.saber.open === true && /Anderson/.test(((s.chat || []).slice(-1)[0] || {}).text || ''), JSON.stringify({ wins: s && s.wins, chat: s && s.chat.slice(-1) }));
      shot('nativa-saber');
      sh('input swipe 540 1900 540 800 600'); await sleep(1200); shot('nativa-saber-2');
      sh('input swipe 540 1900 540 800 600'); await sleep(1200); shot('nativa-saber-3');
      // cambiar, borrar y añadir
      const fv = s && s.saber.facts.find(f => f.k === 'vive'), ft = s && s.saber.facts.find(f => f.k === 'trabajo');
      if (fv) await U('saberEdit', { id: fv.id, t: 'Vivo en Lima, en Miraflores' });
      if (ft) await U('saberDel', { id: ft.id });
      await U('saberAdd', { t: 'Mi perro se llama Toby' }); await sleep(1500);
      s = await js(NI).catch(() => null);
      check('en «Lo que sé de ti» se cambia, se borra y se añade', !!s && s.saber.facts.some(f => f.t === 'Vivo en Lima, en Miraflores') && !s.saber.facts.some(f => f.k === 'trabajo') && s.saber.facts.some(f => /Toby/.test(f.t)), JSON.stringify(s && s.saber.facts));
      shot('nativa-saber-cambiado');
      await U('win-close', { id: 'saber' }); await sleep(600);
      // «olvida todo lo que te he contado» y el diario apagado
      await ask('olvida todo lo que te he contado');
      s = await js(NI).catch(() => null);
      check('«olvida todo lo que te he contado» → borra tu nombre, lo que le contaste y el diario', !!s && s.saber.name === '' && s.saber.facts.length === 0 && s.saber.diary.length <= 1, JSON.stringify(s && s.saber));
      await U('saberDiaryOn', { on: false }); await ask('hola');
      s = await js(NI).catch(() => null);
      check('con «Recordar de qué hablamos» apagado no apunta nada', !!s && s.saber.diaryOn === false && s.saber.diary.length === 0, JSON.stringify(s && s.saber));
      await U('saberDiaryOn', { on: true });
      sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(600);
    } catch (e) { check('la prueba de «Lo que sé de ti» terminó', false, e && e.stack || e); }
  };

  // 7.0 beta 5 · el pulido: con cada nivel de «Animaciones», cambiar de pantalla y abrir una ventana va bien
  //  (las fotos «-entrando» se hacen a mitad de la entrada: con «Ninguna» ya está quieta)
  const pulido = async () => {
    log('\n— el pulido (7.0 beta 5): las animaciones según «Tu forma de usarla»');
    try {
      await U('win-close', { id: 'np' }); await U('win-close', { id: 'saber' }); await sleep(500);
      const ok = [];
      for (const lv of ['intense', 'soft', 'lite', 'full']) {
        await U('usoAnim', { v: lv }); await sleep(300);
        await U('tab', { view: 'ajustes' }); await sleep(140); shot('pulido-' + lv + '-entrando'); await sleep(1100);
        await U('tab', { view: 'inicio' }); await sleep(1100);
        await U('saberOpen'); await sleep(120); shot('pulido-' + lv + '-ventana'); await sleep(1100);
        const s = await js(NI).catch(() => null);
        ok.push(!!s && s.uso && s.uso.anim === lv && s.screen === 'inicio' && (s.wins || []).includes('saber'));
        await U('win-close', { id: 'saber' }); await sleep(500);
      }
      const s = await js(NI).catch(() => null);
      check('con «Intensas», «Suaves», «Ninguna» y «Normales», cambiar de pantalla y abrir una ventana va bien', ok.every(Boolean) && !!s && s.uso.anim === 'full', JSON.stringify({ ok, anim: s && s.uso && s.uso.anim }));
    } catch (e) { check('la prueba del pulido terminó', false, e && e.stack || e); }
  };

  // ================= 8.0 beta 1 · el Estudio de DJ y los efectos =================
  const estudio = async () => {
    log('\n== 8.0 · el Estudio de DJ y los efectos');
    try {
      const rect = (s, n) => s && s.rects && s.rects[n] || null;
      const at = (s, n) => { const r = rect(s, n); return r ? [Math.round(r[0] + r[2] / 2), Math.round(r[1] + r[3] / 2)] : null; };
      const C = async () => { const s = await js(NI).catch(() => null); return s && s.cabina; };
      const tapAt = async (n) => { const xy = at(await js(NI), n); if (!xy || xy[1] < 80 || xy[1] > 2330) return false; tap(...xy); return true; };
      const see = (n, top) => enLista(n, top);
      const pj = (c) => (c && c.plan) || {};
      const fxl = (c, id) => { try { return JSON.parse(((c && c.fx) || {})[id] || '[]'); } catch (e) { return null; } };
      const ftl = (c) => { try { return c && c.fxTotal ? JSON.parse(c.fxTotal) : null; } catch (e) { return null; } };
      const READY = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.open && !c.busy && !!c.plan;`;
      await U('win-close', { id: 'saber' }); await U('cabClose'); await U('remixAgain'); await U('remixClose'); await sleep(600);
      // abrirlo con tres canciones: Nova pone sus efectos (en el total, su ecualizador; desde la 9.0 beta 4, sin compresor: el remix sube y baja)
      await U('remixPick', { n: 3 }); await U('cabOpen');
      const up = await until(READY, 150000); await sleep(1200);
      const c0 = await C(); const ids = (c0 && c0.ids) || []; const id0 = ids[0] || '';
      log('  estudio: ' + JSON.stringify(c0 && { ids, novaFx: c0.novaFx, fxN: c0.fxN, fxTotalN: c0.fxTotalN, efectos: pj(c0).efectos }));
      // (9.0 beta 4 · los efectos de todo el remix, en su apartado plegado: su interruptor es el de los de Nova)
      await see('cab-s-efectos', 900); await U('cabAbre', { que: 'efectos', on: true }); await sleep(900); await see('cab-s-efectos', 420); await sleep(600); shot('estudio-efectos');
      const tappedNo = await tapAt('cab-novafx'); await sleep(1500);
      if (!tappedNo) { await U('cabNovaFx', { on: false }); await sleep(1500); }
      const c1 = await C();
      await U('cabNovaFx', { on: true }); await sleep(1200);
      check('en el Estudio, Nova pone sus efectos (en el total, su ecualizador) y se apagan con su interruptor',
        up && !!c0 && c0.novaFx === true && pj(c0).novaFx === true && c0.fxTotalN >= 1 && pj(c0).efectos >= 2 && !!c1 && c1.novaFx === false && pj(c1).efectos === 0,
        JSON.stringify({ up, tappedNo, c0: c0 && { novaFx: c0.novaFx, fxTotalN: c0.fxTotalN, efectos: pj(c0).efectos }, c1: c1 && { novaFx: c1.novaFx, efectos: pj(c1).efectos } }));
      await U('cabAbre', { que: 'efectos', on: false });
      // un efecto tuyo en la primera canción: se abre «Efectos», «Añadir un efecto» → «Paso bajo», y su frecuencia a 600 Hz
      await see('cab-c-0', 700); await tapAt('cab-c-0'); await sleep(1000); if (((await C()) || {}).sel !== 's:' + id0) { await U('cabSel', { sel: 's:' + id0 }); await sleep(900); }
      await see('cab-fx-abre', 900); const tx = await tapAt('cab-fx-abre'); await sleep(900); if (!(await sitio9('cab-fx'))) { await U('cabAbre', { que: 'fx', on: true }); await sleep(700); }
      await see('cab-fx-anadir', 900); await sleep(500);
      const ta = await tapAt('cab-fx-anadir'); await sleep(900);
      if (!ta) { await U('cabFxPick', { where: 's:' + id0, fam: 'montadas' }); await sleep(600); }
      // (9.0 beta 4) la lista se abre por las combinaciones ya montadas; los efectos sueltos, en su familia
      await see('cab-fx-lista', 400); await sleep(500); shot('estudio-montadas');
      const combos = Object.keys((await js(NI)).rects || {}).filter(k => k.startsWith('cab-fx-combo-')).length;
      const tf = await tapText('Filtros', 900);
      if (((await C()) || {}).fxFam !== 'filtros') { await U('cabFxPick', { where: 's:' + id0, fam: 'filtros' }); await sleep(600); }
      await see('cab-fx-lista', 400); await sleep(500); shot('estudio-lista');
      const tb = await tapAt('cab-fx-tipo-paso_bajo'); await sleep(1200);
      if (!tb) { await U('cabFxAdd', { where: 's:' + id0, t: 'paso_bajo' }); await sleep(900); }
      await U('cabFxSet', { where: 's:' + id0, k: 0, p: 'frec', v: 600 }); await sleep(900);
      await see('cab-fx-0', 400); await sleep(600); shot('estudio-cancion');
      const c2 = await C(); const f2 = fxl(c2, id0) || [];
      check('a una canción se le añade un efecto tuyo («Paso bajo») y se cambia su mando (600 Hz)',
        f2.length === 1 && f2[0].t === 'paso_bajo' && Math.abs((f2[0].p || {}).frec - 600) < 1 && !f2[0].de && ((c2.fxN || [])[0] || 0) >= 1 && pj(c2).efectos > pj(c0).efectos,
        JSON.stringify({ tx, ta, tf, tb, fx: f2, fxN: c2 && c2.fxN, efectos: pj(c2).efectos }));
      // (8.0 beta 2 · fase 2) mover un mando con el tiempo: la frecuencia del paso bajo con una curva dibujada con el dedo
      const W = 's:' + id0;
      const segTap = async (n, frac) => { const r = rect(await js(NI), n); if (!r || r[1] < 80 || r[1] > 2330) return false; tap(Math.round(r[0] + r[2] * frac), Math.round(r[1] + r[3] / 2)); return true; };
      await U('cabFxPick', { where: '' }); await sleep(500); await see('cab-fxa-0', 700); await sleep(500);
      // (los mandos que se pueden mover, en fichas: se toca «Frecuencia» —la de este apartado, no la del mando de arriba—)
      const ficha9 = async (id, texto) => { const r = await sitio9(id); const n = r && ui().find(x => x.text === texto && x.b[1] >= r[1] - 4 && x.b[3] <= r[1] + r[3] + 4 && x.b[0] < 1040); if (!n) return false; tap(...center(n)); return true; };
      const ta1 = await ficha9('cab-fxa-0', 'Frecuencia'); await sleep(900);
      if (((await C()) || {}).fxAuto !== W + '|0|frec') { await U('cabFxAuto', { a: W + '|0|frec' }); await sleep(600); }
      await see('cab-fxa-modo', 900); await sleep(400);
      const ta2 = await segTap('cab-fxa-modo', 0.5); await sleep(1000);
      let ca = await C(); if (!((fxl(ca, id0) || [])[0] || {}).c) { await U('cabFxModo', { where: W, k: 0, p: 'frec', modo: 'curva' }); await sleep(800); }
      await see('cab-fxa-lienzo', 700); await sleep(500);
      const rl = rect(await js(NI), 'cab-fxa-lienzo'); let drew = false;
      if (rl && rl[1] > 80 && rl[1] + rl[3] < 2330) {
        const pad = 12 * ((await js(NI)).dens || 2.625);
        sh(`input swipe ${Math.round(rl[0] + pad + 2)} ${Math.round(rl[1] + rl[3] - pad - 2)} ${Math.round(rl[0] + rl[2] - pad - 2)} ${Math.round(rl[1] + pad + 2)} 1200`); drew = true; await sleep(1500);
      }
      shot('estudio-curva');
      const cc = await C(); const fc = ((fxl(cc, id0) || [])[0] || {}); const cf = (fc.c || {}).frec || [];
      check('un mando se mueve con una curva dibujada con el dedo (la frecuencia del paso bajo, de abajo arriba a lo largo de su trozo)',
        drew && cf.length === 66 && cf[1] < 300 && cf[65] > 6000 && cf[64] > 4,
        JSON.stringify({ ta1, ta2, drew, lienzo: rl, puntos: cf.length, primero: cf.slice(0, 2), ultimo: cf.slice(-2) }));
      // y la resonancia con un vaivén en triángulo
      await see('cab-fxa-0', 700); const tv1 = await ficha9('cab-fxa-0', 'Resonancia'); await sleep(900);
      if (((await C()) || {}).fxAuto !== W + '|0|reso') { await U('cabFxAuto', { a: W + '|0|reso' }); await sleep(600); }
      await see('cab-fxa-modo', 900); await sleep(400);
      const tv2 = await segTap('cab-fxa-modo', 0.84); await sleep(1000);
      ca = await C(); if (!(((fxl(ca, id0) || [])[0] || {}).v || {}).reso) { await U('cabFxModo', { where: W, k: 0, p: 'reso', modo: 'vaiven' }); await sleep(800); }
      await see('cab-fxa-ola', 600); await sleep(400);
      const tv3 = await ficha9('cab-fxa-formas', 'Triángulo'); await sleep(1000);
      if (((((fxl(await C(), id0) || [])[0] || {}).v || {}).reso || [])[0] !== 1) { await U('cabFxVaiven', { where: W, k: 0, p: 'reso', forma: 1, cada: 4, cuanto: 0.5 }); await sleep(700); }
      shot('estudio-vaiven');
      const cv = await C(); const fv = ((fxl(cv, id0) || [])[0] || {}); const vr = (fv.v || {}).reso || [];
      check('otro mando sube y baja al ritmo con un vaivén (la resonancia, en triángulo, cada compás)', vr[0] === 1 && vr[1] === 4 && vr[2] > 0 && ((fv.c || {}).frec || []).length === 66,
        JSON.stringify({ tv1, tv2, tv3, v: fv.v }));
      await U('cabFxAuto', { a: '' }); await sleep(400);
      // (9.0 beta 4) una combinación de un toque en la segunda canción: «Añadir efecto» → «Club», y entran los tres, cada uno donde le toca
      const id1 = ids[1] || '';
      await U('cabSel', { sel: 's:' + id1 }); await sleep(900); await U('cabFxPick', { where: '', fam: 'montadas' }); await see('cab-fx-anadir', 900); await sleep(500);
      const tk = await tapAt('cab-fx-anadir'); await sleep(900); if (!tk) { await U('cabFxPick', { where: 's:' + id1, fam: 'montadas' }); await sleep(600); }
      await see('cab-fx-combo-club', 900); const tk2 = await tapAt('cab-fx-combo-club'); await sleep(1200); if (!tk2) { await U('cabFxCombo', { where: 's:' + id1, id: 'club' }); await sleep(900); }
      await U('cabFxPick', { where: '' }); await sleep(500); await see('cab-fx-0', 700); await sleep(500); shot('estudio-club');
      const ck = await C(); const fk = fxl(ck, id1) || [];
      check('las combinaciones salen lo primero, y con un toque entra entera («Club»: el bombeo solo en la base, y el resto en todo)',
        combos >= 10 && fk.map(x => x.t).join() === 'bombeo,eq,compresor' && fk[0].en === 'base' && !fk[1].en && fk.every(x => !x.de), JSON.stringify({ combos, tk, tk2, fx: fk }));
      // el total: «Efectos del total» → «Añadir efecto» → «Creativos» → «Frenazo de vinilo» (empieza desde los de Nova)
      await U('cabSel', { sel: '' }); await sleep(500);
      await see('cab-s-efectos', 900); const tt = await tapAt('cab-s-efectos'); await sleep(900);
      if (!(await sitio9('cab-total'))) { await U('cabAbre', { que: 'efectos', on: true }); await sleep(600); }
      await see('cab-fx-anadir', 900); await sleep(400);
      const tc = await tapAt('cab-fx-anadir'); await sleep(900);
      await U('cabFxPick', { where: 'total', fam: 'creativos' }); await sleep(900);
      await see('cab-fx-tipo-frenazo_vinilo', 900);
      const td = await tapAt('cab-fx-tipo-frenazo_vinilo'); await sleep(1200);
      if (!td) { await U('cabFxAdd', { where: 'total', t: 'frenazo_vinilo' }); await sleep(900); }
      await U('cabFxPick', { where: '' }); await sleep(500); await see('cab-total', 600); await sleep(600); shot('estudio-total');
      const c3 = await C(); const t3 = ftl(c3) || [];
      check('en los efectos del total se añade uno («Frenazo de vinilo»), y los de Nova pasan a ser tuyos',
        t3.length >= 2 && t3[t3.length - 1].t === 'frenazo_vinilo' && t3.some(x => x.t === 'eq') && t3.every(x => !x.de) && c3.fxTotalN === t3.length,
        JSON.stringify({ tt, tc, td, total: t3.map(x => x.t), fxTotalN: c3 && c3.fxTotalN }));
      // guardar, cerrar y volver a abrirlo: los efectos siguen
      await U('cabSave'); await sleep(700); await U('cabClose'); await sleep(700);
      await U('cabLoad', {});
      const back = await until(READY, 60000); await sleep(800);
      const c4 = await C(); const f4 = fxl(c4, id0) || [], t4 = ftl(c4) || [];
      check('el proyecto guarda los efectos: al volver a abrirlo siguen («Paso bajo» a 600 Hz, con su curva y su vaivén, y el frenazo en el total)',
        back && f4.length === 1 && f4[0].t === 'paso_bajo' && Math.abs((f4[0].p || {}).frec - 600) < 1 && ((f4[0].c || {}).frec || []).length === 66 && ((f4[0].v || {}).reso || [])[0] === 1
          && t4.map(x => x.t).join() === t3.map(x => x.t).join() && c4.novaFx === true,
        JSON.stringify({ back, fx: f4, total: t4.map(x => x.t), novaFx: c4 && c4.novaFx }));
      // hacer el remix: suena con los efectos, Nova lo revisa y deja la partitura
      await U('cabMake'); await sleep(2500);
      const done = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const r = s.remix; return !!r && !r.busy && (!!r.result || !!r.err);`, 360000);
      await sleep(1500);
      const s5 = await js(NI).catch(() => ({})); const r5 = s5.remix || {};
      let rv = {}, pt = {}, ri = {}; try { rv = JSON.parse(r5.rev || '{}'); } catch (e) { } try { pt = JSON.parse(r5.partitura || '{}'); } catch (e) { } try { ri = JSON.parse(r5.info || '{}'); } catch (e) { }
      // (9.0 beta 4 · lo que ha hecho y cómo lo ha revisado, plegado en «Cómo lo he hecho»)
      await enHoja('remix-detalle', 1000); const tH = await tapAt('remix-detalle'); await sleep(1100); await enHoja('remix-revision', 1300); await sleep(600); shot('estudio-remix-listo');
      log('  remix del Estudio: ' + JSON.stringify({ result: r5.result, dur: r5.dur, err: r5.err, ms: r5.ms, efectos: ri.efectos }) + ' · revisión: ' + (r5.rev || '') + ' · ' + (r5.revText || ''));
      log('  partitura: ' + (r5.partitura || '').slice(0, 1500));
      const p0 = (pt.pistas || [])[0] || {}, mae = (pt.maestro || {}).efectos || [];
      const mio = (p0.efectos || []).find(x => x.t === 'paso_bajo' && !x.de) || {};
      check('«Hacer el remix» lo hace con tus efectos y los de Nova; la partitura los lleva, con tus curvas y vaivenes',
        done && !!r5.result && !r5.err && pt.partitura === 1 && ((mio.c || {}).frec || []).length === 66 && ((mio.v || {}).reso || [])[0] === 1 && mae.some(x => x.t === 'frenazo_vinilo') && (ri.efectos || 0) >= 4,
        JSON.stringify({ done, err: r5.err, pista0: p0.efectos, maestro: mae.map(x => x.t), efectos: ri.efectos }));
      // (fase 4) la partitura lleva los sonidos de Nova (los mismos que dice el plan)
      const TSON = /^(subida|golpe|caida|bajada|redoble|arpegio|colchon|ritmo|bombo|caja|charles|palmas)$/;
      check('la partitura del remix lleva los sonidos de Nova (qué, en qué canción, en qué compás y en qué tono)',
        pt.sonidosDeNova === true && Array.isArray(pt.sonidos) && pt.sonidos.length === (ri.sonidos || 0) && pt.sonidos.every(x => TSON.test(x.t) && typeof x.compas === 'number' && x.pista >= 0 && !!x.tono),
        JSON.stringify({ sonidosDeNova: pt.sonidosDeNova, sonidos: (pt.sonidos || []).slice(0, 6), plan: ri.sonidos }));
      // (fase 2) lo que mueve Nova: si la primera tiene entrada, entra sorda y su filtro se abre
      const ent = (p0.secciones || []).some(x => (x.parte || x.n) === 'entrada');
      const abre = (p0.efectos || []).find(x => x.t === 'paso_bajo' && x.de === 'nova' && (x.c || {}).frec);
      check('Nova mueve sus efectos con el tiempo: la primera entra sorda y su filtro se abre (si tiene entrada)', !ent || (!!abre && abre.c.frec[1] < 400 && abre.c.frec[3] > 19000),
        JSON.stringify({ entrada: ent, filtro: abre || null }));
      // (8.0 fase 7) Nova lo escucha entero, lo corrige y lo masteriza: -14 LUFS y picos por debajo de -1 dBTP
      const mst = (pt.maestro || {}).mastering || {};
      check('(fase 7) Nova escucha el remix entero, lo corrige y lo masteriza (volumen de plataformas, -14 LUFS, picos ≤ -1 dB)',
        typeof rv.lufs === 'number' && Math.abs(rv.lufs - (-14 - (rv.menos || 0))) <= 1 &&  /* (si aprieta mucho el limitador, sale hasta 3 dB más bajo a propósito: «menos») */ typeof rv.tp === 'number' && rv.tp <= -0.9 && rv.obj === -14
          && /^(bien|corregido|saltos)$/.test(rv.nota || '') && Array.isArray(rv.correcciones) && /Revisado y masterizado por/.test(r5.revText || '')
          && tH && !!at(await js(NI), 'remix-revision') && mst.on === true && mst.lufs === -14,
        JSON.stringify({ rev: rv, txt: r5.revText, tH, revision: at(await js(NI), 'remix-revision'), mastering: mst }));
      // (fase 7) guardarlo en WAV y en FLAC (en Descargas › Orbita), desde el remix sin masterizar
      try {
        const x0 = (r5.exp || {});
        await enHoja('remix-exportar', 1100); await tapAt('remix-exportar'); await sleep(1100); await enHoja('remix-wav', 1500); await sleep(500); shot('estudio-remix-exportar');
        const EXP = (f) => `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const e = (s.remix || {}).exp || {}; return e.fmt === '${f}' && (e.state === 'listo' || e.state === 'error');`;
        await U('remixExport', { fmt: 'flac' });
        const okF = await until(EXP('flac'), 240000); await sleep(800);
        const xf = ((await js(NI).catch(() => ({}))).remix || {}).exp || {};
        await U('remixExport', { fmt: 'wav' });
        const okW = await until(EXP('wav'), 240000); await sleep(800);
        const xw = ((await js(NI).catch(() => ({}))).remix || {}).exp || {};
        const want = 44 + Math.round((r5.dur || 0) * 44100) * 4, tol = 44100 * 4 * 1.5;
        log('  guardar: ' + JSON.stringify({ antes: x0, flac: xf, wav: xw, esperado: want }));
        try { log('  Descargas/Orbita: ' + String(sh('ls -l /sdcard/Download/Orbita/')).trim().slice(0, 800)); } catch (e) { log('  Descargas/Orbita: ERR ' + e); }
        // (que no salgan repetidos en la biblioteca: Android sí los cuenta como música, pero Órbita se salta Descargas › Orbita al leer el móvil)
        let enMusica = '';
        try { const raw = String(sh('content query --uri content://media/external/audio/media --projection _display_name:is_music:relative_path')); enMusica = /^ERR/.test(raw) ? raw : raw.split('\n').filter(l => /Download\/Orbita/.test(l)).join('\n').trim(); } catch (e) { enMusica = 'ERR ' + e; }
        log('  en la lista de música de Android: ' + enMusica.slice(0, 800));
        const sc0 = (((await js(NI).catch(() => ({}))).remix || {}).exp || {}).scans;
        await U('dev', { act: 'sync' });
        const leido = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const e = (s.remix || {}).exp || {}; return typeof e.scans === 'number' && e.scans > ${typeof sc0 === 'number' ? sc0 : 999999};`, 30000);
        await sleep(800);
        const xb = ((await js(NI).catch(() => ({}))).remix || {}).exp || {};
        check('(fase 7) el WAV y el FLAC guardados no salen repetidos en tu biblioteca al volver a leer la música del móvil',
          leido && xb.enBiblio === 0, JSON.stringify({ leido, scans: [sc0, xb.scans], enBiblio: xb.enBiblio, android: enMusica.slice(0, 400) }));
        check('(fase 7) «Guárdalo en WAV o FLAC»: los dos se guardan en Descargas › Orbita (el FLAC sin pérdida y más pequeño)',
          x0.puede === true && okF && okW && xf.state === 'listo' && xw.state === 'listo' && xf.head === 'fLaC' && xw.head === 'RIFF'
            && Math.abs(xw.size - want) <= tol && xf.size > 1000 && xf.size < xw.size && /Descargas/.test(xw.donde || '') && /Descargas/.test(xf.donde || ''),
          JSON.stringify({ antes: x0, flac: xf, wav: xw, esperado: want }));
      } catch (e) { check('(fase 7) «Guárdalo en WAV o FLAC»', false, 'ERR ' + e); }
      // pedírselo a Nova con palabras nuevas
      await U('remixClose'); await sleep(500); await U('cabClose'); await sleep(400);
      await U('hAsk', { text: 'llévame al estudio' }); await sleep(2500);
      const sn = await js(NI).catch(() => null);
      check('«llévame al estudio» a Nova abre el Estudio', !!sn && (sn.wins || []).includes('cabina'), JSON.stringify(sn && { wins: sn.wins, chat: (sn.chat || []).slice(-2) }));
      // «Retocar en el Estudio»: tus efectos siguen (los de Nova los vuelve a poner ella)
      await U('cabClose'); await sleep(400); await U('cabRetocar');
      const rt = await until(READY, 60000); await sleep(600);
      const c6 = await C(); const f6 = fxl(c6, id0) || [], t6 = ftl(c6) || [];
      check('«Retocar en el Estudio» abre el remix hecho con tus efectos', rt && f6.length === 1 && f6[0].t === 'paso_bajo' && t6.some(x => x.t === 'frenazo_vinilo'),
        JSON.stringify({ rt, fx: f6, total: t6.map(x => x.t) }));
      // (fase 7) en el Estudio: el mastering se puede quitar o poner «Fuerte» (de club)
      try {
        await U('cabMaster', { lufs: -9 }); await sleep(500);
        const m1 = await C();
        await U('cabMaster', { on: false }); await sleep(500);
        const m2 = await C();
        await U('cabMaster', { on: true, lufs: -14 }); await sleep(500);
        const m3 = await C();
        await U('cabAbre', { que: 'volumen', on: true }); await see('cab-s-volumen', 700); await sleep(500); shot('estudio-mastering');
        check('(fase 7) el Estudio deja quitar el mastering o ponerlo fuerte, de club (-9 LUFS)',
          !!m1 && m1.masterLufs === -9 && m1.master === true && !!m2 && m2.master === false && !!m3 && m3.master === true && m3.masterLufs === -14 && !!at(await js(NI), 'cab-master-onoff') && !!at(await js(NI), 'cab-master-vol'),
          JSON.stringify({ m1: m1 && [m1.master, m1.masterLufs], m2: m2 && [m2.master, m2.masterLufs], m3: m3 && [m3.master, m3.masterLufs] }));
      } catch (e) { check('(fase 7) mastering en el Estudio', false, 'ERR ' + e); }
      // borrar el proyecto de la prueba
      await U('cabClose'); await sleep(400);
      const pr = ((await C()) || {}).projects || [];
      await U('cabDel', { id: (pr[0] || {}).id || '' }); await sleep(400);
      await U('remixAgain'); await U('remixClose'); await sleep(500);
      // (8.0 fase 3) las partes de cada canción: una canción de prueba con partes (intro 8 · estrofa 16 · estribillo 16 ·
      // final 8, a 120), compartida con Órbita; Nova las encuentra, elige su trozo desde el estribillo, y en el Estudio
      // se elige el trozo tocando una parte. Y el análisis se guarda: al volver a abrirlas no se escuchan otra vez
      try {
        const pad = (a, b, c, v) => `${v}*(sin(2*PI*${a}*t)+sin(2*PI*${b}*t)+sin(2*PI*${c}*t))`;
        const kick = (v) => `${v}*sin(2*PI*55*mod(t,0.5))*exp(-14*mod(t,0.5))`;
        const segs = [
          [16, pad(220, 261.63, 329.63, 0.05)],
          [32, pad(220, 261.63, 329.63, 0.05) + '+' + kick(0.5)],
          [32, pad(174.61, 220, 261.63, 0.08) + '+' + kick(0.9) + '+0.2*sgn(sin(2*PI*87.31*t))*exp(-6*mod(t,0.5))+0.15*(2*random(0)-1)*exp(-60*mod(t+0.25,0.5))'],
          [16, '(1-t/16)*(' + pad(220, 261.63, 329.63, 0.05) + ')'],
        ];
        execSync(`ffmpeg -loglevel error -y ${segs.map(([d, e]) => `-f lavfi -i "aevalsrc='${e}':s=44100:d=${d}"`).join(' ')} -filter_complex "[0][1][2][3]concat=n=4:v=0:a=1,volume=0.9" -ac 2 -ar 44100 -b:a 128k -metadata title="Partes de prueba" -metadata artist="Prueba" -metadata album="Estudio" musica/partes.mp3`);
        const pmid = await comparte('partes.mp3', 'Partes de prueba');
        await U('win-close', { id: 'saber' }); await U('cabClose'); await U('remixAgain'); await U('remixClose'); await sleep(600);
        const ra = ((await js(NI).catch(() => ({}))) || {}).remix || {};
        await U('remixPick', { titles: ['Partes de prueba'], n: 3 }); await U('cabOpen');
        const up7 = await until(READY, 150000); await sleep(1200);
        const c7 = await C(); const ids7 = (c7 && c7.ids) || []; const partes = (c7 && c7.partes) || [];
        const pl7 = pj(c7); const songs7 = pl7.songs || [];
        log('  partes: ' + JSON.stringify(partes) + ' · trozos: ' + JSON.stringify(c7 && c7.trozos));
        const pi = partes.reduce((b, l, i) => (l.length > ((partes[b] || []).length) ? i : b), 0);
        const pl = partes[pi] || [];
        const fi = pl.findIndex(q => q[0] === 'estribillo' || q[0] === 'drop');
        const kinds = pl.map(q => q[0]).join(' ');
        check('Nova encuentra las partes de una canción (intro, estrofa, estribillo y final) y dónde empieza cada una',
          up7 && !!pmid && pl.length >= 3 && pl[0][1] === 0 && fi >= 1 && partes.every(l => l.length >= 1 && l[0][1] === 0 && l.every(q => /^(intro|estrofa|estribillo|subida|drop|puente|final)$/.test(q[0]))),
          JSON.stringify({ subida: !!pmid, partes: pl, todas: partes.map(l => l.length) }));
        const tz = ((c7 && c7.trozos) || [])[pi] || [];
        check('Nova elige su trozo desde el estribillo', fi >= 1 && tz[0] === pl[fi][1], JSON.stringify({ trozo: tz, estribillo: fi >= 1 ? pl[fi] : null, kinds }));
        // en el Estudio: sus partes, en colores; tocando la primera, el trozo pasa a ser esa parte
        const pid = ids7[pi] || '';
        await U('cabSel', { sel: 's:' + pid }); await sleep(900);
        await see('cab-c-' + pi, 420); await sleep(700); shot('estudio-partes');
        // (9.0 beta 4 · sus partes van debajo de la onda, en colores: tocar encima de una la elige)
        const ro7 = await sitio9('cab-onda'), dn7 = (await js(NI)).dens || 2.625; const hf = !!(await sitio9('cab-partes'));
        if (ro7) tap(ro7[0] + 15 * dn7 + (ro7[2] - 30 * dn7) * (((pl[1] || [0, 8])[1] / 2) / Math.max(1, tz[2])), ro7[1] + ro7[3] * .4); const tq = !!ro7; await sleep(1500);
        let c8 = await C(); let tz8 = ((c8 && c8.trozos) || [])[pi] || [];
        const want = [pl[0] ? pl[0][1] : -1, pl[1] ? Math.max(4, pl[1][1] - pl[0][1]) : -1];
        if (!(tz8[0] === want[0] && tz8[1] === want[1])) { await U('cabParte', { i: pi, j: 0 }); await sleep(1200); c8 = await C(); tz8 = ((c8 && c8.trozos) || [])[pi] || []; }
        shot('estudio-parte-elegida');
        check('en el Estudio se ven sus partes y, tocando una en la onda, el trozo pasa a ser esa parte', tq && hf && tz8[0] === want[0] && tz8[1] === want[1] && (c8.segs || []).includes(pid),
          JSON.stringify({ tocada: tq, trozo: tz8, quiero: want }));
        // el análisis guardado: olvidar lo escuchado en memoria y volver a abrirlas → se leen de lo guardado
        await U('cabClose'); await sleep(400);
        const rb = ((await js(NI).catch(() => ({}))) || {}).remix || {};
        await U('remixOlvida'); await sleep(300);
        await U('cabOpen', { ids: ids7 });
        const up9 = await until(READY, 150000); await sleep(800);
        const rc = ((await js(NI).catch(() => ({}))) || {}).remix || {};
        check('el análisis de cada canción se guarda: al volver a abrirlas, no se escuchan otra vez',
          up9 && (rb.anaSaved || 0) >= 3 && (rc.anaHits || 0) - (rb.anaHits || 0) >= ids7.length,
          JSON.stringify({ antes: { guardados: ra.anaSaved, leidos: ra.anaHits }, luego: { guardados: rb.anaSaved, leidos: rb.anaHits }, alFinal: { guardados: rc.anaSaved, leidos: rc.anaHits } }));
        await U('cabClose'); await sleep(400);
        // (8.0 fase 4) los sonidos de Nova: con un corte, una subida, un redoble y un golpe; en el Estudio se encienden,
        // se apagan y se escuchan
        try {
          await U('cabOpen', { ids: ids7 });
          const upS = await until(READY, 150000); await sleep(800);
          await U('cabTrans', { i: 0, t: 'corte', x: 1 }); await sleep(1500);
          const cs1 = await C(); const ps1 = pj(cs1);
          const tr0 = ((ps1.trans || [])[0] || {}).t;
          check('Nova pone sus sonidos en el remix (con un corte: subida, redoble y golpe)', upS && tr0 === 'corte' && ps1.novaSynth === true && (ps1.sonidos || 0) >= 3 && cs1.novaSynth === true,
            JSON.stringify({ paso: tr0, sonidos: ps1.sonidos, novaSynth: ps1.novaSynth }));
          await U('cabAbre', { que: 'sonidos', on: true }); await see('cab-s-sonidos', 700); await sleep(700); shot('estudio-sonidos');
          const tg = await tapAt('cab-son-golpe');
          let sonando = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.sonPv === 'golpe' && c.pv && c.pv.state === 'sonando';`, 20000);
          if (!sonando) { await U('cabSon', { t: 'golpe' }); sonando = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.sonPv === 'golpe' && c.pv && c.pv.state === 'sonando';`, 20000); }
          await sleep(500); shot('estudio-sonido-sonando');
          const cs2 = await C();
          check('en el Estudio se escucha cada sonido de Nova (el golpe suena)', sonando, JSON.stringify({ tocado: tg, sonPv: cs2 && cs2.sonPv, pv: cs2 && cs2.pv }));
          await U('cabStop'); await sleep(400);
          await U('cabSynth', { on: false }); await sleep(1500);
          const cs3 = await C(); const ps3 = pj(cs3);
          await U('cabSynth', { on: true }); await sleep(1500);
          const cs4 = await C(); const ps4 = pj(cs4);
          check('«Sonidos de Nova» se apaga (ninguno) y se vuelve a encender', ps3.novaSynth === false && (ps3.sonidos || 0) === 0 && ps4.novaSynth === true && (ps4.sonidos || 0) === (ps1.sonidos || 0),
            JSON.stringify({ apagado: [ps3.novaSynth, ps3.sonidos], encendido: [ps4.novaSynth, ps4.sonidos] }));
          // (8.0 fase 5) su personalidad en el Estudio: EDM pone un parón antes del corte; y su caja de ritmos se escucha
          await U('cabPerso', { perso: 'edm' }); await sleep(1800);
          const cs5 = await C(); const ps5 = pj(cs5);
          await U('cabAbre', { que: 'estilo', on: true }); await see('cab-s-estilo', 700); await sleep(600); shot('estudio-personalidad');
          check('en el Estudio, con la personalidad EDM: un parón antes del corte, sus arreglos y la partitura lo dice',
            cs5.perso === 'edm' && ps5.perso === 'edm' && (ps5.parones || 0) >= 1 && (ps5.arreglos || 0) >= 1,
            JSON.stringify({ perso: [cs5.perso, ps5.perso], parones: ps5.parones, arreglos: ps5.arreglos, trans: ps5.trans }));
          await U('cabSon', { t: 'ritmo' });
          const rit = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.sonPv === 'ritmo' && c.pv && c.pv.state === 'sonando';`, 20000);
          check('en el Estudio se escucha la caja de ritmos de Nova', rit, JSON.stringify((await C() || {}).pv));
          await U('cabStop'); await sleep(400);
          // (8.2 beta 2 · con EDM toca su banda: lo dice, y su batería se escucha, la de EDM)
          await U('cabSon', { t: 'bateria' });
          const bat = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.cabina; return !!c && c.sonPv === 'bateria' && c.pv && c.pv.state === 'sonando';`, 20000);
          await see('cab-banda-texto', 700); await sleep(400); shot('estudio-banda');
          check('8.2 beta 2: en el Estudio, con EDM, toca su banda («Su banda toca batería, bajo… de EDM») y su batería se escucha',
            cs5.bandaPlan === true && /de EDM/.test(cs5.bandaText || '') && bat, JSON.stringify({ banda: cs5.banda, bandaPlan: cs5.bandaPlan, bandaText: cs5.bandaText, pv: (await C() || {}).pv }));
          await U('cabStop'); await sleep(400);
          await U('cabPerso', { perso: '' }); await sleep(1200);
          await U('cabClose'); await sleep(400);
        } catch (e) { check('la prueba de los sonidos de Nova terminó', false, e && e.stack || e); }
        const pr2 = ((await C()) || {}).projects || [];
        for (const q of pr2) await U('cabDel', { id: q.id || '' });
        await U('remixAgain'); await U('remixClose'); await sleep(500);
      } catch (e) { check('la prueba de las partes terminó', false, e && e.stack || e); }
      // (8.0 beta 2) los cerebros: el diagnóstico dice la memoria y los tamaños que se ofrecen
      const cgd = ((await js(NI).catch(() => ({}))) || {}).cg || '';
      log('  cerebros: ' + cgd);
      const memMb = +((cgd.match(/memoria (\d+) MB/) || [])[1] || 0);
      check('los cerebros: el diagnóstico dice la memoria y ofrece todos los tamaños que pueden arrancar', memMb > 1000 && /se ofrecen: ligero/.test(cgd) && (memMb < 3500 || /grande/.test(cgd)), cgd);
      check('sin cierres por error en el Estudio', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba del Estudio terminó', false, e && e.stack || e); }
  };

  // ================= NOVA Voice Studio · fase A: la dirección, la cadena y los 5 estilos =================
  const vozEstudio = async () => {
    log('\n== NOVA Voice Studio (fase A)');
    const rect = (s, n) => s && s.rects && s.rects[n] || null;
    // (se desliza por el medio de la pantalla: abajo está la barra, y subirla abre el reproductor)
    const see = async (n, top = 320, x = 540) => {
      for (let k = 0; k < 10; k++) {
        const r = rect(await js(NI), n); if (!r) return false;
        const dy = Math.round(r[1] - top); if (Math.abs(dy) < 120) return true;
        const d = Math.max(-800, Math.min(800, dy));
        sh(`input swipe ${x} ${d > 0 ? 1600 : 800} ${x} ${d > 0 ? 1600 - d : 800 - d} 900`); await sleep(1100);
      }
      return true;
    };
    const VE = async () => { const s = await js(NI).catch(() => null); return s && s.ve; };
    const s0 = await js(NI).catch(() => null);
    const own = !!(s0 && s0.nv && s0.nv.ready);
    check('el estilo de voz viene en «Automático» y la sintonía de Nova, puesta', !!(s0 && s0.ve && s0.ve.elegido === 'auto' && s0.ve.firma === true), JSON.stringify(s0 && s0.ve && { elegido: s0.ve.elegido, firma: s0.ve.firma }));
    // las muestras: la misma frase con cada estilo (y sin efectos), en un WAV cada una, para escucharlas
    const FR = 'Esto es Órbita FM. Ahora suena «Marea lenta», de Los Rayos. ¿Te gusta? [pausa] ¡Seguimos con la fiesta!';
    const ids = ['studio', 'radio', 'dj', 'cine', 'firma', 'natural'];
    const t0 = Date.now();
    for (const id of ids) await U('vozMuestra', { text: FR, estilo: id, name: 'nova-' + id });
    const listo = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.ve && s.ve.muestras && s.ve.muestras.length >= ${ids.length});`, 300000);
    const ms = ((await VE()) || {}).muestras || [];
    log('  muestras (' + Math.round((Date.now() - t0) / 1000) + ' s): ' + JSON.stringify(ms));
    const by = Object.fromEntries(ms.map(m => [m.estilo, m]));
    const sty = ['studio', 'radio', 'dj', 'cine', 'firma'];
    check(`las muestras salen: los 5 estilos y sin efectos (con la voz ${own ? 'propia' : 'del sistema'})`, listo && ids.every(i => by[i] && by[i].ok), JSON.stringify(ids.map(i => by[i] && [i, by[i].ok, by[i].err || '', by[i].ms])));
    check('ningún estilo pasa del techo (−1 dB)', ids.every(i => by[i] && by[i].pico <= -0.9), JSON.stringify(ids.map(i => by[i] && [i, by[i].pico])));
    // (la dirección se mide en la voz dirigida, antes de la cadena: el eco de DJ y la sala de Cinematic rellenan las pausas)
    check('la dirección: lo dice a trozos, con una pausa entre cada trozo (al menos 4)', sty.every(i => by[i] && by[i].trozos >= 4 && by[i].pausasDir >= 4), JSON.stringify(sty.map(i => by[i] && [i, by[i].trozos, by[i].pausasDir, by[i].pausas, by[i].piezas])));
    check('cada estilo a su velocidad: Cinematic más lenta y DJ más rápida que Studio', !!by.cine && !!by.dj && !!by.studio && by.cine.habla > by.studio.habla * 1.05 && by.dj.habla < by.studio.habla * 0.97,
      JSON.stringify(sty.map(i => by[i] && [i, by[i].habla, by[i].dur])));
    check('y en brillo: Cinematic más oscura y DJ más brillante que Studio', !!by.cine && !!by.dj && !!by.studio && by.cine.brillo < by.studio.brillo && by.dj.brillo > by.studio.brillo,
      JSON.stringify(sty.map(i => by[i] && [i, Math.round(by[i].brillo)])));
    fs.mkdirSync(`${OUT}/voz-estudio`, { recursive: true });
    let pulled = 0;
    for (const id of ids) { try { adb(`pull /sdcard/Android/data/${PKG}/files/muestras/nova-${id}.wav ${OUT}/voz-estudio/nova-${id}.wav`, { timeout: 60000 }); if (fs.existsSync(`${OUT}/voz-estudio/nova-${id}.wav`)) pulled++; } catch (e) { } }
    log('  muestras guardadas en voz-estudio/: ' + pulled + ' de ' + ids.length);
    // fase B · la firma de sonido: la sintonía, la cortinilla y el cierre, con su voz encima (y en WAV, para escucharlas)
    const tf = Date.now();
    for (const t of ['sintonia', 'cortinilla', 'cierre']) await U('vozMuestraFirma', { tipo: t, name: 'nova-firma-' + t });
    const listoF = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.ve && s.ve.muestras && s.ve.muestras.filter(m => /^firma-/.test(m.estilo)).length >= 3);`, 180000);
    const fm = Object.fromEntries((((await VE()) || {}).muestras || []).filter(m => /^firma-/.test(m.estilo)).map(m => [m.estilo.slice(6), m]));
    log('  firma (' + Math.round((Date.now() - tf) / 1000) + ' s): ' + JSON.stringify(fm));
    const fOk = t => !!fm[t] && fm[t].ok && fm[t].pico <= -0.9 && fm[t].dur >= (t === 'cortinilla' ? 1.4 : 2.2) && fm[t].dur <= (t === 'cortinilla' ? 3.4 : 5) && fm[t].cuerpo > 0.8 && fm[t].cuerpo < fm[t].dur;
    check('la firma de Nova: la sintonía, la cortinilla y el cierre salen con su voz encima, duran lo suyo y no pasan del techo', listoF && ['sintonia', 'cortinilla', 'cierre'].every(fOk),
      JSON.stringify(['sintonia', 'cortinilla', 'cierre'].map(t => fm[t] && [t, fm[t].ok, fm[t].err || '', fm[t].dur, fm[t].cuerpo, fm[t].pico, fm[t].ms])));
    for (const t of ['sintonia', 'cortinilla', 'cierre']) { try { adb(`pull /sdcard/Android/data/${PKG}/files/muestras/nova-firma-${t}.wav ${OUT}/voz-estudio/nova-firma-${t}.wav`, { timeout: 60000 }); } catch (e) { } }
    // hablar con un estilo (con música): empieza, lo dice entero y no se pasa a la voz de antes
    await U('tab', { view: 'inicio' }); await U('playAny'); await sleep(2500);
    // (8.2 beta 2 · y que lo último dicho sea esta frase, con su estilo [w]: Nova puede decir algo suyo a la vez)
    const say = async (o, w = o.estilo) => {
      const n0 = ((await VE()) || {}).said || 0; const t1 = Date.now();
      await U('nvSay', o);
      const es = w ? ` && !!s.ve.last && s.ve.last.estilo === ${JSON.stringify(w)}` : '';
      const ok = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(s.ve && s.ve.said >= ${n0 + 1}${es});`, 120000);
      const v = await VE();
      return { ok, last: v && v.last, s: Math.round((Date.now() - t1) / 100) / 10 };
    };
    const a1 = await say({ text: 'Ahora suena «Marea lenta», de Los Rayos. ¡Arriba esas manos!', kind: 'siguiente', estilo: 'dj' });
    shot('voz-estudio-hablando');
    check('Nova habla con un estilo (DJ): a trozos, con su cadena, entera y sin pasarse a la voz de antes', a1.ok && !!a1.last && a1.last.estilo === 'dj' && a1.last.fb === '' && a1.last.trozos >= 3, JSON.stringify(a1));
    const a2 = await say({ text: 'Ahora suena «Marea lenta», de Los Rayos. ¡Arriba esas manos!', kind: 'siguiente', estilo: 'dj' });
    log('  la segunda vez (ya hecha): empieza en ' + (a2.last && a2.last.firstMs) + ' ms (la primera, ' + (a1.last && a1.last.firstMs) + ' ms)');
    check('la segunda vez, la frase ya está hecha y empieza enseguida (menos de 1,5 s)', a2.ok && !!a2.last && a2.last.firstMs < 1500, JSON.stringify(a2));
    const a3 = await say({ text: 'Claro. Te pongo algo tranquilo para descansar un rato.', kind: 'chat' }, 'studio');
    check('con «Automático», en el chat habla con Studio', a3.ok && !!a3.last && a3.last.estilo === 'studio', JSON.stringify(a3));
    // (otra vez desde el principio: las de prueba duran 40 s y, si se acababa la lista mientras hablaba, se callaba)
    await U('playAny'); await sleep(1500);
    const a4 = await say({ text: 'Esto es Órbita FM. Empezamos con «Marea lenta».', kind: 'saludo', cortinilla: 'sintonia' });
    check('en el modo radio, al empezar: primero su sintonía con «NOVA» y luego lo dice', a4.ok && !!a4.last && a4.last.cortinilla === 'sintonia' && a4.last.fb === '', JSON.stringify(a4));
    sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(800);
    if (((await js(NI).catch(() => ({}))).wins || []).includes('np')) { await U('np-close'); await sleep(1200); }
    // en Ajustes › Nova: «Estilo de voz», con Automático y los 5 estilos (y sin efectos); al tocar uno, se queda y lo dice
    const av = await ajusta('nov', 'voz.estilo', 320);
    if (((await js(NI).catch(() => ({}))).wins || []).includes('np')) { await U('np-close'); await sleep(1200); }
    await sleep(800); shot('voz-estudio-ajustes');
    const chT = ui().map(q => q.text || q.desc).filter(Boolean);
    const chips = ['Automático', 'Radio', 'DJ', 'Cinematic', 'Studio', 'Signature', 'Sin efectos'].filter(x => chT.includes(x) || chT.some(t => t === 'NOVA ' + x)).length;
    await tapText('Cinematic', 1500);
    const e1 = await VE();
    await sleep(6000);
    check('Ajustes › Nova › «Estilo de voz»: Automático, los 5 estilos y sin efectos; al tocar uno se queda puesto', av.ok && av.y !== undefined && chips === 7 && !!e1 && e1.elegido === 'cine', JSON.stringify({ ok: av.ok, y: av.y, chips, elegido: e1 && e1.elegido, texto: chT.slice(0, 40) }));
    // y «Sintonía de Nova»: al tocarla se quita (y se vuelve a poner)
    await ajusta('nov', 'voz.firma', 320); const fr = await tapText('Sintonía de Nova', 1200);
    const e2 = await VE();
    check('Ajustes › Nova › «Sintonía de Nova»: se quita al tocarla', !!fr && !!e2 && e2.firma === false, JSON.stringify({ fr, firma: e2 && e2.firma }));
    await U('vozFirma', { on: true });
    await U('vozEstilo', { id: 'auto' }); await U('tab', { view: 'inicio' }); await sleep(800);
    check('sin cierres por error con NOVA Voice Studio', crashes() === 0, crashText().slice(0, 1500));
  };

  // (8.4 beta 11) la mascota Nova: que se dibuje en el móvil sin errores, que se mueva y cambie de cara, y que se vea
  // (8.4 beta 16) con su modelo 3D de verdad (v 9, OpenGL ES 3.0): baila según el género, reacciona a lo que pasa en la app
  // y sale también en la conversación. El emulador la dibuja sin tarjeta gráfica: va muy lenta (de unos pocos fotogramas
  // por segundo a uno cada 3 s), así que aquí se espera más que en un móvil.
  const mascota = async () => {
    log('\n== Mascota Nova');
    const png = pngLee;
    // cuántos puntos azules brillantes (el cuerpo de Nova) hay en ese rectángulo
    const azul = (file, r) => { try { const p = png(file); let n = 0, tot = 0; for (let y = Math.max(0, Math.round(r[1])); y < Math.min(p.h, r[1] + r[3]); y += 2) for (let x = Math.max(0, Math.round(r[0])); x < Math.min(p.w, r[0] + r[2]); x += 2) { const [R, G, B] = p.at(x, y); tot++; if (B > 140 && B > R + 50) n++; } return tot ? n / tot : -1; } catch (e) { return -2; } };
    const M = async () => { const s = await js(NI).catch(() => null); return s && s.mascota; };
    const sitio = async (id) => { const s = await js(NI).catch(() => null); return { s, r: s && s.rects && s.rects[id], m: (s && s.mascota) || {} }; };
    // espera a que dibuje [n] fotogramas más (o [ms] milisegundos como mucho)
    const dibuja = async (n, ms = 20000) => { const a = ((await M()) || {}).fotogramas || 0; const t = Date.now(); let b = a; while (Date.now() - t < ms) { await sleep(700); b = ((await M()) || {}).fotogramas || 0; if (b >= a + n) break; } return b - a; };
    // …y a que se cumpla algo de lo que dice de sí misma
    const cumple = async (f, ms = 20000) => { const t = Date.now(); let m = {}; while (Date.now() - t < ms) { m = (await M()) || {}; if (f(m)) return m; await sleep(700); } return m; };
    // (las canciones de prueba duran 40 s y aquí cada dibujo tarda más de 3: antes de mirar un baile, otra vez al principio y sonando, que no se acabe a medias)
    const suena = async () => { await U('seek', { pos: 2 }); await sleep(400); const s = await js(NI).catch(() => null); if (s && !s.playing) { await U('toggle'); await sleep(400); } };
    const corto = (m) => m && ({ modo: m.modo, paso: m.paso, cara: m.cara, gesto: m.gesto, suceso: m.suceso, sucesos: m.sucesos, golpes: m.golpes, genero: m.genero, bpm: m.bpm, ritmo: m.ritmo, fotogramas: m.fotogramas, carga: m.carga, nivel: m.nivel, err: m.err });
    try {
      // (sin nada abierto encima de Inicio: si algo la tapa, se queda quieta)
      for (const w of (((await js(NI).catch(() => null)) || {}).wins || [])) { await U(w === 'np' ? 'np-close' : 'winClose', { id: w }); await sleep(900); }
      await U('mascota', { on: true }); await U('mascotaColor', { on: false }); await U('mascotaPrueba', {}); await U('mascotaModo', { m: '' }); await U('tab', { view: 'inicio' }); await sleep(3000);
      const { r: r0, m: m0 } = await sitio('escena');
      await dibuja(3, 25000); const m1 = (await M()) || {};
      const f0 = shot('mascota84-inicio');
      const az = r0 ? azul(f0, r0) : -1;
      log('  mascota: ' + JSON.stringify({ m0, m1, r0, azul: az }));
      check('8.4 beta 16: la mascota Nova nueva (modelo 3D con OpenGL) sale en Inicio, dibujada sin errores y moviéndose',
        !!r0 && m1.on === true && m1.v === 9 && m1.gl === true && !m1.err && m1.fotogramas >= (m0.fotogramas || 0) + 2 && az > 0.03, JSON.stringify({ r0, m0, m1, azul: az }));
      // (8.4 beta 13) también con tu voz «por turnos» (antes salía el círculo): la mascota sigue en Inicio
      await U('quienPresenta', { v: 'mix' }); await sleep(2500);
      const { r: rT } = await sitio('escena'); const fT = shot('mascota84-por-turnos');
      const azT = rT ? azul(fT, rT) : -1;
      await U('quienPresenta', { v: 'nova' }); await sleep(1500);
      check('8.4 beta 13: con «Por turnos» (tu voz y la de Nova) también sale la mascota en Inicio, no el círculo',
        !!rT && azT > 0.03, JSON.stringify({ rT, azul: azT }));
      // si la tocas en Inicio, reacciona
      const k0 = (await M()) || {};
      const xy = r0 ? [Math.round(r0[0] + r0[2] / 2), Math.round(r0[1] + r0[3] * .37)] : null;   // (el centro del cuerpo: Tocadiscos.kt)
      const enPantalla = !!xy && xy[1] >= 80 && xy[1] <= 2330;
      if (enPantalla) tap(...xy); else await U('mascotaToque');
      const k1 = await cumple(m => m.toques === (k0.toques || 0) + 1 && m.suceso === 'TOQUE' && m.fotogramas > k0.fotogramas + 1, 15000);
      shot('mascota84-tocada');
      log('  toque: ' + JSON.stringify({ xy, enPantalla, antes: { toques: k0.toques, ...corto(k0) }, despues: { toques: k1.toques, ...corto(k1) } }));
      check('8.4 beta 12: si tocas la mascota en Inicio, reacciona',
        k1.toques === (k0.toques || 0) + 1 && k1.suceso === 'TOQUE', JSON.stringify({ xy, enPantalla, k0: corto(k0), k1: corto(k1) }));
      // lo que hace en cada momento
      const vistas = {};
      for (const m of ['feliz', 'baila', 'habla', 'escucha', 'piensa', 'mezcla', 'duerme']) {
        await U('mascotaModo', { m }); await cumple(a => a.modo === m, 6000); const n = await dibuja(m === 'duerme' ? 6 : 4, m === 'duerme' ? 14000 : 9000);
        const f = shot('mascota84-' + m); const { r, m: a } = await sitio('escena');
        vistas[m] = { modo: a.modo, paso: a.paso, cara: a.cara, golpes: a.golpes, dibujos: n, azul: r ? azul(f, r) : -1 };
      }
      await U('mascotaModo', { m: '' });
      log('  lo que hace: ' + JSON.stringify(vistas));
      check('8.4 beta 16: la mascota cambia según el momento (contenta, baila, habla, escucha, piensa, pincha un remix y se duerme) y se sigue viendo en todos',
        Object.entries(vistas).every(([k, v]) => v.modo === k && v.azul > 0.02) && vistas.baila.golpes > (m1.golpes || 0) && !!vistas.baila.paso && vistas.mezcla.paso === 'DJ' && vistas.duerme.cara === 'DORMIDA',
        JSON.stringify(vistas));
      // (8.4 beta 16) un baile distinto para cada género, con una canción sonando de verdad
      const ids = (before && before.ids && before.ids.length > 1 ? before.ids : m1.conPortada || []).slice(0, 4);
      await U('tab', { view: 'inicio' }); if (ids.length > 1) await U('playIds', { ids }); else await U('playAny'); await cumple(m => m.modo === 'baila', 12000);
      const suyos = { REGUETON: 'PERREO BAJO LADO VUELTA PUNO HOMBROS OLA PALMAS', SALSA: 'SALSA VUELTA HOMBROS PALMAS CONGA', METAL: 'CABEZAZOS GUITARRA SALTOS PUNO', CLASICA: 'DIRECTOR FLOTA VAIVEN', FLAMENCO: 'FLAMENCO PALMAS VUELTA ZAPATEO' };
      const bailes = {};
      for (const g of Object.keys(suyos)) {
        await suena(); await U('mascotaPrueba', { genero: g }); const m = await cumple(a => a.modo === 'baila' && a.genero && suyos[g].split(' ').includes(a.paso), 16000); await dibuja(3, 8000);
        shot('mascota84-baila-' + g.toLowerCase()); bailes[g] = { genero: m.genero, paso: m.paso, cara: m.cara, modo: m.modo };
      }
      await U('mascotaPrueba', {});
      log('  bailes: ' + JSON.stringify(bailes));
      check('8.4 beta 16: baila distinto según el género de la canción (reguetón, salsa, metal, clásica y flamenco)',
        Object.entries(bailes).every(([g, b]) => b.modo === 'baila' && suyos[g].split(' ').includes(b.paso)) && new Set(Object.values(bailes).map(b => b.paso)).size >= 4, JSON.stringify(bailes));
      // (8.4 beta 16) reacciona a lo que pasa en la app: un «me gusta», otra canción y la pausa
      const que = ((await js(NI).catch(() => null)) || {}).now;
      const g0 = (await M()) || {}; let g1 = {}, g2 = {};
      if (que) { await U('like', { id: que }); g1 = await cumple(m => /GUSTA/.test(m.suceso) && m.sucesos > g0.sucesos, 9000); await dibuja(3, 8000); shot('mascota84-me-gusta'); await U('like', { id: que }); g2 = await cumple(m => /GUSTA/.test(m.suceso) && m.suceso !== g1.suceso, 9000); }
      await U('next'); const g3 = await cumple(m => m.suceso === 'SALTA' || m.suceso === 'CANCION', 12000);
      await sleep(1500); await U('toggle'); const g4 = await cumple(m => m.suceso === 'PAUSA', 9000); await dibuja(2, 6000); shot('mascota84-pausa');
      log('  reacciones: ' + JSON.stringify({ que, g0: corto(g0), g1: corto(g1), g2: corto(g2), g3: corto(g3), g4: corto(g4) }));
      check('8.4 beta 16: reacciona al «me gusta» (y al quitarlo), a otra canción y a la pausa',
        /GUSTA/.test(g1.suceso || '') && /GUSTA/.test(g2.suceso || '') && g1.suceso !== g2.suceso && /SALTA|CANCION/.test(g3.suceso || '') && g4.suceso === 'PAUSA', JSON.stringify({ que, g1: corto(g1), g2: corto(g2), g3: corto(g3), g4: corto(g4) }));
      // (8.4 beta 16) en la conversación, con lo que le dices
      await U('hTap', { k: '#openChat' }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'chat';`, 6000); await dibuja(3, 12000);
      const { r: rc } = await sitio('chat-mascota'); const fc = shot('mascota84-conversacion'); const azC = rc ? azul(fc, rc) : -1;
      const h0 = (await M()) || {}; await U('chatSend', { text: 'gracias' }); const h1 = await cumple(m => m.suceso === 'c_gracias', 12000); await dibuja(2, 6000); shot('mascota84-conversacion-gracias');
      log('  conversación: ' + JSON.stringify({ rc, azul: azC, h0: corto(h0), h1: corto(h1) }));
      check('8.4 beta 16: en la conversación también está Nova con su cuerpo, y reacciona a lo que le dices', !!rc && azC > 0.03 && h1.suceso === 'c_gracias', JSON.stringify({ rc, azul: azC, h1: corto(h1) }));
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.speaking;`, 20000);
      await U('chatClose'); await sleep(900);
      // (8.4 beta 16) en grande: la bienvenida y el despertador (como con «Probar ahora»); y mientras hace un remix
      const grande = {};
      for (const id of ['bienvenida', 'despertador']) {
        const d0 = (await M()) || {}; await U('mascotaSitio', { id });
        // (al despertarte, Nova se estira; enseguida empieza la canción: vale que haya pasado, aunque ya no sea lo último)
        const dm = id === 'despertador' ? await cumple(a => a.sucesos > (d0.sucesos || 0) && /c_gracias.*DESPIERTA/.test(a.ultimos || ''), 9000) : {};
        await sleep(1500); await dibuja(3, 12000);
        const { s, r, m } = await sitio('nova-grande'); const f = shot('mascota84-' + id);
        grande[id] = { r, azul: r ? azul(f, r) : -1, ...corto(m), despierta: dm.ultimos };
        const rH = (s && s.rects || {})['despierta-hora'];
        if (id === 'despertador' && r) { const hora = rH ? horaEntera(f, rH[1], rH[1] + rH[3]) : { ok: false }; check('9.0: la hora grande del despertador se ve entera, también con dos cifras', hora.ok, JSON.stringify(hora)); }
        await U('mascotaSitio', { id: '' }); await sleep(id === 'despertador' ? 3500 : 1200);
      }
      // (con tres canciones de verdad: con menos no empieza, y las de muestra no valen)
      await U('remixAgain'); await U('remixOpen'); await sleep(900); await U('remixPick', { n: 30 });
      const tres = ((((await js(NI).catch(() => null)) || {}).remix || {}).picked || []).filter(x => !/^demo/.test(x)).slice(0, 3);
      await U('remixPick', { ids: tres }); await sleep(500); await U('remixStart'); await sleep(2000);
      for (let k = 0; k < 3; k++) { const { r } = await sitio('remix-mascota'); if (!r || r[1] + r[3] < 2200) break; sh(`input swipe 540 1800 540 1000 700`); await sleep(1100); }
      await dibuja(3, 12000);
      { const { s, r, m } = await sitio('remix-mascota'); const f = shot('mascota84-remix'); grande.remix = { r, azul: r ? azul(f, r) : -1, ...corto(m), con: tres.length, paso2: ((s && s.remix) || {}).step, busy: ((s && s.remix) || {}).busy }; }
      await U('remixCancel'); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.remix || !s.remix.busy;`, 60000);
      await U('remixAgain'); await U('remixClose'); await sleep(900);
      log('  en grande: ' + JSON.stringify(grande));
      check('8.4 beta 16: sale en grande en la bienvenida y en el despertador, y trabajando mientras hace un remix',
        ['bienvenida', 'despertador', 'remix'].every(k => !!grande[k].r && grande[k].azul > 0.03 && !grande[k].err) && /c_gracias.*DESPIERTA/.test(grande.despertador.despierta || ''), JSON.stringify(grande));
      // (8.4 beta 16) con el fondo claro
      const est0 = (await js(NI).catch(() => null)) || {};
      await U('estilo', { id: 'orbita' }); await U('estiloModo', { v: 'claro' }); await sleep(1500); await dibuja(3, 12000);
      const { r: rl } = await sitio('escena'); const fl = shot('mascota84-claro'); const azL = rl ? azul(fl, rl) : -1;
      await U('estiloModo', { v: 'oscuro' }); await sleep(1200);
      check('8.4 beta 16: con el fondo claro también se la ve bien', !!rl && azL > 0.03, JSON.stringify({ rl, azul: azL, estilo: est0.estilo }));
      await U('tab', { view: 'inicio' }); await sleep(1000);
      // (8.4 beta 12) del color de la portada de lo que suena (con una canción que tiene portada)
      const conP = m1.conPortada || m0.conPortada || [];
      await U('mascotaColor', { on: true }); await sleep(500);
      if (conP.length) await U('play', { ids: [conP[conP.length - 1]], index: 0 }); else await U('playAny');
      const c1 = await cumple(c => c.color === true && c.paleta === true && Math.abs(c.tono - c.tonoObj) < 0.25 && (Math.abs(c.tonoObj) > 0.05 || c.saturObj < 1), 20000); shot('mascota84-color-portada');
      log('  color: ' + JSON.stringify({ conP, c1 }));
      check('8.4 beta 12: con «Mascota del color de la portada», Nova se pone del color de la portada de lo que suena',
        conP.length > 0 && c1.color === true && c1.paleta === true && (Math.abs(c1.tonoObj) > 0.05 || c1.saturObj < 1) && Math.abs(c1.tono - c1.tonoObj) < 0.25, JSON.stringify({ conP, c1 }));
      // en el reproductor, bailando con lo que suena (y del color de la portada)
      await suena(); await U('np-open'); await sleep(3000);
      const p0 = (await M()) || {}; const p1 = await cumple(m => m.modo === 'baila' && m.golpes > p0.golpes, 15000); await dibuja(3, 8000); const { s: sp, r: rp } = await sitio('np-mascota'); shot('mascota84-reproductor');
      log('  reproductor: ' + JSON.stringify({ rp, p0: corto(p0), p1: corto(p1), playing: sp && sp.playing }));
      check('8.4 beta 11: en el reproductor sale pequeña y baila al golpe de la canción', !!rp && p1.modo === 'baila' && p1.golpes > p0.golpes, JSON.stringify({ rp, p0: corto(p0), p1: corto(p1), playing: sp && sp.playing }));
      if (sp && sp.playing) await U('toggle');
      await U('np-close'); await sleep(1500);
      // (sin la opción, vuelve a su azul)
      await U('mascotaColor', { on: false });
      const c2 = await cumple(c => c.color === false && c.paleta === false && Math.abs(c.tono) < 0.12 && Math.abs(c.satur - 1) < 0.1, 20000);
      check('8.4 beta 12: sin «Mascota del color de la portada», Nova vuelve a su azul de siempre',
        c2.color === false && c2.paleta === false && Math.abs(c2.tono) < 0.12 && Math.abs(c2.satur - 1) < 0.1, JSON.stringify(c2));
      // apagada: vuelve el círculo de siempre
      await U('mascota', { on: false }); await sleep(2500);
      const s2 = await js(NI).catch(() => null);
      const fa = await (async () => { const a = (await M()) || {}; await sleep(3000); const b = (await M()) || {}; return b.fotogramas - a.fotogramas; })();
      shot('mascota84-apagada');
      check('8.4 beta 11: con la mascota apagada en Ajustes vuelve el círculo de Nova de siempre (y la mascota no gasta)', s2 && s2.mascota && s2.mascota.on === false && fa === 0, JSON.stringify({ on: s2 && s2.mascota && s2.mascota.on, fotogramas: fa, rect: s2 && s2.rects && s2.rects.escena }));
      await U('mascota', { on: true }); await dibuja(1, 12000);
      const mf = (await M()) || {}; log('  al final: ' + JSON.stringify(mf));
      check('sin cierres por error con la mascota Nova', crashes() === 0 && !mf.err, (mf.err || '') + crashText().slice(0, 1500));
    } catch (e) { check('la prueba de la mascota Nova (8.4 beta 16) terminó', false, e && e.stack || e); }
  };

  // (8.4 beta 14 · solo algunas partes) el separador de voces, para el karaoke sin pasar por «Voces separadas»
  const separador = async () => {
    log('\n== El separador de voces (para el karaoke)');
    const V = async () => { const s = await js(NI).catch(() => null); return s && s.voces; };
    await U('vocesBajar');
    const got = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const v = s.voces; return !!v && (v.ready === true || (v.state === '' && !!v.err));`, 360000);
    if (!((await V()) || {}).ready) {
      const F = 'pruebas/voces/UVR_MDXNET_1_9703.onnx';
      if (fs.existsSync(F) && fs.statSync(F).size > 29000000) {
        adb(`push ${F} /data/local/tmp/voces.onnx`, { timeout: 240000 });
        sh(`run-as ${PKG} mkdir -p files/nova-voces`);
        adb(`shell "cat /data/local/tmp/voces.onnx | run-as ${PKG} sh -c 'cat > files/nova-voces/UVR_MDXNET_1_9703.onnx'"`, { timeout: 240000 });
        await U('vocesMirar'); await sleep(800);
      }
    }
    const v = (await V()) || {};
    check('el separador de voces está (para el karaoke)', v.ready === true, JSON.stringify({ got, v }));
  };

  // (8.4 beta 13) «Conversación» en Inicio: antes decía «Esta pantalla aún no está en la Órbita nativa»
  const conversacion = async () => {
    log('\n== Conversación con Nova');
    try {
      for (const w of (((await js(NI).catch(() => null)) || {}).wins || [])) { await U(w === 'np' ? 'np-close' : 'winClose', { id: w }); await sleep(900); }
      await U('tab', { view: 'inicio' }); await sleep(1200);
      await U('hTap', { k: '#openChat' });
      const abierta = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'chat';`, 6000);
      await sleep(1200); shot('chat-abierta');
      await U('chatSend', { text: '¿Qué puedes hacer?' });
      const contesta = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.chat || []; const i = c.map(m => m.who + ':' + m.text).lastIndexOf('me:¿Qué puedes hacer?'); return i >= 0 && c.slice(i + 1).some(m => m.who === 'nova' && m.text.length > 10) && s.chatUi >= 2;`, 15000);
      await sleep(1500); shot('chat-respuesta');
      const s1 = await js(NI).catch(() => null);
      log('  conversación: ' + JSON.stringify({ abierta, contesta, screen: s1 && s1.screen, chatUi: s1 && s1.chatUi, chat: s1 && (s1.chat || []).slice(-2) }));
      check('8.4 beta 13: «Conversación» abre el chat con Nova en la Órbita nativa (sin el aviso de «aún no está»)', abierta, JSON.stringify({ screen: s1 && s1.screen }));
      check('8.4 beta 13: en la conversación le escribes a Nova y te contesta ahí mismo', contesta, JSON.stringify({ chatUi: s1 && s1.chatUi, chat: s1 && s1.chat }));
      await U('chatClose');
      const vuelve = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'inicio';`, 5000);
      check('8.4 beta 13: «Cerrar» en la conversación vuelve a Inicio', vuelve, '');
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.speaking;`, 20000);
      check('sin cierres por error en la conversación', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba de la conversación (8.4 beta 13) terminó', false, e && e.stack || e); }
  };

  // ================= 8.4 beta 15 · fluidez: lo que gasta Órbita en cada pantalla (para comparar antes y después) =================
  // (procesador: % de un núcleo de todo lo de Órbita —pantalla, su hilo de dibujo y el sonido—; fotogramas: los que pintó
  //  Android y cuántos llegaron tarde; mascota: sus fotogramas por segundo, de todas las que haya)
  const fluidez = async () => {
    log('\n== Fluidez: lo que gasta cada pantalla');
    const res = {};
    try {
      // (en la compilada como la que se publica, si está: es la que va como en el móvil de verdad)
      const REL = 'pruebas-antes/nueva-release.apk';
      if (fs.existsSync(REL)) {
        adb(`uninstall ${PKG}`);
        const i0 = adb(`install -r -g ${REL}`, { timeout: 240000 }); grants();
        startW(); await sleep(3000); await cdpConnect();
        const okR = /Success/.test(i0) && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 120000);
        await U('winClose', { id: 'onb' }); await U('winClose', { id: 'news' }); await sleep(1500);
        log('  (en la compilada como la que se publica: ' + (okR ? 'lista' : 'NO ARRANCA · ' + i0.trim().split('\n').pop()) + ')');
        check('fluidez: la compilada como la que se publica arranca', okR, i0.trim().split('\n').pop());
        if (!okR) return;
      } else log('  (sin la compilada como la que se publica: se mide la de pruebas)');
      await separador();
      const pidO = () => sh(`pidof ${PKG}`).trim().split(/\s+/)[0];
      const cpu = p => { const f = (sh(`cat /proc/${p}/stat`).split(') ')[1] || '').split(' '); return (+f[11] || 0) + (+f[12] || 0); };
      const masc = async () => { const s = await js(NI).catch(() => null); return (s && s.mascota && s.mascota.fotogramas) || 0; };
      const mide = async (nombre, seg = 10) => {
        const p = pidO(); sh(`dumpsys gfxinfo ${PKG} reset`); const c0 = cpu(p), m0 = await masc(), t0 = Date.now();
        await sleep(seg * 1000);
        const c1 = cpu(p), m1 = await masc(), dt = (Date.now() - t0) / 1000; const d = sh(`dumpsys gfxinfo ${PKG}`);
        const num = re => { const m = d.match(re); return m ? +m[1] : -1; };
        const r = { cpu: Math.round((c1 - c0) / dt), fps: Math.round(num(/Total frames rendered: (\d+)/) / dt * 10) / 10, lentos: num(/Janky frames: \d+ \(([\d.]+)%\)/),
          p50: num(/50th percentile: (\d+)ms/), p90: num(/90th percentile: (\d+)ms/), p99: num(/99th percentile: (\d+)ms/), mascota: Math.round((m1 - m0) / dt * 10) / 10, mb: pss() };
        res[nombre] = r; log(`  ${nombre}: ${JSON.stringify(r)}`); return r;
      };
      // (8.4 beta 15 · cada sitio, dos veces: «sin ahorro» —lo de debajo de una ventana se dibuja siempre y la aurora se mueve en
      //  cada fotograma, como hasta la beta 14— y como va ahora; en la misma app y el mismo emulador, para comparar)
      const T = async () => { const s = await js(NI).catch(() => null); return s ? { tapada: s.tapada, veces: s.tapadaVeces, shown: s.shown, wins: s.wins, npP: s.npP } : {}; };
      //  (en las pruebas por partes, dos vueltas de cada, alternadas, y su media: el emulador va a tirones. «prep», antes de cada
      //   medida: en el karaoke, volver al principio —las canciones de prueba duran 40 s y si no se acaba a media medida—)
      const media = rs => { const o = {}; for (const k of Object.keys(rs[0])) { const v = rs.map(r => r[k]).filter(x => typeof x === 'number' && x >= 0); o[k] = v.length ? Math.round(v.reduce((a, b) => a + b, 0) / v.length * 10) / 10 : -1; } return o; };
      const dos = async (nombre, seg = 10, prep = null) => {
        const vueltas = SECCIONES.length ? 2 : 1; const sin = [], con = [];
        for (let v = 0; v < vueltas; v++) {
          await U('ahorro', { on: false }); if (prep) await prep(); await sleep(1500); sin.push(await mide(nombre + ' sin ahorro', seg));
          await U('ahorro', { on: true }); if (prep) await prep(); await sleep(1500); con.push(await mide(nombre, seg));
        }
        if (vueltas > 1) { res[nombre + ' sin ahorro'] = media(sin); res[nombre] = media(con); log(`  ${nombre} (media de ${vueltas}): sin ahorro ${JSON.stringify(res[nombre + ' sin ahorro'])} · con ${JSON.stringify(res[nombre])}`); }
        return res[nombre];
      };
      const dn = (await js(NI).catch(() => null)) || {}; const D = dn.dens || 2.625;
      // (la franja de arriba, debajo de la hora: si lo de debajo no se viera, sería un color liso)
      const Y0 = 40 * D, Y1 = 100 * D;
      await U('tab', { view: 'inicio' }); await sleep(4000);
      const s0 = await js(NI).catch(() => null); log('  (mascota: ' + JSON.stringify(s0 && s0.mascota) + ')');
      await dos('inicio');
      await U('tab', { view: 'biblioteca' }); await sleep(3000); await dos('biblioteca');
      await U('tab', { view: 'inicio' }); await sleep(2500);
      // (9.0 beta 5 · sonando siempre la misma, con su portada y desde el principio: las de muestra duran 30 s y se acababan a media medida)
      await U('dev', { act: 'sync' }); await sleep(6000); const conP = ((((await js(NI).catch(() => null)) || {}).nueve || {}).ids || {})['Marea lenta'];
      const suenaM = async () => { if (conP) await U('playIds', { ids: [conP] }); else await U('playAny'); await sleep(2500); };
      log('  (suena ' + (conP ? '«Marea lenta», con su portada' : 'una de muestra') + ')'); await dos('inicio-musica', 10, suenaM);
      const fRef = shot('fluidez-inicio'); const vRef = variaFranja(fRef, Y0, Y1);
      await U('np-open'); await sleep(3000); await dos('reproductor', 10, suenaM);
      const tNp = await T();
      // al empezar a bajarlo con el dedo, lo de debajo ya se ve (no un hueco negro)
      sh('input motionevent DOWN 540 900'); await sleep(250);
      for (const y of [940, 1000, 1080, 1160, 1250]) { sh(`input motionevent MOVE 540 ${y}`); await sleep(120); }
      await sleep(1500);
      const tDrag = await T(); const fDrag = shot('fluidez-reproductor-bajando'); const vDrag = variaFranja(fDrag, Y0, Y1);
      sh('input motionevent UP 540 1250'); await sleep(2500);
      await U('np-close'); await sleep(2500);
      const tFuera = await T(); const fFuera = shot('fluidez-reproductor-cerrado'); const vFuera = variaFranja(fFuera, Y0, Y1);
      log('  (tapado: ' + JSON.stringify({ tNp, tDrag, tFuera, franja: { inicio: vRef, bajando: vDrag, cerrado: vFuera } }) + ')');
      check('8.4 beta 15: con el reproductor abierto del todo, lo de debajo deja de dibujarse', tNp.tapada === true && (tNp.veces || 0) >= 1, JSON.stringify(tNp));
      check('8.4 beta 15: al bajarlo con el dedo, Inicio ya se ve por arriba (no un hueco)', tDrag.tapada === false && vDrag > Math.max(1.5, vRef * 0.4), JSON.stringify({ tDrag, vRef, vDrag }));
      check('8.4 beta 15: al cerrarlo, Inicio se ve como antes', tFuera.tapada === false && tFuera.shown === true && vFuera > Math.max(1.5, vRef * 0.6), JSON.stringify({ tFuera, vRef, vFuera }));
      // el karaoke cantando, con nota (lo que más gasta)
      const KI = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.karaoke || {};`;
      const K = async () => (await js(KI).catch(() => ({}))) || {};
      const R = async () => { const s = await js(NI).catch(() => null); return s && s.remix; };
      await U('remixAgain'); await U('remixPick', { n: 30 }); const todas = (((await R()) || {}).picked || []); const una = todas.find(x => !/^demo/.test(x)) || todas[0];
      await U('remixAgain'); await U('remixClose'); await sleep(500);
      await U('karaokeAbrir', { id: una }); await sleep(2500);
      const LISTO = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const k = s.karaoke || {}; return k.estado === 'listo' || k.estado === 'error';`;
      const okK = await until(LISTO, 400000);
      if (okK) {
        await U('karaokeSeek', { s: 0 }); await sleep(300); if (!(await K()).sonando) await U('karaokePlay');
        // (cada medida, desde el segundo 2 y sonando; se apunta por dónde iba al acabar, para ver que no se paró)
        const kPrep = async () => { await U('karaokeSeek', { s: 2 }); await sleep(300); if (!(await K()).sonando) await U('karaokePlay'); };
        await sleep(2500); await dos('karaoke', 10, kPrep);
        const tK = await T(); { const k = await K(); log('  (karaoke al acabar de medir: ' + JSON.stringify({ sonando: k.sonando, estado: k.estado, pos: k.pos }) + ')'); }
        await U('karaokeNota', { on: true, prueba: 'musica' }); await sleep(3000); await dos('karaoke-nota', 10, kPrep);
        { const k = await K(); log('  (karaoke con nota al acabar de medir: ' + JSON.stringify({ sonando: k.sonando, estado: k.estado, pos: k.pos, nota: k.nota && { on: k.nota.on, oyendo: k.nota.oyendo } }) + ')'); }
        await U('karaokeCerrar'); await sleep(2500);
        const tKf = await T(); const fK = shot('fluidez-tras-karaoke'); const vK = variaFranja(fK, Y0, Y1);
        log('  (tapado en el karaoke: ' + JSON.stringify({ tK, tKf, franja: vK }) + ')');
        check('8.4 beta 15: con el karaoke abierto, lo de debajo deja de dibujarse; al cerrarlo, Inicio se ve como antes',
          tK.tapada === true && tKf.tapada === false && tKf.shown === true && vK > Math.max(1.5, vRef * 0.6), JSON.stringify({ tK, tKf, vRef, vK }));
      } else log('  (el karaoke no quedó listo: ' + JSON.stringify(await K()) + ')');
      await mide('inicio-final');
      // (lo que se ahorra: menos procesador y fotogramas más cortos con el ahorro que sin él)
      const ah = {}; for (const k of Object.keys(res)) if (res[k + ' sin ahorro']) { const a0 = res[k + ' sin ahorro'], a1 = res[k]; ah[k] = { cpu: [a0.cpu, a1.cpu], p50: [a0.p50, a1.p50], fps: [a0.fps, a1.fps] }; }
      log('  ahorro (sin → con): ' + JSON.stringify(ah));
      check('fluidez: se midió lo que gasta cada pantalla', Object.keys(res).length >= 4, JSON.stringify(res));
    } catch (e) { check('la prueba de fluidez terminó', false, e && e.stack || e); }
  };

  // ================= 8.4 beta 16 · reposo: lo que gasta Órbita sin mirarla (la batería) =================
  // (por hilos: % de un núcleo y veces por segundo que se despierta; sonando con la pantalla apagada, en pausa y a la vista sin
  //  tocar nada. La publicada —la de antes— y la nueva, una detrás de otra en el mismo emulador y las dos sin sus piezas
  //  nativas, que aquí no hacen falta: así la diferencia es de Órbita y no del emulador de ese día)
  const reposo = async () => {
    log('\n== Reposo: lo que gasta sin mirarla');
    const todo = {};
    const una = async (nombre, apk) => {
      if (apk) {
        adb(`uninstall ${PKG}`);
        const i0 = adb(`install -r -g ${apk}`, { timeout: 240000 }); grants();
        startW(); await sleep(3000); await cdpConnect();
        const okR = /Success/.test(i0) && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 120000);
        await U('winClose', { id: 'onb' }); await U('winClose', { id: 'news' }); await sleep(1500);
        if (!okR) { check(`reposo (${nombre}): arranca`, false, i0.trim().split('\n').pop()); return null; }
      }
      const p = sh(`pidof ${PKG}`).trim().split(/\s+/)[0];
      const hilos = () => {
        const o = {};
        for (const l of shTal(`cat /proc/${p}/task/*/stat; grep ^vol /proc/${p}/task/*/status`).split('\n')) {
          let m = l.match(/^(\d+) \((.*)\) (.*)$/); if (m) { const f = m[3].split(' '); (o[m[1]] || (o[m[1]] = { v: 0 })).n = m[2]; o[m[1]].t = (+f[11] || 0) + (+f[12] || 0); continue; }
          m = l.match(/task\/(\d+)\/status:voluntary_ctxt_switches:\s*(\d+)/); if (m) (o[m[1]] || (o[m[1]] = { n: '?', t: 0 })).v = +m[2];
        }
        return o;
      };
      const mide = async (que, seg = 30) => {
        const a = hilos(), t0 = Date.now(); await sleep(seg * 1000); const b = hilos(), dt = (Date.now() - t0) / 1000; const g = {}; let cpu = 0, desp = 0;
        for (const k of Object.keys(b)) { const x = a[k] || { t: 0, v: 0 }; const c = (b[k].t - x.t) / dt, v = (b[k].v - x.v) / dt; cpu += c; desp += v; const y = g[b[k].n] || (g[b[k].n] = { cpu: 0, desp: 0 }); y.cpu += c; y.desp += v; }
        const r1 = v => Math.round(v * 10) / 10;
        const top = Object.entries(g).sort((x, y) => y[1].cpu * 20 + y[1].desp - x[1].cpu * 20 - x[1].desp).slice(0, 9).map(([n, v]) => `${n} ${r1(v.cpu)}%/${r1(v.desp)}`);
        const r = { cpu: r1(cpu), despiertos: r1(desp), hilos: Object.keys(b).length, top }; log(`  ${nombre} · ${que}: ${JSON.stringify(r)}`); return r;
      };
      await U('tab', { view: 'inicio' }); await sleep(4000);
      // (si a mitad otra app del emulador se queda con el sonido, Órbita se calla, como debe: se apunta cuál ha sido y se mide otra vez)
      const quien = () => sh('dumpsys audio').split('\n').filter(l => /(request|abandon)AudioFocus|dispatch.*[Ff]ocus|AUDIOFOCUS_LOSS/.test(l)).slice(-14).map(l => l.trim().slice(0, 230)).join('\n    ');
      await U('playAny'); await sleep(1500); if (((await js(NI).catch(() => null)) || {}).repeat !== 'one') for (let i = 0; i < 3; i++) { await U('repeat'); await sleep(300); if (((await js(NI).catch(() => null)) || {}).repeat === 'one') break; }
      await sleep(1500); sh('input keyevent KEYCODE_HOME'); await sleep(1500); sh('input keyevent KEYCODE_SLEEP'); await sleep(15000);
      let s0 = await js(NI).catch(() => null), sonando = await mide('sonando con la pantalla apagada', 40), s1 = await js(NI).catch(() => null);
      if (s1 && !s1.playing) {
        log('  se ha callado a mitad; quién pidió el sonido:\n    ' + quien()); log('  (' + JSON.stringify({ antes: s0 && s0.pos, despues: s1.pos, notas: ((s1.notes || s1.log || []).slice ? (s1.notes || s1.log || []).slice(-12) : null) }) + ')');
        await U('toggle'); await sleep(8000); s0 = await js(NI).catch(() => null); sonando = await mide('sonando con la pantalla apagada, otra vez', 40); s1 = await js(NI).catch(() => null); if (s1 && !s1.playing) log('  y otra vez:\n    ' + quien());
      }
      log('  (' + JSON.stringify({ sonando: [s0 && s0.playing, s1 && s1.playing], pos: [s0 && s0.pos, s1 && s1.pos], repeat: s1 && s1.repeat }) + ')');
      await U('toggle'); await sleep(12000); const pausa = await mide('en pausa con la pantalla apagada', 40), s2 = await js(NI).catch(() => null);
      sh('input keyevent KEYCODE_WAKEUP'); sh('wm dismiss-keyguard'); await sleep(1500); startW(); await sleep(6000);
      const vista = await mide('a la vista en Inicio, en pausa', 20);
      // (que haya medido de verdad: con los hilos de la app, y no ceros porque la orden no llegó bien al móvil)
      const bien = [sonando, pausa, vista].every(x => x && x.hilos > 10 && x.despiertos > 0) && sonando.cpu > 0;
      check(`reposo (${nombre}): se midió lo que gasta sin mirarla`, bien && !!s1 && s1.playing === true && !!s2 && s2.playing === false, JSON.stringify({ sonando, pausa, vista }));
      return todo[nombre] = { sonando, pausa, vista, disco: s1 && s1.disco };
    };
    try {
      const A = 'pruebas-antes/reposo-antes.apk', N = 'pruebas-antes/reposo-nueva.apk', hay = fs.existsSync(A) && fs.existsSync(N);
      const a = hay ? await una('la publicada', A) : null, n = await una('la nueva', hay ? N : null);
      if (a && n) {
        const par = k => ({ cpu: [a[k].cpu, n[k].cpu], despiertos: [a[k].despiertos, n[k].despiertos] });
        log('  antes → ahora: ' + JSON.stringify({ sonando: par('sonando'), pausa: par('pausa'), vista: par('vista') }));
        check('9.0: sin mirarla, no se despierta más que la publicada', n.sonando.despiertos <= a.sonando.despiertos * 1.1 && n.pausa.despiertos <= a.pausa.despiertos + 1.5, JSON.stringify({ sonando: par('sonando'), pausa: par('pausa') }));
      } else log('  (sin la publicada al lado, no hay con qué comparar)');
      check('8.4 beta 16: apuntar algo no espera al disco (WAL, synchronous=NORMAL)', !!n && n.disco === 1, JSON.stringify(n && n.disco));
      check('sin cierres por error en reposo', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba de reposo terminó', false, e && e.stack || e); }
  };

  // (9.0 · la última publicada, con canciones, gustos, una lista, escuchas y ajustes puestos, y la nueva encima sin desinstalar:
  //  lo que hará quien ya la tiene. Las dos, compiladas como las que se publican. Lo guardado se lee de su base de datos)
  // 9.0 · su base de datos, con la app cerrada: se copia al ordenador, se lee o se cambia ahí, y se vuelve a dejar donde estaba, en el mismo archivo
  const BD = `/data/data/${PKG}/databases/orbita.db`;
  const bd = {
    trae: () => { sh(`su 0 sh -c 'rm -rf /data/local/tmp/bd; mkdir /data/local/tmp/bd; cp ${BD}* /data/local/tmp/bd/; chmod -R 777 /data/local/tmp/bd'`); execSync('rm -rf /tmp/bd && mkdir -p /tmp/bd'); adb('pull /data/local/tmp/bd /tmp/bd/', { timeout: 120000 }); return '/tmp/bd/bd/orbita.db'; },
    py: (src, ...a) => { const r = spawnSync('python3', ['-c', 'import sqlite3, json, sys\nd = sqlite3.connect(sys.argv[1])\n' + src, ...a], { encoding: 'utf8', maxBuffer: 128e6 }); if (r.status !== 0) throw new Error('la base de datos: ' + r.stderr); return r.stdout; },
    lee: () => JSON.parse(bd.py(`print(json.dumps({'kv': dict(d.execute('SELECT k, v FROM kv')), 'rec': {s + '/' + k: v for s, k, v in d.execute("SELECT s, k, v FROM rec WHERE s <> 'analysis'")}, 'ev': d.execute('SELECT COUNT(*) FROM ev').fetchone()[0],
 'ts': [list(d.execute("SELECT COUNT(*), SUM(ts <> json_extract(v, '$.ts')) FROM ev").fetchone())] if 'ts' in [c[1] for c in d.execute('PRAGMA table_info(ev)')] else []}))`, bd.trae())),
    // (cada escucha, con su fecha en su casilla si la base ya la tiene: 9.0 beta 3)
    pon: o => {
      const f = bd.trae(); fs.writeFileSync('/tmp/pon.json', JSON.stringify({ kv: {}, rec: [], ev: [], ...o }));
      const r = bd.py(`o = json.load(open(sys.argv[2], encoding='utf8')); J = lambda x: json.dumps(x, ensure_ascii=False, separators=(',', ':'))
d.executemany('INSERT OR REPLACE INTO kv (k, v) VALUES (?, ?)', [(k, J(v)) for k, v in o['kv'].items()])
d.executemany('INSERT OR REPLACE INTO rec (s, k, v) VALUES (?, ?, ?)', [(s, k, J(v)) for s, k, v in o['rec']])
if 'ts' in [c[1] for c in d.execute('PRAGMA table_info(ev)')]: d.executemany('INSERT INTO ev (v, ts) VALUES (?, ?)', [(J(e), e['ts']) for e in o['ev']])
else: d.executemany('INSERT INTO ev (v) VALUES (?)', [(J(e),) for e in o['ev']])
d.commit(); d.execute('PRAGMA wal_checkpoint(TRUNCATE)'); print(d.execute('PRAGMA integrity_check').fetchone()[0], d.execute('SELECT COUNT(*) FROM ev').fetchone()[0]); d.close()`, f, '/tmp/pon.json').trim();
      adb(`push ${f} /data/local/tmp/bd/nueva.db`, { timeout: 120000 }); return r + ' · ' + sh(`su 0 sh -c 'rm -f ${BD}-wal ${BD}-shm; cp /data/local/tmp/bd/nueva.db ${BD} && ls -laZ ${BD}*'`).trim();
    },
  };
  //  («encima82»: encima de la última que salió para todo el mundo; quien no prueba las betas pasa de esa a la nueva de un salto)
  const encimaDe = (A, foto, cual) => async () => {
    log(`\n== 9.0 · encima de ${cual}, con sus cosas`);
    const N = 'pruebas-antes/reposo-nueva.apk', { pon, lee } = bd;
    try {
      if (!fs.existsSync(A) || !fs.existsSync(N)) { check(`9.0: está ${cual} para poner la nueva encima`, false, 'no se pudo preparar'); return; }
      const lista = `const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`;
      const para = async () => { sh(`am force-stop ${PKG}`); await sleep(1800); };
      const abre = async () => { startW(); await sleep(3000); await cdpConnect(); return until(lista, 120000); };
      const S = () => js(NI).catch(() => null);
      adb(`uninstall ${PKG}`); const i0 = adb(`install -r -g ${A}`, { timeout: 240000 }); grants(); adb('logcat -b crash -c');
      const r0 = /Success/.test(i0) && await abre(); await U('winClose', { id: 'onb' }); await U('winClose', { id: 'news' });
      const r1 = r0 && await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.own >= ${songs.length};`, 60000); await sleep(2500); await para();
      const ids = Object.entries(lee().rec).filter(([k, v]) => k.startsWith('tracks/') && JSON.parse(v).dev).map(([k]) => k.slice(7));
      if (ids.length < songs.length) { check(`9.0: ${cual} tiene las canciones del móvil`, false, JSON.stringify({ i0: i0.trim().split('\n').pop(), r0, r1, ids: ids.length, enElMovil: inStore() })); return; }
      // lo suyo: el fundido quitado, el despertador puesto, otro tema, una Inicio de las de antes, una lista, lo que le ha contado a Nova y veinte mil escuchas
      const ya = Date.now();
      const puesto = { mixStyle: 'corte', xfade: 0, dsHome: 'clasico', dsNp: 'sangre', theme: 'cover', cvTint: 1, lkBg: 'portada', lkRound: 'redondo', lkTitles: 'orbita', lkGlow: 1.3, lkGlass: false, userName: 'Prueba', alarm: { on: true, h: 7, m: 45, days: [1, 2, 3, 4, 5], vol: 60, snooze: 10, music: 'suave', talk: true }, eq: 'reggaeton', lkText: 'l', shuffle: false,
        saber: [{ id: 's1', k: 'vive', t: 'Vives en Lima', v: 'Lima', ts: ya - 40 * 864e5 }, { id: 's2', k: 'dato', t: 'Mi hermana se llama Ana', v: null, ts: ya - 10 * 864e5 }], diario: [{ d: '2026-12-01', n: 3, t: ['tu día'] }] };
      const ev = [...Array(20000)].map((_, i) => { const at = Math.round(ya - 3.6e5 - i * 1.2 * 3.6e6), d = new Date(at), skip = i % 9 === 4; return { ts: at, id: ids[(i * 5) % ids.length], sec: skip ? 7 : 95 + (i % 5) * 20, pct: skip ? .04 : 1, skip, hour: d.getHours(), dow: d.getDay(), src: 'library', title: 'x', artist: 'y', net: false }; });
      const e0 = pon({ kv: puesto, ev, rec: [['playlists', 'pprueba84', { id: 'pprueba84', name: 'La de siempre ñ', description: '', trackIds: ids.slice(0, 4), createdAt: ya }], ['lyrics', ids[0], { id: ids[0], text: '[00:01.00] Hola 😀', src: 'manual', at: ya }]] });
      log('  lo puesto: ' + JSON.stringify({ i0: i0.trim().split('\n').pop(), r0, r1, ids: ids.length, bd: e0.slice(0, 400) }));
      // y la usa un rato: una que le gusta, una cola a medias y en pausa
      const r2 = await abre(); await U('winClose', { id: 'news' }); await U('like', { id: ids[1] }); await U('playIds', { ids: ids.slice(0, 5) }); await sleep(9000); await U('next'); await sleep(6000); if (((await S()) || {}).playing) await U('toggle'); await sleep(3500);
      const a = await S() || {}; shot(foto + '-antes'); await para(); const d0 = lee();
      check(`9.0: ${cual} funciona con lo que le hemos puesto`, r2 && ids.length >= songs.length && a.own >= songs.length && a.likedN >= 1 && !!a.now && d0.ev >= 20000 && crashes() === 0, JSON.stringify({ own: a.own, gusta: a.likedN, now: a.now, cola: (a.queue || []).length, ev: d0.ev, kv: Object.keys(d0.kv).length, rec: Object.keys(d0.rec).length }));
      // ---- la nueva, encima
      const i1 = adb(`install -r -g ${N}`, { timeout: 240000 }); grants(); adb('logcat -b crash -c');
      const r3 = /Success/.test(i1) && await abre();
      const nov = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(), e = s.estreno || {}; return e.fase === '' && (s.wins || []).includes('news');`, 45000); shot(foto + '-novedades');
      await U('winClose', { id: 'news' }); await sleep(2500); const b = await S() || {}; shot(foto + '-inicio');
      check(`9.0: la nueva se instala encima de ${cual}, abre y cuenta lo nuevo`, r3 && nov && b.screen === 'inicio' && crashes() === 0, JSON.stringify({ i1: i1.trim().split('\n').pop(), r3, nov, screen: b.screen, log: (b.log || []).slice(-5) }));
      check(`9.0: encima de ${cual}, siguen tus canciones, tus favoritas y la canción por la que ibas`, b.own === a.own && b.likedN === a.likedN && b.now === a.now && (b.queue || []).length === (a.queue || []).length, JSON.stringify({ own: [a.own, b.own], gusta: [a.likedN, b.likedN], now: [a.now, b.now], cola: [(a.queue || []).length, (b.queue || []).length], pos: [a.pos, b.pos] }));
      // sigue sonando por donde iba (la cola guardada por la de antes), y pasa a la siguiente
      await U('toggle'); const suena = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing === true && s.pos && s.pos.pos > 1;`, 20000); const c1 = await S() || {}; await sleep(2500); const c2 = await S() || {}; await U('next'); await sleep(5000); const c3 = await S() || {};
      check(`9.0: encima de ${cual}, la música sigue donde estaba y pasa a la siguiente`, suena && c1.now === a.now && ((c2.pos || {}).pos || 0) > ((c1.pos || {}).pos || 0) && c3.playing === true && c3.now !== a.now, JSON.stringify({ c1: [c1.now, c1.pos], c2: c2.pos, c3: [c3.now, c3.playing, c3.pos] }));
      // cada pantalla, con sus cosas
      for (const v of ['biblioteca', 'buscar', 'karaoke', 'listas', 'tu', 'ajustes']) { await U('tab', { view: v }); await sleep(2600); shot(foto + '-' + v); }
      await U('tab', { view: 'inicio' }); await sleep(1500); if (((await S()) || {}).playing) await U('toggle'); await sleep(2500);
      const f = await S() || {}; log('  diseño y aspecto: ' + JSON.stringify({ diseno: f.diseno, look: f.look }));
      check(`9.0: encima de ${cual}, ninguna pantalla se cierra`, crashes() === 0, crashText().slice(0, 1500));
      // ---- lo guardado: cada ajuste, cada lista, cada canción y cada escucha, como estaban
      await para(); const d1 = lee(), malo = [], movido = []; const CUENTA = new Set(['plays', 'lastPlayed', 'prevPlayed', 'listenSec', 'hours', 'skips', 'pista', 'size', 'artChecked', 'genre']);
      const igual = (x, y) => { try { const g = z => { const o = JSON.parse(z); for (const q of Object.keys(o)) if (o[q] === null || CUENTA.has(q)) delete o[q]; return JSON.stringify(o); }; return g(x) === g(y); } catch { return x === y; } };
      const SITIO = { saber: 'id', diario: 'd' };   // (9.0 beta 3 · lo que le cuentas y el diario ya no van en los ajustes, sino cada cosa en su sitio)
      if (d1.ts && d1.ts.length) for (const [k, c] of Object.entries(SITIO)) if (d0.kv[k] && d0.kv[k] !== 'null' && !(k in d1.kv)) { for (const x of JSON.parse(d0.kv[k])) if (!igual(d1.rec[k + '/' + x[c]] || '', JSON.stringify(x))) malo.push(`lo de «${k}» no está en su sitio: ` + JSON.stringify(x) + ' → ' + d1.rec[k + '/' + x[c]]); delete d0.kv[k]; }
      if (d1.ts && d1.ts.length && (d1.ts[0][0] !== d1.ev || d1.ts[0][1])) malo.push('escuchas sin su fecha: ' + JSON.stringify(d1.ts));
      for (const k of Object.keys(d0.kv)) if (!(k in d1.kv)) malo.push('falta el ajuste ' + k); else if (d0.kv[k] !== d1.kv[k]) (k in puesto && k !== 'shuffle' ? malo : movido).push(k + ': ' + d0.kv[k].slice(0, 60) + ' → ' + d1.kv[k].slice(0, 60));
      for (const k of Object.keys(d0.rec)) if (!(k in d1.rec)) malo.push('falta ' + k); else if (!igual(d0.rec[k], d1.rec[k])) (/^(playlists|lyrics|tracks)\//.test(k) ? malo : movido).push(k + ': ' + d0.rec[k].slice(0, 90) + ' → ' + d1.rec[k].slice(0, 90));
      if (d1.ev < d0.ev) malo.push('escuchas: ' + d0.ev + ' → ' + d1.ev);
      log('  lo que ha cambiado al abrirla: ' + movido.join(' · ').slice(0, 2500)); log('  lo nuevo que guarda: ' + Object.keys(d1.kv).filter(k => !(k in d0.kv)).join(', '));
      check(`9.0: encima de ${cual}, todo lo guardado sigue igual (cada ajuste, lista, letra, canción y escucha)`, malo.length === 0 && Object.keys(d0.kv).length > 10, malo.slice(0, 10).join(' · ').slice(0, 1500) || JSON.stringify({ ajustes: Object.keys(d0.kv).length, registros: Object.keys(d0.rec).length, escuchas: [d0.ev, d1.ev] }));
    } catch (e) { check(`la prueba de ponerla encima de ${cual} terminó`, false, e && e.stack || e); }
  };
  const encima84 = encimaDe('pruebas-antes/reposo-antes.apk', 'encima84', 'la última publicada'), encima82 = encimaDe('pruebas-antes/todos-antes.apk', 'encima82', 'la última para todos');

  // (8.4 beta 16 · abrir Órbita, cerrarla con «atrás» y volver a abrirla desde su icono, compilada como la que se publica y
  //  sin la página de las pruebas: con la mascota y sin ella. Lo que tarda y, si se atasca, dónde está parado cada hilo)
  const cierre = async () => {
    const REL = 'pruebas-antes/nueva-release.apk', hay = fs.existsSync(REL);
    log(`\n== Abrir, cerrar con «atrás» y volver a abrir (${hay ? 'compilada como la que se publica' : 'la de las pruebas'})`);
    try {
      if (hay) { adb(`uninstall ${PKG}`); const i = adb(`install -r -g ${REL}`, { timeout: 240000 }); grants(); check('abrir y cerrar: se instala', /Success/.test(i), i.trim().split('\n').pop()); }
      const quien = () => sh(`pidof ${PKG}`).trim().split(/\s+/)[0];
      const entrada = leeEntrada;
      const vista = lc => { const m = lc.match(/Displayed \S*MainActivity\S*[^+\n]*\+(?:(\d+)s)?(\d+)ms/); return m ? (+(m[1] || 0)) * 1000 + +m[2] : -1; };
      log('  (con permiso para mirar los hilos: ' + sh('su 0 id').trim().slice(0, 60) + ')');
      // dónde está parado cada hilo, una vez y otra (con la pila de Java y la de Android), hasta que se le dice basta
      const mira = (p, f) => { const fd = fs.openSync(f, 'w'); return spawn('adb', ['shell', `for i in 1 2 3 4 5 6 7 8 9 10 11 12; do echo "=== $(date +%T.%N | cut -c1-12) j"; su 0 debuggerd -j ${p}; echo "=== $(date +%T.%N | cut -c1-12) b"; su 0 debuggerd -b ${p}; done`], { stdio: ['ignore', fd, fd] }); };
      const resume = f => {   // (en corto: solo la pantalla, el que dibuja y la mascota, y el nombre de cada función)
        let t = ''; try { t = fs.readFileSync(f, 'utf8'); } catch { return; }
        try { fs.writeFileSync(f + '.gz', zlib.gzipSync(t)); fs.unlinkSync(f); } catch {}
        const out = [];
        for (const parte of t.split(/^=== /m).slice(1)) {
          out.push('=== ' + parte.slice(0, 14).trim());
          for (const b of parte.split(/\n(?=")/).slice(1)) {
            const n = (b.match(/^"([^"]*)"/) || [])[1] || '', tid = +(b.match(/sysTid=(\d+)/) || [])[1];
            const es = /^"main"/.test(b) || tid === +(parte.match(/----- pid (\d+)/) || [])[1];
            if (!es && !/RenderThread|nova-mascota|hwuiTask|GPU completion|HWC release/.test(n)) continue;
            const ls = b.split('\n').slice(1).map(l => l.trim()).filter(l => /^(#\d+|native: #\d+|at |- )/.test(l)).slice(0, es ? 46 : 22)
              .map(l => { const m = l.match(/^(?:native: )?#(\d+) pc \w+\s+(\S+)(?: \((.*?)\+\d+\))?/); return m ? `#${m[1]} ${m[2].split('/').pop()} ${m[3] || ''}` : l; });
            out.push(`  "${n}"` + (es ? ' (la pantalla)' : ''), ...ls.map(l => '    ' + l.slice(0, 200)));
          }
        }
        try { fs.writeFileSync(f.replace(/\.txt$/, '-corto.txt'), out.join('\n')); } catch {}
      };
      const vez = async (nombre, conHilos) => {
        sh(`am force-stop ${PKG}`); await sleep(1500); adb('logcat -c');
        sh(`am start -n ${PKG}/.MainActivity --ez orbita_sin_pruebas true`);
        // (recién llamada, Android aún puede no haberla puesto en marcha: se espera a que tenga su número)
        let p = ''; for (let q = 0; q < 40 && !p; q++) { p = quien(); if (!p) await sleep(250); }
        let h = null; const fa = `${OUT}/cierre-${nombre}-abrir.txt`, fc = `${OUT}/cierre-${nombre}-cerrar.txt`;
        if (conHilos) { h = mira(p, fa); await sleep(14000); try { h.kill(); } catch {} resume(fa); await sleep(16000); } else await sleep(30000);
        const e1 = entrada(), v1 = vista(adb('logcat -d -v brief -s ActivityTaskManager:I'));
        if (/-1$/.test(nombre)) shot('abierta-' + nombre);
        if (conHilos) h = mira(p, fc);
        for (let q = 0; q < 8; q++) { sh('input keyevent KEYCODE_BACK'); await sleep(2000); if (!sh('dumpsys activity activities | grep -m1 topResumedActivity').includes(PKG + '/')) break; }
        await sleep(1000);
        const l0 = adb('logcat -d -v threadtime'); adb('logcat -c');
        const t0 = Date.now(); sh(`am start -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n ${PKG}/.MainActivity`);
        let e2 = null, seg = -1; while (Date.now() - t0 < 32000) { await sleep(700); e2 = entrada(); if (e2) { seg = +((Date.now() - t0) / 1000).toFixed(1); break; } }
        if (h) { try { h.kill(); } catch {} resume(fc); }
        const l1 = adb('logcat -d -v threadtime'), v2 = vista(l1), l = (l0 + '\n' + l1).split('\n');
        try { fs.writeFileSync(`${OUT}/cierre-${nombre}.log`, l.filter(x => new RegExp(`^\\S+ \\S+\\s+${p}\\s`).test(x) || /ActivityTaskManager|WindowManager|Choreographer|ActivityManager/.test(x)).join('\n')); } catch {}
        const corto = e => e && { listo: e.ready, dibujado: e.drawn, calma: e.calm, ido: e.gone, fotogramas: e.frames, hueco: e.gap, grano: e.grano, nivel: e.nova };
        const r = { mismo: quien() === p, abrir: { vista: v1, ...corto(e1) }, reabrir: { seg, vista: v2, ...corto(e2) }, sinResponder: l.filter(x => /Activity (destroy|stop|pause) timeout/.test(x) && x.includes(PKG)).length };
        log(`  ${nombre}: ${JSON.stringify(r)}`); return r;
      };
      const pon = async on => {
        sh(`am force-stop ${PKG}`); await sleep(1500); startW(); await sleep(3000); await cdpConnect();
        await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 120000);
        await U('winClose', { id: 'onb' }); await U('winClose', { id: 'news' }); await U('tab', { view: 'inicio' }); await U('mascota', { on }); await sleep(3000);
        const s = await js(NI).catch(() => null), m = (s && s.mascota) || {}; log('  mascota ' + (on ? 'puesta' : 'quitada') + ': ' + JSON.stringify({ on: m.on, prep: m.prepMs, nivel: m.nivel, carga: m.carga, granoMs: s && s.granoMs }));
      };
      // (una con ella y otra sin ella, por turnos: el emulador va cada rato a un paso distinto; y la última, mirando los hilos)
      const t = { con: [], sin: [] };
      for (let q = 1; q <= 3; q++) { await pon(true); t.con.push(await vez('con-' + q)); await pon(false); t.sin.push(await vez('sin-' + q)); }
      await pon(true); const mirada = await vez('con-hilos', true);
      const seg = g => g.map(x => x.reabrir.seg < 0 ? 99 : x.reabrir.seg).sort((a, b) => a - b), medio = g => seg(g)[1], sin10 = g => g.reduce((a, x) => a + x.sinResponder, 0);
      const dice = JSON.stringify({ con: t.con.map(x => [x.reabrir.seg, x.sinResponder]), sin: t.sin.map(x => [x.reabrir.seg, x.sinResponder]), mirandoLosHilos: [mirada.reabrir.seg, mirada.sinResponder] });
      check('8.4 beta 16: cerrada con «atrás» y abierta otra vez desde su icono, con la mascota responde tan pronto como sin ella', t.con.every(x => x.reabrir.seg > 0) && medio(t.con) < medio(t.sin) * 1.35 + 1 && sin10(t.con) <= sin10(t.sin) + 3, dice);
      check('8.4 beta 16: sin tarjeta gráfica, la mascota se pone enseguida en lo mínimo (y no frena a la pantalla)', t.con.every(x => x.reabrir.nivel === 4), JSON.stringify(t.con.map(x => [x.abrir.nivel, x.reabrir.nivel])));
      check('sin cierres por error al abrir y cerrar', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba de abrir y cerrar terminó', false, e && e.stack || e); }
  };

  // ================= 9.0 · lo nuevo: las ocho aperturas, Inicio, las hojas, el reproductor, la ola de color y cómo se va cada cosa =================
  // (lo que se mueve, grabado en vídeo en el propio móvil y sacado en una hoja de fotogramas: se ve cómo va, no solo cómo acaba)
  const peli = (nombre, seg, hacer) => {
    const v = `/sdcard/${nombre}.mp4`; sh(`rm -f ${v}`);
    const p = spawn('adb', ['shell', `screenrecord --size 540x1200 --bit-rate 10000000 --time-limit ${seg} ${v}`], { stdio: 'ignore' });
    const fin = new Promise(r => p.on('exit', r));
    return (async () => {
      await sleep(900); await hacer(); await Promise.race([fin, sleep((seg + 12) * 1000)]); await sleep(700);
      try { adb(`pull ${v} ${OUT}/${nombre}.mp4`, { timeout: 60000 }); } catch {}
      sh(`rm -f ${v}`); return fs.existsSync(`${OUT}/${nombre}.mp4`) ? `${OUT}/${nombre}.mp4` : '';
    })();
  };
  // (los fotogramas distintos entre «de» y «a» segundos, en filas de diez)
  const hoja = (mp4, nombre, fps = 5, de = 0, a = 99, ancho = 200, col = 10, fil = 4) => {
    if (!mp4) return false; const f = `${OUT}/${String(++shotN).padStart(2, '0')}-${nombre}.png`;
    try { execSync(`ffmpeg -loglevel error -y -ss ${de} -t ${a - de} -i ${mp4} -vf "fps=${fps},scale=${ancho}:-1,tile=${col}x${fil}:padding=6:color=white" -frames:v 1 ${f}`, { timeout: 120000 }); return true; } catch (e) { log('  (la hoja de ' + nombre + ' no salió: ' + String(e.message || e).slice(0, 200) + ')'); return false; }
  };
  const aperturas = async () => {
    log('\n== Las ocho animaciones al abrir');
    const NUEVE = async () => { const s = await js(NI).catch(() => null); return s || {}; };
    await U('mascota', { on: true }); await U('usoAnim', { v: 'full' }); await U('tab', { view: 'inicio' }); await sleep(1000);
    const vistas = {};
    for (const id of OCHO) {
      // (en el emulador, sin gráfica, Inicio tarda en estar lista diez segundos: se la espera más, para que se abran de verdad)
      await U('entradaPon', { v: id, calma: 8 }); await sleep(500);
      const elegida = ((await NUEVE()).nueve || {}).entrada;
      sh(`am force-stop ${PKG}`); await sleep(1500);
      const mp4 = await peli('apertura-' + id, 75, async () => { sh(`am start -n ${PKG}/.MainActivity`); });
      await cdpConnect(); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(), e = s.estreno || {}; return s.ready === true && !!e.como && e.fase === '';`, 60000); await sleep(1500);
      const s = await NUEVE(); const e = s.estreno || {}, t = s.introT || {};
      vistas[id] = { elegida, id: e.id, como: e.como, fase: e.fase, lista: e.lista, corre: e.corre, cuadros: e.cuadros, peor: e.peor, screen: s.screen, primero: t.f1, sale: t.leave, fuera: t.gone, nota: (s.log || []).filter(x => /entrada/.test(x)).slice(-2) };
      // (desde que se quita la capa del principio hasta que acaba: cuarenta momentos)
      { const a = Math.max(0, ((t.leave || 0) / 1000) - .5), b = Math.min(75, ((t.gone || 0) / 1000) + 3); hoja(mp4, 'apertura-' + id, Math.max(1, Math.min(8, 40 / Math.max(2, b - a))), a, b, 200, 10, 4); }
      shot('apertura-' + id + '-fin');
    }
    await U('entradaPon', { v: 'azar', calma: 1 });
    log('  aperturas: ' + JSON.stringify(vistas));
    check('9.0: las ocho animaciones al abrir salen, se abren sobre Inicio y se quitan solas', OCHO.every(k => vistas[k].elegida === k && vistas[k].id === k && vistas[k].fase === '' && vistas[k].como === 'abre' && vistas[k].screen === 'inicio'), JSON.stringify(Object.fromEntries(OCHO.map(k => [k, [vistas[k].id, vistas[k].como, vistas[k].fase, vistas[k].cuadros, vistas[k].peor]]))));
    check('sin cierres por error al abrirla ocho veces', crashes() === 0, crashText().slice(0, 1500));
  };
  const nueve = async () => {
    log('\n== Lo nuevo de la 9');
    const S = async () => (await js(NI).catch(() => null)) || {};
    try {
      await despeja(); await U('mascota', { on: true }); await U('tab', { view: 'inicio' }); await U('playAny'); await sleep(3500);
      // Inicio, sonando y bajando hasta el final
      shot('nueve-inicio'); sh('input swipe 540 1700 540 500 500'); await sleep(1800); const fAbajo = shot('nueve-inicio-abajo'); const hora = Math.round((await S()).topCut || 0), corteI = corteEn(fAbajo, hora); sh('input swipe 540 600 540 2000 350'); await sleep(1500);
      check('9.0 beta 5: al deslizar Inicio, lo oscuro del título sigue por detrás de la hora, sin una raya', hora > 0 && corteI >= 0 && corteI < 10, JSON.stringify({ hora, corte: corteI }));
      // las hojas
      const hojas = {};
      for (const [boton, id] of [['inicio-todo', 'parati'], ['', 'mas']]) {
        const t = boton ? await (async () => { sh('input swipe 540 1500 540 900 500'); await sleep(1500); return await toca(boton); })() : (await U('hojaAbre', { id }), true);
        const ab = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes(${JSON.stringify(id)});`, 6000); await sleep(1800); shot('nueve-hoja-' + id);
        sh('input keyevent KEYCODE_BACK'); const ce = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.wins.includes(${JSON.stringify(id)});`, 6000); await sleep(1300);
        hojas[id] = { t, ab, ce, quedan: ((await S()).nueve || {}).puestas };
        if (boton) { sh('input swipe 540 700 540 1900 350'); await sleep(1200); }
      }
      check('9.0: las hojas «Para ti hoy» y «Más» se abren, y «atrás» las baja sin dejar nada puesto', Object.values(hojas).every(h => h.t && h.ab && h.ce && (h.quedan || []).length === 0), JSON.stringify(hojas));
      // lo que hay debajo de Nova: los cinco, elegidos dejando el dedo en el disco
      const pl = {}; const esc = (await S()).rects ? (await sitio9('escena')) : null;
      if (esc) { const x = Math.round(esc[0] + esc[2] / 2), y = Math.round(esc[1] + esc[3] * .72); sh(`input motionevent DOWN ${x} ${y}; sleep 1.2; input motionevent UP ${x} ${y}`); for (let q = 0; q < 6 && !pl.sale; q++) { pl.sale = seVe(await sitio9('plato-galaxia')); if (!pl.sale) await sleep(400); } shot('nueve-disco-elegir'); }
      for (const v of ['portada', 'galaxia', 'orbita', 'particulas', 'vinilo']) { await U('platoPon', { v }); await sleep(2800); shot('nueve-disco-' + v); pl[v] = ((await S()).nueve || {}).plato; }
      check('9.0: dejando el dedo en el disco sale qué poner debajo de Nova, y los cinco se ponen', pl.sale === true && ['portada', 'galaxia', 'orbita', 'particulas', 'vinilo'].every(v => pl[v] === v), JSON.stringify(pl));
      // aleatorio y repetir, en el reproductor
      await U('np-open'); await sleep(2800); const r0 = await S(); const ti = {};
      ti.al = await toca('np-aleatorio'); await sleep(700); const r1 = await S(); ti.re = await toca('np-repetir'); await sleep(900); const r2 = await S(); shot('nueve-reproductor-aleatorio');
      await toca('np-repetir'); await sleep(900); const r3 = await S(); shot('nueve-reproductor-repite-una'); await toca('np-repetir'); await sleep(500); await toca('np-aleatorio'); await sleep(700); const r4 = await S();
      const ar = [r0, r1, r2, r3, r4].map(s => [s.shuffle, s.repeat]);
      check('9.0: «Aleatorio» y «Repetir» están en el reproductor y cambian al tocarlos (y vuelven)', ti.al && ti.re && ar[1][0] !== ar[0][0] && ar[4][0] === ar[0][0] && new Set([ar[1][1], ar[2][1], ar[3][1]]).size === 3 && ar[4][1] === ar[0][1], JSON.stringify(ar));
      // el reproductor sube y baja; una ventana se abre y se cierra; se cambia de pestaña: en vídeo
      await U('np-close'); await sleep(1500);
      const v1 = await peli('salidas', 16, async () => {
        for (const v of ['buscar', 'biblioteca', 'karaoke', 'listas', 'tu', 'inicio']) { await U('tab', { view: v }); await sleep(900); }
        await U('np-open'); await sleep(1700); await U('np-close'); await sleep(1500); await U('remixOpen'); await sleep(1500); await U('winClose', { id: 'remix' }); await sleep(1200);
      });
      hoja(v1, 'nueve-salidas', 6, 0, 16, 180, 12, 8);
      await sleep(1500); const q1 = await S();
      check('9.0: al irse, las pestañas y las ventanas no dejan nada puesto', ((q1.nueve || {}).puestas || ['?']).length === 0 && (q1.wins || []).length === 0 && q1.screen === 'inicio', JSON.stringify({ puestas: (q1.nueve || {}).puestas, wins: q1.wins, screen: q1.screen }));
      // la ola de color: al cambiar de tema, de color y a claro
      const m0 = (await S()).muda || {};
      // (con su tiempo por ocho: en el emulador, sin gráfica, la foto y cada fotograma tardan mucho más que en un móvil)
      await U('olaLenta', { v: 8 });
      const v2 = await peli('ola', 34, async () => { await U('estilo', { id: 'ocean' }); await sleep(8000); await U('estiloModo', { v: 'claro' }); await sleep(8000); await U('estiloModo', { v: 'oscuro' }); await sleep(8000); await U('estilo', { id: 'orbita' }); });
      hoja(v2, 'nueve-ola', 4, 0, 34, 150, 17, 8);
      await sleep(2500); const m1 = (await S()).muda || {}; await U('olaLenta', { v: 1 });
      log('  la ola: ' + JSON.stringify({ m0, m1 }));
      check('9.0: al cambiar de tema, los colores nuevos entran como una ola y no se queda a medias', m1.n >= (m0.n || 0) + 3 && m1.anda === false && (m1.sinFoto || 0) <= (m0.sinFoto || 0) + 1, JSON.stringify({ m0, m1 }));
      shot('nueve-tras-la-ola');
      // la frase larga de Nova: dicha entera, vuelve al principio
      await U('hAsk', { text: '¿Qué puedes hacer?' }); await sleep(14000); shot('nueve-frase-larga');
      const sf = await S(); if (sf.playing) { await U('toggle'); await sleep(700); }
      check('sin cierres por error con lo nuevo de la 9', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba de lo nuevo de la 9 terminó', false, e && e.stack || e); }
  };
  // 9.0 · Ajustes: los siete apartados enteros, en fotos, y el buscador
  const ajustes9 = async () => {
    log('\n== Ajustes, entero');
    try {
      await despeja(); await U('tab', { view: 'ajustes' }); await sleep(2500); shot('aj9-siete'); await bajaAj(99999); await sleep(1000); const fAj = shot('aj9-siete-abajo'); const hora = Math.round(((await js(NI)) || {}).topCut || 0), corteA = corteEn(fAj, hora); await bajaAj(0); await sleep(700);
      check('9.0 beta 5: al deslizar Ajustes, tampoco se ve una raya bajo la hora', hora > 0 && corteA >= 0 && corteA < 10, JSON.stringify({ hora, corte: corteA }));
      const toque = {};
      const v = await peli('aj9-abre', 16, async () => {
        for (const s of ['asp', 'son']) {
          const t = await tocaTitulo('aj-' + s, 3000), a = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ajSec === ${JSON.stringify(s)};`, 4000); await sleep(1700);
          sh('input keyevent KEYCODE_BACK'); toque[s] = [t, a, await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'ajustes' && !s.ajSec;`, 4000)]; await sleep(1500);
        }
      });
      hoja(v, 'aj9-abre-y-cierra', 5, 0, 16, 180, 14, 6);
      check('9.0: al tocar la tarjeta de un apartado de Ajustes se abre, y con «atrás» se vuelve a las siete', ['asp', 'son'].every(k => toque[k] && toque[k].every(x => x === true)), JSON.stringify(toque));
      const que = {};
      for (const sec of SIETE) { const a = await ajusta(sec); const r = await recorreAj('aj9-' + sec, 8); que[sec] = { ok: a.ok, ...r, cosas: Object.keys(a.p).length }; }
      await U('ajustesCierra'); await sleep(1500);
      log('  apartados: ' + JSON.stringify(que));
      check('9.0: los siete apartados de Ajustes se abren y se recorren enteros', SIETE.every(k => que[k].ok && que[k].cosas >= 3 && que[k].fotos < 9), JSON.stringify(que));
      // los mandos se ven cambiar al tocarlos (en la 9.0 hubo unos veinte que cambiaban el ajuste y se quedaban igual a la vista)
      const movidos = {};
      for (const [sec, an, x, al, vuelve] of [['asp', 'mueve.vibra', .75, 44, .75], ['asp', 'forma.esquinas', .5, 70, .2], ['nov', 'habla.cuando', .4, 40, .14], ['nov', 'voz.on', .87, 30, .87], ['son', 'eq.on', .8, 40, .8], ['son', 'vol.igual', .3, 56, .3], ['des', 'hora.on', .87, 30, .87], ['ini', 'gestos.lados', .4, 44, .4]]) {
        const a = await ajusta(sec); if (a.p[an] === undefined) { movidos[an] = -1; continue; }
        const r = (await bajaAj(a.p[an] - 300)) || {}; await sleep(1200); const s = (await js(NI).catch(() => null)) || {}, d = s.dens || 2.625;
        const py = (s.topCut || 0) + (a.p[an] - (r.y || 0) + al / 2) * d, px = 1080 * x, f0 = shot('aj9-mando'); tap(px, py); await sleep(1300); const f1 = shot('aj9-mando-tocado');
        try { const p0 = pngLee(f0), p1 = pngLee(f1); let n = 0; for (let yy = Math.round(py - 60); yy < py + 60; yy++) for (let xx = Math.round(px - 160); xx < Math.min(1079, px + 160); xx++) { const c0 = p0.at(xx, yy), c1 = p1.at(xx, yy); if (Math.abs(c0[0] - c1[0]) + Math.abs(c0[1] - c1[1]) + Math.abs(c0[2] - c1[2]) > 90) n++; } movidos[an] = n; } catch (e) { movidos[an] = String(e).slice(0, 60); }
        tap(1080 * vuelve, py); await sleep(900);
      }
      await U('ajustesCierra'); await sleep(1500); const antesDes = shot('aj9-siete-mando'); const td = await toca('aj-des-on', 3000); await sleep(1300); const luegoDes = shot('aj9-siete-mando-tocado'); const rd = await sitio9('aj-des-on');
      try { const p0 = pngLee(antesDes), p1 = pngLee(luegoDes); let n = 0; for (let yy = Math.round(rd[1]); yy < rd[1] + rd[3]; yy++) for (let xx = Math.round(rd[0]); xx < rd[0] + rd[2]; xx++) { const c0 = p0.at(xx, yy), c1 = p1.at(xx, yy); if (Math.abs(c0[0] - c1[0]) + Math.abs(c0[1] - c1[1]) + Math.abs(c0[2] - c1[2]) > 90) n++; } movidos['aj-des-on'] = td ? n : -1; } catch (e) { movidos['aj-des-on'] = String(e).slice(0, 60); }
      if (td) { await toca('aj-des-on', 3000); await sleep(900); }
      log('  mandos: ' + JSON.stringify(movidos));
      check('9.0: los mandos de Ajustes se ven cambiar al tocarlos (también el del despertador en su tarjeta)', Object.values(movidos).every(n => n > 400), JSON.stringify(movidos));
      const halla = {};
      for (const q of ['voz mas lenta', 'que no hable', 'fundido', 'letra más grande', 'copia de seguridad', 'zzzz']) {
        await U('ajustesBusca', { q }); await sleep(1500); const s = (await js(NI).catch(() => null)) || {}; halla[q] = ((s.nueve || {}).halla || []).slice(0, 3); shot('aj9-busca-' + q.replace(/[^a-z]/g, '').slice(0, 12));
      }
      await U('ajustesBusca', { q: '' }); await sleep(900);
      log('  buscador: ' + JSON.stringify(halla));
      check('9.0: el buscador entiende lo que se escribe («voz mas lenta», «que no hable», «letra más grande»…)', /^nov: /.test(halla['voz mas lenta'][0] || '') && /^nov: /.test(halla['que no hable'][0] || '') && /^son: /.test(halla.fundido[0] || '') && /^asp: /.test(halla['letra más grande'][0] || '') && /^cop: /.test(halla['copia de seguridad'][0] || '') && halla.zzzz.length === 0, JSON.stringify(halla));
      await U('ajustesBusca', { q: 'fundido' }); await sleep(1500); const cae = await toca('aj-halla-0'); await sleep(2500); shot('aj9-busca-llega'); const sl = (await js(NI).catch(() => null)) || {};
      check('9.0: el buscador de Ajustes lleva a lo que se busca («fundido» → Sonido)', cae && sl.ajSec === 'son', JSON.stringify({ cae, sec: sl.ajSec }));
      await U('ajustesCierra'); await U('ajustesBusca', { q: '' }); await sleep(900); await U('tab', { view: 'inicio' }); await sleep(900);
      check('sin cierres por error en Ajustes', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba de Ajustes (9.0) terminó', false, e && e.stack || e); }
  };
  // 9.0 · los visualizadores: cuántos fotogramas dibujan (en «Ahora suena» y a pantalla completa) y qué hilos trabajan mientras
  // (vale también con la app de antes, para comparar: «app» en pruebas.yml)
  const visual = async () => {
    log('\n== Los visualizadores');
    try {
      const hilos = () => { const p = sh(`pidof ${PKG}`).trim().split(/\s+/)[0]; const t = sh(`top -H -b -n 2 -d 4 -m 12 -p ${p}`).split(/\n(?=Threads:|Tasks:)/).pop() || '';
        return t.split('\n').filter(l => /^\s*\d+ /.test(l)).map(l => { const c = l.trim().split(/\s+/); return (c[11] || '?') + ' ' + c[8]; }).join(' · '); };
      // (qué está haciendo cada hilo de trabajo ahora mismo: Android lo apunta en un archivo sin parar la app)
      const pilas = () => {
        const p = sh(`pidof ${PKG}`).trim().split(/\s+/)[0]; const uno = () => sh('su 0 ls -t /data/anr').trim().split(/\s+/)[0] || ''; const a = uno(); sh(`su 0 kill -3 ${p}`);
        let b = a; for (let k = 0; k < 12 && b === a; k++) { sh('sleep 0.3'); b = uno(); } if (!b || b === a) return 'sin apuntes';
        sh('sleep 0.6'); const t = sh(`su 0 cat /data/anr/${b}`); sh(`su 0 rm /data/anr/${b}`);
        return t.split('\n\n').filter(x => /^"(pool-|viz|DefaultDisp|orbita)/.test(x) && /^ {2}at /m.test(x) && !/^ {2}at (jdk.internal.misc.Unsafe.park|java.lang.Object.wait)/m.test(x.split('\n').slice(0, 9).join('\n')))
          .map(x => { const l = x.split('\n'); return l[0].split('"')[1] + ': ' + l.filter(y => /^ {2}at /.test(y)).slice(0, 14).map(y => y.trim().slice(3).replace(/^io\.github\.orbita\.musica\./, '')).join(' < '); }).join('\n    ') || 'nadie trabajando';
      };
      const cuenta = async (seg) => { const f = [], t0 = Date.now(); while (Date.now() - t0 < seg * 1000) { const v = await js(NI).then(s => s && s.viz).catch(() => null); f.push([Math.round((Date.now() - t0) / 100) / 10, v ? v.frames : -1]); await sleep(1500); } return f; };
      const ritmo = f => { const q = f.filter(x => x[1] >= 0); const a = q[Math.floor(q.length / 2)], b = q[q.length - 1]; return a && b && b[0] > a[0] ? Math.round((b[1] - a[1]) / (b[0] - a[0]) * 10) / 10 : 0; };
      const pinta = () => { const d = sh(`dumpsys gfxinfo ${PKG}`); const n = re => { const m = d.match(re); return m ? +m[1] : -1; }; return { n: n(/Total frames rendered: (\d+)/), p50: n(/50th percentile: (\d+)ms/), p90: n(/90th percentile: (\d+)ms/) }; };
      await despeja(); await U('tab', { view: 'inicio' }); await sleep(1500);
      const todas = async () => { const a = Object.values((((await js(NI).catch(() => null)) || {}).nueve || {}).ids || {}); if (a.length) await U('playIds', { ids: a }); else await U('playAny'); await U('repeat'); };
      await todas(); await sleep(2500); await U('np-open'); await sleep(4000);
      const nada = () => sh(`dumpsys gfxinfo ${PKG} reset`);
      nada(); log('  reproductor, solo: ' + hilos() + ' · ' + JSON.stringify(pinta()));
      await U('vizNP', { on: true }); await sleep(500); log('  quién trabaja al poner el visualizador: ' + pilas()); await sleep(700); log('  y un poco después: ' + pilas()); const f1 = await cuenta(14); log('  y al final: ' + pilas()); shot('visual-np'); nada(); const h1 = hilos(); if (/pool-\S+ \d{2,}/.test(h1)) log('  hay un hilo sin nombre que trabaja mucho: ' + pilas() + '\n    ' + pilas()); log('  con el visualizador: ' + JSON.stringify(f1) + ' · ' + h1 + ' · ' + JSON.stringify(pinta()));
      await U('vizFull'); await sleep(500); const f2 = await cuenta(14); shot('visual-completo'); nada(); log('  a pantalla completa: ' + JSON.stringify(f2) + ' · ' + hilos() + ' · ' + JSON.stringify(pinta()));
      await U('winClose', { id: 'viz' }); await U('vizNP', { on: false }); await U('winClose', { id: 'np' }); await sleep(1500);
      const r1 = ritmo(f1), r2 = ritmo(f2);
      check('los visualizadores se dibujan seguido, en «Ahora suena» y a pantalla completa (sin tarjeta gráfica: más de uno por segundo)', r1 > 1 && r2 > 1, JSON.stringify({ np: r1, completo: r2 }));
    } catch (e) { check('la prueba de los visualizadores terminó', false, e && e.stack || e); }
  };
  // 9.0 · el apartado de karaoke: el escenario, el cancionero, los filtros y la fiesta por turnos
  const canta = async () => {
    log('\n== El apartado de karaoke');
    const C = async () => (((await js(NI).catch(() => null)) || {}).nueve || {}).canta || {};
    try {
      // (con el micrófono dado: al empezar la fiesta se pide, y la pregunta de Android tapaba lo que venía después)
      sh(`pm grant ${PKG} android.permission.RECORD_AUDIO`);
      await despeja(); await U('mascota', { on: true }); await U('tab', { view: 'karaoke' });
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'karaoke' && s.nueve.canta.canciones > 0;`, 15000); await sleep(2500);
      const c0 = await C(); shot('canta-escenario');
      check('9.0: la pestaña del karaoke abre su escenario, con una canción en el cartel y el cancionero debajo', c0.canciones >= 6 && !!c0.cartel && seVe(await sitio9('escenario-nova')) && seVe(await sitio9('canta-cantar')), JSON.stringify(c0));
      // (desde el título del cancionero: si el emulador se atasca, «input» manda el dedo abajo y arriba sin nada en medio, y eso encima de «Cantar» es tocarlo)
      sh('input swipe 540 1985 540 885 600'); await sleep(1800); shot('canta-cancionero'); const c1 = await C();
      const fi = {}; for (let k = 1; k < 4; k++) { if (seVe(await sitio9('canta-filtro-' + k)) && await toca('canta-filtro-' + k, 1500)) { await sleep(900); fi[k] = (await C()).filas; } }
      if (await toca('canta-filtro-0', 1500)) await sleep(900);
      // otra canción del cancionero sube al cartel (si el emulador se quedó a medio deslizar, la tercera aún no está ni puesta: se baja hasta verla)
      for (let k = 0; k < 4 && !seVe(await sitio9('canta-fila-2')); k++) { sh('input swipe 540 1700 540 1250 500'); await sleep(1300); }
      const f1 = await toca('canta-fila-2', 3000); await sleep(2200); shot('canta-otra-en-el-cartel'); const c2 = await C();
      check('9.0: tocar una canción del cancionero la sube al cartel', f1 && c2.id !== c0.id && !!c2.id, JSON.stringify({ f1, antes: c0.id, ahora: c2.id, filtros: c0.filtros, filas: fi, baja: [c1.baja, c2.baja] }));
      // la fiesta: dos personas y a cantar por turnos
      for (let k = 0; k < 5 && !seVe(await sitio9('canta-anade')); k++) { sh('input swipe 540 1700 540 900 500'); await sleep(1200); }
      shot('canta-abajo'); const nom = {};
      for (const n of ['Ana', 'Leo']) {
        nom[n] = [await toca('canta-anade', 3000)]; await sleep(900); nom[n].push(await toca('canta-nombre', 3000)); await sleep(1200); sh(`input text ${n}`); await sleep(700); if (n === 'Ana') shot('canta-nombre'); nom[n].push(await toca('canta-nombre-ya', 3000)); await sleep(900);
        await sinTeclado('en la fiesta del karaoke');
      }
      const c3 = await C(); const fe = await toca('canta-fiesta', 4000); await sleep(1800); const c4 = await C(); shot('canta-fiesta');
      sh('input swipe 540 700 540 2000 350'); await sleep(900); sh('input swipe 540 700 540 2000 350'); await sleep(1800); shot('canta-fiesta-arriba');
      check('9.0: la fiesta: se añaden personas, empieza y va por turnos', c3.gente >= 2 && fe && c4.fiesta === true, JSON.stringify({ nom, gente: c3.gente, fe, fiesta: c4.fiesta, turno: c4.turno }));
      for (let k = 0; k < 5 && !seVe(await sitio9('canta-fiesta')); k++) { sh('input swipe 540 1700 540 900 500'); await sleep(1200); }
      if ((await C()).fiesta) { await toca('canta-fiesta', 3000); await sleep(1200); }
      // «Cantar» abre el escenario entero (y separa la voz la primera vez)
      sh('input swipe 540 700 540 2000 350'); await sleep(900); sh('input swipe 540 700 540 2000 350'); await sleep(1500);
      const ca = await toca('canta-cantar', 4000); const ab = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('karaoke');`, 8000); await sleep(2500); shot('canta-a-cantar');
      const k5 = ((await js(NI).catch(() => null)) || {}).karaoke || {};
      check('9.0: «Cantar» abre el karaoke con esa canción', ca && ab && k5.abierta === true && k5.id === (await C()).id, JSON.stringify({ ca, ab, estado: k5.estado, id: k5.id }));
      sh('input keyevent KEYCODE_BACK'); await sleep(1500); if (((await js(NI)) || {}).wins.includes('karaoke')) { await U('karaokeCerrar'); await sleep(1200); }
      shot('canta-de-vuelta');
      check('sin cierres por error en el apartado de karaoke', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba del apartado de karaoke (9.0) terminó', false, e && e.stack || e); }
  };
  // 9.0 · la hoja «Mezcla de DJ»: Nova propone, se cambia una, se piden otras, las eliges tú; y la sesión suena mientras se hace
  const sesion = async () => {
    log('\n== La hoja de Mezcla de DJ');
    const S = async () => (await js(NI).catch(() => null)) || {}; const DJ = async () => ((await S()).nueve || {}).dj || {};
    try {
      await despeja(); await U('remixAgain'); await U('tab', { view: 'inicio' }); await U('playAny'); await sleep(2500);
      const t = await toca('inicio-mezcla'); const ab = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.wins.includes('mezcladj');`, 6000);
      await until(`const d = (await Capacitor.Plugins.OrbitaUi.natInfo()).nueve.dj; return d.fase === 'propone' && d.ses.length >= 2;`, 60000); await sleep(2500); shot('dj9-propone');
      const d0 = await DJ();
      check('9.0: «Mezcla DJ» abre la hoja y Nova propone hasta cinco canciones, con cómo se une cada una', t && ab && d0.fase === 'propone' && d0.ses.length >= 3 && d0.ses.length <= 5 && new Set(d0.ses).size === d0.ses.length && d0.juntas.length === d0.ses.length - 1, JSON.stringify(d0));
      const c = await toca('dj-fila-1'); await until(`const d = (await Capacitor.Plugins.OrbitaUi.natInfo()).nueve.dj; return d.cambios > ${d0.cambios};`, 6000); await sleep(1500); shot('dj9-cambiada'); const d1 = await DJ();
      const o = await toca('dj-otras'); await until(`const d = (await Capacitor.Plugins.OrbitaUi.natInfo()).nueve.dj; return d.tanda > ${d1.tanda};`, 8000); await sleep(2000); shot('dj9-otras'); const d2 = await DJ();
      check('9.0: tocar una la cambia por otra que case, y «Otras» propone una sesión nueva', c && d1.cambios === d0.cambios + 1 && d1.ses[1] !== d0.ses[1] && d1.ses[0] === d0.ses[0] && o && d2.tanda > d1.tanda, JSON.stringify({ c, o, antes: d0.ses, cambiada: d1.ses, otras: d2.ses }));
      // «Elegir yo»: tres, y «Listo»
      const e = await toca('dj-elijo'); await until(`const d = (await Capacitor.Plugins.OrbitaUi.natInfo()).nueve.dj; return d.elige && d.fichas >= 6;`, 8000); await sleep(1800); shot('dj9-elige');
      for (const x of ['Faros', 'Pulso', 'Domingo']) { await tapText(x, 900); } await sleep(1200); shot('dj9-elegidas'); const d3 = await DJ();
      const l = await toca('dj-listo'); await until(`const d = (await Capacitor.Plugins.OrbitaUi.natInfo()).nueve.dj; return !d.elige;`, 6000); await sleep(1800); shot('dj9-listo'); const d4 = await DJ();
      check('9.0: «Elegir yo»: se marcan tres y Nova las ordena', e && d3.elige && d3.mias.length === 3 && l && d4.mia === true && d4.ses.length === 3 && [...d4.ses].sort().join() === [...d3.mias].sort().join(), JSON.stringify({ e, l, mias: d3.mias, casan: d3.casan, ses: d4.ses }));
      // mezclarlas: se cierra la hoja, sigue sonando lo de antes y, en cuanto puede, suena la sesión
      const t0 = Date.now(); const m = await toca('dj-mezclar'); await sleep(2500); shot('dj9-haciendo');
      const suena = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.remix.previa.estado === 'sonando' && s.remix.previa.seg > 2 || !s.remix.busy;`, 300000); const sg = Math.round((Date.now() - t0) / 1000);
      const s5 = await S(); const d5 = (s5.nueve || {}).dj || {}; shot('dj9-sonando-inicio'); const med = sessState();
      check('9.0: la sesión empieza a sonar mientras se hace, y es lo que suena en Órbita (la barra y el aviso del móvil)', m && suena && s5.remix.busy === true && d5.manda === true && s5.barPlaying === true && s5.playing === false && s5.now === d5.ses[d5.va], JSON.stringify({ m, sg, busy: s5.remix.busy, previa: s5.remix.previa, manda: d5.manda, barra: [s5.barTitle, s5.barPlaying], now: s5.now, ses: d5.ses, med: String(med).slice(0, 160) }));
      // la pausa del móvil la para y sigue; el reproductor grande, con ella
      sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(1200); const p1 = (await S()).remix.previa || {}; sh('input keyevent KEYCODE_MEDIA_PLAY'); await sleep(1500); const p2 = (await S()).remix.previa || {};
      await U('np-open'); await sleep(2500); shot('dj9-sonando-reproductor'); await U('np-close'); await sleep(1200);
      check('9.0: los botones de los auriculares paran y siguen la sesión', p1.estado === 'pausa' && p2.estado === 'sonando' || !(await S()).remix.busy, JSON.stringify({ p1, p2 }));
      await U('hojaAbre', { id: 'mezcladj' }); await sleep(2200); shot('dj9-hoja-haciendo'); await U('winClose', { id: 'mezcladj' }); await sleep(900);
      // acabada: sigue ella, ya guardada, desde donde iba
      const antes = ((await S()).remix.previa || {}).seg || 0;
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !s.remix.busy;`, 400000); await sleep(2500);
      const s6 = await S(); const d6 = (s6.nueve || {}).dj || {}; shot('dj9-guardada');
      check('9.0: al acabar se guarda en tu música y sigue sonando ella desde donde iba', !!d6.hecha && s6.now === d6.hecha && s6.playing === true && ((s6.pos || {}).pos || 0) >= antes - 3 && !s6.remix.err, JSON.stringify({ hecha: d6.hecha, now: s6.now, playing: s6.playing, pos: s6.pos, antes, err: s6.remix.err, fase: d6.fase, tramos: d6.tramos }));
      await U('hojaAbre', { id: 'mezcladj' }); await sleep(2500); shot('dj9-hoja-suena'); const f = await toca('dj-fila-1', 3000); await sleep(1800); const s7 = await S(); shot('dj9-a-la-segunda');
      check('9.0: en la hoja, tocar la segunda canción salta a donde entra', f && Math.abs(((s7.pos || {}).pos || 0) - (d6.tramos[1] || 0)) < 6, JSON.stringify({ f, pos: s7.pos, tramos: d6.tramos }));
      await U('winClose', { id: 'mezcladj' }); await sleep(900); if ((await S()).playing) { await U('toggle'); await sleep(600); }
      check('sin cierres por error con la Mezcla de DJ', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba de la hoja de Mezcla de DJ (9.0) terminó', false, e && e.stack || e); }
  };
  // 9.0 · el motor de verdad: se graba lo que sale por el altavoz y se escucha aquí. Cada canción de prueba es una nota (220 Hz,
  // 277 Hz…), así que se sabe cuándo suena cada una, si hay hueco entre ellas y si algún cambio da un chasquido.
  // ===== 9.0 beta 2 · Mientras el móvil carga, Nova escucha tu música, también con Órbita cerrada (Noche.kt)
  const noche = async () => {
    log('\n== Nova escucha tu música mientras el móvil carga');
    const ID = 9001; const S = async () => (((await js(NI).catch(() => null)) || {}).nueve || {}).noche || {};
    const pedido = () => new RegExp('JOB #[^\\n]*/' + ID + '[ :]').test(sh(`dumpsys jobscheduler ${PKG}`)); const corre = () => /Active jobs:[\s\S]*OrbitaNoche/.test(sh(`dumpsys jobscheduler ${PKG}`).split(/Pending queue|Concurrency:/)[0]) || /OrbitaNoche/.test(sh(`dumpsys activity services ${PKG}`));
    try {
      await despeja(); sh('dumpsys battery unplug'); await U('anaOlvida'); await sleep(2500); const s0 = await S();
      check('9.0 beta 2: si queda música por escuchar, Órbita pide a Android que avise cuando el móvil esté cargando', s0.faltan >= 4 && pedido(), JSON.stringify(s0) + ' ' + sh(`dumpsys jobscheduler ${PKG}`).split('\n').filter(x => /OrbitaNoche|CHARGING/.test(x)).slice(0, 4).join(' | '));
      // cerrada del todo (sin fuerza: a la fuerza, Android quita también lo pedido)
      if (playing()) { sh('input keyevent KEYCODE_MEDIA_PAUSE'); await sleep(1500); }
      sh('input keyevent KEYCODE_HOME'); await sleep(2500); for (let k = 0; k < 6 && alive(); k++) { sh(`am ${k < 2 ? 'kill' : 'stop-app'} ${PKG}`); await sleep(2500); } const cerrada = !alive();   // (si acaba de sonar algo, su servicio la tiene viva: «stop-app» lo para y deja lo pedido)
      sh('dumpsys battery set ac 1'); sh('dumpsys battery set status 2'); sh('dumpsys battery set level 95'); await sleep(1500); const r = sh(`cmd jobscheduler run -f ${PKG} ${ID}`).trim(); await sleep(4000); const sola = alive() && corre();
      const t0 = Date.now(); while (Date.now() - t0 < 240000 && corre()) await sleep(4000); const sg = Math.round((Date.now() - t0) / 1000);
      sh(`am start -n ${PKG}/.MainActivity`); await sleep(6000); await cdpConnect(); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 40000); const s1 = await S();
      check('9.0 beta 2: con Órbita cerrada y el móvil cargando, Nova escucha las canciones que faltan, sin abrir ninguna pantalla', cerrada && sola && s1.sola === true && s1.hechas >= s0.faltan && s1.faltan === 0, JSON.stringify({ cerrada, sola, r, sg, s1 }));
      check('9.0 beta 2: cuando ya las ha escuchado todas, no pide nada más', !pedido(), sh(`dumpsys jobscheduler ${PKG}`).split('\n').filter(x => /OrbitaNoche/.test(x)).slice(0, 3).join(' | '));
    } catch (e) { check('9.0 beta 2: la escucha mientras carga termina sin errores', false, e && e.stack || e); }
    sh('dumpsys battery reset');
  };
  // ================= 9.0 beta 5 · Música, Listas, el reproductor, la cola, Buscar y Tú, nuevos =================
  // (con toques, arrastres y teclado de verdad. Al final entran cincuenta canciones más, cada una con su portada de 1400 puntos: al deslizar van saliendo y entre todas nunca ocupan más de lo suyo)
  const apartados = async () => {
    log('\n== 9.0 beta 5 · Música, Listas, el reproductor, la cola y Buscar');
    const S = async () => (await js(NI).catch(() => null)) || {}, espera = (c, ms = 10000) => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(${c});`, ms), atras = async () => { sh('input keyevent KEYCODE_BACK'); await sleep(1400); };
    const va = async view => { await despeja(); await U('tab', { view }); const ok = await espera(`s.screen === '${view}'`); await sleep(1300); return ok; };
    // (la coge por su asa, la lleva hasta pasar la otra y la suelta)
    const arrastra = async (de, a, foto) => {
      const x = medio(await sitio9(de)), y = medio(await sitio9(a)); if (!x || !y) return false;
      const z = y[1] + (y[1] > x[1] ? 30 : -30), n = 8; sh(`input motionevent DOWN ${x[0]} ${x[1]}`); await sleep(350);
      for (let k = 1; k <= n; k++) { sh(`input motionevent MOVE ${x[0]} ${Math.round(x[1] + (z - x[1]) * k / n)}`); await sleep(120); }
      await sleep(900); shot(foto); sh(`input motionevent UP ${x[0]} ${z}`); await sleep(1800); return true;
    };
    const para = async () => { if ((await S()).playing) { await U('toggle'); await espera('!s.playing', 4000); } };
    try {
      const s0 = await S(), ids = (s0.nueve || {}).ids || {}, dn = s0.dens || 2.625, SEIS = songs.map(x => x[0]), de = l => l.map(t => ids[t]), nombres = q => (q || []).map(i => (Object.entries(ids).find(e => e[1] === i) || [i])[0]);
      if (SEIS.some(t => !ids[t])) { check('9.0 beta 5: están las canciones de la prueba', false, JSON.stringify(ids)); return; }
      await para();

      // ---- Música: las canciones a la vista nada más entrar; quién las canta, sus discos, el orden y la lupa
      await U('pref', { filter: 'all', sort: 'recent' }); await va('biblioteca'); await espera('s.covers >= 2', 8000); await sleep(1500); shot('ap-musica');
      const m0 = await S(), R0 = m0.rects || {}, barra = (R0['bar-cancion'] || R0['bar-track'] || R0['tab-inicio'] || [0, 2300])[1], vistas = Object.keys(R0).filter(k => /^mus-\d+$/.test(k) && seVe(R0[k]) && R0[k][1] + R0[k][3] <= barra + 4);
      check('9.0 beta 5: en «Música» las canciones están a la vista nada más entrar (seis por lo menos, sin deslizar), con sus portadas', vistas.length >= 6 && SEIS.every(t => (m0.musica.filas || []).slice(0, SEIS.length).includes(t)) && m0.covers >= 2, JSON.stringify({ vistas, barra, musica: m0.musica, covers: m0.covers }));
      const a0 = await toca('mus-artists'); await espera(`s.musica.ver === 'artists' && s.musica.montones.includes('Kora')`); await sleep(1500); shot('ap-artistas'); const kora = ((await S()).musica.montones || []).indexOf('Kora');
      const a1 = await toca('mus-a-' + kora); await espera(`s.musica.abierto.join() === 'artista:Kora'`); await sleep(1500); shot('ap-artista'); const mA = (await S()).musica;
      const a2 = await toca('monton-disco'); await espera('s.musica.abierto.length === 2'); await sleep(1500); shot('ap-disco'); const mD = (await S()).musica;
      await atras(); const mB = (await S()).musica, a3 = await toca('monton-toca'); await espera('s.playing'); await sleep(900); const sA = await S(); shot('ap-artista-suena');
      check('9.0 beta 5: un artista enseña sus canciones y su disco, «atrás» vuelve del disco a él y sus canciones se ponen de una vez', a0 && a1 && a2 && a3 && mA.dentro.length === 2 && ['Luz de las siete', 'Pulso'].every(t => mA.dentro.includes(t)) && mD.abierto.join() === 'artista:Kora,disco:Amanecer' && mD.dentro.length === 2 && mB.abierto.join() === 'artista:Kora' && sA.playing === true && nombres(sA.queue).join() === mA.dentro.join(),
        JSON.stringify({ toques: [a0, a1, a2, a3], mA, mD, atras: mB.abierto, cola: nombres(sA.queue) }));
      await para(); await despeja(); await toca('mus-all'); await espera(`s.musica.ver === 'all'`); await sleep(1300);
      const rO = await sitio9('mus-orden'), o1 = await toca('mus-orden'); await sleep(1200); shot('ap-orden'); if (rO) tap(rO[0] + rO[2] - 70 * dn, rO[1] + 126 * dn);
      const o2 = await espera(`s.musica.orden === 'title'`, 5000); await sleep(1200); shot('ap-orden-titulo'); const porTitulo = [...new Set(((await S()).musica.filas || []).filter(t => SEIS.includes(t)))];   // (dos de las de muestra se llaman igual)
     
      check('9.0 beta 5: el orden se elige en su lista desplegable («Título»)', o1 && o2 && porTitulo.join() === [...SEIS].sort((a, b) => a.localeCompare(b, 'es')).join(), JSON.stringify({ rO, o1, o2, porTitulo })); await U('pref', { sort: 'recent' }); await sleep(900);
      const u1 = await toca('mus-lupa'); await espera('s.musica.lupa === true', 5000); await sleep(1500); await escribe('fraos', 'musica.q'); const u2 = await espera(`s.musica.q === 'fraos' && s.musica.filas.join() === 'Faros'`, 8000); await sleep(900); shot('ap-lupa'); const uM = (await S()).musica;
      await sinTeclado('en la lupa de Música'); await atras(); const uF = (await S()); check('9.0 beta 5: la lupa de «Música» encuentra aunque se escriba mal («fraos»), y «atrás» la cierra', u1 && u2 && uF.musica.lupa === false && uF.screen === 'biblioteca', JSON.stringify({ u1, u2, q: uM.q, filas: uM.filas, lupa: uF.musica.lupa, pantalla: uF.screen }));

      // ---- Listas: una nueva con sus canciones; cambiarla (mover, quitar y el nombre), ponerla desde su portada y borrarla
      await va('listas'); shot('ap-listas'); const l0 = (await S()).listas, n1 = await toca('lis-mas'); await espera(`s.wins.includes('nuevalista')`); await sleep(1800); shot('ap-lista-nueva');
      const n2 = await toca('nueva-idea-0'); await espera(`s.wins.includes('sumar')`); await sleep(1800); const el = []; for (const i of [0, 1, 2]) { el.push(await toca('sumar-' + i)); await sleep(600); } shot('ap-lista-elige');
      const n3 = await toca('sumar-listo'); await espera(`!s.wins.includes('sumar') && s.musica.dentro.length === 3`); await sleep(1500); shot('ap-lista'); const sL = await S(), d = sL.musica.dentro || [], nombre = ((sL.musica.abierto || [])[0] || '').replace('lista:', '');
      check('9.0 beta 5: una lista nueva se crea y se llena en tres toques', n1 && n2 && el.every(Boolean) && n3 && d.length === 3 && !!nombre && !(l0.tuyas || []).includes(nombre) && (sL.listas.tuyas || []).includes(nombre), JSON.stringify({ antes: l0, toques: [n1, n2, el, n3], abierta: sL.musica.abierto, dentro: d, tuyas: sL.listas.tuyas }));
      const e1 = await toca('monton-edita'); await sleep(1200); const e2 = await arrastra('monton-asa-0', 'monton-asa-2', 'ap-lista-llevando'), dM = (await S()).musica.dentro, e3 = await toca('monton-quita-0'); await sleep(1500); const dQ = (await S()).musica.dentro;
      const e4 = await toca('monton-nombre'); await sleep(1500); sh('input keyevent KEYCODE_MOVE_END'); sh('input text %sDos'); await sleep(900); shot('ap-lista-edita'); const e5 = await toca('monton-listo'); await sleep(1500); await sinTeclado('al cambiar el nombre'); const sE = await S(), otro = nombre + ' Dos';
      check('9.0 beta 5: una lista se cambia ahí mismo: se mueve con el asa, se quita con la cruz y se le cambia el nombre', e1 && e2 && e3 && e4 && e5 && dM.join() === [d[1], d[2], d[0]].join() && dQ.join() === [d[2], d[0]].join() && (sE.listas.tuyas || []).includes(otro) && !(sE.listas.tuyas || []).includes(nombre), JSON.stringify({ toques: [e1, e2, e3, e4, e5], d, dM, dQ, tuyas: sE.listas.tuyas }));
      await despeja(); await sleep(900); const k = ((await S()).listas.tuyas || []).indexOf(otro), g1 = await toca(`lis-${k}-pon`); await espera('s.playing'); await sleep(1500); shot('ap-listas-suena'); const sG = await S(); await para();
      check('9.0 beta 5: una lista se pone desde su portada, sin abrirla', g1 && sG.playing === true && nombres(sG.queue).join() === dQ.join() && /^lista:/.test(sG.listas.suena || '') && !(sG.wins || []).includes('monton'), JSON.stringify({ k, g1, cola: nombres(sG.queue), suena: sG.listas.suena, wins: sG.wins }));
      const b0 = await toca('lis-' + k); await espera('s.musica.abierto.length === 1'); await sleep(1300); await toca('monton-edita'); await sleep(900); const b1 = await toca('monton-borra'); await sleep(900); const aun = (await S()).listas.tuyas || [], b2 = await toca('monton-borra', 2000); await espera(`!s.wins.includes('monton')`, 6000); await sleep(900); const sB = await S();
      check('9.0 beta 5: borrar una lista pide tocarlo dos veces', b0 && b1 && b2 && aun.includes(otro) && !(sB.listas.tuyas || []).includes(otro) && !(sB.wins || []).includes('monton'), JSON.stringify({ toques: [b0, b1, b2], aun, tuyas: sB.listas.tuyas, wins: sB.wins }));

      // ---- el reproductor: todo a la vista sin deslizar; la cola, la letra en su sitio y la velocidad
      await U('playIds', { ids: de(SEIS) }); await espera('s.playing'); await U('np-open'); await espera('s.npP > .99'); await sleep(2800); shot('ap-reproductor'); await para();
      const sN = await S(), RN = sN.rects || {}, MANDOS = ['np-close', 'np-more', 'np-titulo', 'np-like', 'np-portada', 'np-seek', 'np-aleatorio', 'np-prev', 'np-toggle', 'np-next', 'np-repetir', 'np-letra', 'np-parecidas', 'np-dormir', 'np-cola'], fuera = MANDOS.filter(x => !seVe(RN[x]));
      check('9.0 beta 5: el reproductor cabe entero sin deslizar: la portada, los mandos, sus botones con nombre y lo que viene', fuera.length === 0 && RN['np-portada'][3] > 500 && RN['np-toggle'][1] < RN['np-letra'][1] && RN['np-letra'][1] < RN['np-cola'][1], JSON.stringify({ fuera, rects: Object.fromEntries(MANDOS.map(x => [x, RN[x]])) }));
      const c1 = await toca('np-cola'); await espera(`s.wins.includes('cola')`); await sleep(1800); shot('ap-cola'); const q0 = (await S()).queue || [], c2 = await arrastra('cola-asa-0', 'cola-asa-2', 'ap-cola-llevando'), q1 = (await S()).queue || [], c3 = await toca('cola-quita-0'); await sleep(1500); const sQ = await S(), q2 = sQ.queue || [];
      check('9.0 beta 5: en la cola se mueve con el asa y se quita con la cruz, y la que suena sigue siendo la misma', c1 && c2 && c3 && q0.length === 6 && nombres(q1).join() === nombres([q0[0], q0[2], q0[3], q0[1], q0[4], q0[5]]).join() && nombres(q2).join() === nombres([q0[0], q0[3], q0[1], q0[4], q0[5]]).join() && sQ.now === q0[0] && sQ.qi === 0, JSON.stringify({ toques: [c1, c2, c3], q0: nombres(q0), q1: nombres(q1), q2: nombres(q2), now: nombres([sQ.now]) }));
      const c4 = await toca('cola-guarda'); await espera(`s.wins.includes('monton') && !s.wins.includes('cola')`); await sleep(1800); shot('ap-cola-guardada'); const sC = await S(); await sinTeclado('al guardar la cola'); await toca('monton-borra'); await sleep(900); await toca('monton-borra', 2000); await espera(`!s.wins.includes('monton')`, 6000); await sleep(900);
      const c5 = await toca('np-cola'); await espera(`s.wins.includes('cola')`); await sleep(1500); const c6 = await toca('cola-vacia'); await sleep(900); const aunQ = ((await S()).queue || []).length, c7 = await toca('cola-vacia', 2000); await sleep(1500); shot('ap-cola-vacia'); const sV = await S();
      check('9.0 beta 5: la cola se guarda como lista tuya, y se vacía tocándolo dos veces', c4 && (sC.musica.abierto || []).length === 1 && /^lista:/.test(sC.musica.abierto[0]) && sC.musica.dentro.join() === nombres(q2).join() && c5 && c6 && c7 && aunQ === 5 && (sV.queue || []).length === 1 && sV.now === q0[0], JSON.stringify({ toques: [c4, c5, c6, c7], abierta: sC.musica.abierto, dentro: sC.musica.dentro, aunQ, queda: nombres(sV.queue) })); await despeja();
      // (la línea que se canta, un poco por encima de la mitad de su sitio)
      await U('playIds', { ids: de(['Faros', 'Pulso']) }); await espera('s.playing'); await U('lyTest'); await espera('s.ly.open && s.ly.synced'); await para(); await U('seek', { pos: 6.5 }); await espera('s.ly.idx === 3', 8000); await sleep(2500); shot('ap-letra'); const sY = await S(), cL = (sY.rects || {}).letra, vL = (sY.rects || {})['letra-va'], alto = cL && vL ? (vL[1] + vL[3] / 2 - cL[1]) / cL[3] : -1;
      check('9.0 beta 5: la línea que se canta queda en medio de la letra, no abajo', sY.ly.idx === 3 && alto > .3 && alto < .56 && seVe(vL), JSON.stringify({ ly: sY.ly, cL, vL, alto: Math.round(alto * 100) / 100 }));
      const v1 = await toca('np-more'); await espera(`s.wins.includes('more')`); await sleep(1300); shot('ap-menu'); const v2 = await delMenu('menu-speed'); await sleep(1200); shot('ap-menu-velocidad'); const v3 = await delMenu('speed-1.25'); await espera('s.speed === 1.25', 5000); const sp1 = (await S()).speed; await U('winClose', { id: 'more' }); await espera(`!s.wins.includes('more')`, 5000); await sleep(1300); shot('ap-reproductor-velocidad');
      const v4 = await toca('np-velocidad'); await espera(`s.wins.includes('speed')`, 5000); await sleep(1300); shot('ap-velocidad'); const v5 = await toca('speed-1.0'); await espera('s.speed === 1', 5000); const sp2 = (await S()).speed;
      check('9.0 beta 5: la velocidad se cambia en los tres puntos y, mientras no es la normal, se ve en el reproductor y se toca ahí', v1 && v2 && v3 && sp1 === 1.25 && v4 && v5 && sp2 === 1, JSON.stringify({ toques: [v1, v2, v3, v4, v5], sp1, sp2 })); await despeja();

      // ---- Buscar: lo tuyo al momento, por su nombre, por quién la canta y por un trozo de su letra; los géneros de radio
      await va('buscar'); shot('ap-buscar'); const f1 = await toca('busca-campo'); await sleep(1800); shot('ap-buscar-escribe'); await escribe('luz', 'buscar.q'); const f2 = await espera(`s.buscar.q === 'luz' && s.buscar.filas.includes('Luz de las siete')`, 8000); await sleep(1800); shot('ap-buscar-luz'); const bL = (await S()).buscar;
      // (y al llegar lo de fuera, el campo sigue siendo el mismo: el teclado no se va y se puede seguir)
      const te0 = await espera(`![-1, -2].includes(s.buscar.online) && ![-1, -2].includes(s.buscar.emisoras)`, 20000); await sleep(1500); const sTe = await S(); sh('input text %sde'); const te1 = await espera(`s.buscar.q === 'luz de'`, 30000); await sleep(1500); const sTe2 = await S(); shot('ap-buscar-luz-de');
      check('9.0 beta 5: mientras se escribe en «Buscar», el teclado no se cierra solo al llegar lo de fuera', te0 && sTe.buscar.foco === true && sTe.teclado === true && te1 && sTe2.buscar.q === 'luz de' && sTe2.buscar.foco === true && sTe2.teclado === true, JSON.stringify({ te0, te1, antes: [sTe.buscar.q, sTe.buscar.foco, sTe.teclado, sTe.buscar.online, sTe.buscar.emisoras], luego: [sTe2.buscar.q, sTe2.buscar.foco, sTe2.teclado] }));
      await U('buscarEscribe', { q: 'tercera' }); await espera('s.buscar.versos.length > 0', 10000); await sinTeclado('buscando'); await sleep(900); shot('ap-buscar-verso'); const bV = (await S()).buscar, f3 = await toca('busca-v-0'); await espera('s.playing', 6000); const sU = await S();
      check('9.0 beta 5: «Buscar» encuentra lo tuyo mientras se escribe, también por un trozo de su letra, y la pone desde ese verso', f1 && f2 && (bV.versos || [])[0] === 'Tercera' && f3 && sU.playing === true && sU.now === ids.Faros && sU.barPos > 2.2 && sU.barPos < 20, JSON.stringify({ toques: [f1, f2, f3], luz: bL.filas, versos: bV.versos, now: nombres([sU.now]), pos: sU.barPos })); await U('playIds', { ids: de(['Faros']) }); await espera(`s.now === '${ids.Faros}'`, 6000); await U('lyOff'); await para();
      await despeja(); await U('tab', { view: 'buscar' }); await U('buscarEscribe', { q: 'kora' }); await espera(`s.buscar.montones[0] === 'artista:Kora'`, 8000); await sleep(1500); shot('ap-buscar-kora'); const f4 = await toca('busca-m-0'); await espera(`s.musica.abierto.join() === 'artista:Kora'`, 6000); const sK = await S(); await despeja();
      const f5 = await toca('busca-borra'); await sleep(1200); await sinTeclado('al borrar'); if ((await S()).buscar.activa) await atras(); const sX = await S(); shot('ap-buscar-fuera'); const f6 = await toca('busca-g-rock'); await espera(`s.wins.includes('genero')`, 6000); await sleep(4000); shot('ap-buscar-genero'); const sR = await S(); await despeja();
      check('9.0 beta 5: en «Buscar», quien canta va delante y abre todo lo suyo; borrar y «atrás» vuelven a las radios, y un género abre las suyas', f4 && (sK.musica.abierto || []).join() === 'artista:Kora' && f5 && sX.buscar.q === '' && sX.buscar.activa === false && sX.screen === 'buscar' && f6 && (sR.wins || []).includes('genero') && sR.buscar.rTag === 'rock', JSON.stringify({ toques: [f4, f5, f6], abierto: sK.musica.abierto, fuera: { q: sX.buscar.q, activa: sX.buscar.activa, pantalla: sX.screen }, genero: { wins: sR.wins, tag: sR.buscar.rTag, radios: sR.buscar.radios, err: sR.buscar.rErr } }));

      // ---- un vídeo de YouTube con una hoja encima: la hoja lo tapa, y al cerrarla vuelve (sin internet no hay vídeo que mirar)
      await va('buscar'); await U('buscarRun', { q: 'https://youtu.be/aqz-KE-bpKQ' }); const y0 = await espera(`s.mode === 3 && s.wins.includes('np') && s.npP > .99`, 15000); await sleep(9000); const fY = shot('ap-video'), sY0 = await S(); await U('buscarGenero', { id: '' }); await espera(`s.wins.includes('genero')`, 6000); await sleep(3500); const fH = shot('ap-video-hoja'), sY1 = await S(); await U('winClose', { id: 'genero' }); await espera(`!s.wins.includes('genero')`, 6000); await sleep(2000); const fZ = shot('ap-video-otra-vez'), sY2 = await S();
      const nY = (sY0.rects || {})['np-portada'] || null; log('  el vídeo: ' + JSON.stringify({ y0, antes: sY0.yt, encima: sY1.yt, luego: sY2.yt, sitio: nY, fotos: [fY, fH, fZ].map(x => variaFranja(x, 260, 700)) }));
      check('9.0 beta 5: con un vídeo de YouTube puesto, lo que se abre encima va por delante del vídeo, y al cerrarlo el vídeo vuelve', !y0 || ((sY0.yt || {}).debajo === false && (sY1.yt || {}).debajo === true && (sY2.yt || {}).debajo === false) , JSON.stringify({ y0, antes: sY0.yt, encima: sY1.yt, luego: sY2.yt }));
      await U('playIds', { ids: de(['Faros']) }); await espera('s.mode !== 3', 6000); await para(); await despeja();

      // ---- una discoteca de verdad: cincuenta más, cada una de un color y con una portada de 1400 puntos (casi 8 MB cada una si se guardaran enteras), y una canción que sí existe, para traer su letra
      const N = 50, color = i => { const h = i * 137.5 % 360 / 60, x = 1 - Math.abs(h % 2 - 1), [r, g, b] = [[1, x, 0], [x, 1, 0], [0, 1, x], [0, x, 1], [x, 0, 1], [1, 0, x]][Math.floor(h)]; return [r, g, b].map(v => Math.round(40 + 190 * v)); }, dos = i => String(i).padStart(2, '0');
      fs.rmSync('musica/muchas', { recursive: true, force: true }); fs.mkdirSync('musica/muchas', { recursive: true });
      const conPortada = (c, titulo, artista, album, sale) => {
        execSync(`ffmpeg -loglevel error -y -f lavfi -i "color=c=0x${c.map(v => v.toString(16).padStart(2, '0')).join('')}:s=1400x1400" -frames:v 1 -q:v 3 musica/portada.jpg`);
        execSync(`ffmpeg -loglevel error -y -i musica/c2.mp3 -i musica/portada.jpg -map 0:a -map 1:v -c copy -id3v2_version 3 -metadata title="${titulo}" -metadata artist="${artista}" -metadata album="${album}" -metadata:s:v title="Album cover" -metadata:s:v comment="Cover (front)" -disposition:v attached_pic ${sale}`);
      };
      for (let i = 0; i < N; i++) conPortada(color(i), 'Prueba ' + dos(i), 'Los Cincuenta', 'Color ' + dos(i), `musica/muchas/m${dos(i)}.mp3`);
      // (y una que Órbita ve cuando aún se está copiando: sin nombre, sin duración y sin portada. Al acabar de copiarse tiene que ser la de verdad)
      const VERDE = [40, 196, 106], escanea = async () => { sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(3000); await U('dev', { act: 'sync' }); await espera('!s.musica.buscando', 15000); await sleep(900); };
      conPortada(VERDE, 'Llega a medias', 'La Que Llega', 'Copiando', 'musica/llega.mp3'); fs.writeFileSync('musica/llega-medias.mp3', fs.readFileSync('musica/llega.mp3').subarray(0, 5000));
      await U('pref', { filter: 'all', sort: 'recent' }); await va('biblioteca'); adb('push musica/llega-medias.mp3 /sdcard/Music/llega.mp3'); await escanea(); const p1 = await S(), hayA = (p1.musica.filas || []).includes('llega');
      adb('push musica/llega.mp3 /sdcard/Music/llega.mp3'); let p2 = {}; for (let q = 0; q < 4; q++) { await escanea(); p2 = await S(); if ((p2.musica.filas || []).includes('Llega a medias')) break; }
      const iL = (p2.musica.filas || []).indexOf('Llega a medias'); let cL2 = [0, 0, 0]; for (let q = 0; q < 5 && iL >= 0; q++) { await sleep(1800); const rL = ((await S()).rects || {})['mus-' + iL]; if (!seVe(rL)) continue; cL2 = pngLee(shot('ap-llega-a-medias')).at(Math.round(rL[0] + 45 * dn), Math.round(rL[1] + rL[3] / 2)); if (VERDE.every((v, i) => Math.abs(v - cL2[i]) < 30)) break; }
      check('9.0 beta 5: una canción que Órbita ve a medio copiar tiene su nombre, su duración y su portada en cuanto acaba de copiarse', hayA && iL >= 0 && !(p2.musica.filas || []).includes('llega') && p2.musica.n === p1.musica.n && p2.musica.seg - p1.musica.seg > 30 && VERDE.every((v, i) => Math.abs(v - cL2[i]) < 30), JSON.stringify({ hayA, antes: [p1.musica.n, p1.musica.seg, (p1.musica.filas || []).slice(0, 3)], luego: [p2.musica.n, p2.musica.seg, (p2.musica.filas || []).slice(0, 3)], iL, color: cL2 }));
      execSync(`ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=330:duration=213" -ac 1 -ar 22050 -b:a 32k -metadata title="Never Gonna Give You Up" -metadata artist="Rick Astley" -metadata album="Whenever You Need Somebody" musica/muchas/mr.mp3`);
      adb('push musica/muchas/. /sdcard/Music/', { timeout: 240000 }); sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(4000); await U('dev', { act: 'sync' });
      let hay = false; for (let q = 0; q < 6 && !hay; q++) { hay = await espera(`!s.musica.buscando && s.musica.delMovil >= ${SEIS.length + N + 2}`, 15000); if (!hay) { sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(3000); await U('dev', { act: 'sync' }); } }
      await U('pref', { filter: 'all', sort: 'title' }); await va('biblioteca'); await sleep(2500); shot('ap-muchas'); sh(`dumpsys gfxinfo ${PKG} reset`); const cuanto = [];
      for (let q = 0; q < 5; q++) { for (let j = 0; j < 3; j++) { sh('input swipe 540 1750 540 650 160'); await sleep(300); } const x = await S(); cuanto.push([x.covers, Math.round(x.coversMb * 10) / 10]); } log('  al deslizar por 57 canciones con portada: ' + gfx());
      // (las que se ven, cada una con el color de SU portada, mirado cerca de una esquina: en medio va la letra de las que no la tienen, o las barras de la que suena,
      //  que además lleva un velo por encima, por si un deslizamiento le ha llegado a la app como un toque. Tardan lo que tarden, pero al final tienen que estar todas)
      let sM = {}, pinta = [], bien = [], miradas = 0, desde = -1; const primera = 'Prueba 00';
      for (; miradas < 4 && (!pinta.length || bien.length < pinta.length); miradas++) {
        await sleep(4500); sM = await S(); const foto = pngLee(shot('ap-muchas-abajo')), RM = sM.rects || {}; desde = (sM.musica.filas || []).indexOf(primera);
        pinta = Object.keys(RM).filter(x => /^mus-\d+$/.test(x) && seVe(RM[x]) && RM[x][1] > 420 && RM[x][1] + RM[x][3] <= barra).map(x => [+x.slice(4) - desde, foto.at(Math.round(RM[x][0] + 28 * dn), Math.round(RM[x][1] + RM[x][3] / 2 - 17 * dn))]).filter(([k]) => desde >= 0 && k >= 0 && k < N);
        bien = pinta.filter(([k, c]) => { const suya = color(k), velo = sM.barTitle === 'Prueba ' + dos(k) ? .48 : 1; return suya.every((v, i) => Math.abs(v * velo - c[i]) < 26); });
      }
      check('9.0 beta 5: con cincuenta canciones más, al deslizar «Música» salen todas las portadas que se ven, sin pasar de la memoria que tienen', hay && pinta.length >= 4 && bien.length === pinta.length && sM.coversMb > 0 && cuanto.every(([, mb]) => mb <= sM.coversTope + .1) && sM.coversMb <= sM.coversTope + .1, JSON.stringify({ hay, delMovil: sM.musica.delMovil, cuanto, covers: sM.covers, mb: sM.coversMb, tope: sM.coversTope, pinta, bien: bien.length, miradas, suena: sM.barTitle }));
      // (en grande, la de la canción que suena de verdad: su número va en el título)
      await sleep(300); const nueva = await toca('mus-' + ((bien[0] || pinta[0] || [0])[0] + Math.max(0, desde))); await espera('s.playing', 6000); await U('np-open'); await espera('s.npP > .99'); await sleep(3500); const fP = shot('ap-portada-grande'), sP = await S(), rP = (sP.rects || {})['np-portada'], cP = rP ? pngLee(fP).at(...medio(rP)) : [0, 0, 0], cual = (String(sP.barTitle || '').match(/^Prueba (\d\d)$/) || [])[1], quiere = cual ? color(+cual) : [0, 0, 0]; await para(); await despeja();
      check('9.0 beta 5: la portada grande del reproductor sale entera y es la de la canción', nueva && !!cual && !!rP && cP.every((v, i) => Math.abs(v - quiere[i]) < 30), JSON.stringify({ rP, cP, quiere, now: sP.barTitle }));
      // (las letras que faltan, de LRCLIB: la que existe llega con sus versos y luego se la encuentra por uno de ellos)
      await U('playIds', { ids: de(['Faros']) }); await para(); await despeja(); await U('tab', { view: 'buscar' }); await U('buscarEscribe', { q: 'never gonna' }); await sleep(1500); await U('buscarTab', { tab: 'letras' }); await sleep(2500); shot('ap-letras-faltan'); const t1 = await toca('busca-cosecha'), l1 = (await S()).buscar.letras;
      const fin = await espera(`/He traído|No he encontrado letras|No puedo conectar/.test(s.toast || '')`, 170000), sT = await S(); await sleep(1500); shot('ap-letras-traidas'); const l2 = await S(); log('  las letras: ' + JSON.stringify({ t1, l1, fin, dice: sT.toast, letras: l2.buscar.letras, versos: (l2.buscar.versos || []).length }));
      if (/No puedo conectar/.test(sT.toast || '')) log('  (LRCLIB no contesta ahora: Órbita lo dice, y las letras se quedan para otro rato)'); else check('9.0 beta 5: «Traerlas ahora» busca las letras que faltan, y la canción aparece por uno de sus versos', t1 && fin && /He traído/.test(sT.toast || '') && l2.buscar.letras > l1 && (l2.buscar.versos || []).length > 0, JSON.stringify({ t1, fin, dice: sT.toast, antes: l1, letras: l2.buscar.letras, versos: (l2.buscar.versos || []).length }));
      await U('buscarEscribe', { q: '' }); await U('pref', { sort: 'recent' }); await U('tab', { view: 'inicio' }); await sleep(900);
      check('9.0 beta 5: sin cierres por error en los apartados nuevos', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('9.0 beta 5: la prueba de los apartados nuevos termina sin errores', false, e && e.stack || e); }
  };
  // 9.0 · el repaso final: lo que ha cambiado de cara, tocado de verdad. La mezcla que se le pide a Nova, la conversación, la bienvenida, el
  //  despertador, el visualizador a pantalla completa, «Tu año», «Para ti hoy» entero y los avisos de Inicio (con el permiso de la música quitado y dado).
  const repaso = async () => {
    log('\n== 9.0 · el repaso final');
    const S = async () => (await js(NI).catch(() => null)) || {}, H = async () => (await js(`return await Capacitor.Plugins.OrbitaUi.natHome();`).catch(() => null)) || {};
    const espera = (c, ms = 10000) => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(${c});`, ms), atras = async () => { sh('input keyevent KEYCODE_BACK'); await sleep(1600); };
    const va = async view => { await despeja(); await U('tab', { view }); const ok = await espera(`s.screen === '${view}'`); await sleep(1300); return ok; }, calla = async () => { if ((await S()).playing) { await U('toggle'); await espera('!s.playing', 4000); } };
    const abre = async () => { startW(); await cdpConnect(); const ok = await espera('s.ready === true', 120000); await sleep(2500); await espera(`(s.estreno || {}).fase === ''`, 30000); await U('winClose', { id: 'news' }); await U('winClose', { id: 'onb' }); await sleep(1200); return ok; };
    const cierra = async () => { sh(`am force-stop ${PKG}`); await sleep(1800); };
    // (con el teclado a la vista, lo que tapa del botón o del campo [id], en puntos de la pantalla: [0, …], nada; [-1], no se sabe)
    const alto = +((sh('wm size').match(/(\d+)x(\d+)/) || [])[2] || 0), tapado = (s, id) => { const r = (s.rects || {})[id]; return !r || !s.ime ? [-1] : [Math.max(0, Math.round(r[1] + r[3] - (alto - s.ime))), Math.round(r[1] + r[3]), alto - s.ime]; }; let tapaB = [-1];
    try {
      await calla(); await U('mascota', { on: true }); const s0 = await S(), ids = (s0.nueve || {}).ids || {}, SEIS = songs.map(x => x[0]), de = l => l.map(t => ids[t]);
      if (SEIS.some(t => !ids[t])) { check('9.0 repaso: están las canciones de la prueba', false, JSON.stringify(ids)); return; }

      // ---- dos meses de escuchas, con la app cerrada: para «Tu año» y para que «Para ti hoy» tenga qué proponer
      const DIA = 864e5, ya = Date.now(), ev = [], art = Object.fromEntries(songs.map(x => [x[0], x[1]])), cat = [...Array(60)].map((_, i) => ({ id: 'r' + i, t: 'Canción ' + i, a: 'Artista ' + i % 17 }));
      const una = (at, x, k) => { const d = new Date(at), corta = k % 9 === 4; ev.push({ ts: Math.round(at), id: x.id, sec: corta ? 9 : 170 + k % 60, pct: corta ? .05 : 1, skip: corta, hour: d.getHours(), dow: d.getDay(), src: k % 4 ? 'library' : 'radio', title: x.t, artist: x.a, net: false, con: 'auriculares' }); };
      for (let d = 60, k = 0; d >= 1; d--) { let h = ya - d * DIA - 3 * 3.6e6; for (const t of [SEIS[0], SEIS[0], SEIS[d % 6], SEIS[(d * 2) % 6]]) { una(h, { id: ids[t], t, a: art[t] }, k++); h += 24e4; } for (let q = 0; q < 9; q++) { una(h, cat[(d * 7 + q * q) % 60], k++); h += 24e4; } }
      await cierra(); const puesto = bd.pon({ kv: { recapSeen: 0, recapHintOff: 0, onboarded: true, devWelcomeDone: true }, ev }); log('  lo puesto: ' + ev.length + ' escuchas · ' + puesto.slice(0, 120)); await abre(); await espera('s.memoria.completo === true', 60000);

      // ---- el aviso fino de Inicio (en diciembre y enero, el de «Tu año») y «Tu año», con el dedo: sigue, vuelve y se para
      await U('tab', { view: 'inicio' }); await sleep(2500); shot('rep-inicio'); const ban = (((await H()).top || {}).ban || []).map(b => b.b), toca9 = ban.some(b => /en Órbita ya está listo/.test(b)); log('  los avisos de Inicio: ' + JSON.stringify(ban));
      if (toca9) await toca('aviso-si'); else await U('recapOpen');
      const y0 = await espera('s.rc.open && s.rc.n >= 5', 8000); await U('recapGo', { i: 3 }); await espera('s.rc.i === 3', 4000); tap(150, 1300); const y1 = await espera('s.rc.i === 2', 5000); tap(940, 1300); const y2 = await espera('s.rc.i === 3', 5000);
      sh('input motionevent DOWN 540 1300'); await sleep(1500); const p0 = ((await S()).rc || {}).i; await sleep(12000); const p1 = ((await S()).rc || {}).i; sh('input motionevent UP 540 1300'); await sleep(500); const p2 = ((await S()).rc || {}).i;
      check('9.0 repaso: «Tu año» se abre (desde su aviso, si toca), tocando a los lados sigue y vuelve, y con el dedo puesto se para', y0 && y1 && y2 && p0 === p1 && p2 === p0, JSON.stringify({ ban, toca9, y0, y1, y2, p: [p0, p1, p2] }));
      const nR = ((await S()).rc || {}).n || 0; for (let i = 0; i < nR; i++) { await U('recapGo', { i }); await sleep(i === nR - 1 ? 5000 : 3200); shot('rep-anio-' + String(i).padStart(2, '0')); }
      await espera('s.rc.img', 15000); const c1 = await toca('rec-comparte'); await sleep(4000); const arriba = sh('dumpsys activity activities | grep -m1 topResumedActivity'); shot('rep-anio-comparte'); await atras(); const c2 = await espera('s.rc.open', 6000), c3 = await toca('rec-guarda'), c4 = await espera(`/Imagen guardada/.test(s.toast || '')`, 10000); shot('rep-anio-guarda');
      check('9.0 repaso: la imagen de «Tu año» se comparte desde la hoja del móvil y se guarda', c1 && /[Cc]hooser|[Rr]esolver/.test(arriba) && c2 && c3 && c4, JSON.stringify({ c1, arriba: arriba.trim().slice(0, 140), c2, c3, c4, dice: (await S()).toast })); await U('recapClose'); await sleep(1200); await calla();
      { const b2 = (((await H()).top || {}).ban || []).map(b => b.b); check('9.0 repaso: visto «Tu año», su aviso ya no sale en Inicio', !b2.some(b => /en Órbita ya está listo/.test(b)), JSON.stringify(b2)); }

      // ---- «Para ti hoy», entero: lo que prepara, con sus porqués, y se pone desde ahí
      await va('inicio'); await U('hojaAbre', { id: 'parati' }); await espera(`s.wins.includes('parati')`); await sleep(2500); shot('rep-parati'); const fu = (await H()).fundas || [], una9 = fu.find(f => (f.son || []).length > 1) || {}, RP = (await S()).rects || {}, q1 = await toca('hoy-' + una9.id), q2 = await espera('s.playing', 8000); await sleep(1500); shot('rep-parati-suena');
      for (let k = 1; k <= 2; k++) { sh('input swipe 540 1800 540 700 500'); await sleep(1600); shot('rep-parati-' + k); }
      check('9.0 repaso: «Para ti hoy» entero enseña todo lo preparado y se pone tocándolo', fu.length >= 3 && seVe(RP['hoy-' + una9.id]) && q1 && q2 && ((await S()).wins || []).includes('parati'), JSON.stringify({ fundas: fu.map(f => [f.id, f.t, (f.son || []).length]), una9: una9.id, q1, q2 })); await calla();

      // ---- «Que la haga Nova», desde una lista nueva: se le escribe con el teclado y sale la mezcla (antes se abría una hoja sin dónde pedir)
      await va('listas'); const a1 = await toca('lis-mas'); await espera(`s.wins.includes('nuevalista')`); await sleep(1800); shot('rep-lista-nueva'); const a2 = await toca('nueva-nova'), a3 = await espera(`s.wins[s.wins.length - 1] === 'mezcla'`, 8000); await sleep(2200); shot('rep-mezcla-pide');
      const a4 = await toca('mezcla-texto'); await espera('s.teclado', 8000); await sleep(1200); const a5 = await escribe('una hora de fiesta', 'nueve.escribe.mezcla'); await sleep(600); shot('rep-mezcla-escribe'); const tapaM = tapado(await S(), 'mezcla-pide'); const a6 = await toca('mezcla-mic'); let hM = {};
      for (let k = 0; k < 40; k++) { hM = (await H()).mezcla || {}; if (hM.pide === 'una hora de fiesta' && !hM.busy && hM.n > 0) break; await sleep(800); }
      await sleep(2000); shot('rep-mezcla-hecha'); const a7 = await toca('mezcla-toca'), a8 = await espera(`s.playing && s.source === 'mix'`, 8000); await sleep(900); shot('rep-mezcla-suena'); const a9 = await toca('mezcla-guarda'), a10 = await espera(`s.listas.tuyas.includes(${JSON.stringify(hM.name || '?')})`, 6000);
      check('9.0 repaso: «Que la haga Nova» deja pedirle la lista escribiendo; la hace, se pone y se guarda con las tuyas', a1 && a2 && a3 && a4 && a5 && a6 && hM.pide === 'una hora de fiesta' && hM.n >= 2 && a7 && a8 && a9 && a10 && tapaM[0] === 0, JSON.stringify({ toques: [a1, a2, a3, a4, a5, a6, a7, a8, a9, a10], mezcla: hM, tapaM })); await calla();

      // ---- la conversación: escribir, que conteste, borrarla (preguntando) y las órdenes de cantar
      await va('inicio'); const b1 = await toca('inicio-frase'), b2 = await espera(`s.screen === 'chat'`, 6000); await sleep(1500); if (((await S()).chatUi || 0) < 2) { await U('chatSend', { text: 'hola' }); await espera('s.chatUi >= 2', 15000); await sleep(1500); } shot('rep-chat');
      const b3 = await toca('chat-borra'); await sleep(1200); shot('rep-chat-borra'); const b4 = await toca('chat-borra-no'); await sleep(900); const n1 = (await S()).chatUi, b5 = await toca('chat-borra'); await sleep(900); const b6 = await toca('chat-borra-si'), b7 = await espera('s.chatUi === 0', 6000); await sleep(2200); shot('rep-chat-vacia');
      const b8 = await toca('chat-texto'); await espera('s.teclado', 8000); await sleep(1200); const b9 = await escribe('cuentame un chiste', 'nueve.escribe.chat'); await sleep(500); shot('rep-chat-escribe'); const tapaC = tapado(await S(), 'chat-pide'); const b10 = await toca('chat-mic'), b11 = await espera('s.chatUi >= 2', 20000); await sleep(1800); shot('rep-chat-contesta'); await sinTeclado('en la conversación');
      check('9.0 repaso: la conversación se abre tocando lo que dice Nova, se borra preguntando antes, y se le escribe con el teclado', b1 && b2 && b3 && b4 && n1 >= 2 && b5 && b6 && b7 && b8 && b9 && b10 && b11 && tapaC[0] === 0 && (await S()).screen === 'chat', JSON.stringify({ toques: [b1, b2, b3, b4, b5, b6, b7, b8, b9, b10, b11], n1, tapaC, chat: (await S()).chat }));
      await espera('!s.speaking', 20000); await U('chatSend', { text: 'karaoke' }); const k1 = await espera(`s.screen === 'karaoke'`, 9000); await sleep(1500); shot('rep-karaoke'); await U('playIds', { ids: de(['Faros', 'Pulso']) }); await espera('s.playing'); await calla(); await U('tab', { view: 'chat' }); await espera(`s.screen === 'chat'`); await U('chatSend', { text: 'quiero cantar esta' }); const k2 = await espera(`s.wins.includes('karaoke')`, 9000); await sleep(2500); shot('rep-karaoke-esta');
      await U('karaokeCerrar'); await sleep(1500); await despeja(); await U('tab', { view: 'chat' }); await espera(`s.screen === 'chat'`); await U('chatSend', { text: 'pon la letra' }); const k3 = await espera(`s.wins.includes('np') && s.ly.open`, 9000);
      check('9.0 repaso: «karaoke» abre su apartado, «quiero cantar esta» la canta y «pon la letra» sigue abriendo la letra', k1 && k2 && k3, JSON.stringify({ k1, k2, k3, wins: (await S()).wins, ly: (await S()).ly })); await U('lyOff'); await calla(); await despeja();

      // ---- el visualizador a pantalla completa: un toque lo deja solo; donde estaba un botón ya no hay nada; «atrás» cierra primero sus ajustes
      await U('playIds', { ids: de(SEIS) }); await espera('s.playing'); await U('vizFull'); await espera(`s.wins.includes('viz')`); await sleep(4000); shot('rep-visual'); const rA = medio(((await S()).rects || {})['vizg-ajustes']) || [990, 200]; tap(540, 1000); const v1 = await espera('s.nueve.vizg.oculta === true', 6000); await sleep(2000); shot('rep-visual-solo');
      tap(...rA); const v2 = await espera('s.nueve.vizg.oculta === false', 6000), v3 = ((await S()).nueve || {}).vizg || {}; await sleep(1200); const v4 = await toca('vizg-ajustes') && await espera('s.nueve.vizg.panel === true', 6000); await sleep(1800); shot('rep-visual-ajustes'); await atras(); const sV = await S(); await atras(); const v5 = await espera(`!s.wins.includes('viz')`, 5000);
      check('9.0 repaso: el visualizador se queda solo al tocarlo, sus botones escondidos no responden y «atrás» cierra primero sus ajustes', v1 && v2 && v3.panel === false && v4 && ((sV.nueve || {}).vizg || {}).panel === false && (sV.wins || []).includes('viz') && v5, JSON.stringify({ v1, v2, v3, v4, luego: (sV.nueve || {}).vizg, wins: sV.wins, v5 })); await calla(); await despeja();

      // ---- la bienvenida, paso a paso (desde Ajustes), y el despertador (con «Probar ahora»)
      await ajusta('app', 'ver.bienvenida'); const w0 = await tapText('Ver la bienvenida', 300) && await espera(`s.wins.includes('onb') && s.nueve.onb === 'hola'`, 8000), pasos = []; await sleep(3500); shot('rep-bienvenida-1-hola');
      for (const [i, k] of ['musica', 'gustos', 'dj', 'listo'].entries()) {
        if (k === 'dj') { await toca('onb-g-0'); await sleep(500); await toca('onb-g-3'); await sleep(1200); shot('rep-bienvenida-3-elegidos'); }
        pasos.push(await toca('onb-sigue') && await espera(`s.nueve.onb === '${k}'`, 8000)); await sleep(3500); shot(`rep-bienvenida-${i + 2}-${k}`);
        if (k === 'dj') { await toca('onb-nombre'); await espera('s.teclado', 8000); await sleep(1500); shot('rep-bienvenida-4-teclado'); tapaB = tapado(await S(), 'onb-sigue'); await sinTeclado('en la bienvenida'); await sleep(900); }
      }
      await atras(); const w1 = ((await S()).nueve || {}).onb; await toca('onb-sigue'); await espera(`s.nueve.onb === 'listo'`, 6000); await sleep(1200); const w2 = await toca('onb-otro') && await espera(`!s.wins.includes('onb') && s.screen === 'inicio'`, 8000);
      check('9.0 repaso: la bienvenida va paso a paso, «atrás» vuelve al de antes y al acabar se queda en Inicio', w0 && pasos.length === 4 && pasos.every(Boolean) && w1 === 'dj' && w2 && tapaB[0] === 0, JSON.stringify({ w0, pasos, w1, w2, tapaB, wins: (await S()).wins })); await espera('!s.speaking', 20000);
      await ajusta('des', 'suena.prueba'); const d1 = await tapText('Probar ahora', 300) && await espera(`s.wins.includes('alarm')`, 8000); await espera('s.playing', 9000); await sleep(4000); const fD = shot('rep-despertador'), sD = await S(), RD = sD.rects || {}, rH = RD['despierta-hora'], hora = rH ? horaEntera(fD, rH[1], rH[1] + rH[3]) : { ok: false };
      const tres = ['despierta-pospone', 'despierta-arriba', 'despierta-apaga'].map(x => RD[x]); await atras(); const d2 = ((await S()).wins || []).includes('alarm'), d3 = await toca('despierta-apaga') && await espera(`!s.wins.includes('alarm')`, 6000), d4 = await espera('!s.playing', 8000);
      check('9.0 repaso: el despertador enseña la hora entera y sus tres botones, «atrás» no lo quita y «Apagar la música» la apaga', d1 && hora.ok && tres.every(seVe) && d2 && d3 && d4, JSON.stringify({ d1, hora, tres, d2, d3, d4 }));

      // ---- guardar una canción muy larga: su aviso, encima de la barra (es un momento: solo la foto)
      try {
        execSync('ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=180:duration=900" -ac 2 -ar 48000 -metadata title="Muy larga" musica/larga.wav'); await va('inicio'); sh('mkdir -p /sdcard/Download'); adb('push musica/larga.wav /sdcard/Download/larga.wav', { timeout: 240000 }); sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(5000);
        const iL = (sh('content query --uri content://media/external/audio/media --projection _id:title').match(/_id=(\d+), title=(?:Muy larga|larga)(?:\s|$)/) || [])[1]; log('  la larga: ' + iL);
        if (iL) { sh(`am start -a android.intent.action.SEND -t audio/x-wav --eu android.intent.extra.STREAM content://media/external/audio/media/${iL} --grant-read-uri-permission -n ${PKG}/.MainActivity`); for (let k = 1; k <= 4; k++) { await sleep(350); shot('rep-guardando-' + k); } log('  guardándola: ' + JSON.stringify((await S()).wins)); }
        sh('rm -f /sdcard/Download/larga.wav'); await sleep(4000);
      } catch (e) { log('  (la canción larga: ' + e + ')'); }

      // ---- Android le quita el permiso de la música (lo hace con las apps que llevan meses sin abrirse): las canciones siguen en la lista, pero no suenan.
      //  Lo dicen Inicio y Música. Dado desde fuera, Órbita lo nota al volver; tocando una canción (o el botón del aviso), sale la hoja del móvil
      const quita = async () => { sh(`pm revoke ${PKG} android.permission.READ_MEDIA_AUDIO`); await sleep(2000); await cierra(); await abre(); await U('tab', { view: 'inicio' }); await sleep(3500); };
      await quita(); shot('rep-aviso-musica'); const m0 = await S(), hP = ((await H()).top || {}).ban || [], g0 = hP.some(b => /ya no puede abrir tu música/.test(b.b)) && seVe((m0.rects || {})['aviso-si']) && (m0.musica || {}).permiso !== 'granted' && (m0.musica || {}).delMovil >= songs.length;
      await U('tab', { view: 'biblioteca' }); await espera(`s.screen === 'biblioteca'`); await sleep(1800); shot('rep-aviso-en-musica'); const gM = seVe(((await S()).rects || {})['mus-aviso']) && ((await S()).musica || {}).aviso === 'conecta'; await U('tab', { view: 'inicio' }); await sleep(1500);
      sh('input keyevent KEYCODE_HOME'); await sleep(2000); sh(`pm grant ${PKG} android.permission.READ_MEDIA_AUDIO`); const tG = Date.now(); startW(); const g1 = await espera(`s.musica.permiso === 'granted' && s.musica.delMovil >= ${songs.length}`, 25000), seg = Math.round((Date.now() - tG) / 100) / 10; await sleep(1500); const g2 = !(((await H()).top || {}).ban || []).some(b => /ya no puede abrir/.test(b.b)); shot('rep-aviso-dado');
      check('9.0 repaso: si Android le quita el permiso, lo dicen Inicio y Música; si se da desde los ajustes del móvil, al volver la música ya está y el aviso se va', g0 && gM && g1 && g2, JSON.stringify({ g0, gM, antes: m0.musica, avisos: hP.map(b => b.b), g1, seg, g2, luego: (await S()).musica }));
      const hoja = () => /permissioncontroller/i.test(sh('dumpsys activity activities | grep -m1 topResumedActivity')); await quita(); const j1 = await toca('aviso-si'); await sleep(3500); const j2 = hoja(); shot('rep-aviso-permiso'); await atras(); await sleep(1500);
      await U('playIds', { ids: de(['Faros', 'Pulso']) }); await sleep(5000); const j3 = hoja(), j4 = !(await S()).playing; shot('rep-permiso-al-tocar'); const j5 = await tapText('Allow', 2500), j6 = await espera(`s.musica.permiso === 'granted' && s.musica.delMovil >= ${songs.length}`, 25000); await U('playIds', { ids: de(['Faros', 'Pulso']) }); const j7 = await espera('s.playing', 10000);
      check('9.0 repaso: sin permiso, «Dar acceso» y tocar una canción abren la hoja del móvil, no pasa de canción en canción y, al darlo, suena', j1 && j2 && j3 && j4 && j5 && j6 && j7, JSON.stringify({ j: [j1, j2, j3, j4, j5, j6, j7], musica: (await S()).musica, toast: (await S()).toast })); await calla();
      check('9.0 repaso: sin cierres por error', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('9.0 repaso: la prueba termina sin errores', false, e && e.stack || e); }
  };
  // 9.0 · el repaso final: las canciones que dejan de estar, las que vuelven y las que cambian de número. Borrar la que suena; una de la cola que ya no está en
  //  el móvil; las que vuelven (Android les da otro número); todas con el número cambiado, como en otro móvil con los datos de este; y abrir sin la última que sonó.
  const ausentes = async () => {
    log('\n== 9.0 · las que faltan y las que vuelven');
    const S = async () => (await js(NI).catch(() => null)) || {}, espera = (c, ms = 10000) => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(${c});`, ms), ids = async () => ((await S()).nueve || {}).ids || {};
    const calla = async () => { if ((await S()).playing) { await U('toggle'); await espera('!s.playing', 5000); } }, cierra = async () => { sh(`am force-stop ${PKG}`); await sleep(1800); }, escanea = async () => { sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(2500); };
    const abre = async () => { startW(); await cdpConnect(); const ok = await espera('s.ready === true', 120000); await sleep(2500); await espera(`(s.estreno || {}).fase === ''`, 30000); await U('winClose', { id: 'news' }); await sleep(1200); return ok; };
    const mira9 = async () => { await escanea(); await U('dev', { act: 'sync' }); await sleep(700); return espera('!s.musica.buscando', 20000); }, suena9 = (id, ms = 12000) => espera(`s.now === ${JSON.stringify(id)} && s.playing && s.pos && s.pos.pos > .8`, ms);
    // (los números que Android tiene ahora mismo para cada una, y lo que Órbita guarda de ella)
    const SEIS = songs.map(x => x[0]), RARA = 'Viernes 23:59', MIA = 'Viernes de madrugada', enMovil = () => Object.fromEntries([...sh('content query --uri content://media/external/audio/media --projection _id:title').matchAll(/_id=(\d+), title=([^\r\n]*)/g)].map(m => [m[2].trim(), 'dev:' + m[1]]).filter(([t]) => SEIS.includes(t)));
    const guardado = () => { const d = bd.lee(), m = enMovil(); return { d, m, r: t => JSON.parse(d.rec['tracks/' + m[t]] || '{}'), lista: () => (JSON.parse(d.rec['playlists/paus9'] || '{}').trackIds || []).map(i => (Object.entries(m).find(x => x[1] === i) || [i])[0]).join('|'), nota: () => d.kv['karNota:' + m.Pulso] }; };
    const VIAJE = ['Faros', 'Pulso', RARA].join('|'), comoEstaba = g => { const p = g.r('Pulso'), v = g.r(RARA); return { bien: p.liked === true && p.plays >= 41 && v.title === MIA && v.edited === true && v.plays >= 7 && g.lista() === VIAJE && g.nota() === '88', pulso: [p.id, p.liked, p.plays], viernes: [v.id, v.title, v.plays], lista: g.lista(), nota: g.nota() }; };
    try {
      await calla(); await despeja(); await mira9(); await cierra(); let g = guardado(); if (SEIS.some(t => !g.m[t] || !g.r(t).id)) { check('9.0 repaso: están las canciones de la prueba', false, JSON.stringify(g.m)); await abre(); return; }
      const con = (t, x) => ['tracks', g.m[t], { ...g.r(t), ...x }]; log('  lo puesto: ' + bd.pon({ kv: { ['karNota:' + g.m.Pulso]: 88, session: null }, rec: [con('Pulso', { liked: true, plays: 41 }), con(RARA, { title: MIA, edited: true, plays: 7 }), ['playlists', 'paus9', { id: 'paus9', name: 'El viaje', description: '', trackIds: VIAJE.split('|').map(t => g.m[t]), createdAt: Date.now() }]] }).slice(0, 60));
      await abre(); let i = await ids();

      // ---- borrar la que suena y, en pausa, la de después: entra la siguiente y el botón de play sigue respondiendo
      await U('playIds', { ids: ['Luz de las siete', 'Domingo', 'Faros', 'Marea lenta'].map(t => i[t]) }); const a0 = await suena9(i['Luz de las siete']); await U('del', { id: i['Luz de las siete'] }); const a1 = await suena9(i.Domingo); await U('toggle'); const a2 = await espera('!s.playing', 5000); await sleep(1200);
      await U('del', { id: i.Domingo }); const a3 = await espera(`s.now === '${i.Faros}' && !s.playing`, 6000); await sleep(1500); await U('toggle'); const a4 = await suena9(i.Faros), sA = await S();
      check('9.0 repaso: si borras la que suena entra la siguiente, y en pausa el botón de play sigue respondiendo', a0 && a1 && a2 && a3 && a4 && sA.queue.length === 2, JSON.stringify({ a: [a0, a1, a2, a3, a4], cola: sA.queue })); await calla();
      await U('hojaAbre', { id: 'traer' }); await espera(`s.wins.includes('traer')`); await sleep(2000); shot('aus-traer'); const b1 = await toca('traer-quitadas'), b2 = await espera(`s.nueve.ids['Luz de las siete'] && s.nueve.ids.Domingo`, 20000); await sleep(1500); shot('aus-recuperadas'); const b3 = !((await S()).rects || {})['traer-quitadas']; await despeja();
      check('9.0 repaso: las que quitas de Órbita se pueden recuperar', b1 && b2 && b3, JSON.stringify({ b1, b2, b3 }));

      // ---- una de la cola ya no está en el móvil: sale de la cola y la música sigue. Si Órbita aún no lo sabe y se va a ella, lo dice y pasa a la siguiente
      i = await ids(); const P = i.Pulso, V = i[MIA]; await U('playIds', { ids: [i.Faros, P, i['Marea lenta'], V, i['Luz de las siete']] }); const c0 = await suena9(i.Faros); sh('rm -f /sdcard/Music/c3.mp3'); const c1 = await mira9(), sC = await S(); await sleep(500); shot('aus-falta-una');
      await U('test-seek', { pos: 36 }); const c2 = await suena9(i['Marea lenta'], 20000); sh('rm -f /sdcard/Music/c5.mp3'); await U('q-jump', { i: (await S()).queue.indexOf(V) }); const c3 = await espera(`/No consigo abrir/.test(s.toast || '')`, 9000); shot('aus-no-se-abre'); const c4 = await suena9(i['Luz de las siete'], 20000), c5 = await espera(`!s.queue.includes('${V}')`, 25000), sD = await S();
      check('9.0 repaso: una canción que ya no está en el móvil sale de la cola sin parar la música; y si se va a ella, se dice y suena la siguiente', c0 && c1 && sC.playing && sC.now === i.Faros && !sC.queue.includes(P) && sC.queue.length === 4 && c2 && c3 && c4 && c5 && sD.playing, JSON.stringify({ c: [c0, c1, c2, c3, c4, c5], cola: sC.queue, luego: sD.queue, now: sD.now })); await calla();

      // ---- vuelven (Android les pone otro número): con su corazón, sus veces, su nombre, su nota del karaoke y su sitio en la lista
      for (const c of ['c3', 'c5']) adb(`push musica/${c}.mp3 /sdcard/Music/${c}.mp3`); let e1 = false; for (let q = 0; q < 6 && !e1; q++) { await mira9(); e1 = await espera(`s.nueve.ids.Pulso && s.nueve.ids['${MIA}']`, 5000); } const dice = (await S()).toast; await U('tab', { view: 'listas' }); await sleep(2500); shot('aus-listas'); await cierra(); g = guardado(); const vE = comoEstaba(g);
      check('9.0 repaso: si vuelven, están como las dejaste: favorita, veces, nombre, nota del karaoke y su sitio en tus listas', e1 && vE.bien, JSON.stringify({ e1, dice, antes: [P, V], ahora: [g.m.Pulso, g.m[RARA]], ...vE }));

      // ---- todas con el número de otra (otro móvil con todo lo de este): cada cosa vuelve a su canción, también lo escuchado
      const viejo = Object.fromEntries(SEIS.map((t, k) => [g.m[t], g.m[SEIS[(k + 1) % 6]]])), hace = Date.now() - 3 * 864e5, oida = (t, n) => ({ ts: hace + n * 24e4 + (t === 'Pulso' ? 0 : 36e5), id: viejo[g.m[t]], sec: 180, pct: 1, skip: false, hour: 12, dow: 3, src: 'prueba9', title: t, artist: 'x', net: false });
      bd.pon({ kv: { ['karNota:' + g.m.Pulso]: 11, ['karNota:' + viejo[g.m.Pulso]]: 88, session: null, daily: null }, ev: [...[0, 1, 2, 3, 4].map(n => oida('Pulso', n)), ...[0, 1, 2].map(n => oida('Faros', n))],
        rec: [...SEIS.map(t => { const b = viejo[g.m[t]]; return ['tracks', b, { ...g.r(t), id: b, uri: 'content://media/external/audio/media/' + b.slice(4) }]; }), ['playlists', 'paus9', { id: 'paus9', name: 'El viaje', description: '', trackIds: VIAJE.split('|').map(t => viejo[g.m[t]]), createdAt: Date.now() }]] });
      const f0 = await abre(), f1 = await espera(SEIS.map(t => `s.nueve.ids[${JSON.stringify(t === RARA ? MIA : t)}] === '${g.m[t]}'`).join(' && '), 40000); await sleep(4000); await U('tab', { view: 'biblioteca' }); await espera(`s.screen === 'biblioteca'`); await sleep(2500); shot('aus-numeros-musica'); await U('playIds', { ids: [g.m.Pulso] }); const f2 = await suena9(g.m.Pulso); await sleep(1200); shot('aus-numeros-suena'); await calla(); await cierra();
      const g2 = guardado(), vF = comoEstaba(g2), oidas = JSON.parse(bd.py(`print(json.dumps([json.loads(v) for (v,) in d.execute("SELECT v FROM ev WHERE json_extract(v, '$.src') = 'prueba9'")]))`, bd.trae())), malas = oidas.filter(e => e.id !== g2.m[e.title]), titulos = SEIS.map(t => [t, g2.r(t).title, g2.r(t).liked === true]);
      check('9.0 repaso: con todos los números cambiados, cada canción recupera lo suyo: favorita, nombre, nota, listas y lo escuchado', f0 && f1 && f2 && vF.bien && oidas.length === 8 && malas.length === 0 && titulos.every(([t, x, l]) => x === (t === RARA ? MIA : t) && l === !!g.r(t).liked), JSON.stringify({ f: [f0, f1, f2], ...vF, titulos, oidas: oidas.length, malas: malas.slice(0, 3) }));

      // ---- la última que sonó ya no está al abrir: no se pone a sonar nada solo, y el botón de play pone la siguiente
      await abre(); i = await ids(); await U('playIds', { ids: [i.Pulso, i.Faros, i.Domingo] }); const h0 = await suena9(i.Pulso); await sleep(3000); await calla(); await sleep(2500); await cierra(); sh('rm -f /sdcard/Music/c3.mp3'); await escanea(); const h1 = await abre(); await espera('!s.musica.buscando', 15000); await sleep(5000); const sH = await S(); shot('aus-sin-la-ultima');
      await U('toggle'); const h2 = await espera(`s.playing && s.now && s.now !== '${i.Pulso}'`, 12000); check('9.0 repaso: si la última que sonó ya no está al abrir, no suena nada solo y el botón de play pone la siguiente', h0 && h1 && !sH.playing && sH.now !== i.Pulso && h2, JSON.stringify({ h: [h0, h1, h2], now: sH.now, cola: sH.queue, suena: sH.playing, toast: sH.toast })); await calla();
      check('9.0 repaso: sin cierres por error con canciones que faltan y vuelven', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('9.0 repaso: la prueba de las que faltan termina sin errores', false, e && e.stack || e); }
    // (todo como estaba: las seis en el móvil)
    await lleva(); for (let q = 0; q < 5; q++) { await mira9(); if (await espera(`s.musica.delMovil >= ${songs.length}`, 5000)) break; } await U('winClose', { id: 'traer' });
  };
  // 9.0 · aguantar lo que nadie hace a propósito: la letra y la pantalla del móvil más grandes, tumbada, sin internet, sin memoria, con Android
  //  cerrándola por detrás y, al final, un buen rato de toques al azar (cada semilla, los mismos). Con fotos de cada pantalla: lo que no cabe, se ve.
  const resiste = async () => {
    log('\n== 9.0 · aguantar');
    const S = async () => (await js(NI).catch(() => null)) || {}, espera = (c, ms = 10000) => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return !!(${c});`, ms);
    const TODAS = ['inicio', 'buscar', 'biblioteca', 'karaoke', 'listas', 'tu', 'ajustes', 'chat'], recorre = async (n, l = TODAS) => { for (const v of l) { await U('tab', { view: v }); await espera(`s.screen === '${v}'`, 8000); await sleep(2300); shot(`res-${n}-${v}`); } };
    const vuelve = async () => { await sleep(3500); startW(); await cdpConnect(); const ok = await espera('s.ready === true', 90000); await sleep(3000); await U('winClose', { id: 'news' }); await sleep(900); return ok; }, calla = async () => { if ((await S()).playing) { await U('toggle'); await espera('!s.playing', 4000); } };
    // (las ventanas que ocupan la pantalla entera, una detrás de otra)
    const ventanas = async (n, l) => { for (const id of l) { if (id === 'onb') { await ajusta('app', 'ver.bienvenida'); await tapText('Ver la bienvenida', 300); } else await U('hojaAbre', { id }); if (!await espera(`s.wins.includes('${id}')`, 7000)) { log(`  (no se ha abierto «${id}»)`); continue; } await sleep(2600); shot(`res-${n}-${id}`); await U('winClose', { id }); await espera(`!s.wins.includes('${id}')`, 5000); await sleep(700); } };
    const HOJAS = ['parati', 'mezcla', 'mezcladj', 'remix', 'more', 'cola', 'sleep', 'speed', 'nuevalista', 'traer', 'saber', 'onb'], accel = sh('settings get system accelerometer_rotation').trim();
    try {
      const ids = Object.values(((await S()).nueve || {}).ids || {}).slice(0, 6), mal = [];
      const suena = async n => { await U('playIds', { ids }); await espera('s.playing'); await U('np-open'); await espera('s.npP > .99', 8000); await sleep(3000); shot(`res-${n}-reproductor`); await U('np-close'); await espera('s.npP < .01', 6000); await calla(); };
      for (const [n, pon, quita] of [['letra', 'settings put system font_scale 1.3', 'settings put system font_scale 1.0'], ['grande', 'wm density 500', 'wm density reset'], ['tumbado', 'settings put system accelerometer_rotation 0; settings put system user_rotation 1', 'settings put system user_rotation 0']]) {
        await despeja(); sh(pon); const ok = await vuelve(); await recorre(n); await suena(n); await ventanas(n, HOJAS); const c = crashes(); if (!ok || c) mal.push(n); sh(quita); await vuelve(); if (c) break;
      }
      if (/^[01]$/.test(accel)) sh('settings put system accelerometer_rotation ' + accel);
      check('9.0 aguantar: con la letra del móvil grande, la pantalla ampliada y tumbada, todas las pantallas se abren sin cerrarse', mal.length === 0 && crashes() === 0, JSON.stringify(mal) + ' ' + crashText().slice(0, 1200));

      // ---- sin internet: Inicio, Buscar (también buscando) y un género de radio lo dicen y siguen
      await despeja(); sh('svc wifi disable; svc data disable'); await sleep(4000); await recorre('sinred', ['inicio', 'buscar']); await U('buscarRun', { q: 'rosalia' }); await sleep(5000); shot('res-sinred-buscando'); await U('buscarEscribe', { q: '' }); await U('buscarGenero', { id: '' }); await sleep(5000); shot('res-sinred-genero'); await despeja(); await U('hojaAbre', { id: 'parati' }); await sleep(2500); shot('res-sinred-parati'); await despeja();
      sh('svc wifi enable; svc data enable'); await sleep(6000); check('9.0 aguantar: sin internet no se cierra nada', crashes() === 0 && (await S()).ready === true, crashText().slice(0, 1200));

      // ---- Android la cierra por detrás (o le pide memoria): al volver, la misma canción y la misma cola, y sigue por donde iba
      await U('playIds', { ids }); await espera('s.playing'); await U('next'); await espera(`s.now === ${JSON.stringify(ids[1])}`); await sleep(12000); await calla(); await sleep(2500); const a = await S(); sh('input keyevent KEYCODE_HOME'); await sleep(2500);
      for (const x of ['RUNNING_CRITICAL', 'UI_HIDDEN', 'COMPLETE']) { sh(`am send-trim-memory ${PKG} ${x}`); await sleep(700); }
      const pid0 = sh(`pidof ${PKG}`).trim(); startW(); await sleep(3500); const t1 = await S(); shot('res-memoria'); sh('input keyevent KEYCODE_HOME'); await sleep(2000); sh(`su 0 kill -9 ${pid0}`); await sleep(2500); const murio = sh(`pidof ${PKG}`).trim() !== pid0; await vuelve(); const b = await S(); shot('res-revive'); await U('toggle'); const sigue = await espera(`s.playing && s.barPos >= ${Math.max(0, (a.barPos || 0) - 4)}`, 12000), c = await S(); await calla();
      check('9.0 aguantar: si Android la cierra por detrás, al volver están la misma canción y la misma cola, y sigue por donde iba', t1.now === a.now && murio && b.now === a.now && JSON.stringify(b.queue) === JSON.stringify(a.queue) && sigue && c.now === a.now && c.barPos < (a.barPos || 0) + 20, JSON.stringify({ murio, now: [a.now, t1.now, b.now, c.now], cola: [(a.queue || []).length, (b.queue || []).length], pos: [a.barPos, b.barPos, c.barPos] }));

      // ---- de noche y de día (el sistema cambia de claro a oscuro con ella abierta), y los tres modos de Órbita
      for (const m of ['yes', 'no']) { sh('cmd uimode night ' + m); await sleep(2500); } for (const m of ['claro', 'negro']) { await U('estiloModo', { v: m }); await sleep(2000); await recorre(m, ['inicio', 'chat', 'listas']); await ventanas(m, ['parati', 'mezcla', 'saber']); } await U('pref', { key: 'lkMode', v: 'oscuro' }); await sleep(1500);
      check('9.0 aguantar: cambiar de claro a oscuro con ella abierta no la cierra', crashes() === 0, crashText().slice(0, 1200));

      // ---- toques al azar
      const monos = [];
      for (const semilla of [11, 23, 37, 58]) {
        await despeja(); await U('tab', { view: 'inicio' }); await sleep(1500); const t0 = Date.now();
        const out = adb(`shell monkey -p ${PKG} -s ${semilla} --throttle 80 --pct-touch 60 --pct-motion 28 --pct-majornav 4 --pct-appswitch 3 --pct-rotation 2 --pct-pinchzoom 3 --pct-syskeys 0 --pct-nav 0 --pct-trackball 0 --pct-anyevent 0 --pct-flip 0 --ignore-security-exceptions --ignore-timeouts --monitor-native-crashes -v 1200`, { timeout: 560000 });
        fs.writeFileSync(`${OUT}/mono-${semilla}.txt`, out); shot('res-mono-' + semilla); const cayo = crashes(), ev = +((out.match(/Events injected: (\d+)/) || [])[1] || -1); sh('settings put system user_rotation 0'); await vuelve(); const s = await S();
        monos.push({ semilla, ev, s: Math.round((Date.now() - t0) / 1000), cayo, viva: s.ready === true, mb: pss(), pantalla: s.screen, wins: s.wins, anr: (adb('logcat -d -v brief').match(/ANR in io\.github\.orbita/g) || []).length }); log('  al azar: ' + JSON.stringify(monos[monos.length - 1])); if (cayo) break;
      }
      check('9.0 aguantar: cuatro mil toques al azar no la cierran', monos.length === 4 && monos.every(m => !m.cayo && m.viva && m.ev >= 1000), JSON.stringify(monos) + ' ' + crashText().slice(0, 2500));
    } catch (e) { check('9.0 aguantar: la prueba termina sin errores', false, e && e.stack || e); }
    sh('settings put system font_scale 1.0; wm density reset; settings put system user_rotation 0; svc wifi enable; svc data enable; cmd uimode night no');
  };
  // 9.0 beta 3 · la memoria sin límite: tres años de escuchas puestos en su base con la app cerrada, como si la hubiera usado todo ese
  //  tiempo. Mil doscientas canciones que ya no están en el móvil, con gustos que van cambiando, y las ocho que sí, cada una con su
  //  historia: dos del coche, dos de julio y agosto, y cuatro que no paraba de poner hace un año y ha dejado.
  const memoria = async () => {
    log('\n== 9.0 beta 3 · la memoria sin límite');
    const S = async () => (await js(NI).catch(() => null)) || {}, DIA = 864e5, REL = 'pruebas-antes/nueva-release.apk';
    const para = async () => { sh(`am force-stop ${PKG}`); await sleep(1800); };
    const abre = async () => { const t = Date.now(); startW(); await cdpConnect(); return await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 120000) ? Date.now() - t : 999999; };
    const completa = () => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.memoria.completo === true && s.memoria.tardo.propone > 0;`, 180000);
    // le dice algo a Nova y espera lo que conteste
    const dile = async (text, ms = 45000) => {
      const n = await js(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return JSON.stringify(s.chat || []);`); await U('chatSend', { text });
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(), c = s.chat || [], i = c.map(m => m.who === 'me' ? m.text : '').lastIndexOf(${JSON.stringify(text)}); return s.libreta.idle === true && i >= 0 && JSON.stringify(c) !== ${JSON.stringify(n)} && c.slice(i + 1).some(m => m.who === 'nova');`, ms);
      const s = await S(), c = s.chat || [], i = c.map(m => m.who === 'me' ? m.text : '').lastIndexOf(text); return { t: c.slice(i + 1).filter(m => m.who === 'nova').map(m => m.text).join(' · '), s };
    };
    // (dos canciones más, solo para esta parte)
    const mis = [...songs, ['Andén 3', 'Nadia Vela', 'Andenes', 233], ['Lámpara de escritorio', 'Nadia Vela', 'Andenes', 311]], repasa = () => sh('content call --uri content://media --method scan_volume --arg external_primary');
    const lasDeMas = mis.map((_, i) => `c${i + 1}.mp3`).slice(songs.length);
    try {
      await despeja();
      mis.slice(songs.length).forEach(([t, a, al, f], i) => execSync(`ffmpeg -loglevel error -y -f lavfi -i "sine=frequency=${f}:duration=40" -ac 2 -ar 44100 -b:a 128k -metadata title="${t}" -metadata artist="${a}" -metadata album="${al}" musica/${lasDeMas[i]}`));
      for (let k = 0; k < 8 && inStore() < mis.length; k++) { for (const c of lasDeMas) adb(`push musica/${c} /sdcard/Music/${c}`); repasa(); await sleep(3000); }
      if (fs.existsSync(REL)) { adb(`uninstall ${PKG}`); const i = adb(`install -r -g ${REL}`, { timeout: 240000 }); grants(); if (!/Success/.test(i)) { check('9.0 beta 3: la compilada como la que se publica se instala', false, i.trim().split('\n').pop()); return; } await abre(); await U('winClose', { id: 'onb' }); }
      else log('  (sin la compilada como la que se publica: con la de pruebas)');
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return Object.keys((s.nueve || {}).ids || {}).length >= ${mis.length};`, 90000); await U('winClose', { id: 'news' }); await U('mascota', { on: false }); await sleep(2500);
      const ids = ((await S()).nueve || {}).ids || {}, art = Object.fromEntries(mis.map(s => [s[0], s[1]]));
      // (Android intenta adivinar cómo está escrito cada nombre y, si lleva solo un acento, a veces falla: «LÃ¡mpara de escritorio»)
      const deAndroid = sh('content query --uri content://media/external/audio/media --projection title').split('\n').map(l => (l.match(/title=(.*?)\s*$/) || [])[1]).filter(Boolean), rotas = deAndroid.filter(t => /[ÂÃ]/.test(t)); log('  así las lee Android: ' + JSON.stringify(deAndroid));
      if (rotas.length) check('9.0 beta 3: los nombres con acentos que Android lee mal, en Órbita salen bien', mis.every(s => ids[s[0]]) && !Object.keys(ids).some(t => /[ÂÃ]/.test(t)), JSON.stringify({ rotas, ids }));
      if (mis.some(s => !ids[s[0]])) { check('9.0 beta 3: están las canciones de la prueba', false, JSON.stringify(ids)); return; }
      const COCHE = ['Faros', 'Pulso'], VERANO = ['Luz de las siete', 'Marea lenta'], ANIO = ['Viernes 23:59', 'Domingo', 'Andén 3', 'Lámpara de escritorio'], de = l => l.map(t => ids[t]);
      await para(); const vacia = await abre(); const m0 = (await S()).memoria || {}; await para();

      // ---- tres años de escuchas
      const zona = (sh('date +%z').trim().match(/([+-])(\d\d)(\d\d)/) || [0, '+', '0', '0']), tz = (zona[1] === '-' ? -1 : 1) * (+zona[2] * 60 + +zona[3]) * 6e4, ya = Date.now(), hoy = Math.floor((ya + tz) / DIA) * DIA - tz, ev = [];
      let sem = 7; const az = () => { sem = (Math.imul(sem, 1664525) + 1013904223) >>> 0; return sem / 4294967296; };
      const cat = [...Array(1200)].map((_, i) => ({ id: 'x' + i, t: 'Canción ' + i, a: 'Artista ' + Math.floor(az() * 160) }));
      const una = (at, x, con, corta = az() < .12) => { const d = new Date(at + tz), sec = corta ? 8 : 150 + Math.floor(az() * 90); ev.push({ ts: Math.round(at), id: x.id, sec, pct: corta ? .04 : 1, skip: corta, hour: d.getUTCHours(), dow: d.getUTCDay(), src: az() < .3 ? 'radio' : 'library', title: x.t, artist: x.a, net: false, con, ...(az() < .2 ? { el: true } : {}) }); };
      const mia = t => ({ id: ids[t], t, a: art[t] }), VE = (y => [Date.UTC(y, 6, 1), Date.UTC(y, 8, 1)])(new Date(ya).getUTCFullYear() - (ya < Date.UTC(new Date(ya).getUTCFullYear(), 8, 24) ? 1 : 0));
      for (let d = 1095; d >= 1; d--) {
        const D = hoy - d * DIA, dow = new Date(D + tz).getUTCDay(); let h = D + 8 * 3.6e6; const otra = con => { una(h, cat[Math.floor(az() ** 1.5 * 400 + (1095 - d) / 1095 * 800)], con); h += 245e3; };
        if (d === 1095) { una(h, mia(ANIO[3]), 'movil', false); h += 245e3; }
        if (dow > 0 && dow < 6) for (const t of COCHE) { una(h, mia(t), 'bt8:MAZDA CX-5', false); h += 245e3; }
        h = D + 12 * 3.6e6; for (let k = 0; k < 18; k++) otra('movil');
        h = D + 17 * 3.6e6; if (D + tz >= VE[0] && D + tz < VE[1]) for (const t of [...VERANO, ...VERANO, ...VERANO]) { una(h, mia(t), 'auriculares', false); h += 245e3; } for (let k = 0; k < 16; k++) otra('auriculares');
        h = D + 20 * 3.6e6; if (d >= 354 && d <= 376) for (const t of ANIO) { una(h, mia(t), 'bt8:JBL Flip 5', false); h += 245e3; } for (let k = 0; k < 19; k++) otra(az() < .5 ? 'bt8:JBL Flip 5' : 'auriculares');
      }
      const vale = l => l.filter(e => e.sec >= 30 || e.pct >= .5).length, N = ev.length, delCoche = ev.filter(e => /MAZDA/.test(e.con)), faros = vale(ev.filter(e => e.id === ids.Faros)), seg = ev.reduce((a, e) => a + e.sec, 0);
      // (un Bluetooth que por su nombre no se sabe qué es y ha sonado ya dos veces; un karaoke del mes pasado; y lo que le pide cada día a esta hora)
      const rec = [['aparatos', 'AKQ-55', { t: 8, n: 2, s: 400, a: ya - 3 * DIA, u: ya - 2 * DIA }], ['hecho', (ya - 30 * DIA + '').padStart(13, '0') + '-karaoke', { t: 'Faros', ids: [ids.Faros], nota: 87 }],
        ['pide', 'pon la radio de neon norte', { t: 'pon la radio de Neón Norte', n: 5, h: [...Array(24)].map((_, i) => i === new Date(ya + tz).getUTCHours() ? 5 : 0), f: [5, 4, 3, 2, 1].map(d => ya - d * DIA) }]];
      const puesto = bd.pon({ kv: { tuRange: 0, memoSaid: '', weekSaid: '' }, rec, ev }); log('  lo puesto: ' + JSON.stringify({ N, coche: delCoche.length, faros, bd: puesto.slice(0, 160), zona: zona[0] }));

      // ---- abrir
      const llena = await abre(), m1 = (await S()).memoria || {}; await sleep(1500); shot('memoria-abre'); const listo = await completa(); const m2 = (await S()).memoria || {}; await para(); const otra = await abre(); await completa(); const m3 = (await S()).memoria || {};
      log('  al abrir (ms): ' + JSON.stringify({ vacia, m0: m0.tardo, llena, m1: m1.tardo, m2: m2.tardo, otra, m3: m3.tardo }));
      check(`9.0 beta 3: con ${N} escuchas de tres años, Órbita abre igual de rápido que recién estrenada`, llena < vacia + 5000 && otra < vacia + 3000 && (m1.tardo || {}).abrir < 2500, JSON.stringify({ vacia, llena, otra, abrir: [m0, m1, m3].map(m => (m.tardo || {}).abrir) }));
      check('9.0 beta 3: los meses de antes se resumen solos una vez, y al abrir otra vez ya están hechos', listo && m2.cuantas === N && m2.meses >= 36 && m3.cuantas === N && m3.completo === true && m3.tardo.meses < m2.tardo.meses * .6, JSON.stringify({ m2, m3 }));
      // ---- lo que le cuesta a la pantalla cuando acaba una canción, y lo que cuenta «Tú»
      await U('memoriaMide'); await sleep(500); await U('memoriaMide'); await sleep(1200); const mt = ((await S()).memoria || {}).tardo || {}, pesa = ['apunta', 'mes', 'siempre', 'anio', 'racha', 'sabe', 'tu', 'inicio'];
      log('  en la pantalla (ms): ' + JSON.stringify(Object.fromEntries(pesa.map(k => [k, mt[k]]))));
      check('9.0 beta 3: apuntar una canción y volver a contar tres años no para la pantalla', pesa.every(k => mt[k] >= 0) && mt.apunta + mt.mes + mt.siempre + mt.inicio < 250 && mt.tu < 400, JSON.stringify(mt));
      // (9.0 beta 5 · «Tú» son tus meses: entra en el de ahora, y «Siempre», al final de la tira, lo junta todo)
      const TU = c => until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.screen === 'tu' && !!s.tu && ${c};`, 15000);
      await U('tab', { view: 'tu' }); await TU(`s.tu.clave !== '?'`); await sleep(2000); shot('memoria-tu'); const esteMes = ((await S()).tu) || {};
      const tocaSiempre = await toca('tu-siempre'); await TU(`s.tu.clave === ''`); await sleep(1500); shot('memoria-tu-siempre'); const tu = ((await S()).tu) || {}, primera = new Date(ev[0].ts + tz);
      check('9.0 beta 5: «Tú» lo cuenta todo, desde el primer día (tus meses en la tira y «Siempre», al tocarlo)', tocaSiempre && tu.clave === '' && Math.abs(tu.sec - seg) < 2 && / en \*1\.?095\* días/.test(tu.frase || '') && (tu.tira || []).length >= 36 && (tu.compara || '').startsWith('Desde el ' + primera.getUTCDate() + ' de ') && (tu.compara || '').endsWith(' de ' + primera.getUTCFullYear()) && /^\d{4}-\d\d$/.test(esteMes.clave || '') && esteMes.sec > 0 && esteMes.sec < tu.sec,
        JSON.stringify({ tu, esteMes: { clave: esteMes.clave, sec: esteMes.sec, frase: esteMes.frase }, seg, dias: 1095 }));
      await U('tab', { view: 'inicio' }); await sleep(1200);

      // ---- preguntarle
      const q1 = await dile('¿qué escuchaba en verano?'), q2 = await dile('¿cuántas veces he escuchado Faros?'), q3 = await dile('¿cuál fue la primera canción que escuché contigo?'), q4 = await dile('¿con qué escucho música?'), q5 = await dile('¿cómo han cambiado mis gustos?'), q6 = await dile('¿cuál es mi mejor nota?');
      log('  contesta: ' + [q1, q2, q3, q4, q5, q6].map(q => q.t).join(' ‖ '));
      check('9.0 beta 3: contesta de hace meses y de hace años (el verano, cuántas veces, la primera, con qué, tus gustos, tu nota)', VERANO.every(t => q1.t.includes(t)) && q2.t.includes(`${faros} veces`) && q3.t.includes(ANIO[3]) && /coche/.test(q4.t) && /auriculares/.test(q4.t) && /ahora/.test(q5.t) && q5.t.length > 60 && /87/.test(q6.t), JSON.stringify([q1, q2, q3, q4, q5, q6].map(q => q.t)));
      await U('tab', { view: 'chat' }); await sleep(1500); shot('memoria-chat'); await U('tab', { view: 'inicio' });
      const p1 = await dile('pon lo del coche'); await sleep(2500); const s1 = await S(); const p2 = await dile('pon lo que escuchaba en verano'); await sleep(2500); const s2 = await S();
      check('9.0 beta 3: «pon lo del coche» y «pon lo que escuchaba en verano» ponen lo que era', s1.playing === true && s1.queue.length === 2 && s1.queue.every(x => de(COCHE).includes(x)) && s1.source === 'recuerdo' && s2.playing === true && de(VERANO).every(x => s2.queue.includes(x)) && de(VERANO).includes(s2.now) && !de(ANIO).some(x => s2.queue.includes(x)), JSON.stringify({ p1: p1.t, cola1: s1.queue, p2: p2.t, cola2: s2.queue, now: s2.now }));

      // ---- 9.0 beta 5 · «Tú»: «hace un año hoy», un mes de antes y uno de sus días, con lo que sonó de verdad
      const calla = async () => { if ((await S()).playing) { await U('toggle'); await sleep(900); } }, dos = n => String(n).padStart(2, '0'), dia9 = at => { const d = new Date(at + tz); return `${d.getUTCFullYear()}-${dos(d.getUTCMonth() + 1)}-${d.getUTCDate()}`; }, quien9 = q => (q || []).map(i => (Object.entries(ids).find(e => e[1] === i) || [i])[0]);
      const sonoEl = k => quien9([...new Set(ev.filter(e => dia9(e.ts) === k && (e.sec >= 30 || e.pct >= .5)).map(e => e.id))].filter(i => Object.values(ids).includes(i)));
      const aLaVista = async id => { for (let k = 0; k < 9; k++) { const R = (await S()).rects || {}, r = R[id], b = (R['bar-cancion'] || R['bar-track'] || R['tab-inicio'] || [0, 2300])[1]; if (r && r[1] > 240 && r[1] + r[3] < b - 10) return true; const sube = r && r[1] <= 240; sh(`input swipe 1040 ${sube ? 1000 : 1700} 1040 ${sube ? 1500 : 1200} 700`); await sleep(1100); } return false; };
      await calla(); await U('tab', { view: 'tu' }); await TU('true'); await sleep(1500); const w1 = await toca('tu-mes-' + esteMes.clave); await TU(`s.tu.clave === '${esteMes.clave}'`); await sleep(1500); const hoyTu = (await S()).tu || {}, w2 = await aLaVista('tu-vuelta-pon') && await toca('tu-vuelta-pon'); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing;`, 8000); await sleep(900); shot('memoria-tu-vuelta'); const sW = await S(); await calla();
      check('9.0 beta 5: «Hace un año hoy» enseña lo que sonó ese día, y se vuelve a poner desde ahí', w1 && w2 && hoyTu.vuelta === 'Hace un año hoy' && ANIO.every(t => (hoyTu.deVuelta || []).includes(t)) && sW.playing === true && quien9(sW.queue).join() === hoyTu.deVuelta.join(), JSON.stringify({ toques: [w1, w2], vuelta: hoyTu.vuelta, deVuelta: hoyTu.deVuelta, cola: quien9(sW.queue) }));
      const mesA = (hoyTu.tira || []).slice(-2)[0] || '', [aA, mA] = mesA.split('-').map(Number), deMes = ev.filter(e => dia9(e.ts).startsWith(mesA + '-')).reduce((a, e) => a + e.sec, 0), nA = [8, 9, 10].find(n => { const w = new Date(Date.UTC(aA, mA - 1, n)).getUTCDay(); return w > 0 && w < 6; }) || 8;
      await aLaVista('tu-mes-' + mesA); const w3 = await toca('tu-mes-' + mesA); await TU(`s.tu.clave === '${mesA}'`); await sleep(1800); shot('memoria-tu-mes'); const tuA = (await S()).tu || {}, w4 = await aLaVista('tu-d-' + nA) && await toca('tu-d-' + nA); await TU(`s.tu.dia === ${nA}`); await sleep(1800); const w5 = await aLaVista('tu-dia-pon'); shot('memoria-tu-dia'); const w6 = await toca('tu-dia-pon'); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing;`, 8000); await sleep(900); const sD = await S(), ese = sonoEl(`${mesA}-${nA}`); await calla();
      check('9.0 beta 5: «Tú» enseña un mes de antes con su cuenta exacta, y al tocar un día, lo que sonó ese día', w3 && w4 && w5 && w6 && tuA.clave === mesA && Math.abs(tuA.sec - deMes) < 2 && tuA.dias === new Date(Date.UTC(aA, mA, 0)).getUTCDate() && ese.length >= 2 && sD.playing === true && quien9(sD.queue).join() === ese.join(),
        JSON.stringify({ toques: [w3, w4, w5, w6], mes: mesA, sec: tuA.sec, deMes, dias: tuA.dias, frase: tuA.frase, compara: tuA.compara, dia: nA, ese, cola: quien9(sD.queue) })); await U('tab', { view: 'inicio' }); await sleep(900);

      // ---- lo que propone ella, y la funda de hace un año
      const i0 = (((await S()).libreta || {}).ideas || []).map(x => x.toLowerCase()); await U('finge', { v: 'bt8:MAZDA CX-5' }); await sleep(600); const i1 = (((await S()).libreta || {}).ideas || []).map(x => x.toLowerCase()); const fu = await js(`const h = await Capacitor.Plugins.OrbitaUi.natHome(); return h.fundas;`) || [], an = (((await S()).libreta || {}).antes) || {};
      check('9.0 beta 3: propone lo que sueles pedir a esta hora, lo del coche si estás en él y lo de hace un año', i0[0] === 'pon la radio de neón norte' && i1[0] === i0[0] && i1.includes('pon lo del coche') && !i0.includes('pon lo del coche') && i0.includes('pon lo que escuchaba hace un año'), JSON.stringify({ i0, i1 }));
      check('9.0 beta 3: en «Para ti hoy» está la funda «Hace un año», con lo que no parabas de poner entonces', an.titulo === 'Hace un año' && an.n === 4 && fu.some(f => f.t === 'Hace un año'), JSON.stringify({ an, fu: fu.map(f => f.t) }));
      if (((await S()) || {}).playing) { await U('toggle'); await sleep(800); } await U('tab', { view: 'inicio' }); await sleep(1500); shot('memoria-inicio');

      // ---- un aparato que no conoce: lo pregunta a la tercera, y lo de antes cambia también
      await U('finge', { v: 'bt8:AKQ-55' }); await U('playIds', { ids: de(['Domingo', 'Faros']) }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing && s.pos && s.pos.pos > 33;`, 60000);
      // (y de paso, dos vueltas atrás a la misma parte: su favorita)
      await U('seek', { pos: 20 }); await sleep(12500); await U('seek', { pos: 20 }); await sleep(3000); await U('next'); const pre = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return /AKQ-55/.test(JSON.stringify((s.chat || []).slice(-1)));`, 15000); shot('memoria-aparato'); await U('tab', { view: 'chat' }); await sleep(1500); const s3 = await S(); shot('memoria-aparato-chat');
      const r3 = await dile('el coche'), a3 = ((r3.s.libreta || {}).aparatos || []).find(a => a.nombre === 'AKQ-55') || {};
      check('9.0 beta 3: de un Bluetooth que no conoce pregunta qué es (con tres respuestas a mano) y se lo apunta', pre && (s3.chatIdeas || []).slice(0, 3).join('|') === 'Es el coche|Son mis auriculares|Es un altavoz' && a3.dicho === 'coche' && (r3.s.libreta.salida || {}).clase === 'coche', JSON.stringify({ chat: (s3.chat || []).slice(-1), ideas: s3.chatIdeas, r3: r3.t, a3 }));
      await U('tab', { view: 'inicio' }); const r4 = await dile('¿cuál es mi parte favorita de Domingo?'); check('9.0 beta 3: sabe qué parte repites de una canción', /del 0:20 al 0:3\d/.test(r4.t), r4.t);
      if (((await S()) || {}).playing) { await U('toggle'); await sleep(600); } await U('finge', { v: '' }); await completa();

      // ---- «Lo que sé de ti» y una fecha
      const f = new Date(ya + tz), MES = ['enero', 'febrero', 'marzo', 'abril', 'mayo', 'junio', 'julio', 'agosto', 'septiembre', 'octubre', 'noviembre', 'diciembre'], c1 = await dile(`mi cumpleaños es el ${f.getUTCDate()} de ${MES[f.getUTCMonth()]}`); await dile('mi hermana se llama Ana'); await U('buscarRun', { q: 'neon norte' }); await sleep(1500);
      sh(`dumpsys gfxinfo ${PKG} reset`); await U('saberOpen'); await sleep(3500); shot('memoria-saber'); await U('saberAbre', { id: 'escuchas' }); await sleep(1500); await U('saberAbre', { id: 'pides' }); await sleep(1800); sh('input swipe 540 1700 540 900 500'); await sleep(1500); shot('memoria-saber-abierta'); log('  «Lo que sé de ti»: ' + JSON.stringify(gfx()));
      const ab = ((await S()).wins || []).includes('saber'); await U('winClose', { id: 'saber' }); await sleep(900); await para(); await abre();
      const cum = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return /cumple/i.test(JSON.stringify((s.chat || []).slice(-1)));`, 30000); const s5 = await S(); await sleep(600); shot('memoria-cumple');
      check('9.0 beta 3: el día de tu cumpleaños, al abrir, te felicita', ab && cum && (s5.chat || []).slice(-1)[0].who === 'nova', JSON.stringify({ c1: c1.t, chat: (s5.chat || []).slice(-2) }));

      // ---- la copia de seguridad: se hace, se borra todo y vuelve todo
      await completa(); const antes = await S(), L = s => { const l = s.libreta || {}; return JSON.stringify({ n: (s.memoria || {}).cuantas, pide: [...(l.pide || [])].sort(), busca: [...(l.busca || [])].sort(), partes: l.partes, hecho: l.hecho, aparatos: (l.aparatos || []).map(a => a.nombre + a.dicho).sort(), datos: (s.saber || {}).facts.map(x => x.t).sort(), dias: (s.saber || {}).dias }); };
      const espera = async ms => { const t0 = Date.now(); await sleep(800); while (Date.now() - t0 < ms) { const c = (await S()).copia; if (c && !c.busy) return c; await sleep(700); } return (await S()).copia || {}; };
      await U('copiaHacer', { prueba: true }); const k1 = (await espera(180000)).info || {}; await U('saberClear'); await sleep(2500); const nada = await S();
      await U('copiaRestaurar', { prueba: true }); const k2 = (await espera(240000)).info || {}; await completa(); await sleep(1500); const vuelta = await S(); log('  la copia: ' + JSON.stringify({ k1, k2 }));
      check('9.0 beta 3: «Borrar todo lo que sé de ti» lo borra todo, y la copia de seguridad lo devuelve entero', k1.hecha === true && k1.escuchas === antes.memoria.cuantas && nada.memoria.cuantas === 0 && nada.libreta.pide.length === 0 && nada.libreta.aparatos.length === 0 && nada.saber.facts.length === 0 && L(vuelta) === L(antes), JSON.stringify({ antes: L(antes), nada: L(nada), vuelta: L(vuelta) }).slice(0, 1500));

      // ---- una canción que cambia de carpeta: para Android es otra, y lo escuchado durante años vuelve con ella
      // (copiada y borrada, como de un móvil a otro: con mover el archivo, Android 15 le deja su número y no hay nada que reconocer)
      const v0 = await dile('¿cuántas veces he escuchado Andén 3?'), ida = ids['Andén 3']; await para(); sh(`mkdir -p /sdcard/Music/otra && cp /sdcard/Music/${lasDeMas[0]} /sdcard/Music/otra/${lasDeMas[0]} && rm /sdcard/Music/${lasDeMas[0]}`); repasa(); await sleep(4000); await abre(); await completa();
      const cambia = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.memoria.alias > 0 && s.memoria.completo === true;`, 60000), sv = await S(), idn = ((sv.nueve || {}).ids || {})['Andén 3'], v1 = await dile('¿cuántas veces he escuchado Andén 3?');
      check('9.0 beta 3: una canción que cambia de carpeta conserva lo que has escuchado de ella', cambia && !!idn && idn !== ida && /Andén 3» ha sonado \d+ veces/.test(v0.t) && v1.t === v0.t && sv.memoria.cuantas === (vuelta.memoria || {}).cuantas, JSON.stringify({ ida, idn, alias: (sv.memoria || {}).alias, v0: v0.t, v1: v1.t }));

      // ---- olvidar un trozo
      const o1 = await dile('olvida lo del coche'), n1 = (vuelta.memoria || {}).cuantas, son = +((o1.t.match(/Son (\d+) escuchas/) || [])[1] || 0); await dile('sí', 90000); await sleep(1500); await completa(); const s6 = await S(), o2 = await dile('¿qué escucho en el coche?');
      check('9.0 beta 3: «olvida lo del coche» pregunta antes, y luego borra solo eso', son >= delCoche.length && son <= delCoche.length + 6 && s6.memoria.cuantas === n1 - son && s6.memoria.completo === true && /no te he oído nada/i.test(o2.t), JSON.stringify({ o1: o1.t, son, coche: delCoche.length, n1, n2: (s6.memoria || {}).cuantas, o2: o2.t }));
      check('9.0 beta 3: con toda esa memoria, Órbita no se cierra', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('9.0 beta 3: la prueba de la memoria termina sin errores', false, e && e.stack || e); }
  };
  // 9.0 beta 2 · «salta al estribillo»: con una canción inventada (pruebas/mezcla/PruebaCoro.java) que se canta de verdad: los suyos, del
  //  segundo 30 al 50 y del 70 al 90
  // ================= 9.0 · lo de todos los días, dicho como lo dice cualquiera (sin el cerebro descargado) =================
  const ordenes = async () => {
    log('\n== Lo que se le pide a Nova todos los días');
    const S = async () => (await js(NI).catch(() => null)) || {};
    // (se lo dice y espera a que se cumpla [cond], con s = natInfo y r = lo que ha contestado; devuelve si se ha cumplido, lo contestado y cómo queda)
    const DICE = t => `const c = s.chat || []; const i = c.map(m => m.who + ':' + m.text).lastIndexOf(${JSON.stringify('me:' + t)}); const r = i < 0 ? '' : c.slice(i + 1).filter(m => m.who === 'nova').map(m => m.text).join(' ');`;
    const dile = async (text, cond, ms = 9000) => {
      await U('chatSend', { text }); const ok = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); ${DICE(text)} return i >= 0 && !!(${cond});`, ms);
      const s = await S(); const c = s.chat || [], i = c.map(m => m.who + ':' + m.text).lastIndexOf('me:' + text);
      return { ok, r: i < 0 ? null : c.slice(i + 1).filter(m => m.who === 'nova').map(m => m.text).join(' '), s };
    };
    const mira = (name, l) => check('9.0 · ' + name, l.every(([, x]) => x.ok), JSON.stringify(l.map(([t, x]) => ({ t, ok: x.ok, r: x.r, ...(x.ok ? {} : { now: x.s.now, playing: x.s.playing, qi: x.s.qi, wins: x.s.wins, screen: x.s.screen }) }))));
    try {
      await despeja(); await U('tab', { view: 'inicio' }); await sleep(800);
      let ids = {}; for (let k = 0; k < 8 && !(ids['Faros'] && ids['Pulso'] && ids['Marea lenta'] && ids['Domingo']); k++) { if (k) { await U('dev', { act: 'sync' }); await sleep(4000); } ids = ((await S()).nueve || {}).ids || {}; }
      const q = t => JSON.stringify(ids[t]); const suena = t => `s.now === ${q(t)} && s.playing`;
      await U('playIds', { ids: [ids['Domingo'], ids['Luz de las siete']] }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return ${suena('Domingo')};`, 20000);
      const a = [];
      a.push(['pon X', await dile('pon Faros', suena('Faros'), 15000)]);
      a.push(['lo que venía sigue detrás', { ...a[0][1], ok: (a[0][1].s.queue || []).indexOf(ids['Luz de las siete']) > a[0][1].s.qi }]);
      a.push(['después X', await dile('después pon Pulso', `s.queue[s.qi + 1] === ${q('Pulso')}`)]);
      a.push(['qué viene', await dile('¿qué viene después?', `/Pulso/.test(r)`)]);
      a.push(['siguiente', await dile('sáltate esta', suena('Pulso'), 15000)]);
      a.push(['la de antes', await dile('pon la anterior', suena('Faros'), 15000)]);
      mira('«pon Faros», «después pon Pulso», «¿qué viene después?», «sáltate esta» y «pon la anterior» hacen eso mismo, sin perder lo que venía', a);
      const b = [];
      await sleep(6000); const antes = ((await S()).pos || {}).pos;
      b.push(['desde el principio', await dile('ponla otra vez desde el principio', `s.pos && s.pos.pos < ${Math.max(1, (antes || 6) - 2)} && ${suena('Faros')}`)]);
      b.push(['para', await dile('para la música', `!s.playing`)]);
      b.push(['sigue', await dile('dale al play', `s.playing && s.now === ${q('Faros')}`)]);
      b.push(['se apaga', await dile('apágate en media hora', `s.sleep !== '' && /media hora/.test(r)`)]);
      b.push(['no se apaga', await dile('ya no te apagues', `s.sleep === ''`)]);
      b.push(['quién canta', await dile('¿quién canta esta?', `/Banda Sur/.test(r)`)]);
      b.push(['cuántas', await dile('¿cuántas canciones tengo?', `/\\d+ canciones|una canción|[a-z]+ canciones/.test(r)`)]);
      mira('lo de todos los días («ponla otra vez desde el principio», «para la música», «dale al play», «apágate en media hora», «¿quién canta esta?»…)', b);
      const c = [];
      c.push(['no la tienes', await dile('pon Despacito', `/No tengo «Despacito»/.test(r)`)]);
      c.push(['no', await dile('no', `r !== ''`)]);
      c.push(['como X', await dile('pon canciones como Marea lenta', `s.source === 'mix' && s.playing && s.now !== ${q('Marea lenta')} && /Marea lenta/.test(r)`, 20000)]);
      c.push(['una mezcla con X', await dile('hazme una mezcla con Domingo', `s.source === 'mix' && ${suena('Domingo')}`, 20000)]);
      mira('lo que no tienes lo dice, y «canciones como Marea lenta» y «una mezcla con Domingo» parten de esa canción', c);
      const d = [];
      d.push(['mezcla X con Y', await dile('mezcla Faros con Pulso', `s.wins.includes('mezcladj') && JSON.stringify(s.nueve.dj.ses) === ${JSON.stringify(JSON.stringify([ids['Faros'], ids['Pulso']]))}`)]); await sleep(1500); shot('ordenes-mezcla'); await U('winClose', { id: 'mezcladj' }); await sleep(900);
      d.push(['remix de X', await dile('hazme un remix de Pulso y Domingo', `s.wins.includes('remix')`)]); await sleep(1500); shot('ordenes-remix'); await U('winClose', { id: 'remix' }); await sleep(900);
      d.push(['una que falta', await dile('mezcla Faros con Despacito', `s.wins.includes('mezcladj') && /No tengo «Despacito»/.test(r)`)]); await sleep(1500); shot('ordenes-mezcla-falta'); await U('winClose', { id: 'mezcladj' }); await sleep(900);
      d.push(['abre un sitio', await dile('abre mi música', `s.screen === 'biblioteca'`)]);
      mira('«mezcla Faros con Pulso» y «un remix de Pulso y Domingo» abren su hoja con esas puestas; si falta una, lo dice', d);
      const e = []; await U('tab', { view: 'chat' }); await sleep(900);
      e.push(['no lo pilla', await dile('el gato de mi vecina es naranja', `r !== ''`)]); await sleep(900); shot('ordenes-chat');
      check('9.0 · lo que no entiende no lo toma por una petición: ni cambia la música ni busca nada', e[0][1].ok && e[0][1].s.now === d[3][1].s.now && !/No tengo/.test(e[0][1].r || ''), JSON.stringify({ r: e[0][1].r, now: e[0][1].s.now, antes: d[3][1].s.now }));
    } catch (e) { check('9.0: la prueba de lo que se le pide todos los días termina sin errores', false, e && e.stack || e); }
  };
  const estribillo = async () => {
    log('\n== «Salta al estribillo»');
    const S = async () => (await js(NI).catch(() => null)) || {}; const T = 'Vuelve a cantar';
    try {
      await despeja(); execSync(`bash pruebas/mezcla/coro.sh cancion musica/e1.wav ".4 a8 E8 b8 E8 .4"`, { stdio: 'pipe', timeout: 120000 });
      execSync(`ffmpeg -loglevel error -y -i musica/e1.wav -ac 2 -ar 44100 -b:a 160k -metadata title="${T}" -metadata artist="Las Olas" -metadata album="Prueba" musica/e1.mp3`);
      adb('push musica/e1.mp3 /sdcard/Music/e1.mp3'); sh('am broadcast -a android.intent.action.MEDIA_SCANNER_SCAN_FILE -d file:///sdcard/Music/e1.mp3'); sh('content call --uri content://media --method scan_volume --arg external_primary'); await sleep(3000);
      let id = null; for (let k = 0; k < 10 && !id; k++) { await U('dev', { act: 'sync' }); await sleep(4000); id = (((await S()).nueve || {}).ids || {})[T]; }
      if (!id) { check('9.0 beta 2: la canción del estribillo llega a Órbita', false, JSON.stringify(((await S()).nueve || {}).ids)); return; }
      const ids = ((await S()).nueve || {}).ids || {}; await U('playIds', { ids: [id] }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing && s.pos && s.pos.pos > 0.4;`, 20000);
      const pide = async (text, a, b, ms = 60000, cual = id) => { await U('chatSend', { text }); const ok = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.now === ${JSON.stringify(cual)} && s.pos && s.pos.pos >= ${a} && s.pos.pos <= ${b};`, ms); const s = await S(); return { ok, pos: (s.pos || {}).pos, now: s.now === cual }; };
      await U('chatSend', { text: 'salta al estribillo' }); await sleep(1200); await U('chatSend', { text: 'salta al coro' }); await sleep(300);
      if (((await S()).pos || {}).pos < 20) await U('toggle');   // (en pausa mientras la escucha: con lo que tarda el emulador, el primero ya habría pasado y saltaría, bien hecho, al segundo)
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.globo === 'Al estribillo.';`, 90000); await sleep(400); const s1 = await S(), r1 = { ok: s1.now === id && s1.pos.pos >= 28.5 && s1.pos.pos <= 34, pos: (s1.pos || {}).pos, chat: (s1.chat || []).slice(-4).map(m => m.text) };
      const r2 = await pide('salta al estribillo', 68, 73, 9000); const r3 = await pide('otra vez el coro', 68, 71, 9000);
      check('9.0 beta 2: «salta al estribillo» va al primero (la escucha entera si hace falta), otra vez al siguiente, y «otra vez el coro» lo repite', r1.ok && r2.ok && r3.ok, JSON.stringify({ r1, r2, r3 }));
      await U('tab', { view: 'chat' }); await sleep(1500); const ideas = ((await S()).chatIdeas || []); shot('estribillo-chat'); check('9.0 beta 2: en la conversación, «Salta al estribillo» sale entre las ideas si la que suena lo tiene', ideas.includes('Salta al estribillo'), JSON.stringify(ideas));
      await U('playIds', { ids: [ids['Faros'], ids['Domingo']] }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.now === ${JSON.stringify(ids['Faros'])} && s.playing;`, 20000); await sleep(1500);
      const r4 = await pide(`ponme el estribillo de ${T.toLowerCase()}`, 28, 34, 15000);
      check('9.0 beta 2: «ponme el estribillo de…» pone esa canción por su estribillo', r4.ok, JSON.stringify(r4));
      await U('playIds', { ids: [ids['Faros'], ids['Domingo']] }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.now === ${JSON.stringify(ids['Faros'])} && s.playing;`, 20000);
      await U('chatSend', { text: 'salta al estribillo' }); const dice = await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); const c = s.chat || []; return /estribillo/.test((c[c.length - 1] || {}).text || '') && (c[c.length - 1] || {}).who === 'nova' && !/Dame un momento/.test(c[c.length - 1].text);`, 60000); const s5 = await S();
      check('9.0 beta 2: si la canción no tiene estribillo, lo dice y sigue sonando donde iba', dice && s5.playing && s5.now === ids['Faros'], JSON.stringify({ chat: (s5.chat || []).slice(-2), now: s5.now === ids['Faros'] }));
    } catch (e) { check('9.0 beta 2: la prueba del estribillo termina sin errores', false, e && e.stack || e); }
  };
  const motor = async () => {
    log('\n== El motor y el fundido, escuchados');
    const S = async () => (await js(NI).catch(() => null)) || {};
    const lee = async (name) => {
      await U('sonidoGuarda', { name }); await until(`const g = (await Capacitor.Plugins.OrbitaUi.natInfo()).nueve.grabado || {}; return g.name === ${JSON.stringify(name)};`, 20000);
      const f = `${OUT}/${name}.wav`; adb(`pull /sdcard/Android/data/${PKG}/files/muestras/${name}.wav ${f}`, { timeout: 60000 });
      const b = fs.readFileSync(f), sr = b.readUInt32LE(24), n = Math.floor((b.length - 44) / 4), x = new Float32Array(n);
      for (let i = 0; i < n; i++) x[i] = (b.readInt16LE(44 + i * 4) + b.readInt16LE(46 + i * 4)) / 65536;
      try { execSync(`ffmpeg -loglevel error -y -i ${f} -b:a 96k ${OUT}/${name}.mp3`); fs.unlinkSync(f); } catch {}
      return { sr, x, seg: n / sr };
    };
    // cuánto suena una nota (dB) en ventanas de [ms], cada [paso] ms
    const nota = (w, f, ms = 500, paso = 100) => {
      const N = Math.round(w.sr * ms / 1000), P = Math.round(w.sr * paso / 1000), k = 2 * Math.cos(2 * Math.PI * f / w.sr), out = [], win = new Float32Array(N); let g = 0;
      for (let i = 0; i < N; i++) { win[i] = .5 - .5 * Math.cos(2 * Math.PI * i / N); g += win[i]; }
      for (let a = 0; a + N <= w.x.length; a += P) { let s1 = 0, s2 = 0; for (let i = 0; i < N; i++) { const s = w.x[a + i] * win[i] + k * s1 - s2; s2 = s1; s1 = s; } out.push(20 * Math.log10(Math.max(1e-6, 2 * Math.sqrt(Math.max(0, s1 * s1 + s2 * s2 - k * s1 * s2)) / g))); }
      return out;
    };
    const total = (w, ms = 500, paso = 100) => { const N = Math.round(w.sr * ms / 1000), P = Math.round(w.sr * paso / 1000), out = []; for (let a = 0; a + N <= w.x.length; a += P) { let s = 0; for (let i = 0; i < N; i++) s += w.x[a + i] ** 2; out.push(10 * Math.log10(Math.max(1e-12, s / N))); } return out; };
    // chasquidos: saltos entre dos puntos seguidos mucho mayores que los de la propia música
    const saltos = (w) => { const d = new Float32Array(w.x.length); for (let i = 1; i < d.length; i++) d[i] = Math.abs(w.x[i] - w.x[i - 1]); const o = Float32Array.from(d).sort(); const p = Math.max(.004, o[Math.floor(o.length * .999)]); const l = []; for (let i = 1; i < d.length; i++) if (d[i] > 2.6 * p) { if (!l.length || i / w.sr - l[l.length - 1][0] > .02) l.push([+(i / w.sr).toFixed(3), +(d[i] / p).toFixed(1)]); } return l; };
    // el silencio más largo (en milésimas) entre [a] y [b] segundos
    const callado = (w, a = 0, b = 1e9) => { let r = 0, m = 0, en = 0; for (let i = Math.max(0, Math.round(a * w.sr)); i < Math.min(w.x.length, b * w.sr); i++) { if (Math.abs(w.x[i]) < .0015) { r++; if (r > m) { m = r; en = i; } } else r = 0; } return { ms: Math.round(m / w.sr * 1000), en: +(en / w.sr).toFixed(2) }; };
    const HZ = { 'Luz de las siete': 220, 'Faros': 277, 'Marea lenta': 196, 'Viernes 23:59': 392, 'Domingo': 262, 'Pulso': 330 };
    // cómo pasa de la nota [fa] a la [fb]: desde que baja la primera hasta que manda la segunda, cuánto suenan las dos y lo más bajo del total
    const paso = (w, fa, fb) => {
      const a = nota(w, fa), b = nota(w, fb), t = total(w); const med = [...t].sort((x, y) => x - y)[Math.floor(t.length * .5)]; const ma = Math.max(...a), mb = Math.max(...b);
      let entra = b.findIndex(v => v > mb - 24), sale = -1; for (let i = a.length - 1; i >= 0; i--) if (a[i] > ma - 24) { sale = i; break; }
      const juntas = a.filter((v, i) => v > ma - 15 && b[i] > mb - 15).length / 10; const i0 = Math.max(0, Math.min(entra, sale) - 10), i1 = Math.min(t.length - 1, Math.max(entra, sale) + 10);
      let bajo = 99, en = 0; for (let i = i0; i <= i1; i++) if (t[i] - med < bajo) { bajo = t[i] - med; en = i / 10; }
      return { entra: entra / 10, sale: sale / 10, juntas, bajo: +bajo.toFixed(1), en, saltos: saltos(w).slice(0, 6), callado: callado(w, i0 / 10, i1 / 10 + .5), a: a.filter((_, i) => i % 10 === 0).map(v => Math.round(v - ma)), b: b.filter((_, i) => i % 10 === 0).map(v => Math.round(v - mb)) };
    };
    try {
      await despeja(); await U('tab', { view: 'biblioteca' }); await U('usoAnim', { v: 'lite' }); await U('mascota', { on: false });   // (que el emulador se dedique al sonido)
      const ids = ((await S()).nueve || {}).ids || {}; const T = ['Luz de las siete', 'Faros', 'Marea lenta'].map(t => ids[t]).filter(Boolean);
      const suena = async (l) => { await U('playIds', { ids: l }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.playing && s.pos && s.pos.pos > 0.4 && s.pos.dur > 30;`, 20000); };
      // (que las haya escuchado antes: así planea el cambio con su ritmo, como en el móvil)
      await suena(T); await sleep(9000);
      // («Pulso» casa con «Luz de las siete» y a Nova no le parece que nadie cante: van juntas lo que se le pide, la haya escuchado ya o no.
      //  «Faros» choca de tono, y sus dos notas le parecen una voz: ahí, con «Automática», un eco. De «Pulso» se mira su quinta, que «Luz» no tiene)
      const r = {}, CON = { suave: 'Pulso', auto: 'Faros', dj: 'Pulso', corte: 'Faros' }, NOTA = { Pulso: HZ.Pulso * 1.5, Faros: HZ.Faros };
      for (const [v, len] of [['suave', 8], ['auto', 8], ['dj', 8], ['corte', 0]]) {
        const otra = ids[CON[v]]; await U('fundido', { v, len: len || 8, largas: false }); await suena([T[0], otra, T[2]]); await U('seek', { pos: 24 }); await sleep(1200);
        await U('sonidoGraba', { seg: 40 }); const de = ((await S()).pos || {}).pos;
        await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.now === ${JSON.stringify(otra)} && s.pos && s.pos.pos > 9;`, 45000); const s = await S();
        const w = await lee('motor-' + v); r[v] = { de, seg: +w.seg.toFixed(1), sr: w.sr, now: s.now === otra, pos: (s.pos || {}).pos, ...paso(w, HZ['Luz de las siete'], NOTA[CON[v]]) };
        log(`  fundido «${v}»: ` + JSON.stringify(r[v]));
      }
      check('9.0: el fundido «suave», escuchado: las dos canciones suenan juntas unos segundos, sin hueco y sin chasquidos', r.suave.now && r.suave.juntas > 1.5 && r.suave.bajo > -9 && r.suave.saltos.length === 0 && r.suave.callado.ms < 60, JSON.stringify(r.suave));
      check('9.0: el fundido «automático» y el de DJ, escuchados: sin hueco y sin chasquidos', [r.auto, r.dj].every(x => x.now && x.bajo > -12 && x.saltos.length === 0 && x.callado.ms < 120), JSON.stringify({ auto: r.auto, dj: r.dj }));
      check('9.0: con «Sin fundido», la siguiente entra pegada, sin el silencio de los MP3', r.corte.now && r.corte.juntas < 1.2 && r.corte.callado.ms < 60, JSON.stringify(r.corte));
      await U('fundido', { v: 'auto', len: 8 });
      // pausar y seguir: baja y sube suave (mientras está en pausa no se graba nada: las dos rampas quedan seguidas)
      await suena(T); await U('seek', { pos: 6 }); await sleep(1500); await U('sonidoGraba', { seg: 12 }); await sleep(1500); await U('toggle'); await sleep(1500); const p1 = await S(); await U('toggle'); await sleep(2500); const p2 = await S();
      const wp = await lee('motor-pausa'); const tp = total(wp, 60, 20); const medp = [...tp].sort((x, y) => x - y)[Math.floor(tp.length * .6)]; const rp = { seg: +wp.seg.toFixed(2), bajo: +(Math.min(...tp.slice(5, -5)) - medp).toFixed(1), saltos: saltos(wp).slice(0, 6), p1: p1.playing, p2: p2.playing };
      check('9.0: pausar y seguir bajan y suben suave, sin chasquido', p1.playing === false && p2.playing === true && rp.bajo < -14 && rp.saltos.length === 0, JSON.stringify(rp));
      // saltar dentro de la canción y pasar a la siguiente a mano
      await U('sonidoGraba', { seg: 14 }); await sleep(1200); await U('seek', { pos: 20 }); await sleep(2200); await U('next'); await sleep(3500); const p3 = await S();
      const wn = await lee('motor-salto-y-siguiente'); const rn = { seg: +wn.seg.toFixed(2), now: p3.now === T[1], callado: callado(wn), saltos: saltos(wn).slice(0, 6) };
      check('9.0: saltar dentro de la canción y pasar a la siguiente, sin silencio ni chasquido', rn.now && rn.saltos.length === 0 && rn.callado.ms < 150, JSON.stringify(rn));
      // un WAV, como las canciones de muestra: ya viene sin comprimir, y si se le piden decimales a Android dura la mitad y suena a ruido
      // (la primera empieza con do, mi y sol; esas notas tienen que estar y las de al lado, no)
      await U('playIds', { ids: ['demo-1'] }); await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.now === 'demo-1' && s.playing && s.pos && s.pos.pos > 0.3;`, 20000);
      await U('seek', { pos: 0.1 }); await sleep(400); await U('sonidoGraba', { seg: 3 }); await sleep(5000); const wv = await lee('motor-wav');
      const ac = [261.63, 329.63, 392].map(f => Math.round(Math.max(...nota(wv, f, 1500, 500)))), fu = [277.2, 349.2, 740].map(f => Math.round(Math.max(...nota(wv, f, 1500, 500)))), fuerte = +Math.max(...total(wv)).toFixed(1);
      await U('seek', { pos: 19 }); await sleep(3500); const p4 = await S();
      check('9.0: un WAV (como las canciones de muestra) suena como es y dura lo suyo', Math.min(...ac) - Math.max(...fu) > 12 && fuerte < -10 && p4.now === 'demo-1' && p4.playing === true && ((p4.pos || {}).pos || 0) > 20, JSON.stringify({ acorde: ac, fuera: fu, fuerte, seg: +wv.seg.toFixed(1), now: p4.now, playing: p4.playing, pos: p4.pos }));
      // subir el volumen de golpe no toca aquí; y al final, se queda en pausa
      if ((await S()).playing) { await U('toggle'); await sleep(700); }
      check('sin cierres por error con el motor', crashes() === 0, crashText().slice(0, 1500));
    } catch (e) { check('la prueba del motor, escuchado (9.0), terminó', false, e && e.stack || e); }
    await U('usoAnim', { v: 'full' });
  };

  // ================= en orden =================
  // (8.4 beta 15 · antes de las pruebas por partes: algunas, como «uso», miran lo que había antes de instalarla)
  let before = null;
  // 9.0 · lo de siempre: encima de las versiones publicadas y la app entera por dentro (lo de la 5.4 a la 8.1)
  const base = async () => {
    before = null;
    for (const [v, f] of OLD) { const b = await upgrade(v, f); if (b) before = b; }
    if (!before) {
      // (sin las versiones publicadas: la 6.2 recién instalada, con la música del emulador)
      log('  (sin las versiones publicadas: sigue con la recién instalada)');
      adb(`install -r -g ${APK}`, { timeout: 240000 }); grants();
      sh(`am start -n ${PKG}/.MainActivity`); await sleep(8000); await cdpConnect();
      await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return s.ready === true;`, 30000);
      await U('winClose', { id: 'onb' }); await sleep(800);
    }
    // (8.4 beta 14 · la mascota, apagada hasta su parte: aquí se dibuja sin tarjeta gráfica y frena todo el emulador)
    await U('mascota', { on: false }); await sleep(300);
    const ajustes = await natTests(before || { songs: songs.length, ids: [], titles: [], all: [], arts: 0, meta: '', dev: '' });
    await vozPropia();
    await vozEstudio();
    await extras();
    await ajustes();
  };
  await fresh();
  if (SECCIONES.length) {
    // (8.4 beta 14 · solo esas partes: la recién instalada, sin la bienvenida, y el separador de voces si hace falta)
    log('\n(solo estas partes: ' + SECCIONES.join(', ') + ')');
    await U('winClose', { id: 'onb' }); await sleep(800);
    await sinAvisoAnr('antes de las partes');
    // (9.0 · las canciones de verdad, como las que se quedan al probar encima de una versión publicada: algunas partes las ponen a sonar)
    await until(`const s = await Capacitor.Plugins.OrbitaUi.natInfo(); return Object.keys((s.nueve || {}).ids || {}).length >= ${songs.length};`, 60000);
    { const s0 = await js(NI).catch(() => null), m = ((s0 || {}).nueve || {}).ids || {}, l = Object.entries(m); before = { songs: l.length, ids: l.slice(0, 6).map(x => x[1]), titles: l.slice(0, 6).map(x => x[0]), all: l.map(x => x[1]), arts: 1, liked: 0, meta: `${((s0 || {}).musica || {}).n || 0} canciones`, dev: `${((s0 || {}).musica || {}).delMovil || 0} canciones conectadas` }; log('  las canciones del móvil: ' + JSON.stringify(before.titles)); }
    const partes = { fluidez, reposo, encima84, cierre, noche, estribillo, ordenes, memoria, mascota, conversacion, karaoke, voces, remix, remix9, cabina, mezcla, mashup, pistas, estudio, copia, claro, columnas, disenos, uso, temas, vozHD,
      base, memReal, vozPropia, vozEstudio, saber, pulido, aperturas, nueve, aj9: ajustes9, canta, sesion, motor, visual, apartados, repaso, ausentes, resiste, encima82 };
    let conVoces = false;
    for (const x of SECCIONES) {
      if (['karaoke', 'mashup', 'pistas'].includes(x) && !SECCIONES.includes('voces') && !conVoces) { conVoces = true; await separador(); }
      if (partes[x]) await partes[x](); else check('la parte «' + x + '» de la prueba existe', false, Object.keys(partes).join(', '));
    }
    check('sin cierres por error en estas partes', crashes() === 0, crashText().slice(0, 1500));
    saveLogs(); finish('');
  }
  await base();
  await ajustes9();
  await motor();
  await noche();
  await estribillo();
  await temas();
  await remix();
  await cabina();
  await remix9();
  await voces();
  await karaoke();
  await canta();
  await mezcla();
  await sesion();
  await mashup();
  await pistas();
  await saber();
  await pulido();
  await estudio();
  await copia();
  await disenos();
  await uso();
  await columnas();
  await claro();
  await mascota();
  await conversacion();
  await ordenes();
  await nueve();
  await aperturas();
  await vozHD();
  await apartados();
  await repaso();
  await ausentes();
  check('sin cierres por error en toda la prueba de la 6.2', crashes() === 0, crashText().slice(0, 1500));
  await memoria();
  await memReal();
  log('\nmedidas (emulador): ' + JSON.stringify(meter));
  fs.writeFileSync(`${OUT}/medidas.json`, JSON.stringify(meter, null, 1));
} catch (e) {
  check('la prueba terminó sin errores propios', false, e && e.stack || e);
}
saveLogs();
finish('');
