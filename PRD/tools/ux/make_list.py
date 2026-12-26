"""Turns the results of look.py into the lists in `To try/`:  python3 make_list.py <folder with look-…/*.jsonl> …
Nothing is merged or left out here: repeats stay. Also packs everything into found.jsonl.gz, one record per screen or group of features."""
import collections, glob, gzip, json, os, re, sys
HERE = os.path.dirname(os.path.abspath(__file__)); TRY = os.path.join(HERE, '../../../To try')
sys.path.insert(0, HERE)
SCREENS = re.findall(r"^    \('([a-z-]+)', (?:'([^']*)'|\"([^\"]*)\")", open(HERE + '/look.py').read(), re.M)
ABOUT = {a: b or c for a, b, c in SCREENS}
cases = json.load(open(HERE + '/cases.json')); left_out = json.load(open(HERE + '/left-out.json'))
KIND = {'broken': 'Doesn\'t work', 'unclear': 'Unclear', 'unseen': 'Hard to see', 'long': 'Takes long'}
BAD = {1: 'small', 2: 'bothers', 3: 'stops you'}
DATA = re.compile(r'made-up|placeholder text|test data|dummy|repeated (?:name|headline)|same (?:headline|photo|picture)|(?:photo|picture|image)s? (?:is|are) (?:blank|empty|grey|gray)|lorem|identical (?:headline|row|title|name)', re.I)

def flat(t): return re.sub(r'\s+', ' ', str(t or '')).replace('<', '&lt;').strip()
def sure(f): return bool(f.get('real') or f.get('sure'))
def bad(f):
    n = f.get('checked_bad') if f.get('checked_bad') in BAD else f.get('how_bad')
    return n if n in BAD else 1
def line(f):
    s = f"- [ ] {flat(f['what'])}"
    if f.get('where'): s += f" *At: {flat(f['where'])}.*"
    s += f" ({KIND.get(f.get('kind'), 'Unclear')}, {BAD[bad(f)]})"
    if DATA.search(f['what']): s += ' **May only be the made-up data.**'
    return s
def by_bad(fs): return sorted(fs, key=lambda f: -bad(f))

def main(folders):
    recs = {}
    for folder in folders:
        for p in sorted(glob.glob(folder + '/**/*.jsonl', recursive=True)):
            for l in open(p):
                x = json.loads(l)
                if not x.get('problem'): recs[(folder, x['kind'], x['screen'])] = x
    recs = list(recs.values())
    with gzip.open(HERE + '/found.jsonl.gz', 'wt') as f: f.writelines(json.dumps(x, ensure_ascii=False) + '\n' for x in recs)
    tours = collections.defaultdict(list); feats = collections.defaultdict(list); verdicts = {}
    toured = {x['screen']: x for x in recs if x['kind'] == 'screen'}
    for x in recs:
        if x['kind'] == 'screen': tours[x['screen']] += x['faults']; continue
        for v in x['verdicts']:
            feats[v['id']] += x['faults'][v['faults'][0]:v['faults'][1]]
            verdicts.setdefault(v['id'], []).append(v)
    # The verdict that counts is the better of the two tries.
    ORDER = ['works', 'poor', 'broken', 'not_found', 'cannot_try', 'not settled']
    best = {i: min(vs, key=lambda v: ORDER.index(v['verdict']) if v['verdict'] in ORDER else 9) for i, vs in verdicts.items()}
    allf = [f for fs in tours.values() for f in fs] + [f for fs in feats.values() for f in fs]
    yes = sum(map(sure, allf)); no = len(allf) - yes
    said = collections.Counter(v['verdict'] for v in best.values())

    def lists(want):
        out = ['## By screen', '', 'Every control on a screen was tried, starting there. The tester also went where the controls led, so a problem can lie one or two screens further on.', '']
        for s in ABOUT:
            some = by_bad([f for f in tours.get(s, []) if sure(f) == want])
            if some: out += [f'### {s}: {ABOUT[s]} ({len(some)})', '', *map(line, some), '']
        out += ['## By feature', '', 'What came up while trying one feature. The number is the line in `Feature results.md`.', '']
        area = None
        for c in cases:
            some = by_bad([f for f in feats.get(c['id'], []) if sure(f) == want]); b = best.get(c['id'])
            why = f"- [ ] **The feature itself:** {flat(b['why'])}" if want and b and b['verdict'] in ('broken', 'poor') else f"- [ ] **Not found:** {flat(b['why'])}" if not want and b and b['verdict'] == 'not_found' else None
            if not some and not why: continue
            if c['area'] != area: area = c['area']; out += [f'### {area}', '']
            out += [f"**{c['id']}. {flat(c['try'])}**", '', *([why] if why else []), *map(line, some), '']
        return out

    old = open(TRY + '/Problems.md').read().split('\n## ')
    top = next(x for x in old if x.startswith('Found by you'))
    notes = open(HERE + '/list-notes.md').read().strip()
    fill = dict(yes=f'{yes:,}', no=f'{no:,}', screens=len(tours), allscreens=len(ABOUT), feats=len(best), allfeats=len(cases), left=len(left_out), broken=said['broken'], poor=said['poor'], works=said['works'], nf=said['not_found'], cannot=said['cannot_try'] + said['not settled'])
    for k, v in fill.items(): notes = notes.replace('{' + k + '}', str(v))
    open(TRY + '/Problems.md', 'w').write('# Problems\n\nEverything that is wrong, so far as it is known. Only a list: what is done about it is decided later.\n\n## ' + top.strip() + '\n\n' + notes + '\n\n' + '\n'.join(lists(True)).strip() + '\n')
    rest = ['# Problems, not confirmed', '', f'{no:,} more things a tester wrote down that a second look at the picture did not confirm, and the features the tester couldn\'t find. Many are wrong or a matter of taste; some are real. `Problems.md` holds the confirmed ones.', '', *lists(False),
            '## Not tried on the screens', '', 'Seen by the tester, but not tapped before the tour of that screen ended.', '']
    for s, x in toured.items():
        if x.get('not_tried'): rest += [f"- **{s}** ({len(x['not_tried'])} of {x['seen']}): " + '; '.join(flat(n) for n in x['not_tried'])]
    gone = [s for s in ABOUT if s not in tours]
    if gone: rest += ['', 'Screens not reached at all: ' + ', '.join(gone) + '.']
    open(TRY + '/Problems, not confirmed.md', 'w').write('\n'.join(rest).strip() + '\n')
    WORD = {'works': 'Works', 'poor': 'Works, but poorly', 'broken': 'Doesn\'t work', 'not_found': 'Not found', 'cannot_try': 'Couldn\'t be tried', 'not settled': 'No clear answer'}
    res = ['# Feature results', '', 'Each line of `Current features.md`, tried on an emulator with made-up data and without keys on 26 December 2026. A tester\'s word, not proof. "Not found" can also mean that the made-up data had nothing to show it with.', '', '| Result | Features |', '| --- | --- |', *[f'| {WORD[k]} | {said[k]} |' for k in ORDER if said[k]], f'| Not reached | {len(cases) - len(best)} |', f'| Left out before the test | {len(left_out)} |', '']
    area = None
    for c in cases:
        if c['area'] != area: area = c['area']; res += ['', f'## {area}', '']
        b = best.get(c['id']); tail = '' if not b else ' Found only after being told where it is.' if b['helped'] and b['verdict'] in ('works', 'poor') else ''
        res.append(f"- {c['id']}. {flat(c['try'])}: **{WORD.get(b['verdict'], 'No clear answer') if b else 'Not reached'}.**{tail}" + (f" {flat(b['why'])}" if b and b['why'] else ''))
    res += ['', '## Left out before the test', '', *[f"- {flat(x['try_'])}: {flat(x['why'])}" for x in left_out]]
    open(TRY + '/Feature results.md', 'w').write('\n'.join(res) + '\n')
    print(fill, gone, len(cases) - len(best))

if __name__ == '__main__': main(sys.argv[1:])
