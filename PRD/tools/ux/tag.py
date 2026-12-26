"""Sorts `To try/Problems.md` into groups with DeepSeek:  python3 tag.py tag   (asks, writes tags.json)   python3 tag.py write   (writes the lists)
Every line is asked twice, in different company; where the two answers differ, a third one decides. Repeats stay."""
import collections, concurrent.futures as cf, json, os, random, re, sys, urllib.request
HERE = os.path.dirname(os.path.abspath(__file__)); TRY = os.path.join(HERE, '../../../To try'); TAGS = HERE + '/tags.json'
LIMIT = 1.2  # dollars, for one run
GROUPS = {  # key: (heading, what belongs in it, for the AI)
    'dead': ("Tapping does nothing", "a tap, switch, tick, swipe or Save has no effect at all: nothing opens, is stored or changes"),
    'wrong': ("It does something else than asked", "something happens but it is the wrong thing: a note becomes a task, a typed command is saved as text or not understood, a filter or sort doesn't filter, a wrong page or chooser opens, a value is stored wrongly or lost"),
    'absent': ("Something promised isn't there", "a feature, control, section or piece of information that should exist (by the handbook or the feature's description) can't be found anywhere on the page"),
    'reach': ("Hard to find or reach", "it exists or may exist, but the way there is hidden, long, or under another name; no path from here; too many steps"),
    'silent': ("It doesn't say whether it worked", "the action may have worked, but there is no message or visible sign, so one can't tell if it was saved, sent, applied or refused"),
    'undo': ("Messages and Undo are too vague", "a message, notice or Undo does appear but doesn't say what was done, to which items, how many, where they went or what Undo will take back; or it vanishes too soon"),
    'state': ("Can't see what is on or chosen", "a switch, chip, filter, tick, timer or option doesn't show whether it is on, off, chosen, active, running or paused"),
    'fold': ("Can't see what is open, or where it ends", "folding sections and rows with arrows: can't tell which part is open or shut, where it begins or ends, where to close it; arrows that mean different things"),
    'tap': ("Can't tell what can be tapped", "a button or link looks like plain text, or plain text looks like a button; nothing marks it as a control"),
    'exit': ("No clear way out", "no close, back, cancel, done or dismiss; a sheet, card or page that can't be left or won't go away"),
    'cut': ("Cut off or covered", "text or controls cut short, ending in dots, half off the screen, or hidden behind the bottom bar, the keyboard, a card or a message"),
    'faint': ("Too faint or too small to read", "weak contrast, grey on grey, tiny text or tiny targets, dark mode legibility"),
    'layout': ("Crowded, empty or untidy layout", "missing headings, uneven gaps, big empty areas, everything the same weight, unrelated things run together, too much at once, poor order"),
    'words': ("Words that don't explain themselves", "there are words, but their meaning, purpose, price or consequence isn't clear; technical words; a label that doesn't say what it does"),
    'noname': ("Buttons and rows without a name", "blank rows, icons without words, empty labels, controls whose screen-reader name is missing or unlike what is shown"),
    'clash': ("Numbers and statements that contradict each other", "two counts, dates, states or sentences that don't agree; 'nothing here' next to things; title and content that don't match; a status that is out of date"),
    'twice': ("The same thing twice, or look-alikes", "the same text, card, button or message repeated on one page; items that can't be told apart because they are named alike"),
    'typing': ("Trouble with typing fields", "hint text mixed with typed text, old text left behind, can't clear, cursor or keyboard trouble, a field that doesn't say what is needed or wrong"),
    'blank': ("Empty pages that don't help", "a page, list or section with nothing in it that doesn't explain why or say what to do next"),
    'wait': ("Waiting and errors", "no progress shown, stuck on looking or loading, an error that is unclear, stays or gives no way on"),
    'crash': ("One closes itself", "the app stops or crashes"),
    'other': ("Fits nowhere", "only when no other group fits"),
}
DOUBTS = {'data': 'may only be the made-up data', 'phone': 'may only be the emulator', 'key': 'may only be the missing key or internet', 'below': 'may be further down the page', 'no': ''}
YOURS = {'1': "In Settings it is hard to see which part is open and where to close it (the same grey behind everything, white and blue words)",
         '2': "\"Filed 45 notes\" doesn't say which notes or where they went; there is only Undo"}
SYS = f'''You sort problems that testers found in a phone app (notes, tasks, projects, news digests) into groups. The testers used an emulator with made-up notes and headlines, no keys and hardly any internet.
Groups:
{chr(10).join(f"- {k}: {v[0]}. {v[1]}" for k, v in GROUPS.items())}
For each problem give:
"g": the ONE group that names its main fault, the thing one would have to repair. Judge by the fault itself, not by its consequence: nearly every line ends with "so I can't tell …", and that alone doesn't make it "silent" or "words". If a tap has clearly no effect it is "dead"; if it may have worked without saying so it is "silent".
"d": "data" if made-up content causes it (odd or repeated names, headlines that don't match the text); "phone" if the emulator does (camera, gallery without photos, other apps, folder chooser); "key" if it is only so because no key, AI answer or internet was there; "below" if it claims something is missing that may just be further down; else "no". Only when likely.
"y": "1" if it is really this problem, on a Settings page: {YOURS['1']}. "2" if it is really this one: {YOURS['2']}: a message about filing or changing several notes that doesn't name them or their place. Else "0".
Answer with one JSON object only: {{"r": [{{"n": 1, "g": "dead", "d": "no", "y": "0"}}]}}, one entry for each number.'''


def problems():
    out, sec, sub = [], '', ''
    for l in open(TRY + '/Problems.md'):
        if l.startswith('## '): sec = l[3:].strip()
        elif l.startswith('### '): sub = re.sub(r' \(\d+\)$', '', l[4:].strip())
        elif l.startswith('- [ ] ') and sec.startswith('By '): out.append((sec, sub, l[6:].strip()))
    return out


def tag():
    P = problems(); spent = [0]; votes = [[] for _ in P]
    def ask(ids):
        text = '\n'.join(f'{n}. [{P[i][1].split(":")[0]}] {P[i][2]}' for n, i in enumerate(ids, 1))
        body = {'model': 'deepseek-flash', 'max_tokens': 4000, 'temperature': 0, 'thinking': {'type': 'disabled'}, 'response_format': {'type': 'json_object'}, 'messages': [{'role': 'system', 'content': SYS}, {'role': 'user', 'content': text}]}
        for _ in range(4):
            if spent[0] > LIMIT: return
            try:
                r = json.load(urllib.request.urlopen(urllib.request.Request('https://api.deepseek.com/chat/completions', json.dumps(body).encode(), {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + os.environ.get('DEEPSEEK_API_KEY', 'none')}), timeout=110))
                u = r['usage']; hit = u.get('prompt_cache_hit_tokens', 0); spent[0] += (hit * .006 + (u['prompt_tokens'] - hit) * .3 + u['completion_tokens'] * 1.2) / 1e6
                got = {x['n']: x for x in json.loads(r['choices'][0]['message']['content'])['r']}
                if set(got) != set(range(1, len(ids) + 1)) or any(x['g'] not in GROUPS for x in got.values()): raise ValueError('incomplete')
                for n, i in enumerate(ids, 1): votes[i].append((got[n]['g'], got[n].get('d') if got[n].get('d') in DOUBTS else 'no', str(got[n].get('y', '0'))))
                return
            except (OSError, ValueError, KeyError, TypeError) as e: print(type(e).__name__, e)
    def round_(ids, size, seed):
        ids = list(ids)
        if seed: random.Random(seed).shuffle(ids)
        with cf.ThreadPoolExecutor(10) as ex: list(ex.map(ask, [ids[i:i + size] for i in range(0, len(ids), size)]))
        print('asked', len(ids), '$', round(spent[0], 3), flush=True)
    if len(sys.argv) > 2: round_(range(0, len(P), 57), 40, 0)
    else:
        round_(range(len(P)), 40, 0); round_(range(len(P)), 40, 7)
        round_([i for i, v in enumerate(votes) if len(v) < 2 or any(a != b for a, b in zip(*v[:2]))], 20, 9)
    json.dump([dict(line=p[2], sec=p[0], sub=p[1], votes=v) for p, v in zip(P, votes)], open(sys.argv[2] if len(sys.argv) > 2 else TAGS, 'w'), ensure_ascii=False, indent=0)
    print('without an answer:', sum(not v for v in votes))


def settle(x):
    """Two equal answers win; three different ones: the last, which had the least company."""
    v = x['votes']
    if not v: return dict(x, g='other', d='no', y='0', split=True)
    top = lambda k, least: next((a for a, n in collections.Counter(a[k] for a in v).most_common(1) if n >= least), None)
    fix = FIXED.get(x['line'], {})
    return dict(x, g=fix.get('g') or top(0, 2) or v[-1][0], d=fix.get('d') or top(1, 2) or 'no', y=fix.get('y') or top(2, 2) or '0', split=top(0, 2) is None and 'g' not in fix)


FIXED = json.load(open(HERE + '/tags-by-hand.json')) if os.path.exists(HERE + '/tags-by-hand.json') else {}  # line: {"g": …, "y": …}, from the last look


REFINED = json.load(open(HERE + '/refined.json')) if os.path.exists(HERE + '/refined.json') else {}  # group: what a review found, its parts, and the part of each line


def write():
    X = [settle(x) for x in json.load(open(TAGS))]
    for x in X:  # the AI took "2" too widely: only messages about filing are the user's own; the rest are kin
        if x['y'] == '2' and not re.search(r'Filed (?:\d|under)', x['line'].replace("'Filed 45 notes'", '')): x['y'] = '3'
    folder = TRY + '/Problems by group'; os.makedirs(folder, exist_ok=True)
    for f in os.listdir(folder): os.remove(folder + '/' + f)
    poor = re.findall(r'\*\*(Works, but poorly|Doesn\'t work)\.\*\* (.+)', open(TRY + '/Feature results.md').read()); poor = {b.strip()[:120]: a for a, b in poor}
    def bad(x):
        if x['line'].startswith('**The feature itself:**'): return 3 if poor.get(x['line'][24:].strip()[:120]) == "Doesn't work" else 2
        m = re.search(r', (small|bothers|stops you)\)', x['line']); return {'small': 1, 'bothers': 2, 'stops you': 3}[m[1]] if m else 2
    for x in X: x['bad'] = bad(x)
    by = collections.defaultdict(list)
    for x in X: by[x['g']].append(x)
    order = [g for g in sorted(by, key=lambda g: (g != 'crash', -len(by[g]))) if g != 'other'] + (['other'] if by['other'] else [])
    top = ['# Problems by group', '', f'The {len(X):,} lines under "By screen" and "By feature" in `Problems.md`, each put into one group by its main fault. DeepSeek did it, two or three times for each line. **Nothing is merged or left out: repeats are still there, so the numbers say how often something was seen, not how many different faults there are.** Nothing here is put right yet, except the crash.', '',
           '| | Group | Lines | Stops you | Bothers | Small | In doubt | Most on | Review |', '| --- | --- | --- | --- | --- | --- | --- | --- | --- |']
    for n, g in enumerate(order, 1):
        xs = by[g]; c = collections.Counter(x['bad'] for x in xs); name = f'{n:02d} {GROUPS[g][0]}.md'
        most = ', '.join(a for a, _ in collections.Counter(x['sub'].split(':')[0] for x in xs).most_common(3))
        top.append(f"| {n} | [{GROUPS[g][0]}](<{name}>) | {len(xs)} | {c[3]} | {c[2]} | {c[1]} | {sum(x['d'] != 'no' for x in xs)} | {most} |" + (' reviewed |' if g in REFINED else ' |'))
        out = [f'# {GROUPS[g][0]}', '', f'{len(xs)} lines, repeats included. What belongs here: {GROUPS[g][1]}.', '']
        def lines(ys, mark=None):
            subs = collections.defaultdict(list)
            for y in ys: subs[y['sub']].append(y)
            for s in sorted(subs, key=lambda s: -len(subs[s])):
                out.extend([f'### {s} ({len(subs[s])})', ''])
                for y in sorted(subs[s], key=lambda y: -y['bad']): out.append('- [ ] ' + y['line'].replace(' **May only be the made-up data.**', '') + (f" **Doubt: {DOUBTS[y['d']]}.**" if (mark or mark is None and y["d"] != "no") else '') + (' **The one you found.**' if y['y'] in '12' else ''))
                out.append('')
        if g in REFINED:
            R = REFINED[g]; at = {p[0]: [x for x in xs if R['lines'].get(x['line']) == p[0]] for p in R['parts']}
            assert sum(map(len, at.values())) == len(xs), 'a line without a part in ' + g
            out += R['head'] + ['| Part | Lines | Stops you |', '| --- | --- | --- |'] + [f"| {h} | {len(at[k])} | {sum(x['bad'] == 3 for x in at[k])} |" for k, h, _ in R['parts']] + ['']
            for k, h, text in R['parts']: out += [f'## {h} ({len(at[k])})', '', text, '']; lines(at[k])
        else: lines([x for x in xs if x['d'] == 'no'], False)
        doubt = [x for x in xs if x['d'] != 'no' and g not in REFINED]
        if doubt: out.extend(['## In doubt', '', 'These may come from the test and not from the app.', '']); lines(doubt, True)
        open(folder + '/' + name, 'w').write('\n'.join(out).rstrip() + '\n')
    n = collections.Counter(x['y'] for x in X)
    top += ['', '"Stops you" also counts the features that don\'t work at all. "In doubt" lines stand at the end of their group; in a reviewed group they stand in their part, marked.', '', f"The two problems you found yourself came up too: Settings in {n['1']} lines, \"Filed … notes\" in {n['2']}, and {n['3']} more messages with the same fault. See [The two you found](<The two you found.md>)."]
    mine = ['# The two you found', '', 'The testers were told about both before they began, so this shows where they are, not that others would trip over them too. Each line also stands in its group.', '']
    for k, h in (('1', YOURS['1']), ('2', YOURS['2']), ('3', 'The same fault in other messages: "Saved", "Undone", "Changed a task" and so on, without saying what or where')):
        mine += [f'## {h} ({n[k]})', ''] + ['- [ ] ' + x['line'] for x in X if x['y'] == k] + ['']
    open(folder + '/The two you found.md', 'w').write('\n'.join(mine).rstrip() + '\n')
    open(folder + '/00 Overview.md', 'w').write('\n'.join(top).rstrip() + '\n')
    assert sum(map(len, by.values())) == len(problems()); print(len(X), 'lines;', sum(x['split'] for x in X), 'with three different answers')


if __name__ == '__main__': {'tag': tag, 'write': write}[sys.argv[1]]()
