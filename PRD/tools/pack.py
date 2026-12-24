"""Prints everything one package needs, on one sheet:  python tools/pack.py PK-T1
Run it from the PRD folder. It takes the package, its requirements, and the parts of the shared documents they lean on."""
import re, sys, pathlib
sys.stdout.reconfigure(encoding='utf-8')
root = pathlib.Path(__file__).resolve().parent.parent
read = lambda p: (root / p).read_text(encoding='utf-8')
pid = sys.argv[1].upper()
files = [p for p in (root / 'areas').glob('*.md') if not p.stem.startswith('_')] + [root / '09-tests.md']
for f in files:
    text = f.read_text(encoding='utf-8') if f.exists() else ''
    m = re.search(r'(?ms)^### ' + pid + r' · .+?(?=^### |^## |\Z)', text)
    if m: break
else: sys.exit(f'No package {pid}')
pack = m[0].strip(); name = f.relative_to(root).as_posix()
def section(doc, head, level='## '):
    t = read(doc); m = re.search(r'(?ms)^' + re.escape(level) + head + r'.*?(?=^#{2,' + str(len(level) - 1) + r'} |\Z)', t)
    return m[0].strip() if m else f'({doc}: no section "{head}")'
covers = re.findall(r'\b[A-Z]\d+\.\d+\b', pack)
reqs = []
for r in dict.fromkeys(covers):
    for g in files:
        q = re.search(r'(?ms)^### ' + re.escape(r) + r' · .+?(?=^### |^## |\Z)', g.read_text(encoding='utf-8') if g.exists() else '')
        if q: reqs.append((g.relative_to(root).as_posix(), q[0].strip())); break
body = pack + '\n'.join(t for _, t in reqs)
write = (re.search(r'(?m)^- \*\*Write:\*\* (.+)$', pack) or [None, ''])[1]
screen, data = bool(re.search(r'\bui/|Screen|Sheet|Card\.kt', write)), bool(re.search(r'data/|action/|query/|work/', write))
P = lambda *a: print(*a, sep='\n', end='\n\n')
P(f'# {pid}: everything you need', f'From `{name}` and the shared documents. Contracts are in the code: `core/.../model/Rows.kt`, `Enums.kt`, `Parts.kt`, `action/Action.kt`, `settings/Settings.kt`. Read the ones you use. *I* = the person the app is for.')
P('## Your package', pack[4:])
intro = text.split('## Requirements')[0].strip() if name != '09-tests.md' else ''
if intro: P('## The area it belongs to', re.sub(r'^# ', '', intro))
if reqs: P('## Its requirements', 'Several packages share a requirement. **Passes when** above says which of its checks are yours.'); [P(t) for _, t in reqs]
acts = [a for a in re.findall(r'`(\w+)`', pack + write) ] + re.findall(r'\b([A-Z][a-z]+[A-Z]\w+)\b', pack)
rows = [l for g in files for l in (g.read_text(encoding='utf-8') if g.exists() else '').split('\n') if re.match(r'\| `(\w+)` \|', l) and (re.match(r'\| `(\w+)` \|', l)[1] in acts or ('action/' in write and l in text)) and 'undo' not in l.lower()[:3]]
if rows: P('## Actions it handles or runs', '| Action | What it changes | The line | Undo |', '| --- | --- | --- | --- |', *dict.fromkeys(rows))
nums = []
for m2 in re.finditer(r'`?05-rules\.md`?,? ?((?:\d+(?:,? and |, | to )?)+)', body):
    ns = [int(x) for x in re.findall(r'\d+', m2[1])]
    nums += range(ns[0], ns[1] + 1) if ' to ' in m2[1] and len(ns) == 2 else ns
if nums: P('## From `05-rules.md`'); [P(section('05-rules.md', f'{n}\\. ')) for n in sorted(set(nums)) if n <= 15]
jobs = [j for j in re.findall(r'(?m)^\| `([a-z_]+)`', read('06-ai.md')) if f'`{j}`' in body]
if 'AiDesk' in body or jobs:
    table = [l for l in read('06-ai.md').split('\n') if any(l.startswith(f'| `{j}`') or f'`{j}`' in l.split('|')[1:2] for j in jobs)]
    if table: P('## Its AI jobs (`06-ai.md`; prompts and answer formats are in `core/ai/Jobs.kt`)', '| Job | Runs when | Input, in this order | Without AI |', '| --- | --- | --- | --- |', *table)
    P(section('06-ai.md', 'Checking every answer')); P(section('06-ai.md', 'Reading isn'))
if data: P('## From `03-data.md`'); [P(section('03-data.md', h)) for h in ('Writing: `Store`', 'Undo', 'Links')]
if screen:
    P('## From `07-screens.md`'); [P(section('07-screens.md', h)) for h in ('Words', 'Shared parts', 'Every screen has four states', 'For every screen')]
    if 'Screens.kt' in write or 'Shell' in write or pid in ('PK-AP6', 'PK-AP17', 'PK-AP18'): P(section('07-screens.md', 'The map'))
    low = (write + pack.split('\n')[0]).lower()
    for h in re.findall(r'(?m)^### (.+)$', read('07-screens.md')):
        key = re.sub(r'^(a|an|the|my) ', '', re.split(r'[:,]', h.lower())[0]).strip()
        if key.replace(' ', '') in low.replace(' ', '') or key.rstrip('s') in low: P(section('07-screens.md', re.escape(h), '### '))
if data or 'app/' in write or screen: P(section('02-architecture.md', 'Putting it together'))
arch = section('02-architecture.md', 'Shared parts')
P('## Shared parts, with exactly these signatures (use them; the ones under **Write** are yours to make)', arch[arch.index('```kotlin'):])
if re.search(r'Service|Worker|Receiver|Alarm|work/', write): P(section('02-architecture.md', 'Background work'))
if re.search(r'\bHttp\b|Pacer|FakeNet', body): P(section('02-architecture.md', 'Network'))
P(section('02-architecture.md', 'Code rules'))
P('## How you work', '1. Look at the example files your package names, and at the contracts you use. 2. Write only the files under **Write**. 3. Tests from **Passes when** first, then the code. Exact words, numbers and names. 4. Run what stands under **Check**, then all tests of the module. 5. Report in five lines: what you built, which tests cover it, what you changed outside your files, what you decided, what is left.',
  '**Never:** loosen or skip a test; add a library, permission, table, column, action or setting; put a key, an address or anything of mine into code or logs; reach the internet from a test; use the system\'s clock instead of `AppClock`; write to a kept table except through `Store`; add what no requirement asks for. After two failed tries at the same error, stop and report it.')
