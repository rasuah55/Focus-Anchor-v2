#!/usr/bin/env bash
# Saves changes to the PRD and the notes in main (the code in app/ only gets in through putin.sh):  bash save.sh "What changed"
set -e
P="$(dirname "$(git -C "$(dirname "$0")" rev-parse --path-format=absolute --git-common-dir)")"
export GIT_AUTHOR_NAME=Claude GIT_AUTHOR_EMAIL=noreply@anthropic.com GIT_COMMITTER_NAME=Claude GIT_COMMITTER_EMAIL=noreply@anthropic.com
git -C "$P" add -A PRD "To try" .gitignore .gitattributes; git -C "$P" diff --cached --quiet && { echo "Nothing to save."; exit 0; }
git -C "$P" commit -q -m "$1" -m "Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>"; git -C "$P" log -1 --format='%h %s'
