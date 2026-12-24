# Desktop lot: DK1 DK3 DK4 DK5 (lane one), DK2 DK6 DK7 DK9 (lane two)

- DK1, DK2: in main (d18c6b8, ca23cfd), code read, green (1323 tests).
- DK7, DK9: committed on pk-dk7, copy w15. NOT reviewed, not in main. Builder: 46 tests green. Next: review, then putin.sh.
- DK3 (L), DK4, DK5, DK6 (L): not started. Order DK3, DK4, DK5; DK6 is free now. w14 is clean (pk-dk1, merged).

Check in DK7/9: `.jpeg` is refused (I'd accept it); 19 MB = 19,000,000 bytes; WindowsDesk never run; by-hand check open; nothing constructs SettingsWindow/Saver yet (tray/Main must).

For DK3: Mail.kt functions are top-level (parts, MailIn, deskMail, keyOf). StatusBook.ok can't set lastOkAt: use db.status(). Row lines as in BackupJob.lines(). AppGraph has a "desktop" section.

Decisions: DK1 tests use FakeNet, not MockWebServer (the app's test net). "Immutable" is detected by that word in GitHub's answer (guess). The 1 s gap is per host, so uploads.github.com may follow api.github.com sooner; harmless, left.

PRD (areas/desktop.md, N2.1 "What I see"), add: "GitHub asked me to wait. I'll try again later.", "I can't reach GitHub right now. I'll try again later.", "GitHub answered with an error (NNN).", "GitHub sent an answer I can't read." N2.3 window: "Type the passphrase." (not in PRD). PK-DK1 "Passes when": "against MockWebServer" → "against FakeNet".
