"""What can be built now. ../done.txt = ids in main; ../doing.txt = ids being built.
python next.py            ready packages by area, with size, stage and what they unlock
python next.py done N1 N2 …   mark as in main     python next.py doing N1 …   mark as being built     python next.py free N1 …   back to open"""
import re, sys, pathlib, collections
sys.stdout.reconfigure(encoding='utf-8')
b = pathlib.Path(__file__).resolve().parents[1]; prd = b.parents[1]
def ids(n): p = b / n; return [x for x in (p.read_text().split() if p.exists() else [])]
def put(n, l): (b / n).write_text(' '.join(dict.fromkeys(l)))
done, doing = ids('done.txt'), ids('doing.txt')
if len(sys.argv) > 2:
    l = [x.upper().replace('PK-', '') for x in sys.argv[2:]]
    if sys.argv[1] == 'done': done += l; doing = [x for x in doing if x not in l]
    if sys.argv[1] == 'doing': doing += l
    if sys.argv[1] == 'free': doing = [x for x in doing if x not in l]; done = [x for x in done if x not in l]
    put('done.txt', done); put('doing.txt', doing)
plan = (prd / '10-build-plan.md').read_text(encoding='utf-8'); packs = collections.OrderedDict(); st = 0
for line in plan.split('\n'):
    m = re.match(r'## Stage (\d)', line); st = int(m[1]) if m else st
    m = re.match(r'\| PK-(\w+) \| (.+?) \| (\w) \| (.+?) \|', line)
    if m: packs[m[1]] = (m[2], m[3], [] if m[4] == '–' else m[4].split(', '), st)
ready = [i for i, (t, z, a, s) in packs.items() if i not in done and i not in doing and all(x in done for x in a)]
print(f'{len(done)} of {len(packs)} in main, {len(doing)} being built: {" ".join(doing)}')
for i in ready:
    t, z, a, s = packs[i]; un = [k for k, v in packs.items() if i in v[2]]
    print(f'{s} {i:5} {z} {t}' + (f'  → {" ".join(un)}' if un else ''))
