"""Saves what the teams haven't committed yet:  python keep.py once   |   python keep.py 120   (every 5 minutes for 120 minutes)
Every working copy with open work gets a branch unfinished/<its branch> in the project's repository, as it stands right now. No team notices. Goes away by itself once the work is committed.
         python keep.py pack   puts every branch that isn't in main into ../unfinished.bundle, so that pushing main backs up everything. copy.sh takes a branch out of it again."""
import os, shutil, subprocess, sys, time
sys.path.insert(0, __file__.replace('\\', '/').rpartition('/')[0] or '.')   # some Pythons don't look beside the script
from g import B, ME, ROOT
sys.stdout.reconfigure(encoding='utf-8')
def git(at, *a, index=None): return subprocess.run(['git', '-C', str(at), *a], capture_output=True, text=True, encoding='utf-8', errors='replace', env=dict(os.environ, **ME, **({'GIT_INDEX_FILE': str(index)} if index else {}))).stdout.strip()
def once():
    kept = {}
    for w in sorted(B.glob('w[0-9]*')):
        branch = git(w, 'branch', '--show-current')
        if not branch or not git(w, 'status', '--porcelain'): continue
        index = B / 'tmp' / f'{w.name}.index'; shutil.copyfile(git(w, 'rev-parse', '--path-format=absolute', '--git-path', 'index'), index); git(w, 'add', '-A', index=index)
        head = git(w, 'commit-tree', git(w, 'write-tree', index=index), '-p', git(w, 'rev-parse', 'HEAD'), '-m', f'Unfinished: {branch} in {w.name} as it stood at {time.strftime("%H:%M", time.gmtime())} UTC')
        if head: kept[f'refs/heads/unfinished/{branch}'] = head; git(ROOT, 'update-ref', f'refs/heads/unfinished/{branch}', head)
    for ref in git(ROOT, 'for-each-ref', '--format=%(refname)', 'refs/heads/unfinished').split():
        if ref not in kept: git(ROOT, 'update-ref', '-d', ref)
    return sorted(r.split('/', 3)[3] for r in kept)
def pack():
    file = ROOT / 'PRD/tools/build/unfinished.bundle'; names = [n for n in git(ROOT, 'for-each-ref', '--no-merged', 'main', '--format=%(refname:short)', 'refs/heads').split()]; file.unlink(missing_ok=True)
    if names: git(ROOT, 'bundle', 'create', str(file), *names, '--not', 'main'); print(git(ROOT, 'bundle', 'list-heads', str(file)))
    print(f'{len(names)} unfinished branches packed')
if __name__ == '__main__' and sys.argv[1:] == ['pack']: pack()
elif __name__ == '__main__':
    end = 0 if sys.argv[1:] == ['once'] else time.time() + 60 * float(sys.argv[1])
    while True:
        k = once()
        if time.time() + 300 > end: break
        time.sleep(300)
    print(f'{len(k)} copies with open work kept:', ' '.join(k))
