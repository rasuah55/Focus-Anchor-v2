"""One Gradle build at a time on this computer. From a working copy:  bash g.sh :core:test --tests "dev.oneapp.core.tasks.*"
The very first build on a new computer has to fetch the libraries:  ONLINE=1 bash g.sh :core:test
Builds queue: first come, first served. Prints only what matters; the whole output is in build.log."""
import ctypes, glob, html, json, os, pathlib, re, subprocess, sys, threading, time
WIN = os.name == 'nt'
def root():
    """The project folder (the repository with main), also when this file runs from a working copy."""
    r = subprocess.run(['git', '-C', str(pathlib.Path(__file__).resolve().parent), 'rev-parse', '--path-format=absolute', '--git-common-dir'], capture_output=True, text=True, encoding='utf-8')
    return pathlib.Path(r.stdout.strip()).parent
ROOT = root(); B = ROOT / 'work'; (B / 'tmp').mkdir(parents=True, exist_ok=True)   # git ignores work/; nothing goes to the computer's temp folder
ME = {f'GIT_{who}_{what}': value for who in ('AUTHOR', 'COMMITTER') for what, value in (('NAME', 'Claude'), ('EMAIL', 'noreply@anthropic.com'))}
def top():
    """The folder with gradlew, from anywhere in a working copy."""
    for d in (pathlib.Path.cwd(), *pathlib.Path.cwd().parents):
        for t in (d, d / 'app'):
            if (t / 'gradlew').exists(): return t
    print('Run this from a working copy (work/w1 …).'); sys.exit(2)

# The computer has little memory to spare: smaller limits than gradle.properties, the same for every copy, or a second helper would start.
SMALL = ['-Dorg.gradle.jvmargs=-Xmx2g -Dfile.encoding=UTF-8', '-Pkotlin.daemon.jvmargs=-Xmx1536m', f'-Dorg.gradle.workers.max={min(8, os.cpu_count() or 4)}']

class Mem(ctypes.Structure): _fields_ = [('l', ctypes.c_ulong), ('load', ctypes.c_ulong)] + [(n, ctypes.c_ulonglong) for n in ('tp', 'ap', 'tc', 'ac', 'tv', 'av', 'x')]
def mem(): m = Mem(); m.l = ctypes.sizeof(Mem); ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m)); return m
def free_gb():
    if WIN: return min(mem().ap / 2**30, mem().ac / 2**30 - 4)
    try: return int(re.search(r'MemAvailable:\s+(\d+)', pathlib.Path('/proc/meminfo').read_text())[1]) / 2**20
    except (OSError, TypeError): return 99
TINY = WIN and mem().tp / 2**30 < 12   # 8 GB: Kotlin compiles inside Gradle's helper, at most two things at a time, and all of it takes longer. Builds are started in the background there, so they may wait
if TINY: SMALL = ['-Dorg.gradle.jvmargs=-Xmx1800m -XX:MaxMetaspaceSize=768m -XX:+UseSerialGC -Dfile.encoding=UTF-8', '-Pkotlin.compiler.execution.strategy=in-process', '-Dorg.gradle.workers.max=2']
ROOM = 1.7 if WIN else 5   # GB that must be free before a second build may run beside the first; on Linux that is free memory only, so more of it

class Gate:
    """One at a time, in the order of asking. A waiting or running process keeps its file fresh; one that was killed drops out by itself."""
    def __init__(self, name, longest=480):
        self.dir = B / f'queue-{name}'; self.dir.mkdir(exist_ok=True); self.lock = None
        self.locks = [B / f'{name}.run'] + ([B / f'{name}2.run'] if name == 'gradle' else [])
        self.copy, self.longest, self.waited = top().parent.name, 7200 if TINY or not WIN and name == 'in' else longest, 0
        self.ticket = self.dir / f'{self.copy}-{os.getpid()}.t'; self.place = self.dir / f'{self.copy}.place'; self.stop = threading.Event()
    def fresh(self, p, s):
        try: return time.time() - p.stat().st_mtime < s
        except OSError: return False
    def old(self, p, s):
        """The first build has run for s seconds, so its memory shows. Its file says when it began."""
        try: return time.time() - float(p.read_text().split()[-1]) > s
        except (OSError, ValueError, IndexError): return False
    def __enter__(self):
        asked = time.time()
        if self.fresh(self.place, 240): asked = min(asked, float(self.place.read_text()))
        self.place.unlink(missing_ok=True); self.ticket.write_text(str(asked)); start = time.time()
        while True:
            os.utime(self.ticket)
            before = False
            for t in self.dir.glob('*.t'):
                if t == self.ticket or not self.fresh(t, 25): continue
                try: before = before or float(t.read_text() or 9e18) < asked
                except (OSError, ValueError): pass
            if not before:
                got = None
                for lock in self.locks:
                    beside = [o for o in self.locks if o != lock and self.fresh(o, 60)]
                    if beside and (free_gb() < ROOM or not self.old(beside[0], 8)): continue
                    if lock.exists() and not self.fresh(lock, 60): lock.unlink(missing_ok=True)
                    try: os.close(os.open(lock, os.O_CREAT | os.O_EXCL | os.O_WRONLY)); got = lock; break
                    except (FileExistsError, PermissionError): pass
                if got: self.lock = got; break
            if time.time() - start > self.longest:
                self.place.write_text(str(asked)); self.ticket.unlink(missing_ok=True)
                print(f'Still waiting after {time.time() - start:.0f}s. Run the same command again now: the place in the queue is kept.'); sys.exit(3)
            time.sleep(0.7)
        self.waited = int(time.time() - start); self.ticket.unlink(missing_ok=True); self.lock.write_text(f'{self.copy} {time.time()}')
        def beat():
            while not self.stop.wait(5):
                try: os.utime(self.lock)
                except OSError: pass
        threading.Thread(target=beat, daemon=True).start(); return self
    def __exit__(self, *_): self.stop.set(); self.lock.unlink(missing_ok=True)

def gradle(args):
    """Runs the build of this working copy; returns its exit code."""
    here = top(); os.chdir(here); web = bool(os.environ.get('ONLINE'))
    with Gate('gradle') as gate:
        start = time.time()
        for f in glob.glob('*/build/test-results/**/*.xml', recursive=True):
            try: os.remove(f)
            except OSError: pass
        whole = ':app:assembleDebug' in args; most = 3600 if web else (420 if whole else 240) * (5 if TINY else 1 if WIN else 3)
        with open('build.log', 'wb') as out:
            run = subprocess.Popen([str(here / ('gradlew.bat' if WIN else 'gradlew')), *([] if web else ['--offline']), '--console=plain', *SMALL, *args], stdout=out, stderr=subprocess.STDOUT, stdin=subprocess.DEVNULL, start_new_session=not WIN, env=dict(os.environ, TMP=str(B / 'tmp'), TEMP=str(B / 'tmp'), TMPDIR=str(B / 'tmp')))
            try: code = run.wait(most)
            except subprocess.TimeoutExpired:   # A test that waits for ever would block everybody else's builds.
                subprocess.run(['taskkill', '/T', '/F', '/PID', str(run.pid)], capture_output=True) if WIN else os.killpg(run.pid, 9); code = 124
                print(f'STOPPED after {most}s: something hangs, most likely a test that waits for ever (a flow that never ends, a lock, a real clock). Find it by reading; run one test class at a time.')
        log = open('build.log', encoding='utf-8', errors='replace').read().replace('\r\n', '\n')
        wrong = sorted({re.sub(r'file:///\S*?/(core|data|app|desktop|wake)/', r'\1/', l) for l in log.split('\n') if re.match(r'e: |error:', l) or 'error: [ksp]' in l or 'Unresolved' in l})
        print('\n'.join(wrong[:25])) if wrong else None
        ran = bad = 0
        for f in glob.glob('*/build/test-results/**/*.xml', recursive=True):
            s = open(f, encoding='utf-8').read(); ran += len(re.findall('<testcase ', s))
            for m in re.finditer(r'<testcase name="([^"]+)" classname="([^"]+)"[^>]*>\s*<failure message="([^"]*)"[^>]*>(.*?)</failure>', s, re.S):
                bad += 1; at = re.search(r'at dev\.oneapp\.[^\n]*\((\w+\.kt:\d+)\)', m[4])
                if bad <= 12: print('TEST FAILED', m[2].split('.')[-1] + '.' + m[1], '->', html.unescape(m[3])[:600].replace('\n', ' '), 'at', at[1] if at else '?')
        print(f'tests run: {ran}, failed: {bad}')
        if code and 'What went wrong' in log: print('\n'.join(log[log.index('What went wrong'):].split('\n')[:8]))
        if code and 'offline mode' in log: print('A library is missing on this computer. Once, with internet: ONLINE=1 bash g.sh ' + ' '.join(args))
        took = int(time.time() - start)
        with open(B / 'times.log', 'a') as t: t.write(f'{time.strftime("%H:%M", time.gmtime())} {gate.copy} {"second " if gate.lock.name == "gradle2.run" else ""}waited {gate.waited} took {took} exit {code} {" ".join(args)}\n')
        print('BUILD SUCCESSFUL' if code == 0 else 'BUILD FAILED', f'(waited {gate.waited}s, took {took}s)'); return code

if __name__ == '__main__':
    sys.stdout.reconfigure(encoding='utf-8'); sys.exit(gradle(sys.argv[1:]))
