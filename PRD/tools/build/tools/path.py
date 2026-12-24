"""Longest chain that hangs on each open package. python path.py [how many]"""
import re, sys, pathlib, collections, functools
sys.stdout.reconfigure(encoding='utf-8')
b = pathlib.Path(__file__).resolve().parents[1]; prd = b.parents[1]
ids = lambda n: (b / n).read_text().split() if (b / n).exists() else []
have = set(ids('done.txt') + ids('doing.txt'))
packs = collections.OrderedDict(); st = 0
for line in (prd / '10-build-plan.md').read_text(encoding='utf-8').split('\n'):
    m = re.match(r'## Stage (\d)', line); st = int(m[1]) if m else st
    m = re.match(r'\| PK-(\w+) \| (.+?) \| (\w) \| (.+?) \|', line)
    if m: packs[m[1]] = (m[2], m[3], [] if m[4] == '–' else m[4].split(', '), st)
kids = {k: [i for i, v in packs.items() if k in v[2] and i not in have] for k in packs}
w = {'S': 1, 'M': 2, 'L': 3}
@functools.lru_cache(None)
def far(k): return w[packs[k][1]] + max([far(c) for c in kids[k]], default=0)
def path(k): return [k] + (path(max(kids[k], key=far)) if kids[k] else [])
@functools.lru_cache(None)
def below(k): return frozenset(kids[k]).union(*[below(c) for c in kids[k]]) if kids[k] else frozenset()
left = [k for k in packs if k not in have]
ready = [k for k in left if all(d in have for d in packs[k][2])]
print(len(left), 'open,', len(ready), 'ready')
for k in sorted(ready, key=lambda k: (-far(k), -len(below(k)))): print(f'{far(k):3} {len(below(k)):3}  {k:5}{packs[k][1]} s{packs[k][3]}  {packs[k][0]}   ' + ' '.join(path(k)[1:]))
