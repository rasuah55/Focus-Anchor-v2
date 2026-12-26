"""Blind testers. One persona tries every task on an emulator, seeing only the screen; every step is written down.
python3 walk.py <persona>   (needs adb, a running emulator with the debug app, DEEPSEEK_API_KEY). Results go to ux-out/."""
import base64, json, os, re, shutil, sqlite3, subprocess, sys, time, urllib.request
import xml.etree.ElementTree as ET

APP = 'dev.oneapp.phone'
OUT = 'ux-out'
MOST_STEPS = 24
MOST_USD = float(os.environ.get('UX_MOST_USD', '0.7'))

PERSONAS = {
    'newcomer': 'You have never seen this app. You know ordinary phone apps, nothing special. You are patient, but you only trust what the screen tells you.',
    'returning': 'You used an older notes and focus app for a year and expect settings behind a gear or a menu, search that finds everything, and a plus button to add things.',
    'hurried': 'You are in a hurry on a train, holding the phone in one hand. You skim, tap the first thing that looks right, and give up when it is annoying.',
}

# want: what the tester is told. sql: at least one row must come back. seen: words that must be on the last screen.
TASKS = [
    dict(id='first-start', fresh=True, want='You just installed this app. Get through its start pages until you are in the app itself. You do not want to set anything up now.', sql="SELECT id FROM status WHERE id='first:end'"),
    dict(id='write-note', want='Write down this thought and make sure it is saved as a note: Ask Meera about blue paint', sql="SELECT id FROM note WHERE deletedAt IS NULL AND text LIKE '%Ask Meera about blue paint%'"),
    dict(id='find-note', want='A few days ago you wrote a note comparing two printers. Find it and open it.', seen='cheaper one is fine'),
    dict(id='task-deadline', want='Add a task "Renew passport" that must be done by 15 March.', sql="SELECT id FROM task WHERE deletedAt IS NULL AND text LIKE '%passport%' AND (dueOn LIKE '%-03-15' OR doOn LIKE '%-03-15')"),
    dict(id='reminder', want='Have the app remind you tomorrow at 10 in the morning to call the bank.', sql="SELECT id FROM timer WHERE deletedAt IS NULL AND label LIKE '%bank%' AND fireAt IS NOT NULL"),
    dict(id='new-project', want='Start a new project called Kitchen shelf.', sql="SELECT id FROM project WHERE deletedAt IS NULL AND title LIKE '%Kitchen shelf%'"),
    dict(id='next-step', want='In your project about the photo book, set the next step to: Order paper samples', sql="SELECT id FROM project WHERE nextStep LIKE '%Order paper samples%'"),
    dict(id='follow', want='You want this app to keep you up to date on electric bicycles. Set that up.', sql="SELECT id FROM topic WHERE deletedAt IS NULL AND (title LIKE '%bicycle%' OR sentence LIKE '%bicycle%') AND state='ACTIVE'"),
    dict(id='search-key', want='You have a DeepSeek key for web searches: test12345. Put it where it belongs and save it.', seen='Saved on this phone'),
    dict(id='money-limit', want='The app may spend money on AI. Make sure it never spends more than 500 rupees a month.', sql="SELECT id FROM setting WHERE id='money.monthLimitInr' AND value='500'"),
    dict(id='backup', want='You are afraid of losing your notes. Find the place where you choose the folder for backups. Stop there, do not choose one.', seen='Back up now'),
    dict(id='habit', want='You want to go for a walk three times a week, and have the app keep track of it as a habit.', sql="SELECT id FROM habit WHERE deletedAt IS NULL AND title LIKE '%walk%'"),
    dict(id='digest-time', want='The daily digest should be ready at 7 in the morning. Change that.', sql="SELECT id FROM setting WHERE id='digest.readyAt' AND value LIKE '%07:00%'"),
]

SYSTEM = '''You test a phone app for people. {persona}
You see one screen at a time: a picture and a numbered list of what is on it. You know nothing else about the app. Do not use knowledge of how such apps are built.
Do the task as this person would. Answer with one JSON object only:
{{"think": "one short sentence: what you see and expect", "do": "tap|hold|type|clear|scroll_down|scroll_up|back|enter|done|give_up", "on": <number, for tap and hold>, "text": "<for type; it is added to the field that is active; clear empties that field>", "unsure": <0 to 3, how lost you feel>, "annoyed": "<what on this screen misled or slowed you, or empty>"}}
Say done only when the screen shows you that the task is finished.'''

spent = 0.0


def adb(*a, binary=False, check=False):
    r = subprocess.run(['adb', *a], capture_output=True, timeout=90)
    if check and r.returncode: raise RuntimeError(r.stderr.decode()[:300])
    return r.stdout if binary else r.stdout.decode('utf-8', 'replace')


def sh(cmd): return adb('shell', cmd)


def screen(path):
    png = adb('exec-out', 'screencap', '-p', binary=True)
    open(path, 'wb').write(png)
    from PIL import Image
    im = Image.open(path).convert('RGB'); im.thumbnail((540, 1200)); jpg = path[:-4] + '.jpg'; im.save(jpg, quality=70); os.remove(path)
    for _ in range(4):
        sh('uiautomator dump /sdcard/ui.xml')
        xml = sh('cat /sdcard/ui.xml')
        if xml.startswith('<?xml'): break
        time.sleep(1)
    try: root = ET.fromstring(xml)
    except ET.ParseError: return jpg, [], ''
    return jpg, *read(root)


def words(node):
    own = (node.get('text') or '').strip()
    return ' '.join(x for x in [own] + [words(c) for c in node if c.get('clickable') != 'true'] if x).strip()


def read(root):
    """The list a tester gets. A control with no words on it is called just that: its hidden name would give it away."""
    items, seen = [], []
    def go(node, inside):
        b = [int(x) for x in re.findall(r'-?\d+', node.get('bounds') or '')]
        big = len(b) == 4 and b[2] > b[0] and b[3] > b[1]
        text = (node.get('text') or '').strip()
        if text: seen.append(text)
        live = node.get('clickable') == 'true' or node.get('long-clickable') == 'true' or 'EditText' in (node.get('class') or '')
        if big and live:
            field = 'EditText' in (node.get('class') or '')
            items.append(((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, ('text field: ' if field else '') + (words(node)[:140] or ('(empty)' if field else '(a symbol without words)')) + (' [active]' if node.get('focused') == 'true' else '')))
        elif big and text and not inside:
            items.append(((b[0] + b[2]) // 2, (b[1] + b[3]) // 2, 'words: ' + text[:200]))
        for c in node: go(c, inside or (big and live))
    go(root, False)
    return items, '\n'.join(seen)


def ask(messages, most=500):
    global spent
    if spent > MOST_USD: raise SystemExit('The limit of this run is reached.')
    body = {'model': 'deepseek-flash', 'messages': messages, 'max_tokens': most, 'thinking': {'type': 'disabled'}, 'response_format': {'type': 'json_object'}}
    for n in range(4):
        try:
            req = urllib.request.Request('https://api.deepseek.com/chat/completions', json.dumps(body).encode(),
                                         {'Content-Type': 'application/json', 'Authorization': 'Bearer ' + os.environ['DEEPSEEK_API_KEY']})
            r = json.load(urllib.request.urlopen(req, timeout=90))
            u = r['usage']; hit = u.get('prompt_cache_hit_tokens', 0)
            spent += (hit * .006 + (u['prompt_tokens'] - hit) * .3 + u['completion_tokens'] * 1.2) / 1e6    # the dearer hours' prices
            return json.loads(r['choices'][0]['message']['content'])
        except (OSError, ValueError, KeyError) as e:
            if n == 3: raise
            print('again:', type(e).__name__, getattr(e, 'code', ''), flush=True); time.sleep(4 * (n + 1))


def setup(task):
    sh(f'pm clear {APP}')
    sh(f'pm grant {APP} android.permission.POST_NOTIFICATIONS')
    if not task.get('fresh'):
        sh(f'am broadcast -n {APP}/dev.oneapp.app.FillReceiver --es scene morning --ez started true')
        for _ in range(30):
            time.sleep(1)
            if rows("SELECT id FROM status WHERE id='first:end'"): break
        else: raise RuntimeError('The made-up data did not go in')
    sh(f'am start -W -n {APP}/dev.oneapp.app.MainActivity'); time.sleep(4)


def rows(sql):
    shutil.rmtree('db', ignore_errors=True); os.makedirs('db')
    for f in ('one.db', 'one.db-wal'):
        data = adb('exec-out', 'run-as', APP, 'cat', f'databases/{f}', binary=True)
        if data and not data.startswith(b'cat:') and not data.startswith(b'run-as:'): open('db/' + f, 'wb').write(data)
    try:
        db = sqlite3.connect('db/one.db')
        try: return db.execute(sql).fetchall()
        finally: db.close()
    except sqlite3.Error: return []


def passed(task, text): return bool(rows(task['sql'])) if 'sql' in task else task['seen'].lower() in text.lower()


def type_in(text):
    for i, part in enumerate(re.findall(r'[^ ]+| +', text)):
        sh('input text ' + ("%s" * len(part) if part.isspace() else "'" + part.replace("'", "'\\''") + "'"))


def run(persona, task):
    setup(task)
    folder = f'{OUT}/{persona}/{task["id"]}'; os.makedirs(folder, exist_ok=True)
    talk, steps, end, ok = [], [], 'too many steps', False
    for n in range(1, MOST_STEPS + 1):
        jpg, items, text = screen(f'{folder}/{n:02}.png')
        ok = passed(task, text)
        listing = '\n'.join(f'{i}. {t}' for i, (_, _, t) in enumerate(items, 1))
        picture = 'data:image/jpeg;base64,' + base64.b64encode(open(jpg, 'rb').read()).decode()
        told = f'Your task: {task["want"]}\n\nWhat you did so far:\n' + ('\n'.join(talk) or 'nothing yet') + f'\n\nThe screen now:\n{listing}'
        a = ask([{'role': 'system', 'content': SYSTEM.format(persona=PERSONAS[persona])},
                 {'role': 'user', 'content': [{'type': 'text', 'text': told}, {'type': 'image_url', 'image_url': {'url': picture}}]}])
        do = a.get('do'); on = a.get('on'); hit = items[on - 1] if isinstance(on, int) and 0 < on <= len(items) else None
        steps.append(dict(n=n, do=do, on=hit[2] if hit else None, text=a.get('text'), think=a.get('think'), unsure=a.get('unsure'), annoyed=a.get('annoyed'), done_already=ok))
        talk.append(f'{n}. {do} {hit[2][:70] if hit else a.get("text") or ""} ({a.get("think", "")[:140]})')
        if do in ('done', 'give_up'): end = do; break
        if do == 'tap' and hit: sh(f'input tap {hit[0]} {hit[1]}')
        elif do == 'hold' and hit: sh(f'input swipe {hit[0]} {hit[1]} {hit[0]} {hit[1]} 900')
        elif do == 'type': type_in(a.get('text') or '')
        elif do == 'clear': sh('input keycombination 113 29'); sh('input keyevent 67')
        elif do == 'enter': sh('input keyevent 66')
        elif do == 'back': sh('input keyevent 4')
        elif do == 'scroll_down': sh('input swipe 500 1500 500 700 400')
        elif do == 'scroll_up': sh('input swipe 500 700 500 1500 400')
        else: talk.append('(that was not possible)')
        time.sleep(1.6)
    first = next((s['n'] - 1 for s in steps if s['done_already']), None)
    r = dict(persona=persona, task=task['id'], want=task['want'], success=ok, end=end, steps=len(steps) - (end in ('done', 'give_up')), done_after=first, spent=round(spent, 4), path=steps)
    print(f"{persona:9} {task['id']:14} {'ok ' if ok else 'NO '} {end:14} {r['steps']} steps  ${spent:.3f}", flush=True)
    return r


def check():
    """Without a key, for nothing: does the phone work, does the data go in, can the screen be read, is no task done from the start?"""
    os.makedirs(OUT, exist_ok=True); bad = []
    for task in TASKS[:2]:
        setup(task); jpg, items, text = screen(f'{OUT}/check-{task["id"]}.png')
        print(task['id'], len(items), 'things on the screen'); print('\n'.join('  ' + t for _, _, t in items), flush=True)
        if len(items) < 3: bad.append(task['id'] + ': nothing to read')
    for task in TASKS:
        if not task.get('fresh') and passed(task, text): bad.append(task['id'] + ': already done at the start')
    if not bad:
        field = next((i for i in items if 'find or ask' in i[2]), None)
        if not field: bad.append('no box')
        else:
            sh(f'input tap {field[0]} {field[1]}'); time.sleep(2); type_in("Ask Meera's 2 sisters"); time.sleep(1)
            _, items, text = screen(f'{OUT}/check-typed.png'); print('\n'.join('  ' + t for _, _, t in items))
            if "Ask Meera's 2 sisters" not in text: bad.append('typing')
    if bad: raise SystemExit('NOT READY: ' + '; '.join(bad))
    print('Ready.')


if __name__ == '__main__':
    if sys.argv[1] == 'check': check(); raise SystemExit
    persona = sys.argv[1]; only = set(sys.argv[2:])
    os.makedirs(OUT, exist_ok=True)
    for task in TASKS:
        if only and task['id'] not in only: continue
        try: r = run(persona, task)
        except SystemExit: raise
        except Exception as e:
            r = dict(persona=persona, task=task['id'], want=task['want'], success=False, end='broken: ' + type(e).__name__ + ' ' + str(e)[:200], steps=0, path=[]); print(r['task'], r['end'], flush=True)
        with open(f'{OUT}/{persona}.jsonl', 'a') as f: f.write(json.dumps(r, ensure_ascii=False) + '\n')
