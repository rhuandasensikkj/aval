# -*- coding: utf-8 -*-
import os, sys, io, re, glob, socket, shutil, zipfile, subprocess, platform, datetime, importlib.util

ROOT = os.getcwd()
buf = io.StringIO()
OUTFILE = os.path.join(ROOT, "diag.txt")
SKIP_DIRS = {".git","__pycache__","venv",".venv","env","node_modules",".buildozer","build","dist",".idea",".vscode",".gradle","gradle","obj",".mypy_cache",".pytest_cache",".tox","site-packages","__MACOSX","bin"}

def w(s=""): buf.write(str(s) + "\n")
def sec(t): w(); w("="*72); w("== " + t); w("="*72)

def run(cmd, timeout=25):
    try:
        p = subprocess.run(cmd, capture_output=True, text=True, timeout=timeout,
                           errors="replace", shell=isinstance(cmd, str))
        o = ((p.stdout or "") + (p.stderr or "")).strip()
        return o if o else "(vazio)"
    except FileNotFoundError:
        return "(nao instalado)"
    except subprocess.TimeoutExpired:
        return "(timeout)"
    except Exception as e:
        return "(erro: %r)" % (e,)

def walk():
    for dp, dns, fns in os.walk(ROOT):
        dns[:] = sorted(d for d in dns if d not in SKIP_DIRS and not d.startswith("."))
        for f in sorted(fns):
            if f.endswith((".pyc",".pyo")): continue
            yield os.path.join(dp, f)

def rel(p):
    try: return os.path.relpath(p, ROOT)
    except: return p

def size(p):
    try: return os.path.getsize(p)
    except: return -1

sec("0. CABECALHO")
w("gerado em: " + datetime.datetime.now().isoformat())
w("raiz: " + ROOT)
w("cwd: " + os.getcwd())

sec("1. SISTEMA")
w("platform: " + platform.platform())
w("os: %s %s %s" % (platform.system(), platform.release(), platform.machine()))
w("hostname: " + socket.gethostname())
try:
    s = socket.socket(socket.AF_INET, socket.SOCK_DGRAM); s.connect(("8.8.8.8", 80))
    w("ip local: " + s.getsockname()[0]); s.close()
except Exception as e: w("ip local: (erro %r)" % e)

sec("2. FERRAMENTAS")
for name, cmd in [("python", [sys.executable, "--version"]), ("pip", [sys.executable, "-m", "pip", "--version"]),
                  ("git", "git --version"), ("node", "node -v"), ("npm", "npm -v"),
                  ("java", "java -version"), ("gradle", "gradle -v"), ("buildozer", "buildozer version"),
                  ("adb", "adb devices"), ("aapt", "aapt version"), ("keytool", "keytool -help")]:
    w("-- %s: %s" % (name, run(cmd).splitlines()[0] if run(cmd) not in ("(nao instalado)","(vazio)") else run(cmd)))

sec("3. PYTHON / DEPENDENCIAS")
w("executavel: " + sys.executable)
w("versao: " + sys.version.replace("\n", " "))
w("prefix: " + sys.prefix)
w("venv ativo: " + str(sys.prefix != getattr(sys, "base_prefix", sys.prefix)))
w("-- pip freeze (limite 250):")
w("\n".join(run([sys.executable, "-m", "pip", "freeze"]).splitlines()[:250]))
w("-- pip check:")
w(run([sys.executable, "-m", "pip", "check"]))

sec("4. ESTRUTURA")
lines, total = [], 0
for p in walk():
    total += 1
    r = rel(p)
    depth = 0 if os.sep not in r else r.count(os.sep)
    if depth > 5: continue
    lines.append("%s%s  [%s bytes]" % ("  "*depth, r, size(p)))
    if len(lines) > 700:
        lines.append("... (truncado)"); break
w("\n".join(lines) if lines else "(vazio)")
w("\ntotal de arquivos (sem dirs ignorados): %d" % total)

sec("5. CONTAGEM DE LINHAS")
for p in walk():
    if p.endswith((".py",".js",".java",".kt",".html",".xml",".kv",".sh")):
        try:
            n = sum(1 for _ in open(p, "r", encoding="utf-8", errors="replace"))
            w("%5d  %s" % (n, rel(p)))
        except Exception as e: w("   ??  %s (%r)" % (rel(p), e))

sec("6. CHECAGEM DE SINTAXE (py_compile)")
py_files = [p for p in walk() if p.endswith(".py")]
errs = 0
for p in py_files:
    r = subprocess.run([sys.executable, "-m", "py_compile", p], capture_output=True, text=True, errors="replace", cwd=ROOT)
    if r.returncode != 0:
        errs += 1
        w("FALHA %s\n%s\n" % (rel(p), (r.stderr or "").strip()[:500]))
w("arquivos .py verificados: %d | com falha: %d" % (len(py_files), errs))

sec("7. MODULOS IMPORTADOS E AUSENTES")
local = {os.path.splitext(os.path.basename(p))[0] for p in py_files}
std = set(getattr(sys, "stdlib_module_names", ()))
mods = set()
for p in py_files:
    try: txt = open(p, "r", encoding="utf-8", errors="replace").read()
    except: continue
    for m in re.findall(r"(?m)^\s*(?:from|import)\s+([A-Za-z_][\w.]*)", txt):
        mods.add(m.split(".")[0])
faltando = []
for m in sorted(mods):
    if m in std or m in local or m in ("__future__",): continue
    try:
        if importlib.util.find_spec(m) is None: faltando.append(m)
    except Exception: faltando.append(m + " (?)")
w("imports de terceiros detectados: " + (", ".join(sorted(mods - std - local)) or "(nenhum)"))
w("AUSENTES no ambiente: " + (", ".join(faltando) or "(nenhum)"))

sec("8. ARQUIVOS-CHAVE")
CFG_N = {"requirements.txt","buildozer.spec","pyproject.toml","setup.py","setup.cfg","dockerfile","docker-compose.yml",".env","config.json","config.py","settings.py",".gitignore"}
CFG_E = {".spec",".toml",".ini",".cfg",".yml",".yaml",".json",".env",".jks",".keystore"}
SRC_E = {".py",".js",".ts",".html",".java",".kt",".gradle",".xml",".kv",".sh",".bat",".ps1"}
KEY = {"main","app","server","client","panel","bot","start","run","init","core","config"}
def score(p):
    b = os.path.basename(p).lower(); e = os.path.splitext(b)[1]
    if b in CFG_N or b == "androidmanifest.xml": return 0
    if e in CFG_E: return 1
    if os.path.splitext(b)[0] in KEY: return 2
    if e in SRC_E: return 3
    return 9
cand = sorted([p for p in walk() if score(p) < 9], key=lambda p: (score(p), size(p)))
lidos = 0
for p in cand:
    if lidos >= 30: break
    lidos += 1
    w("\n----- %s (%d bytes) -----" % (rel(p), size(p)))
    try:
        txt = open(p, "r", encoding="utf-8", errors="replace").read()
    except Exception as e:
        w("(erro ao ler: %r)" % e); continue
    if len(txt) > 60000 or score(p) > 0:
        ls = txt.splitlines()
        w("\n".join(ls[:160]))
        if len(ls) > 160: w("... (%d linhas restantes)" % (len(ls) - 160))
    else:
        w(txt)
w("\narquivos lidos: %d de %d candidatos" % (lidos, len(cand)))

sec("9. GREP: IPs, PORTAS, URLS, SEGREDOS, PALAVRAS-CHAVE")
PAT = {
 "IP": r"\b(?:\d{1,3}\.){3}\d{1,3}\b",
 "URL": r"https?://[^\s'\"<>)]+",
 "porta": r"(?i)\bport\s*[=:]\s*\d+",
 "segredo": r"(?i)(password|senha|secret|token|api[_-]?key|bearer|authorization|chave)\s*[=:]\s*\S+",
 "kw": r"(?i)\b(flask|fastapi|uvicorn|socket\.|requests\.|subprocess|streamlit|pyinstaller|kivy|buildozer|webrtc|adb|sqlite|jwt)\b",
}
for label, pat in PAT.items():
    w("\n-- %s:" % label)
    hits, seen = 0, set()
    for p in walk():
        if not p.endswith((".py",".js",".html",".json",".yml",".yaml",".ini",".cfg",".toml",".spec",".env",".txt",".sh",".bat",".xml",".kv")): continue
        if size(p) > 400000: continue
        try: txt = open(p, "r", encoding="utf-8", errors="replace").read()
        except: continue
        for i, ln in enumerate(txt.splitlines(), 1):
            m = re.search(pat, ln)
            if not m: continue
            k = (rel(p), ln.strip()[:180])
            if k in seen: continue
            seen.add(k); hits += 1
            w("%s:%d: %s" % (rel(p), i, ln.strip()[:180]))
            if hits >= 80: break
        if hits >= 80: break
    if not hits: w("(nada)")

sec("10. PORTAS ESCUTANDO E PROCESSOS")
if platform.system() == "Windows":
    w(run("netstat -ano | findstr /i LISTENING"))
    w("-- processos python/node/java:")
    w(run('tasklist | findstr /i "python node java adb"'))
else:
    w(run("ss -tulpn") if shutil.which("ss") else run("netstat -tulpn"))
    w("-- processos:")
    w(run('ps aux | grep -iE "python|node|java|adb" | grep -v grep'))

sec("11. APK / BUILD / ASSINATURA")
apks = [p for p in walk() if p.lower().endswith(".apk")]
w("APKs encontrados: " + (", ".join(rel(a) for a in apks) or "(nenhum)"))
for a in apks[:5]:
    w("\n-- %s (%d bytes)" % (rel(a), size(a)))
    try:
        with zipfile.ZipFile(a) as z:
            w("\n".join(z.namelist()[:200]))
    except Exception as e: w("(erro zip: %r)" % e)
    for tool in ("aapt", "aapt2", "apkanalyzer"):
        if shutil.which(tool):
            w(run([tool, "dump", "badging", a] if tool != "apkanalyzer" else [tool, "manifest", "print", a]))
            break
w("\n-- keystores: " + (", ".join(rel(p) for p in walk() if p.endswith((".jks",".keystore"))) or "(nenhum)"))
w("\n-- arquivos de build: " + (", ".join(rel(p) for p in walk() if os.path.basename(p).lower() in ("buildozer.spec","build.gradle","settings.gradle","gradle.properties","pyproject.toml","*.spec")) or "(nenhum)"))

sec("12. LOGS")
logs = [p for p in walk() if p.lower().endswith(".log") or os.path.basename(p).lower() in ("nohup.out","out.txt","error.txt","stderr.txt","stdout.txt","logcat.txt")]
if not logs: w("(nenhum log encontrado)")
for p in logs[:10]:
    w("\n----- %s (%d bytes) -----" % (rel(p), size(p)))
    try:
        ls = open(p, "r", encoding="utf-8", errors="replace").read().splitlines()
        w("\n".join(ls[-80:]))
    except Exception as e: w("(erro: %r)" % e)

sec("13. GIT")
if os.path.isdir(os.path.join(ROOT, ".git")):
    w("-- branch: " + run("git rev-parse --abbrev-ref HEAD"))
    w("-- status:"); w(run("git status --short"))
    w("-- ultimos commits:"); w(run("git log --oneline -10"))
else:
    w("(nao e repositorio git)")

sec("14. VARIAVEIS DE AMBIENTE RELEVANTES")
for k in sorted(os.environ):
    if re.search(r"(?i)(android|java|gradle|python|token|key|secret|pass|host|ip|port|db|url)", k):
        v = os.environ[k]
        w("%s=%s" % (k, v if len(v) < 200 else v[:200] + "..."))

sec("15. RESUMO")
w("arquivos: %d | .py: %d | erros de sintaxe: %d | modulos ausentes: %d | apks: %d | logs: %d"
  % (total, len(py_files), errs, len(faltando), len(apks), len(logs)))

with open(OUTFILE, "w", encoding="utf-8") as f:
    f.write(buf.getvalue())
print("OK -> " + OUTFILE)
