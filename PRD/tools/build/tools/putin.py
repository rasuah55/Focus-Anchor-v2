"""The only way into main. From the working copy of a finished, reviewed, committed branch:  bash putin.sh
One at a time: brings main into the branch, runs every test once, and puts the branch in only when all is green.
Branches that wait at the same moment ride along, so one run serves them all. If that run is red, each goes alone. main is what the project folder shows; only this script changes the code there."""
import os, pathlib, subprocess, sys, time
sys.path.insert(0, __file__.replace('\\', '/').rpartition('/')[0] or '.')   # some Pythons don't look beside the script
from g import B, ME, ROOT, Gate, gradle, top
sys.stdout.reconfigure(encoding='utf-8'); here = top().parent
def git(at, *a): return subprocess.run(['git', '-C', str(at), *a], capture_output=True, text=True, encoding='utf-8', errors='replace', env=dict(os.environ, **ME))
def end(text, code=1): print(text); sys.exit(code)
def branch_of(copy): return git(copy, 'branch', '--show-current').stdout.strip()
branch = branch_of(here)
if here == ROOT or branch in ('', 'main'): end('Run this from the working copy of your branch, not from main.')
if git(here, 'status', '--porcelain').stdout.strip(): end('Commit everything first:\n' + git(here, 'status', '--short').stdout[:800])
with Gate('in', longest=540) as gate:
    if git(ROOT, 'status', '--porcelain', 'app').stdout.strip(): end('main has unsaved changes in app/. Nobody may work there; tell the one who started you.')
    if git(here, 'merge', '-q', '--no-edit', 'main').returncode:
        files = git(here, 'diff', '--name-only', '--diff-filter=U').stdout; git(here, 'merge', '--abort')
        end('main clashes with your branch in:\n' + files + 'Run "git merge main" yourself, settle these files so that both sides stay, commit, and run this again.')
    if not git(here, 'diff', '--name-only', 'main...HEAD').stdout.strip(): end('Everything on this branch is in main already (it may have gone in together with another one).', 0)
    alone, riders = git(here, 'rev-parse', 'HEAD').stdout.strip(), []
    for t in sorted((B / 'queue-in').glob('*.t')):
        other = B / t.name.rsplit('-', 1)[0]; name = branch_of(other) if other.exists() else ''
        if other == here or not name or time.time() - t.stat().st_mtime > 25 or git(other, 'status', '--porcelain').stdout.strip(): continue
        if git(here, 'merge', '-q', '--no-edit', name).returncode: git(here, 'merge', '--abort')
        else: riders.append(name)
    def run():
        changed = git(here, 'diff', '--name-only', 'main...HEAD').stdout.split('\n')
        return gradle([':core:test', ':data:testDebugUnitTest', ':app:testDebugUnitTest', ':app:assembleDebug'] + ([':desktop:test'] if any(c.startswith(('app/desktop/', 'app/core/')) for c in changed) else []), shift=-100000)
    code = run()
    if code and riders: print(f'Red together with {", ".join(riders)}. Now {branch} alone.'); git(here, 'reset', '-q', '--hard', alone); riders = []; code = run()
    if code: end('NOT put in. Put it right on your branch, commit, and run this again.', code)
    dirty = git(here, 'status', '--short').stdout
    if dirty.strip(): end('NOT put in: the build changed or left files. Commit or ignore them, then run this again:\n' + dirty[:600])
    all_in = ', '.join([branch, *riders]); m = git(ROOT, 'merge', '--no-ff', '-q', '-m', f'Put {all_in} in', branch)
    if m.returncode or git(ROOT, 'diff', '--quiet', branch, 'main', '--', 'app').returncode: end('Something is wrong with main: ' + (m.stdout + m.stderr)[:600])
    print(f'{all_in}: in main at {git(ROOT, "log", "-1", "--format=%h").stdout.strip()}.')
