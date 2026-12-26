"""Makes cases.json, what look.py tries, out of `To try/Current features.md`: where each feature starts, what should happen and the
handbook's way to it. A feature that no emulator can show is kept in left-out.json with the reason. Costs a few rupees of DeepSeek credit."""
import concurrent.futures as cf, json, os, re, urllib.request
import look
HERE = os.path.dirname(os.path.abspath(__file__)); ROOT = HERE + '/../../..'
SKIP = {'The desktop program': 'runs on Windows', 'What it does by itself': 'happens over nights or without internet'}
STARTS = {s[0]: s[1] for s in look.SCREENS if not s[0].startswith(('box-plus',))}
SYS = f'''You prepare test cases for a person trying a phone app on an emulator. They can tap, hold, pull, type, scroll and go back inside the app; it has made-up data, internet, no AI keys. They can also share a text into the app (start "share"). Being absent from the handbook is no reason not to try a feature. They can't: use a widget, quick settings, another app, a file or folder picker, notifications, a night passing, no internet, real mail, real AI answers.
For each numbered feature answer: "start": one of these screens, the nearest one: {json.dumps(STARTS)}; "expect": what must be seen or stored when it works, one short sentence; "way": how to get there from the handbook, one short sentence with the exact labels; "cannot": "" or the short reason why it can't be tried there; "same": the number of another feature in this list that is the very same thing, or null.
Answer with one JSON object only: {{"cases": [{{"n": 1, "start": "", "expect": "", "way": "", "cannot": "", "same": null}}]}}'''


def main():
    book = '\n'.join(f"{h['title']}. Way: {h['way']} Shows: {h['see']} Can do: {' '.join(h['can'])} Hidden: {h['hidden']}" for h in look.HANDBOOK.values())
    jobs, out, left, spent = [], [], [], [0]
    for part in re.split(r'\n## ', open(ROOT + '/To try/Current features.md').read())[1:]:
        area = part.split(' (')[0]; lines = re.findall(r'- \[.\] (.+)', part)
        if area in SKIP: left += [dict(area=area, try_=l, why=SKIP[area]) for l in lines]; continue
        jobs += [(area, lines[i:i + 25]) for i in range(0, len(lines), 25)]
    def go(job):
        area, lines = job
        body = {'model': 'deepseek-flash', 'max_tokens': 6000, 'thinking': {'type': 'disabled'}, 'response_format': {'type': 'json_object'}, 'messages': [{'role': 'system', 'content': SYS + '\n\nTHE HANDBOOK\n' + book}, {'role': 'user', 'content': f'Part: {area}\n' + '\n'.join(f'{i}. {l}' for i, l in enumerate(lines, 1))}]}
        head = {'Content-Type': 'application/json'}
        if os.environ.get('DEEPSEEK_API_KEY'): head['Authorization'] = 'Bearer ' + os.environ['DEEPSEEK_API_KEY']
        for n in range(3):
            try:
                r = json.load(urllib.request.urlopen(urllib.request.Request('https://api.deepseek.com/chat/completions', json.dumps(body).encode(), head), timeout=110))
                u = r['usage']; hit = u.get('prompt_cache_hit_tokens', 0); spent[0] += (hit * .006 + (u['prompt_tokens'] - hit) * .3 + u['completion_tokens'] * 1.2) / 1e6
                return area, lines, {c['n']: c for c in json.loads(r['choices'][0]['message']['content'])['cases']}
            except (OSError, ValueError, KeyError) as e: print(area, type(e).__name__)
        return area, lines, {}
    with cf.ThreadPoolExecutor(8) as ex: done = list(ex.map(go, jobs))
    for area, lines, got in done:
        for i, l in enumerate(lines, 1):
            c = got.get(i, {}); same = c.get('same')
            if c.get('cannot'): left.append(dict(area=area, try_=l, why=c['cannot'])); continue
            if isinstance(same, int) and same < i and same in got and not got[same].get('cannot'): left.append(dict(area=area, try_=l, why='the same as: ' + lines[same - 1])); continue
            out.append(dict(id=len(out) + 1, area=area, start=c.get('start') if c.get('start') in STARTS else 'today', **{'try': l}, expect=c.get('expect', ''), way=c.get('way', '')))
    json.dump(out, open(HERE + '/cases.json', 'w'), ensure_ascii=False, indent=0); json.dump(left, open(HERE + '/left-out.json', 'w'), ensure_ascii=False, indent=0)
    print(len(out), 'to try,', len(left), 'left out, at most $', round(spent[0], 3))


main()
