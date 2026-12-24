# Google Keep in Google Takeout: format and matching rules

Checked 22 Dec 2026. Field types and code behaviour come from the Obsidian Importer source (`src/formats/keep/models.ts`, `convert.ts`, `src/formats/keep-json.ts`) and a Keep converter gist, read in this session. Google's help page covers archive splitting only. Nothing here was checked against a real export, so treat the layout as UNVERIFIED until a real export is inspected.

## 1. Folder layout

| Item | Status | Detail |
|---|---|---|
| `Takeout/Keep/` | Verified (converters) | Keep notes sit in a folder named `Keep` inside the zip, under the product root `Takeout/`. |
| Localised folder name | UNVERIFIED | No source found for a localised name. Program should match `Keep` first, and fall back to any folder whose name contains a JSON note set. |
| One `.json` + one `.html` per note | Verified (converters) | Same base name, e.g. `Groceries.json` and `Groceries.html`. Obsidian importer ignores `.html` and `.txt` in zips. |
| Image files | Verified (converters) | Stored beside the JSON in the same `Keep/` folder, named by Google. Referenced from `attachments[].filePath`. |
| Audio files | UNVERIFIED | Not seen in the sources read. |
| `Labels.txt` | UNVERIFIED | Not described by the sources read. Labels are read from each JSON's `labels` array. Do not rely on `Labels.txt` for anything. |
| Note base names | Verified (converters) | Titles are used for file names, so two notes with the same title get a suffix. Do not assume the JSON name equals the title. |

**Split zips.** Google's help page says: "Archives that are larger than the size limit you selected are split into multiple files." Choosing the 50 GB limit reduces splitting. Archives expire after about 7 days and each can be downloaded 5 times. A split export can put `Keep/` in one zip and images in another, or split a single note's JSON from its photo. Program rule: unzip all parts of one export into one empty folder before matching, so that `Keep/` and its images land together. Do not match across zip files without extracting first. Google's help page gives a different rule for a different case: when several products are exported, unzip each archive into a separate folder so the Takeout folders don't merge. The program should treat one export as one folder and never mix two exports in the same folder.

## 2. JSON fields

Types are from the Obsidian Importer `KeepJson` interface. Optional means the field may be absent.

| Field | Type | Required | Meaning |
|---|---|---|---|
| `title` | string | optional | Note title. Obsidian splits it on `\n` for aliases. Can be empty. |
| `textContent` | string | optional | Plain body text. Used when no `textContentHtml`. |
| `textContentHtml` | string | optional | Body as HTML. Preferred when present. |
| `listContent` | array of `KeepListItem` | optional | Checklist items, in the order stored. |
| `listContent[].text` | string | optional | Item text. Empty items are skipped by the converter. |
| `listContent[].textHtml` | string | optional | Item text as HTML. |
| `listContent[].isChecked` | boolean | required | Checked state. |
| `labels` | array of `{name: string}` | optional | Label names. |
| `attachments` | array of `{filePath: string, mimetype: string}` | optional | Photos or files, named in the zip. |
| `annotations` | array of `{url?, title?, description?, source?}` | optional | Web links. All four keys are optional strings. |
| `color` | string | optional | Upper-case colour name, e.g. `DEFAULT`. Converter skips `DEFAULT`. Full value list UNVERIFIED. |
| `isTrashed` | boolean | optional | Note is in trash. |
| `isPinned` | boolean | optional | Note is pinned. |
| `isArchived` | boolean | optional | Note is archived. |
| `userEditedTimestampUsec` | number | required | Last edit, microseconds since Unix epoch. Converter uses it as modified time when > 0. |
| `createdTimestampUsec` | number | required | Created time, microseconds since Unix epoch. Must be > 0. |
| `sharees` | array of `{isOwner: boolean, type: string, email: string}` | optional | Collaborators. Obsidian keeps them only in template variables. |
| `tasks` | array of `{id: string}` | optional | Seen in the Obsidian model. Purpose UNVERIFIED. |

**Timestamps.** Divide by 1,000 for milliseconds, or by 1,000,000 for seconds. The Obsidian converter uses `ctime: Math.floor(createdTimestampUsec / 1000)` and `mtime` from `userEditedTimestampUsec` when it is positive, else from created time. A valid note has `createdTimestampUsec > 0` and `userEditedTimestampUsec >= 0`.

**Text.** If `textContentHtml` exists, convert it; otherwise use `textContent`. Notes with a checklist have `listContent` and usually no `textContent`. Converter code: `- [X] item` for checked, `- [ ] item` for unchecked, in stored order, never sorted.

**Newer fields.** Anything not listed above should be stored unchanged, not dropped. Keep the raw JSON.

## 3. Attachment name mismatches

| Problem | What converters do | Source |
|---|---|---|
| Extension `.jpeg` in JSON, `.jpg` in zip (or the reverse) | Gist: copies `{basename}.jpg` for every `image/jpeg` attachment. Original extension is dropped. | Gist (verified in session) |
| Missing extension in `filePath` | Obsidian: `attachmentPaths` keyed by both `file.name` and full path, then falls back to basename. Not solved for a missing extension. | Obsidian `keep/convert.ts` (verified) |
| Truncated names | Not seen in the sources read. A Keep converter's `--fix` option was reported for a Takeout bug that truncates HTML file names when a title ends in a period and digit. Applies to HTML files, not attachments. | Search snippet only, UNVERIFIED for attachments |
| Numbered duplicates (`(1)`, `-1`) | Obsidian: on a name collision it reuses the existing file if size and bytes are identical, otherwise gives a new path. | Obsidian (verified) |
| Unusual characters | Obsidian: `resolveAttachment` returns the path unchanged; no sanitising step is visible in the sources read. | Obsidian (verified as far as shown) |

Obsidian's lookup chain, verbatim in behaviour: `attachmentPaths.get(sourcePath) ?? attachmentPaths.get(basename) ?? sourcePath`. It never checks that the file exists.

## 4. Matching order and leftovers

### 4a. Matching a photo to its JSON reference (strictest first)

Index every file in the extracted `Keep/` folder (recursive) by full relative path, base name and lowercased base name.

1. **Exact relative path.** `filePath` equals a file's path in the folder. Accept.
2. **Exact base name, case-insensitive.** Accept if exactly one file matches.
3. **Same stem, image extension swapped.** Strip the extension from `filePath`. Find files with the same stem and one of `jpg, jpeg, png, gif, webp, heic` in any letter case. Accept if exactly one matches. (This covers `.jpeg`/`.jpg`; the other extensions are a design choice, not from a source.)
4. **Stem prefix.** `filePath` stem is a prefix of the zip file's stem, or the reverse, with a length of at least 8 characters, and exactly one candidate. (Design choice for truncation; UNVERIFIED.)
5. **Numbered variant.** Strip a trailing ` (n)` or `-n` from the zip file's stem and retry steps 2 to 3. (Design choice; UNVERIFIED.)

Stop at the first step that gives exactly one match. If a step gives more than one candidate, do not guess: move to the next step and log it.

### 4b. Leftovers

- **Leftover photo** (file in `Keep/` that no reference matched): copy it to a folder named `_unlinked/` and record it in an import log with its note's title if one can be found by name. Do not delete it.
- **Leftover reference** (`attachments[]` entry matched by no file): keep the note, keep the reference text, and add a visible marker such as `[missing attachment: filePath]`. Record it in the log.
- **Duplicate photo referenced twice:** copy once, link both.

### 4c. Matching a Takeout note to an already-imported note

The already-imported note has only text, title, created time and labels. Compare in this order and stop at the first rule that gives exactly one candidate.

| Order | Keys | Tolerance | Strength |
|---|---|---|---|
| 1 | created time | within ±2 seconds | Required in every rule |
| 2 | created time + normalised title | title trimmed, collapsed spaces, case-folded; exact after that | Strong |
| 3 | created time + normalised body text | body: remove all whitespace and markdown markers (`- [ ]`, `- [X]`, `#`, `*`), case-folded; exact after that. Use the first 200 characters if the bodies differ only in length. | Strong |
| 4 | created time + labels | label names as a set, case-folded; equal sets | Medium |
| 5 | created time within ±60 seconds + body prefix (first 100 characters, normalised) | 60 seconds | Weak; confirm by hand |

Timestamps in microseconds; divide by 1,000 to compare to milliseconds. The ±2 s and ±60 s tolerances are design choices, not source values (UNVERIFIED). Edit times are not used for matching because they change when a note is edited.

## 5. Example notes (invented)

Plain text:
```json
{
  "color": "DEFAULT",
  "isArchived": false,
  "isTrashed": false,
  "isPinned": false,
  "textContent": "Call the plumber on Monday about the kitchen tap.",
  "title": "Plumber",
  "userEditedTimestampUsec": 1797916800000000,
  "createdTimestampUsec": 1797900000000000
}
```

Checklist:
```json
{
  "color": "YELLOW",
  "isArchived": false,
  "isTrashed": false,
  "isPinned": true,
  "title": "Packing list",
  "listContent": [
    {"text": "Passport", "isChecked": true},
    {"text": "Charger", "isChecked": false},
    {"text": "Umbrella", "isChecked": false}
  ],
  "labels": [{"name": "Travel"}],
  "userEditedTimestampUsec": 1798003200000000,
  "createdTimestampUsec": 1797950000000000
}
```

Photo and web link:
```json
{
  "color": "DEFAULT",
  "isArchived": false,
  "isTrashed": false,
  "isPinned": false,
  "title": "Shelf idea",
  "textContent": "Use this bracket for the hall shelf.",
  "attachments": [
    {"filePath": "IMG_20261201_101530.jpeg", "mimetype": "image/jpeg"}
  ],
  "annotations": [
    {
      "url": "https://example.com/bracket",
      "title": "Wall bracket",
      "description": "Steel, 30 cm",
      "source": "example.com"
    }
  ],
  "userEditedTimestampUsec": 1798089600000000,
  "createdTimestampUsec": 1798060000000000
}
```
In this example the zip file is `IMG_20261201_101530.jpg`, so step 3 of 4a matches it. The `source` value is invented; the real `source` value is UNVERIFIED.

## Sources

- Obsidian Importer, `src/formats/keep/models.ts`, `src/formats/keep/convert.ts`, `src/formats/keep/util.ts`, `src/formats/keep-json.ts`, `src/formats/keep/` folder listing: https://github.com/obsidianmd/obsidian-importer/tree/master/src/formats/keep (raw files read via raw.githubusercontent.com)
- Keep converter gist by ThomasHineXYZ: https://gist.github.com/ThomasHineXYZ/36b61133a2c86ffa1422ee6c3063f786
- Google Takeout help, archive size and expiry: https://support.google.com/accounts/answer/3024190
- Search snippets only (not read in full): https://www.npmjs.com/package/google-keep-converter (fetch returned 403); https://github.com/andyjohnson0/TakeoutExtractor; https://github.com/Xentraxx/GooglePhotosTakeoutHelper_Neo (photo extension issues, not Keep-specific)

## Not settled

- Localised Keep folder names, and whether `Labels.txt` has a stable format.
- Complete list of `color` values.
- Meaning of `tasks[].id`, `sharees`, and the `source` value in `annotations`.
- Whether audio or other attachment types occur, and their mimetypes.
- Truncated and numbered-name patterns for attachments: sources found only mention them for HTML files.
- Whether a note's `.html` file is ever needed for data not in the JSON.
- The matching tolerances (±2 s, ±60 s) and extension list are design choices, not tested against real data.
- Confirm all of the above against one real export from the user's own account before the PRD is locked. Do not do this with personal data in any request.
