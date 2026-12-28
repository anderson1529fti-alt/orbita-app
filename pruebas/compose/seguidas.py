#!/usr/bin/env python3
"""9.0 beta 5 · Una trampa de Compose que compila sin avisar: python3 pruebas/compose/seguidas.py [carpeta]

Lo que Compose recuerda (un remember, un LocalX.current, una función nuestra que devuelve algo) no puede ir detrás de un «&&». Cuando
lo de delante pasa de verdadero a falso, Compose se salta un grupo sin apuntarlo, y todo lo que viene después en ese trozo de la
pantalla se tira y se hace otra vez. Así se cerraba el teclado en Buscar: al empezar a buscar fuera, el campo de escribir era otro.
Con «||» y «?:» no pasa, ni con los return de antes de tiempo (se miró el código que sale). Arreglo: leerlo antes, en su val.
"""
import glob
import os
import re
import sys

carpeta = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'android-ui')
CABEZA = re.compile(r'@Composable(?:\s+|@\w+(?:\([^)]*\))?\s*)*(?:(?:internal|private|inline|public|override)\s+)*fun\s+(?:<[^>]*>\s*)?([\w.<>?]+)\s*\(')
DE_COMPOSE = {'remember', 'rememberUpdatedState', 'rememberCoroutineScope', 'rememberScrollState', 'rememberLazyListState', 'rememberInfiniteTransition',
              'collectAsState', 'produceState', 'animateFloatAsState', 'animateColorAsState', 'animateDpAsState', 'animateIntAsState', 'isSystemInDarkTheme'}


def cierra(s, i, abre, cie):
    """Dónde se cierra lo que se abre en [i]."""
    n = 0
    for j in range(i, len(s)):
        if s[j] == abre:
            n += 1
        elif s[j] == cie:
            n -= 1
            if n == 0:
                return j
    return len(s)


def sin_comentarios(s):
    s = re.sub(r'/\*.*?\*/', lambda m: re.sub(r'[^\n]', ' ', m.group(0)), s, flags=re.S)
    return re.sub(r'(?<!:)//[^\n]*', lambda m: ' ' * len(m.group(0)), s)


textos = {f: sin_comentarios(open(f, encoding='utf-8').read()) for f in sorted(glob.glob(os.path.join(carpeta, '*.kt')))}
nuestras = set()
for s in textos.values():
    for m in CABEZA.finditer(s):
        fin = cierra(s, m.end() - 1, '(', ')')
        tipo = re.match(r'\s*:\s*([^={]+?)\s*[={]', s[fin + 1:fin + 200])
        if tipo and tipo.group(1) != 'Unit':
            nuestras.add(m.group(1).split('.')[-1])
# (Mezcla.mueve no es LazyItemScope.mueve: lo que se le pide a un objeto no es de Compose)
LLAMA = re.compile(r'\bLocal[A-Z]\w*\.current\b|(?<![\w.])(?:' + '|'.join(sorted(nuestras | DE_COMPOSE)) + r')\s*(?:<[^>]*>\s*)?[({]'
                   r'|(?<=\bModifier)\.(?:' + '|'.join(sorted(nuestras)) + r')\s*\(')
SUELTA = re.compile(r'(@Composable[^\n]*\n?\s*)?(?:(?:internal|private|override|public)\s+)*fun\s+(?:<[^>]*>\s*)?(\w+)\s*\(')

malas = 0
for f, s in textos.items():
    # (y si el archivo tiene una suya con ese nombre que no es de Compose, es esa)
    propias = {m.group(2) for m in SUELTA.finditer(s) if not m.group(1)} - {m.group(1) for m in CABEZA.finditer(s)}
    for m in re.finditer(r'&&', s):
        i = m.end()
        par = lla = 0
        while i < len(s):          # hasta donde acaba esa condición
            c = s[i]
            if c in '([':
                par += 1
            elif c in ')]':
                par -= 1
                if par < 0:
                    break
            elif c == '{':
                lla += 1
            elif c == '}':
                lla -= 1
                if lla < 0:
                    break
            elif par == 0 and lla == 0 and (c in ';,' or c == '\n' and s[m.end():i].strip() and not re.match(r'\s*(?:&&|\|\||\?:|\.)', s[i:i + 80])):
                break
            i += 1
        # (lo que va dentro de unas llaves que no son de Compose, como un clic, no cuenta: se quita, salvo las de remember)
        trozo = s[m.end():i]
        toca = LLAMA.search(trozo)
        if toca and re.match(r'\w*', toca.group(0)).group(0) not in propias and trozo[:toca.start()].count('{') == trozo[:toca.start()].count('}'):
            malas += 1
            print(f"FALLA · {os.path.basename(f)}:{s.count(chr(10), 0, m.start()) + 1}: && {' '.join(trozo.split())[:150]}")
print(f"{'BIEN' if not malas else 'FALLA'} · nada de Compose detrás de un «&&» ({len(textos)} archivos, {len(nuestras)} funciones nuestras que devuelven algo, {malas} malas)")
sys.exit(1 if malas else 0)
