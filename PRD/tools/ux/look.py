"""Screen by screen: a reviewer opens every screen, tries what is on it, and writes down each fault. Then every fault is checked again on
its picture by fresh eyes. python3 look.py <part> <parts>   (needs what walk.py needs). Results go to look-out/."""
import base64, json, os, re, shutil, sys, time
import xml.etree.ElementTree as ET
import walk
from walk import APP, adb, sh, rows, type_in

OUT = 'look-out'
STEPS = 20
walk.MOST_USD = float(os.environ.get("UX_MOST_USD", "0.4"))


def one(sql): return (rows(sql) or [('',)])[0][0]
def r(name, **k): return json.dumps({'type': 'dev.oneapp.app.ui.Route.' + name, **k})


# name, what it is for, the route (worked out once the data is in), the made-up data
SCREENS = [
    ('today', 'where things stand, what is next and the digest', lambda: r('Today'), 'full'),
    ('today-quiet', 'the same with little in it', lambda: r('Today'), 'morning'),
    ('today-empty', 'the same on a new phone', lambda: r('Today'), 'empty'),
    ('projects', 'all projects, goals, habits, study', lambda: r('Projects'), 'full'),
    ('projects-empty', 'the same with nothing yet', lambda: r('Projects'), 'empty'),
    ('following', 'topics, sources, newsletters, opportunities', lambda: r('Following'), 'full'),
    ('following-empty', 'the same with nothing yet', lambda: r('Following'), 'empty'),
    ('notes', 'every note', lambda: r('Notes'), 'full'),
    ('notes-empty', 'the same with nothing yet', lambda: r('Notes'), 'empty'),
    ('box', 'one line to add, find or ask anything', lambda: r('BoxScreen', line=''), 'full'),
    ('box-plus', 'adding something new with +', lambda: r('BoxScreen', line='', photos=True), 'full'),
    ('tasks', 'all tasks', lambda: r('Tasks'), 'full'),
    ('digest', 'the news of the day about what I follow', lambda: r('DigestOf', day=one('SELECT day FROM digest ORDER BY day DESC')), 'full'),
    ('digests', 'older digests', lambda: r('Digests'), 'full'),
    ('project', 'one project: its work, tasks, notes, decisions, time', lambda: r('ProjectOf', id=one("SELECT id FROM project WHERE state='ACTIVE' ORDER BY lastWorkAt DESC")), 'full'),
    ('goal', 'one goal', lambda: r('GoalOf', id=one('SELECT id FROM goal')), 'full'),
    ('topic', 'one topic I follow', lambda: r('TopicOf', id=one("SELECT id FROM topic WHERE state='ACTIVE'")), 'full'),
    ('source', 'one source', lambda: r('SourceOf', id=one('SELECT id FROM source')), 'full'),
    ('add-many', 'follow many addresses at once', lambda: r('AddMany'), 'full'),
    ('findings', 'every finding of one topic', lambda: r('Findings', topicId=one("SELECT id FROM topic WHERE state='ACTIVE'")), 'full'),
    ('opportunities', 'grants, jobs, calls that fit me', lambda: r('Opportunities'), 'full'),
    ('post-ideas', 'ideas for posts', lambda: r('PostIdeas'), 'full'),
    ('note', 'reading and changing one note', lambda: r('NoteOf', id=one('SELECT id FROM note ORDER BY createdAt DESC')), 'full'),
    ('task', 'one task', lambda: r('OneThing', kind='TASK', id=one("SELECT id FROM task WHERE state='OPEN'")), 'full'),
    ('settings', 'all settings, health and the log; start at the top', lambda: r('LogStatus'), 'full'),
    ('settings-keys', 'typing the keys of AI and search services, and their order', lambda: r('LogStatus', part='Keys for AI and search'), 'full'),
    ('settings-money', 'what the AI cost and its limit', lambda: r('LogStatus', part='AI and money'), 'full'),
    ('settings-digest', 'when the digest is ready, notifications', lambda: r('LogStatus', part='Digest and notifications'), 'full'),
    ('settings-alone', 'what the app may do without asking', lambda: r('LogStatus', part='What it may do alone'), 'full'),
    ('settings-backup', 'backup, bringing in, the copy on the computer', lambda: r('LogStatus', part='Backup and desktop'), 'full'),
    ('fine-tuning', 'the finer settings', lambda: r('FineTuning'), 'full'),
    ('profile', 'what the app knows about me', lambda: r('Profile'), 'full'),
    ('likes', 'what it thinks I like', lambda: r('Likes'), 'full'),
    ('import', 'bringing in notes from Google Keep or an older app', lambda: r('Import'), 'full'),
    ('restore', 'bringing back a backup', lambda: r('Restore'), 'full'),
    ('first-start', 'the first pages after installing', None, None),
    ('share', 'saving something shared from another app', 'share', 'full'),
]

# The owner's handbook, by screen: what should be possible there, also what is hidden.
HANDBOOK = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'handbook.json')))
PAGES = {
    'today': 'today blocks-on-today todays-digest todays-habits', 'today-quiet': 'today', 'today-empty': 'today',
    'projects': 'projects-list goals-section habits-sheet study-section', 'projects-empty': 'projects-list goals-section',
    'following': 'following add-source newsletters setup-mailbox quiet-sources', 'following-empty': 'following setup-mailbox',
    'notes': 'notes', 'notes-empty': 'notes', 'box': 'box-screen answer-card what-was-done cant-do-it box-help list-from-box',
    'box-plus': 'the-box-bar', 'tasks': 'tasks move-sheet field-sheets remind-me check-back smaller-steps reminder-row',
    'digest': 'one-days-digest digest-more change-this-digest', 'digests': 'older-digests clear-digests',
    'project': 'project-page project-more decision-sheets time-section', 'goal': 'goal-page change-goal', 'topic': 'topic-page topic-more plan-sheet',
    'source': 'source-page', 'add-many': 'add-many', 'opportunities': 'opportunities opportunity-card', 'post-ideas': 'post-ideas one-idea-card places-formats',
    'note': 'a-note filing-sheet note-more earlier-wording', 'task': 'one-task field-sheets', 'settings': 'settings-main settings-rest',
    'settings-keys': 'keys-ai', 'settings-money': 'ai-money', 'settings-backup': 'backup-desktop', 'fine-tuning': 'fine-tuning',
    'profile': 'my-profile', 'likes': 'what-it-thinks', 'import': 'bring-things-in', 'restore': 'bring-back-copy', 'first-start': 'first-start',
    'share': 'shared-sheet',
}


def handbook(name):
    out = []
    for key in PAGES.get(name, '').split():
        h = HANDBOOK[key]
        out.append(f"{h['title']}. Way: {h['way']} Shows: {h['see']} Can do: {' '.join(h['can'])}" + (f" Hidden: {h['hidden']}" if h['hidden'] else ''))
    return '\n\nWhat the handbook says should be here (try as much of it as you can, the hidden things too; what is only findable by reading this is itself a fault; where the app does otherwise, write that down, but the handbook may be a little out of date):\n' + '\n'.join(out) if out else ''


SYSTEM = '''You review the screens of a phone app for notes, projects, tasks and news, for its one owner. You are an experienced, demanding designer and tester. Your job is only to find faults, not to praise or to fix.
You see one screen at a time: its picture and a numbered list of what is on it (in brackets: the name a screen reader says, which a person who sees does not get).
Use the screen: tap things, open and close every folded part, scroll to the end, fill in fields, save, undo, go back. Look for, in this order:
- it does not work: a tap does nothing or something else than it says, an error, something lost, a dead end;
- it can't be seen: what is open and what is closed, where an open part ends and where to close it, what can be tapped and what is only text, which thing is chosen, everything in one shade, text cut off, covered, too small, too pale, too crowded or lost in empty space;
- it can't be understood: words only the makers know, two names for one thing, a label that says something else than what happens, no word on what just happened;
- it is long-winded: too many taps, something needed is far down or missing.
Write a fault only when you see it on this screen or saw it happen. Be concrete: name the exact words and place. Do not repeat one you wrote already. No taste, no wishes for new features. The data is made up: never judge it. The app is new to you, but do not call something a fault only because it is unusual.
Answer with one JSON object only:
{"faults": [{"what": "<one or two plain sentences: what is wrong and what it does to me>", "where": "<the words or thing on the screen>", "kind": "broken|unseen|unclear|long", "how_bad": <3 stops me, 2 slows me, 1 small>}],
"do": "tap|hold|pull_left|pull_right|type|clear|scroll_down|scroll_up|back|enter|done", "on": <number, for tap, hold and pull>, "text": "<for type>", "why": "<what you try, and what you expect>"}
Say done when there is nothing left on this screen that you have not tried.'''

CHECK = '''You check the list of faults another tester wrote about a phone app. For each, look at the pictures (before and after their action) and the list of what was on the screen, and be strict: is it really so, and would a normal person be bothered by it? Faults about made-up data, taste, or things that are normal on Android are not real. Answer with one JSON object only: {"checked": [{"n": <number>, "real": true|false, "how_bad": <1 to 3>, "why": "<short>"}]}'''


def see(path):
    """The picture and everything on the screen, with the names a screen reader says."""
    png = adb('exec-out', 'screencap', '-p', binary=True)
    open(path, 'wb').write(png)
    from PIL import Image
    im = Image.open(path).convert('RGB'); im.thumbnail((720, 1600)); jpg = path[:-4] + '.jpg'; im.save(jpg, quality=75); os.remove(path)
    xml = ''
    for _ in range(4):
        sh('uiautomator dump /sdcard/ui.xml'); xml = sh('cat /sdcard/ui.xml')
        if xml.startswith('<?xml'): break
        time.sleep(1)
    try: root = ET.fromstring(xml)
    except ET.ParseError: return jpg, [], ''
    items, own = [], True
    def said(n):
        t = [(n.get('text') or '').strip()]; d = (n.get('content-desc') or '').strip()
        if d: t.append('[' + d + ']')
        return ' '.join(x for x in t + [said(c) for c in n if c.get('clickable') != 'true'] if x).strip()
    def go(n, inside):
        b = [int(x) for x in re.findall(r'-?\d+', n.get('bounds') or '')]
        big = len(b) == 4 and b[2] > b[0] and b[3] > b[1]
        live = n.get('clickable') == 'true' or n.get('long-clickable') == 'true' or 'EditText' in (n.get('class') or '') or n.get('checkable') == 'true'
        at = ((b[0] + b[2]) // 2, (b[1] + b[3]) // 2) if big else None
        if big and live:
            state = ''.join(w for k, w in (('focused', ' (active)'), ('checked', ' (on)'), ('selected', ' (chosen)')) if n.get(k) == 'true')
            items.append((*at, ('field: ' if 'EditText' in (n.get('class') or '') else 'can be tapped: ') + (said(n)[:160] or '(nothing written)') + state))
        elif big and not inside and ((n.get('text') or '').strip() or (n.get('content-desc') or '').strip()):
            items.append((*at, 'words: ' + ((n.get('text') or '').strip() or '[' + n.get('content-desc').strip() + ']')[:240]))
        for c in n: go(c, inside or (big and live))
    go(root, False)
    return jpg, items, root[0].get('package') if len(root) else ''


def pic(path): return {'type': 'image_url', 'image_url': {'url': 'data:image/jpeg;base64,' + base64.b64encode(open(path, 'rb').read()).decode()}}


def fill(scene):
    sh(f'pm clear {APP}'); sh(f'pm grant {APP} android.permission.POST_NOTIFICATIONS')
    if scene is None: return
    sh(f'am broadcast -n {APP}/dev.oneapp.app.FillReceiver --es scene {scene} --ez started true')
    for _ in range(40):
        time.sleep(1)
        if rows("SELECT id FROM status WHERE id='first:end'"): return
    raise RuntimeError('The made-up data did not go in')


def start(route):
    if route == 'share':
        sh(f"am start -W -n {APP}/dev.oneapp.app.ShareActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://example.com/an-article\\ about\\ paper'")
    else:
        extra = " --es route '" + route.replace("'", "'\\''") + "'" if route else ''
        sh(f'am start -W -S -n {APP}/dev.oneapp.app.MainActivity{extra}')
    time.sleep(3)


def crash():
    log = adb('logcat', '-d', '-b', 'crash'); adb('logcat', '-b', 'crash', '-c')
    return log[-1500:] if APP in log else ''


def tour(name, about, route, scene):
    fill(scene)
    way = route() if callable(route) else route
    start(way); crash()
    folder = f'{OUT}/{name}'; os.makedirs(folder, exist_ok=True)
    talk, faults, last, old = [], [], None, None
    for n in range(1, STEPS + 1):
        jpg, items, package = see(f'{folder}/{n:02}.png')
        broke = crash()
        if broke: faults.append(dict(what='The app crashed: ' + broke[-300:], where=talk[-1] if talk else 'start', kind='broken', how_bad=3, step=n, sure=True)); talk.append('(THE APP CRASHED; opened again)'); start(way); continue
        if package and package != APP and 'permission' not in package:
            talk.append(f'(that left the app for {package}; came back)'); start(way); jpg, items, package = see(f'{folder}/{n:02}.png')
        listing = '\n'.join(f'{i}. {t}' for i, (_, _, t) in enumerate(items, 1))
        if old is not None and listing == old: talk.append('(nothing on the screen changed)')
        old = listing
        told = f'The screen is for: {about}.{handbook(name)}\n\nWhat you did so far:\n' + ('\n'.join(talk) or 'nothing yet') + '\n\nFaults you wrote already:\n' + ('\n'.join('- ' + f['what'] for f in faults) or 'none') + f'\n\nThe screen now ({STEPS - n} more steps):\n{listing}'
        a = walk.ask([{'role': 'system', 'content': SYSTEM}, {'role': 'user', 'content': [{'type': 'text', 'text': told}, pic(jpg)]}], 1100)
        for f in a.get('faults') or []:
            if isinstance(f, dict) and f.get('what'): faults.append({**f, 'step': n, 'after': talk[-1] if talk else ''})
        do = a.get('do'); on = a.get('on'); hit = items[on - 1] if isinstance(on, int) and 0 < on <= len(items) else None
        if do == 'done': break
        talk.append(f'{n}. {do} {hit[2][:80] if hit else a.get("text") or ""} (expected: {(a.get("why") or "")[:140]})')
        if do == 'tap' and hit: sh(f'input tap {hit[0]} {hit[1]}')
        elif do == 'hold' and hit: sh(f'input swipe {hit[0]} {hit[1]} {hit[0]} {hit[1]} 900')
        elif do == 'pull_left' and hit: sh(f'input swipe 950 {hit[1]} 200 {hit[1]} 500')
        elif do == 'pull_right' and hit: sh(f'input swipe 150 {hit[1]} 900 {hit[1]} 500')
        elif do == 'type': type_in(a.get('text') or '')
        elif do == 'clear': sh('input keycombination 113 29'); sh('input keyevent 67')
        elif do == 'enter': sh('input keyevent 66')
        elif do == 'back': sh('input keyevent 4')
        elif do == 'scroll_down': sh('input swipe 540 1500 540 600 400')
        elif do == 'scroll_up': sh('input swipe 540 700 540 1600 400')
        else: talk.append('(that was not possible)')
        time.sleep(1.3)
    # The same screen in the dark and with large letters: only looked at.
    for word, on, off in (('dark', 'cmd uimode night yes', 'cmd uimode night no'), ('letters at 150%', 'settings put system font_scale 1.5', 'settings put system font_scale 1.0')):
        sh(on); time.sleep(1); start(way)
        jpg, items, _ = see(f'{folder}/{word.split()[0]}.png'); sh(off)
        a = walk.ask([{'role': 'system', 'content': SYSTEM}, {'role': 'user', 'content': [{'type': 'text', 'text': f'The screen is for: {about}. It is shown here {"in dark colours" if word == "dark" else "with " + word}. Write only what is wrong because of that: cut off, overlapping, unreadable, not to be told apart. "do" is "done".\n' + '\n'.join(t for _, _, t in items)}, pic(jpg)]}], 900)
        for f in a.get('faults') or []:
            if isinstance(f, dict) and f.get('what'): faults.append({**f, 'step': word.split()[0], 'after': '', 'what': f'({word}) ' + f['what']})
    return dict(screen=name, steps=talk, faults=check(folder, faults))


def check(folder, faults):
    """Fresh eyes, one picture pair at a time."""
    for step in dict.fromkeys(f['step'] for f in faults):
        some = [f for f in faults if f['step'] == step and not f.get('sure')]
        if not some: continue
        now = f'{folder}/{step:02}.jpg' if isinstance(step, int) else f'{folder}/{step}.jpg'
        before = f'{folder}/{step - 1:02}.jpg' if isinstance(step, int) and step > 1 else None
        text = '\n'.join(f'{i}. {f["what"]} (where: {f.get("where")}; just before: {f["after"]})' for i, f in enumerate(some, 1))
        content = [{'type': 'text', 'text': 'The faults:\n' + text + ('\n\nFirst picture: before. Second: when it was written.' if before and os.path.exists(before) else '')}]
        if before and os.path.exists(before): content.append(pic(before))
        content.append(pic(now))
        for c in walk.ask([{'role': 'system', 'content': CHECK}, {'role': 'user', 'content': content}], 1200).get('checked') or []:
            if isinstance(c, dict) and isinstance(c.get('n'), int) and 0 < c['n'] <= len(some): some[c['n'] - 1].update(real=c.get('real'), checked=c.get('why'), checked_bad=c.get('how_bad'))
    return faults


if __name__ == '__main__':
    part, parts = int(sys.argv[1]), int(sys.argv[2])
    os.makedirs(OUT, exist_ok=True)
    for i, s in enumerate(SCREENS):
        if i % parts != part: continue
        if len(sys.argv) > 3 and s[0] not in sys.argv[3:]: continue
        try: out = tour(*s)
        except SystemExit: raise
        except Exception as e: out = dict(screen=s[0], steps=[], faults=[], problem=f'{type(e).__name__} {e}'[:300])
        with open(f'{OUT}/part{part}.jsonl', 'a') as f: f.write(json.dumps(out, ensure_ascii=False) + '\n')
        print(f"{s[0]:18} {len(out['steps'])} steps, {len(out['faults'])} faults, {sum(bool(f.get('real') or f.get('sure')) for f in out['faults'])} confirmed  ${walk.spent:.3f} {out.get('problem', '')}", flush=True)
