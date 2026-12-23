# Bringing lists in from files

"Bring things in" takes a file of one of two formats. Each file is one JSON object with `format` and `version` (1).

## Projects: `"format": "one-projects"`

`projects` is a list. A project needs `key` (a lasting id at its origin, unique in the file) and `title`.

Other fields, all optional: `purpose`, `names` (other names), `field`, `repo`, `createdOn`, `lastWorkedOn`, `leftOff`, `nextStep`, and `decisions`.

A decision needs `choice`. Its other fields are optional: `rejected` (other choices), `reason`, `on`, `leansOn` (tools relied on).

Dates are `YYYY-MM-DD`.

## Interests: `"format": "one-interests"`

- `topics`: each needs `key` and `sentence` (what to follow). Optional: `title`, `area`, `lookFor`, `queries`, `must` (an item needs at least one), `may` (raises relevance), `not` (drops an item), `everyDays` (days between looks, above 0).
  - A query has `text` (12 words at most, required), `place` (one of the places in the app), and `language` (two letters).
- `sources`: each needs `address` (https). Optional: `kind` (a source kind), `title`, `trust` (1 to 5), `topic` (the key of a topic in the file).
- `profile`: each needs `key`, `label` and `value`. Optional: `words`.
- `opportunities`: each needs `key`, `title` and `kind` (`WORK`, `FUNDING`, `GAP` or `EVENT`). Optional: `url`, `deadline` (a date), `state` (`INTERESTED` or `IN_PROGRESS`), `note`.

## What happens to a file

- Unknown fields are skipped.
- An entry that can't be read is left out and named in the list of what couldn't be read. The other entries still come in.
- A field that can't be read is left empty and named too. A field that isn't in the file stays empty without a message.
- A file from a newer version of the app is not read. A file that isn't one of these formats is not changed.
