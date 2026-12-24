"""Watches the build for N minutes and ends early when something needs a look: python watch.py 25"""
import ctypes, pathlib, re, shutil, sys, time
sys.path.insert(0, __file__.replace('\\', '/').rpartition('/')[0] or '.')   # some Pythons don't look beside the script
from g import B, ROOT
end = time.time() + 60 * float(sys.argv[1]); low = 0; why = 'time is up'
class M(ctypes.Structure): _fields_ = [('l', ctypes.c_ulong), ('load', ctypes.c_ulong)] + [(n, ctypes.c_ulonglong) for n in ('tp', 'ap', 'tc', 'ac', 'tv', 'av', 'x')]
def mem(): m = M(); m.l = ctypes.sizeof(M); ctypes.windll.kernel32.GlobalMemoryStatusEx(ctypes.byref(m)); return m.ap / 2**30, m.ac / 2**30
begin = len((B / 'times.log').read_text().splitlines()); least = 99; seen, moved = begin, time.time()
while time.time() < end:
    free = shutil.disk_usage(ROOT).free / 2**30; ram, commit = mem(); least = min(least, ram); low = low + 1 if ram < 0.35 or commit < 3 else 0
    seen, moved = (n, time.time()) if (n := len((B / 'times.log').read_text().splitlines())) != seen else (seen, moved)
    waiting = sum(time.time() - q.stat().st_mtime < 25 for q in list((B / 'queue-gradle').glob('*.t')) if q.exists())
    if waiting > 3 and time.time() - moved > 330: why = f'the queue has not moved for {time.time() - moved:.0f}s'; break
    if free < 6: why = f'only {free:.1f} GB free on the disk'; break
    if low > 8: why = f'memory is short: {ram:.1f} GB free, {commit:.1f} GB more can be promised'; break
    time.sleep(max(1, min(20, end - time.time())))
rows = [re.match(r'(\S+) (\S+) (?:second )?waited (\d+) took (\d+) exit (\d+) (.*)', l) for l in (B / 'times.log').read_text().splitlines()[begin:]]; rows = [r for r in rows if r]
w = [int(r[3]) for r in rows]; t = [int(r[4]) for r in rows]
print(f'{why}: {len(rows)} builds, busy {sum(t) / 60:.0f} min, mean wait {sum(w) / max(1, len(w)):.0f}s, longest {max(w, default=0)}s, mean build {sum(t) / max(1, len(t)):.0f}s, beside another {sum(' second ' in l for l in (B / "times.log").read_text().splitlines()[begin:])}, whole runs {sum(":app:assembleDebug" in r[6] for r in rows)}; {shutil.disk_usage(ROOT).free / 2**30:.0f} GB free on the disk, least memory {least:.1f} GB, waiting now {sum(time.time() - p.stat().st_mtime < 25 for p in (B / "queue-gradle").glob("*.t"))}')
