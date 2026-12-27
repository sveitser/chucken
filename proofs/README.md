# How progress syncs

`Sync.lean` models the rules and proves them. To check it, which takes seconds:

```sh
nix shell --inputs-from . nixpkgs#lean4 -c lean proofs/Sync.lean
```

It is right if it prints no error and no `sorryAx`.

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
- The code does what the model does. `SyncTest.kt` runs three devices at once over relays that are slow, hang up, forget everything and give only a few files at a time, with clocks that are wrong. `ModelTest.kt` plays random histories with the app's code, and `Sync.lean`, run as a program, says what must come out. 200 new ones run with the tests, more with `HISTORIES=4000 nix develop -c gradle :shared:jvmTest --rerun --tests '*ModelTest*'`.
