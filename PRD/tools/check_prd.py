"""Checks the PRD: python tools/check_prd.py [area ...]   Run it from the PRD folder. No area = everything, plus coverage."""
import re, sys, pathlib
sys.stdout.reconfigure(encoding='utf-8')
root = pathlib.Path(__file__).resolve().parent.parent
core = root / 'starter/core/src/main/kotlin/dev/oneapp/core'
read = lambda p: p.read_text(encoding='utf-8')
points = dict(re.findall(r'\*\*([A-Z]\d+-\d\d)\*\* (.+)', read(root / 'reference/intent-points.md')))
settings = set(re.findall(r'(?:int|num|flag|text|words)\("([^"]+)"', read(core / 'settings/Settings.kt')))
actions = set(re.findall(r'data (?:class|object) (\w+)', read(core / 'action/Action.kt')))
model = read(core / 'model/Rows.kt') + read(core / 'model/Parts.kt') + read(core / 'model/Enums.kt')
prefixes = {k.split('.')[0] for k in settings}
labels = ['What happens.', 'What I see.', 'Limits.', 'Without AI.', 'Without internet or money.', 'Log and undo.', 'Costs.', 'It passes when', 'For the builder.']
banned = re.compile(r'\b(overdue|streak|backlog|TBD|TODO)\b')
names = sys.argv[1:] or sorted(p.stem for p in (root / 'areas').glob('*.md') if not p.stem.startswith('_'))
bad, covered, reqs, packs, handled = [], {}, {}, {}, {}
for n in names:
    t = read(root / f'areas/{n}.md'); say = lambda m: bad.append(f'{n}: {m}')
    parts = re.split(r'(?m)^## ', t)
    heads = [p.split('\n')[0].strip() for p in parts[1:]]
    if heads != ['Requirements', 'Actions', 'Decided here', 'Packages']: say(f'parts are {heads}')
    body = {p.split('\n')[0].strip(): p for p in parts[1:]}
    for m in re.finditer(r'(?ms)^### ([A-Z]\d+\.\d+) · (.+?)\n(.*?)(?=^### |\Z)', body.get('Requirements', '')):
        rid, title, text = m[1], m[2], m[3]; reqs[rid] = (n, title)
        first = re.match(r'(Must|Should|Bonus) · covers (.+)', text)
        if not first: say(f'{rid}: no priority or covers line'); continue
        for c in re.findall(r'[A-Z]\d+-\d\d', first[2]):
            if c not in points: say(f'{rid}: unknown point {c}')
            covered.setdefault(c, []).append(rid)
        at = [text.find(f'**{l}**') for l in labels]
        if -1 in at: say(f'{rid}: missing {[l for l, a in zip(labels, at) if a == -1]}')
        elif at != sorted(at): say(f'{rid}: labels out of order')
        checks = text[text.find('**It passes when**'):text.find('**For the builder.**')]
        if len(re.findall(r'(?m)^\d+\. ', checks)) < 2: say(f'{rid}: fewer than two checks')
    for m in re.finditer(r'(?m)^\| `(\w+)`', body.get('Actions', '')):
        if m[1] not in actions: say(f'unknown action {m[1]}')
        handled.setdefault(m[1], []).append(n)
    for m in re.finditer(r'(?ms)^### (PK-\w+) · (.+?)\n(.*?)(?=^### |\Z)', body.get('Packages', '')):
        packs[m[1]] = (n, m[2], m[3])
        if not re.match(r'(S|M|L) · (after .+?|first) · covers ', m[3]): say(f'{m[1]}: first line should be "S · after … · covers …"')
        for l in ('**Read:**', '**Write:**', '**Do:**', '**Passes when:**', '**Check:**'):
            if l not in m[3]: say(f'{m[1]}: missing {l}')
    for k in set(re.findall(r'`([a-zA-Z]+\.[a-zA-Z]+)`', t)):
        if k.split('.')[0] in prefixes and k not in settings and not re.search(r'\b' + k.split('.')[1] + r'\b', model): say(f'unknown setting {k}')
    for m in re.finditer(r'\[\\?\*?~?[₹\d][^\]\n]{0,30}\](?!\()', t): say(f'number in brackets: {m[0]}')
    for line in t.split('\n'):
        if banned.search(line) and not re.search(r'(?i)never|no word|isn.t', line): say(f'banned word: {line.strip()[:90]}')
    for f in set(re.findall(r'`((?:\d\d-[\w-]+|areas/[\w-]+|reference/[\w./-]+|research/[\w.-]+)\.(?:md|json|kt|ts))`', t)):
        if not (root / f).exists() and not re.match(r'(04|08|09|10|11|12)-|areas/', f): say(f'no such file {f}')
for p, (n, _, text) in packs.items():
    for a in re.findall(r'PK-\w+', text.split('\n')[0]):
        if a not in packs and not sys.argv[1:]: bad.append(f'{n}: {p} comes after unknown {a}')
    for r in re.findall(r'\b([A-Z]\d+\.\d+)\b', text.split('\n')[0]):
        if r not in reqs and not sys.argv[1:]: bad.append(f'{n}: {p} covers unknown {r}')
print(f'{len(reqs)} requirements, {len(packs)} packages, {len(covered)} of {len(points)} points covered')
if not sys.argv[1:]:
    process = set(re.findall(r'(?m)^\| ((?:[EW]\d-\d\d(?:, )?)+)', read(root / '12-coverage.md')) and re.findall(r'\b[EW]\d-\d\d\b', read(root / '12-coverage.md').split('<!--')[0]))
    bad += [f'NOT COVERED {k}: {v[:110]}' for k, v in points.items() if k not in covered and k not in process]
    bad += [f'ACTION handled by {handled.get(a, "nobody")}: {a}' for a in sorted(actions) if len(handled.get(a, [])) != 1]
    built = set(re.findall(r'\b[A-Z]\d+\.\d+\b', ' '.join(t.split('\n')[0] for _, _, t in packs.values())))
    bad += [f'NO PACKAGE for {r} ({n})' for r, (n, _) in reqs.items() if r not in built]
print('\n'.join(bad) or 'All good.')
