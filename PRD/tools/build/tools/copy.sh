#!/usr/bin/env bash
# A working copy for one worker:  bash copy.sh w1 pk-t1   → work/w1 on branch pk-t1 (a new branch starts at main, one that is there already goes on)
# In it: bash g.sh <tasks> builds and tests, bash putin.sh puts the finished branch into main.
set -e
T="$(cd "$(dirname "$0")" && pwd)"; P="$(dirname "$(git -C "$T" rev-parse --path-format=absolute --git-common-dir)")"; W="$P/work/$1"
git -C "$P" worktree prune; git -C "$P" config extensions.worktreeConfig true
U="$P/PRD/tools/build/unfinished.bundle"   # unfinished branches travel in this file, because only main is pushed
git -C "$P" show-ref -q --verify "refs/heads/$2" || { [ -f "$U" ] && git -C "$P" fetch -q "$U" "refs/heads/$2:refs/heads/$2" 2>/dev/null; } || true
if git -C "$P" show-ref -q --verify "refs/heads/$2"; then GO=("$2"); NEW=(); else GO=(main); NEW=(-B "$2"); fi
if [ -e "$W/.git" ]; then [ -z "$(git -C "$W" status --porcelain)" ] || { echo "$1 has work that isn't committed:"; git -C "$W" status --short | head; exit 1; }; git -C "$W" checkout -q "${NEW[@]}" "${GO[@]}"; else git -C "$P" worktree add -q "${NEW[@]}" "$W" "${GO[@]}"; fi
git -C "$W" config --worktree user.name Claude; git -C "$W" config --worktree user.email noreply@anthropic.com
for f in g putin; do printf '#!/usr/bin/env bash\nexec bash "$(dirname "$(git rev-parse --path-format=absolute --git-common-dir)")/PRD/tools/build/tools/%s.sh" "$@"\n' $f > "$W/$f.sh"; done
grep -qx '/g.sh' "$P/.git/info/exclude" 2>/dev/null || printf '/g.sh\n/putin.sh\n' >> "$P/.git/info/exclude"
cp "$P/app/local.properties" "$W/app/" 2>/dev/null || true
echo "$W is on $(git -C "$W" branch --show-current), at $(git -C "$W" log -1 --format='%h %s')"
