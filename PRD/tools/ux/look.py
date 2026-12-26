"""The two ways of finding problems, both on an emulator, both for `To try/Problems.md`:
  python3 look.py screens  <part> <parts> [names]   every thing on every screen: a list of all controls is kept, and the tour goes on until each was tried
  python3 look.py features <part> <parts> [starts]  every feature of `To try/Current features.md` (cases.json), each with a verdict
Needs what walk.py needs. Results go to look-out/. Every fault is checked again on its picture by fresh eyes."""
import base64, json, os, re, sqlite3, sys, time
import xml.etree.ElementTree as ET
import walk
from walk import APP, adb, sh, rows, type_in

OUT = 'look-out'
MOST = 90    # steps on one screen; a small screen ends long before
HELP_AFTER = 5    # steps without finding a feature, then the handbook's way is told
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
    ('today-sheets', 'choosing the blocks of Today, catching up after days away', lambda: r('Today'), 'away'),
    ('projects-more', 'habits, goals and study: adding, changing, ending them', lambda: r('Projects'), 'full'),
    ('project-sheets', 'settings, finishing, splitting, deleting a project; one decision', lambda: r('ProjectOf', id=one("SELECT id FROM project WHERE state='ACTIVE' ORDER BY lastWorkAt")), 'full'),
    ('study', 'learning one subject with questions', lambda: r('Study', subjectId=one('SELECT id FROM study_subject')), 'full'),
    ('note-photo', 'a note with photos, and looking at them', lambda: r('NoteOf', id=one('SELECT noteId FROM photo')), 'full'),
    ('newsletters', 'newsletters and one issue', lambda: r('Following'), 'full'),
    ('box-commands', 'typed commands: finding, asking, deleting, bringing back, showing less, undoing', lambda: r('BoxScreen', line=''), 'full'),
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
    'share': 'shared-sheet', 'today-sheets': 'blocks-on-today catch-up', 'projects-more': 'habits-sheet goals-section study-section',
    'project-sheets': 'project-settings finish-drop-sheets split-sheet one-decision project-asides project-delete-sheet add-change-time', 'study': 'study-subject',
    'note-photo': 'photo-viewer deleted-note', 'newsletters': 'newsletters issue-page confirm-signup sources-picked',
    'box-commands': 'check-command choose-which show-less delete-project-box bring-back-box earlier-answer',
}


def handbook(name):
    out = []
    for key in PAGES.get(name, '').split():
        h = HANDBOOK[key]
        out.append(f"{h['title']}. Way: {h['way']} Shows: {h['see']} Can do: {' '.join(h['can'])}" + (f" Hidden: {h['hidden']}" if h['hidden'] else ''))
    return '\n\nWhat the handbook says should be here (try as much of it as you can, the hidden things too; what is only findable by reading this is itself a fault; where the app does otherwise, write that down, but the handbook may be a little out of date):\n' + '\n'.join(out) if out else ''


WANTS = '''The owner has already named these; do not write them again, but look hard for others of the same sort:
- in Settings an open part can't be told from a closed one, and it is unclear where to close it; everything has the same grey behind it, or white and blue words;
- "Filed 45 notes" says that something was done but not to which notes or where they went, and offers only Undo.
What counts as a fault, in this order:
- it does not work: a tap does nothing or something else than it says, an error, something lost, a dead end, something stored that is not shown or shown but not stored;
- it can't be seen: what is open or closed, where an open part ends, what can be tapped and what is only words, which thing is chosen, everything in one shade, words cut off, covered, too small, too pale, too crowded;
- it can't be understood: words only the makers know, two names for one thing, a label that says something else than what happens, no word on what just happened or to what;
- it is long-winded: too many taps, something needed is far down, hidden or missing.
Write a fault only when you see it now or saw it happen. Name the exact words and place. Do not repeat one already written for this same place. No taste, no wishes for new features. The data is made up: never judge it; names and headlines in it repeat ("Photo book 3", the same headline twice), and its photos have no picture in them, only an empty frame. The app files its made-up notes in the background, so counts may move by themselves. What the handbook says and you don't find is only a fault after you scrolled to the end. No keys of AI services are set, so answers by AI can't come; that alone is no fault. Do not type any key or password.'''

DO = '''"do": "tap|hold|pull_left|pull_right|type|clear|scroll_down|scroll_up|back|enter|reopen|done", "on": <number, for tap, hold and pull>, "text": "<for type; first tap the field>", "why": "<what you try, and what you expect>"'''
FAULTS = '''"faults": [{"what": "<one or two plain sentences: what is wrong and what it does to me>", "where": "<the words or thing on the screen>", "kind": "broken|unseen|unclear|long", "how_bad": <3 stops me, 2 slows me, 1 small>}]'''

SYSTEM = '''You review the screens of a phone app for notes, projects, tasks and news, for its one owner. You are an experienced, demanding designer and tester. Your job is only to find faults, not to praise or to fix.
You see one screen at a time: its picture and a numbered list of what is on it (in brackets: the name a screen reader says, which a person who sees does not get).
Try EVERY thing on this screen: each button, switch, field, menu, folded part, each gesture, and what opens from it, one level deep; save, undo, cancel and close too. You are told what was seen but not tried yet: work through it. Of rows of the same sort (many notes, many tasks) try one or two. Leave the bottom bar and other screens alone unless they are what this tour is about; "reopen" brings this screen back from anywhere. Look at what happened after each step before going on.
''' + WANTS + '''
Answer with one JSON object only: {''' + FAULTS + ''', "skip": [<at most 5 names from the not-tried list that are rows of a sort you really tried, or the bottom bar; never a button, switch, menu or folded part>], ''' + DO + '''}
Say done only when nothing is left to try.'''

FEATURE = '''You try out what a phone app for notes, projects, tasks and news promises, for its one owner. You are given a few features, one after the other. Try each really, to its end, the way a normal person would, and judge what happened, not what is promised.
You see one screen at a time: its picture and a numbered list of what is on it (in brackets: the name a screen reader says, which a person who sees does not get). After each step you are told what was changed in the app's own storage. A good result needs both: it was done, and the screen tells me so.
''' + WANTS + '''
Answer with one JSON object only: {''' + FAULTS + ''', "verdict": null or {"is": "works|poor|broken|not_found|cannot_try", "why": "<what you saw>"}, ''' + DO + '''}
Give a verdict as soon as the feature at hand is settled; the next one is then given to you. works: done and clear. poor: it can be done, but it was hard to find, slow or unclear (write the fault as well). broken: it does not do what it says. not_found: you searched and it is not there. cannot_try: only when it needs something this phone doesn't have (a key, a night passing, another app, no internet), or a sort of data that isn't there and that you can't make yourself. While verdict is null, do the next step. Never say done.'''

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
    for go in range(3):
        sh(f'pm clear {APP}'); sh(f'pm grant {APP} android.permission.POST_NOTIFICATIONS')
        if scene is None: return
        time.sleep(1 + 5 * go); sh(f'am broadcast -n {APP}/dev.oneapp.app.FillReceiver --es scene {scene} --ez started true')
        for _ in range(60):
            time.sleep(1)
            if rows("SELECT id FROM status WHERE id='first:end'"): return
    raise RuntimeError('The made-up data did not go in')


def start(route):
    if route == 'share':
        # Untouched, the sheet closes after four seconds, faster than a tester reads: touch its field at once, then put the keyboard away.
        for _ in range(3):
            sh(f'am start -W -S -n {APP}/dev.oneapp.app.MainActivity'); time.sleep(2)
            sh(f"am start -W -n {APP}/dev.oneapp.app.ShareActivity -a android.intent.action.SEND -t text/plain --es android.intent.extra.TEXT 'https://example.com/an-article-about-paper'")
            time.sleep(1); sh('input tap 540 1575'); time.sleep(1.5); sh('input keyevent 4'); time.sleep(1)
            sh('uiautomator dump /sdcard/ui.xml')
            if 'Make it a task' in sh('cat /sdcard/ui.xml'): return
        return
    else:
        extra = " --es route '" + route.replace("'", "'\\''") + "'" if route else ''
        sh(f'am start -W -S -n {APP}/dev.oneapp.app.MainActivity{extra}')
    time.sleep(3)


def crash():
    log = adb('logcat', '-d', '-b', 'crash'); adb('logcat', '-b', 'crash', '-c')
    return log[-1500:] if APP in log else ''


MINE = 'note task project topic goal milestone habit habit_day habit_break timer time_entry decision study_subject study_review post_place post_idea profile_fact setting'.split()


def stored():
    """My things in the app's storage, counted, and what the log says I did. What the app does by itself is left out."""
    rows('SELECT 1'); out = {}
    try:
        db = sqlite3.connect('db/one.db')
        for t in MINE: out[t] = db.execute(f'SELECT count(*) FROM "{t}" WHERE deletedAt IS NULL').fetchone()[0]
        out['log'] = {i: d for i, d in db.execute("SELECT id, did || CASE WHEN undoneAt IS NULL THEN '' ELSE ' (undone)' END FROM log WHERE \"by\" = 'ME' ORDER BY at")}
        db.close()
    except sqlite3.Error as e: out.setdefault('log', {}); out['trouble'] = str(e)
    return out


def changed(old, new):
    said = [f'{t} {old[t]}->{new[t]}' for t in MINE if t in old and t in new and old[t] != new[t]]
    said += ['log: ' + d[:90] for i, d in new['log'].items() if old['log'].get(i) != d][:4]
    return '; '.join(said) or 'nothing'


def act(a, items, way):
    do = a.get('do'); on = a.get('on'); hit = items[on - 1] if isinstance(on, int) and 0 < on <= len(items) else None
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
    elif do == 'reopen': start(way)
    else: return hit, False
    time.sleep(1.3); return hit, True


def name_of(t): return re.sub(r' \((active|on|chosen)\)', '', re.sub(r'^(field|can be tapped): ', '', t))[:70]


class Walk:
    """One stay in the app: takes the picture, notices crashes and leaving, keeps what was done and found."""
    def __init__(self, folder, way):
        self.folder, self.way, self.n, self.talk, self.faults, self.old, self.db = folder, way, 0, [], [], None, stored(); self.away = 0; os.makedirs(folder, exist_ok=True)
    def look(self):
        self.n += 1; path = f'{self.folder}/{self.n:03}.png'
        jpg, items, package = see(path); broke = crash()
        if broke:
            self.faults.append(dict(what='The app crashed: ' + broke[-300:], where=self.talk[-1] if self.talk else 'start', kind='broken', how_bad=3, step=self.n, after=self.talk[-1] if self.talk else '', sure=True))
            self.talk.append('(THE APP CRASHED; opened again)'); start(self.way); jpg, items, package = see(path)
        elif package and package != APP and 'permission' not in package:
            self.away += 1; self.talk.append(f'(that opened another app: {package})')
            if 'launcher' in package or self.away > 6:    # a folder picker may be used for a while; the home screen is no part of this
                sh(f'am force-stop {package}'); self.away = 0; self.talk[-1] = f'(that left the app for {package}; this screen was opened again)'; start(self.way); jpg, items, package = see(path)
        else: self.away = 0
        self.package = package
        self.listing = '\n'.join(f'{i}. {t}' for i, (_, _, t) in enumerate(items, 1))
        if self.listing == self.old: self.talk.append('(nothing on the screen changed)')
        self.old = self.listing; self.items = items; self.jpg = jpg
    def ask(self, system, told):
        written = '\n'.join('- ' + f['what'] for f in self.faults[-25:]) or 'none'
        a = walk.ask([{'role': 'system', 'content': system}, {'role': 'user', 'content': [{'type': 'text', 'text': f'{told}\n\nWhat you did so far:\n' + ('\n'.join(self.talk[-25:]) or 'nothing yet') + f'\n\nFaults written already:\n{written}\n\nThe screen now:\n{self.listing}'}, pic(self.jpg)]}], 1100)
        for f in a.get('faults') or []:
            if isinstance(f, dict) and f.get('what'): self.faults.append({**f, 'step': self.n, 'after': self.talk[-1] if self.talk else ''})
        return a
    def do(self, a):
        hit, fine = act(a, self.items, self.way); new = stored()
        self.talk.append(f'{self.n}. {a.get("do")} {hit[2][:80] if hit else a.get("text") or ""} (expected: {str(a.get("why") or "")[:140]}; stored: {changed(self.db, new)})' + ('' if fine else ' (that was not possible)')); self.db = new
        return hit


HOW = {
    'looks': 'Do not act now, only look, as a designer who has to sign this screen off: contrast, sameness, what is open or closed, what is chosen, what can be tapped, order and weight of things, spacing, words cut off, wording. Write every single thing that is wrong, small ones too.',
    'dark': 'The screen is shown here in dark colours. Write only what is wrong because of that: unreadable, too pale, not to be told apart.',
    'letters': 'The screen is shown here with letters at 150%. Write only what is wrong because of that: cut off, overlapping, pushed out, unreadable.',
}


def tour(name, about, route, scene):
    """Every thing on one screen."""
    fill(scene); way = route() if callable(route) else route
    start(way); crash(); w = Walk(f'{OUT}/{name}', way); system = SYSTEM + '\n\nThis screen is for: ' + about + '.' + handbook(name)
    seen, tried, skipped, again = {}, set(), set(), 0
    for _ in range(MOST):
        w.look()
        for _, _, t in w.items:
            if not t.startswith('words: ') and w.package == APP: seen.setdefault(name_of(t), w.n)
        left = [x for x in seen if x not in tried]
        a = w.ask(system, 'Seen but not tried yet:\n' + ('\n'.join('- ' + x for x in left[:60]) or 'nothing'))
        for x in (a.get('skip') or [])[:5]: tried.add(str(x)[:70]); skipped.add(str(x)[:70])
        left = [x for x in seen if x not in tried]
        if a.get('do') == 'done':
            if not left or again == 4: break
            again += 1; w.talk.append(f'(not done: {len(left)} things are not tried yet; reopened)'); start(way); continue
        hit = w.do(a)
        if hit: tried.add(name_of(hit[2]))
        elif a.get('do') == 'type': tried.update(name_of(t) for _, _, t in w.items if t.startswith('field') and '(active)' in t)
    # The same screen in the dark and with large letters: only looked at.
    for word, on, off in (('looks', 'true', 'true'), ('dark', 'cmd uimode night yes', 'cmd uimode night no'), ('letters', 'settings put system font_scale 1.5', 'settings put system font_scale 1.0')):
        sh(on); time.sleep(1); start(way); jpg, items, _ = see(f'{w.folder}/{word}.png'); sh(off)
        a = walk.ask([{'role': 'system', 'content': system}, {'role': 'user', 'content': [{'type': 'text', 'text': HOW[word] + ' "do" is "done".\n' + '\n'.join(t for _, _, t in items)}, pic(jpg)]}], 900)
        for f in a.get('faults') or []:
            if isinstance(f, dict) and f.get('what'): w.faults.append({**f, 'step': word, 'after': '', 'what': f'({word}) ' + f['what']})
    return dict(kind='screen', screen=name, steps=w.talk, seen=len(seen), not_tried=[x for x in seen if x not in tried], skipped=sorted(skipped), faults=check(w.folder, w.faults))


def try_out(name, start_at, cases, again=False):
    """A few features that belong together, one after the other in the same made-up data."""
    _, about, route, scene = next(s for s in SCREENS if s[0] == start_at)
    fill(scene); way = route() if callable(route) else route
    start(way); crash(); w = Walk(f'{OUT}/{name}', way); verdicts = []
    for c in cases:
        w.talk.append(f'--- next feature: {c["try"]}'); v, begun, helped = None, len(w.faults), False
        for n in range(16):
            w.look(); told = f'The feature to try now: {c["try"]}\nWhat should happen: {c.get("expect") or "what the words say"}'
            if again or n >= HELP_AFTER: helped = True; told += '\nWhere it is, in case you have not found it (needing this is a fault: hard to find): ' + (c.get('way') or 'not known')
            a = w.ask(FEATURE, told); v = a.get('verdict')
            if isinstance(v, dict) and v.get('is'): break
            v = None; w.do(a)
        verdicts.append(dict(id=c['id'], try_=c['try'], verdict=(v or {}).get('is', 'not settled'), why=(v or {}).get('why', ''), helped=helped, steps=n + 1, at=w.n, faults=[begun, len(w.faults)]))
    out = [dict(kind='features', screen=name, steps=w.talk, verdicts=verdicts, faults=check(w.folder, w.faults))]
    # What didn't work is tried once more from the start by someone who knows the way: was it the app or the tester?
    failed = {v['id'] for v in verdicts if v['verdict'] in ('broken', 'not_found', 'not settled')}
    if failed and not again: out += try_out(name + '-again', start_at, [c for c in cases if c['id'] in failed], True)
    return out


def check(folder, faults):
    """Fresh eyes, one picture pair at a time."""
    for step in dict.fromkeys(f['step'] for f in faults):
        some = [f for f in faults if f['step'] == step and not f.get('sure')]
        if not some: continue
        now = f'{folder}/{step:03}.jpg' if isinstance(step, int) else f'{folder}/{step}.jpg'
        before = f'{folder}/{step - 1:03}.jpg' if isinstance(step, int) and step > 1 else None
        text = '\n'.join(f'{i}. {f["what"]} (where: {f.get("where")}; just before: {f["after"]})' for i, f in enumerate(some, 1))
        content = [{'type': 'text', 'text': 'The faults:\n' + text + ('\n\nFirst picture: before. Second: when it was written.' if before and os.path.exists(before) else '')}]
        if before and os.path.exists(before): content.append(pic(before))
        content.append(pic(now))
        for c in walk.ask([{'role': 'system', 'content': CHECK}, {'role': 'user', 'content': content}], 1200).get('checked') or []:
            if isinstance(c, dict) and isinstance(c.get('n'), int) and 0 < c['n'] <= len(some): some[c['n'] - 1].update(real=c.get('real'), checked=c.get('why'), checked_bad=c.get('how_bad'))
    return faults


if __name__ == '__main__':
    what, part, parts, only = sys.argv[1], int(sys.argv[2]), int(sys.argv[3]), sys.argv[4:]
    os.makedirs(OUT, exist_ok=True); work = []
    if what == 'screens': work = [(s[0], lambda s=s: tour(*s)) for s in SCREENS if not only or s[0] in only]
    else:
        cases = json.load(open(os.path.join(os.path.dirname(os.path.abspath(__file__)), 'cases.json')))
        for at in dict.fromkeys(c['start'] for c in cases):
            some = [c for c in cases if c['start'] == at]
            for i in range(0, len(some), 5): work.append((f'{at}-{i // 5 + 1}', lambda i=i, at=at, some=some: try_out(f'{at}-{i // 5 + 1}', at, some[i:i + 5])))
        if only: work = [x for x in work if x[0] in only or x[0].rsplit('-', 1)[0] in only]
        if os.environ.get('UX_PILOT'): work = work[::max(1, len(work) // int(os.environ['UX_PILOT']))]
    for i, (name, go) in enumerate(work):
        if i % parts != part: continue
        try: out = go()
        except SystemExit as e: print(name, e, flush=True); break
        except Exception as e: out = dict(kind=what, screen=name, steps=[], faults=[], problem=f'{type(e).__name__} {e}'[:300])
        for res in out if isinstance(out, list) else [out]:
            with open(f'{OUT}/{what}{part}.jsonl', 'a') as f: f.write(json.dumps(res, ensure_ascii=False) + '\n')
            print(f"{res['screen']:20} {len(res['steps'])} steps, {len(res['faults'])} faults, {sum(bool(f.get('real') or f.get('sure')) for f in res['faults'])} confirmed, {len(res.get('not_tried', []))} of {res.get('seen', 0)} not tried, {[v['verdict'] for v in res.get('verdicts', [])]} ${walk.spent:.3f} {res.get('problem', '')}", flush=True)
