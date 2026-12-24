"""Writes the generated half of 04-actions, 10-build-plan, 11-decisions and 12-coverage from the area files.
Run it from the PRD folder after changing an area: python tools/make_lists.py
What stands above the marker line in each of those files is written by hand and stays."""
import re, sys, pathlib, collections
sys.stdout.reconfigure(encoding='utf-8')
root = pathlib.Path(__file__).resolve().parent.parent
MARK = '<!-- From here on written by tools/make_lists.py -->'
read = lambda p: (root / p).read_text(encoding='utf-8')
def fill(name, text):
    head = read(name).split(MARK)[0].rstrip()
    (root / name).write_text(head + '\n\n' + MARK + '\n\n' + text.strip() + '\n', encoding='utf-8', newline='\n')

ORDER = ['notes', 'desktop', 'projects', 'tasks', 'research', 'topics', 'channels', 'digest', 'opportunities', 'posts', 'growth', 'assistant', 'money-privacy', 'app']
areas = {a: read(f'areas/{a}.md') for a in ORDER}
part = lambda t, h: re.split(r'(?m)^## ', t[t.index('## ' + h) + 3:])[0]
title = lambda a: re.match(r'# (.+)', areas[a])[1]

# ---- 04: actions
code = read('starter/core/src/main/kotlin/dev/oneapp/core/action/Action.kt')
notai = set(re.findall(r'"([a-z_]+)"', re.search(r'NOT_FOR_AI[^=]*= setOf\((.*?)\)', code, re.S)[1])) if 'NOT_FOR_AI' in code else set()
serial = dict((c, s) for s, c in re.findall(r'@SerialName\("(\w+)"\) data (?:class|object) (\w+)', code))
UNASKED = set('FileNote BackUp SendToDesktop SetProjectState AddTask EditTopic PauseTopic ResumeTopic StopTopic SetTaste BuildDigest JudgeSource SuggestPosts DigDeeper CheckNow ResumeTimer'.split())
out = []
for a in ORDER:
    rows = re.findall(r'(?m)^\| `(\w+)` \| (.+?) \| (.+?) \| (.+?) \|$', part(areas[a], 'Actions'))
    if rows:
        out += [f'## {title(a)}', '', '| Action | What it changes | The line | Undo | Who |', '| --- | --- | --- | --- | --- |']
        out += [f'| `{n}` | {c} | {l} | {u} | ' + ('me, the app' if n in UNASKED else 'me') + ('' if serial.get(n) in notai else ', the in-app AI') + ' |' for n, c, l, u in rows] + ['']
fill('04-actions.md', '\n'.join(out))

# ---- packages
class Pack: pass
packs = {}
sources = [(a, part(areas[a], 'Packages')) for a in ORDER]
if (root / '09-tests.md').exists() and '## Packages' in read('09-tests.md'): sources.append(('09-tests', part(read('09-tests.md'), 'Packages')))
for a, text in sources:
    for m in re.finditer(r'(?ms)^### (PK-\w+) · (.+?)\n(.*?)(?=^### |\Z)', text):
        p = Pack(); p.id, p.title, p.area = m[1], m[2], a
        first = m[3].split('\n')[0]; p.size = first[0]
        p.after = re.findall(r'PK-\w+', first.split('covers')[0]); p.covers = re.findall(r'[A-Z]\d+\.\d+', first)
        w = re.search(r'(?m)^- \*\*Write:\*\* (.+)$', m[3]); line = w[1] if w else ''
        p.files = [f for f in re.findall(r'[\w/….-]*?(\w+\.(?:kts?|xml|md|json))', line)]; packs[p.id] = p
unknown = [(p.id, d) for p in packs.values() for d in p.after if d not in packs]
for i, d in unknown: print('UNKNOWN', i, 'after', d); packs[i].after.remove(d)

# the stage a package belongs to by what it is about; shared parts then move to the stage that first needs them
def base(p):
    n = p.id[3:]; k = re.match(r'[A-Z]+', n)[0]; i = int(re.sub(r'\D', '', n) or 0)
    special = {'N21': 6, 'DK11': 5, 'T13': 4, 'AP1': 1, 'AP2': 1, 'AP3': 1, 'AP6': 3, 'AP14': 3, 'AP15': 3, 'AP16': 3, 'AP17': 7, 'AP18': 7, 'AP19': 7, 'A1': 2, 'A2': 2, 'A7': 2, 'A9': 2, 'P5': 6, 'P13': 6, 'P15': 6, 'P16': 5, 'P17': 5, 'P18': 7, 'CH6': 5, 'D3': 6, 'D4': 6, 'D9': 6, 'D16': 6, 'TP12': 7,
               'Q1': 2, 'Q2': 2, 'Q3': 4, 'Q4': 2, 'Q5': 4, 'Q6': 3, 'Q7': 4, 'Q8': 6, 'Q9': 5, 'Q10': 4, 'Q11': 6, 'Q13': 4, 'Q14': 1}
    return special.get(n) or {'N': 2, 'DK': 2, 'AP': 2, 'P': 3, 'T': 3, 'R': 4, 'TP': 4, 'CH': 4, 'D': 4, 'A': 5, 'M': 5, 'O': 6, 'PO': 6, 'G': 7, 'Q': 8}[k]
stage = {i: base(p) for i, p in packs.items()}
moved = True
while moved:
    moved = False
    for p in packs.values():
        for d in p.after:
            if stage[d] > stage[p.id]: stage[d] = stage[p.id]; moved = True
# waves: everything in one wave can be built side by side
def waves(s):
    left = [p for p in packs.values() if stage[p.id] == s]; done = {i for i in packs if stage[i] < s}; res = []
    while left:
        wave, files = [], set()
        for p in left:
            if all(d in done for d in p.after) and not files & {(p.area, f) for f in p.files if not f.startswith(('AppGraph', 'AndroidManifest', 'Screens'))}:
                wave.append(p); files |= {(p.area, f) for f in p.files}
        if not wave: print('CIRCLE in stage', s, [(p.id, [d for d in p.after if d not in done]) for p in left]); break
        res.append(wave); done |= {p.id for p in wave}; left = [p for p in left if p not in wave]
    return res
names = {1: 'Look and shell', 2: 'Notes and safety', 3: 'Projects and tasks', 4: 'Research by rules', 5: 'AI on top', 6: 'Learning, opportunities and ideas for posts', 7: 'Goals, habits and study', 8: 'The whole app'}
count = collections.Counter(stage.values()); out = [f'## The packages: {len(packs)}', '', '| Stage | Packages | S | M | L |', '| --- | --- | --- | --- | --- |']
for s in names: out.append(f'| {s}. {names[s]} | {count[s]} | ' + ' | '.join(str(sum(1 for i, p in packs.items() if stage[i] == s and p.size == z)) for z in 'SML') + ' |')
for s in names:
    out += ['', f'## Stage {s}: {names[s]}']
    for n, w in enumerate(waves(s), 1):
        out += ['', f'**Wave {s}.{n}**', '', '| Package | What | Size | After | Covers |', '| --- | --- | --- | --- | --- |']
        out += [f'| {p.id} | {p.title} | {p.size} | {", ".join(d[3:] for d in p.after) or "–"} | {", ".join(p.covers)} |' for p in w]
fill('10-build-plan.md', '\n'.join(out))

# ---- 11: decisions of each area
out = ['## Area by area', '', 'Smaller choices, made while the areas were written. Each area file has its own.', '']
for a in ORDER:
    rows = [r for r in re.findall(r'(?m)^\| (.+?) \| (.+?) \|$', part(areas[a], 'Decided here')) if r[0] not in ('Decision', '---')]
    if rows: out += [f'**{title(a)}**', '', '| Decision | Why |', '| --- | --- |'] + [f'| {d} | {w} |' for d, w in rows] + ['']
fill('11-decisions.md', '\n'.join(out))

# ---- 12: coverage
points = collections.OrderedDict(re.findall(r'\*\*([A-Z]\d+-\d\d)\*\* (.+)', read('reference/intent-points.md')))
ideas = collections.OrderedDict(re.findall(r'(?m)^## ([A-Z]\d+) · (.+)$', read('reference/intent-points.md')))
cov, reqs = collections.defaultdict(list), {}
for a in ORDER:
    for m in re.finditer(r'(?ms)^### ([A-Z]\d+\.\d+) · (.+?)\n(Must|Should|Bonus) · covers (.+?)$', areas[a]):
        reqs[m[1]] = (a, m[2], m[3])
        for c in re.findall(r'[A-Z]\d+-\d\d', m[4]): cov[c].append(m[1])
out = ['## Every point and the requirements that cover it', '', '| Idea | Points → requirements |', '| --- | --- |']
for i, t in ideas.items():
    if i[0] in 'EW': continue
    out.append(f'| **{i}** {t} | ' + ' · '.join(f'{k[-2:]} → {", ".join(cov[k]) or "**nothing**"}' for k in points if k.startswith(i + '-')) + ' |')
out += ['', '## Every requirement', '', '| Requirement | | Area |', '| --- | --- | --- |']
key = lambda r: (ideas and list(ideas).index(r.split('.')[0]), int(r.split('.')[1]))
out += [f'| {r} {reqs[r][1]} | {reqs[r][2]} | `areas/{reqs[r][0]}.md` |' for r in sorted(reqs, key=key)]
fill('12-coverage.md', '\n'.join(out))
print(f'{len(packs)} packages in {sum(len(waves(s)) for s in names)} waves; {len(reqs)} requirements; uncovered: {[k for k in points if k[0] not in "EW" and not cov[k]]}')
if 'why' in sys.argv:      # which packages were moved to an earlier stage than their subject, and for whom
    for s in names:
        for i, p in packs.items():
            if stage[i] == s and base(p) > s: print(f'stage {s}: {i} {p.title} (from {base(p)}), for', ', '.join(q.id for q in packs.values() if i in q.after and stage[q.id] == s))
