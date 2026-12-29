# The rules, proven

`Study.lean` has the rules of studying and `Sync.lean` those of syncing. To check them, which takes seconds:

```sh
nix develop -c lean proofs/Study.lean
nix develop -c lean proofs/Sync.lean
```

They are right if they print no error and no `sorryAx`. The tests run both as programs and compare the apps with them on random cases, more of them with `HISTORIES=4000 nix develop -c gradle :shared:jvmTest --rerun --tests '*ModelTest*'`.

To change a rule, change the model first. A theorem that no longer holds is something users could count on until now: decide whether that is wanted, then change the code.

# How studying works

`Study.lean` is written to be read. In short:

1. A card with Cantonese in front has a level: one up for a right answer, one down from what was on screen for a wrong one.
2. At level 0 everything shows. In between, that part of the characters, of the readings and of the tones is hidden, each at random and anew every time. After as many right answers as the setting says, only the sound is left. Known there, the card is learned.
3. FSRS says when a card comes back, but not after more than 4 days until it is learned.
4. The level is not stored. It follows from the answers since cards fade (`Fading.SINCE`), so devices that know the same answers agree, and the setting applies to all cards at once.
5. Each day asks all that is due, then as many new cards as wanted. A missed card comes back after five others.

Proven: it is never sound only too early (`not_too_early`), always gets there (`gets_there`, `gets_learned`), and is learned only by the sound (`learned_by_ear`). A right answer never brings anything back, a wrong one never hides more, and there is something to read again after missing the sound (`right_hides`, `wrong_shows`, `wrong_helps`). No card comes later than FSRS wants, and with "never" all is as FSRS says (`due_le`, `never_changes_nothing`). Nothing due is left out, nothing comes too early, and no card gets lost (`due_is_asked`, `asked_is_due`, `missed_stays`).

Not in the model: FSRS itself, undo, removed cards and topics, which `StudyTest` covers, and questions about tones, which `TonesTest` does. Where a card cannot be heard, the app shows all of it, and the answer still counts.

# How progress syncs

`Merge.kt` follows rules 1 to 4, also for backup files. `Sync.kt` follows 5 to 7.

## The rules

1. Only events are shared, and they never change: an answer, an undo, a saved or deleted card, the schedule from before answers were logged.
2. The schedule is worked out from all answers, ordered by time and then by everything else in them.
3. An old schedule lists the answers that are in it already. Of two for one card, the later one is used.
4. A card is saved with the clock's time, or one more than the latest version known, whichever is later. The latest wins, and the text decides between equals.
5. A device writes only its own files. New answers go to a small one, and from there to one of up to 1,500. An answer leaves a file only once another one has it.
6. It also uploads what it saw from others that is in no file any more.
7. The name of its files is random and never part of a phone's backup.

## Where the files are

On five public Nostr relays at once, and any one of them is enough. Each has everything, and the rules hold for each by itself. A relay may forget: once a day a device looks at all that is there, and puts back what is missing.

- The code that connects two devices holds a random key of 256 bits. All of them have the same one, and it never goes over the network.
- Files are encrypted with AES-256-GCM before they leave the device, with their name and time, so nobody can read, change or swap them. Quantum computers are not known to break that.
- Nostr's own signature is not that strong. Whoever forges it could replace files with rubbish, which the devices ignore and write anew.
- A relay sees IP addresses, when something changes, and about how much.
- When two groups of devices are connected, all go on with the lower of their two keys, and leave a note for whoever still comes with the other one.
- Whoever has the code can read everything. To shut out a lost device, stop syncing on all the others and connect them anew.

## Proven

For any number of devices, with lost phones, no connection, interrupted uploads, missing or old files, old backups, and a relay that forgets everything:

- Devices that know the same show the same, in whatever order they learned it (`agree`, `settled_agree`).
- Every answer counts, once, unless it was taken back (`every_answer_counts`, `replayed_is_real`, `replayed_once`). Taken back stays taken back (`undo_stays`).
- An edit or a deletion always takes effect, however wrong the clocks are (`edit_wins`).
- No device forgets anything or removes anything from a relay (`device_keeps`, `relay_keeps`).
- Of the versions of a card, keeping only the latest is enough (`latest_is_enough`).
- One round of syncing settles any mess, and loses nothing that a working device or the relay still had (`can_settle`).

`Traps` in the file has an example of what is lost without each rule.

## Not solved

- What a phone never uploaded is lost with it.
- Relays promise nothing. Once all devices are lost, so may be the progress. A backup file helps.
- Two edits of a card that did not know of each other: one is kept, the same one everywhere.
- Progress from before version 1.4 that differs between two devices: one is used.
- An answer in an old schedule cannot be taken back.
- An old backup file brings back a card deleted or changed before the update that adds syncing.
- An answer given on a phone whose clock is behind counts at its wrong time after the next merge.
- Devices with different versions of FSRS show different schedules until both are updated.

## Taken for granted

- A relay replaces a file as a whole or not at all.
- No two different answers to a card have the same millisecond.
- The code does what the model does. `SyncTest.kt` runs three devices at once over relays that are slow, hang up, forget everything and give only a few files at a time, with clocks that are wrong. `ModelTest.kt` plays random histories with the app's code, and `Sync.lean`, run as a program, says what must come out. 200 new ones run with the tests.
