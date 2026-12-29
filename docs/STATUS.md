# Status

Last updated: 1 January 2027

Tessera is being rebuilt into an authenticator that can replace 2FAS and Google Authenticator. Until this file says
otherwise, keep real accounts in the old apps.

## Next action

Merge `feat/new-look`, the approved screens with their icons, once the screens that weren't drawn before are approved.
Then phase 4, which starts with the recovery key.

## Phases

| Phase | State |
|---|---|
| 1. A scan that works on the phone | Done on 1 January 2027. A Pixel 8 scans a code, saves it, locks when the app is left, opens again and shows the same code as 2FAS. |
| 2. Decisions | In progress, see below |
| 3. Screens | Approved on 29 December 2026: look A, a list with a tile per account, with real service icons |
| 4. Vault and recovery | Not started |
| 5. Features | Not started |
| 6. Moving accounts over | Not started |
| 7. Release and portfolio | Not started |

## Fixed in phase 1

An independent review of these changes found more, listed at the end and fixed too. Each of the first five
and the counter was put back afterwards, and a test caught it.

Nine of the old faults were put back one at a time, and a test caught each one: swapped export fields, a key wiped
during a save, an unlock that ignores a lock, passphrase padding, the scanner's own form, row padding, bad entries, no
way back to the unlock screen, and the plus sign. The others have a test where the list says so.

- A scanned code filled a form that no screen showed. The scanner now uses the form's own view model.
- A code for something else stopped the scanner. It now says why, and keeps looking.
- Camera frames were read as if rows had no padding, at a resolution too low for the dense codes of an export.
- Google exports swapped digits and type, ignored that an export can have several parts, and could hang on a crafted code.
  All parts are now collected first and saved in one write, and every entry left out is named with the reason.
- An account with no key, 9 or more digits or a period of 0 crashed every unlock. It can't be saved any more, and one
  from an earlier version shows a message in place of a code.
- Locking while a save was running could encrypt the vault with a wiped key. Locking while unlocking could leave it open.
- After locking, the app showed an empty list. It now shows the unlock screen, and Back leaves the app. A half-typed form
  and a file chosen in another app are still there after unlocking.
- Turning the phone locked the vault. No test yet.
- Exporting wrote an empty file, because choosing the file had locked the vault.
- Fingerprint unlock kept extra zero bytes with longer passphrases.
- A plus sign in an account name became a space, an unknown algorithm became SHA1, and an edited type was not saved.
- A damaged vault file was reported as a wrong passphrase. This now holds for a damaged header. Damage after the header
  still looks like a wrong passphrase until the vault format changes.

Found by the review:

- A second press on Done queued an unlock that could open the vault after the app was left.
- A damaged file header could ask for more memory than the phone has and crash every unlock.
- A double press on Save added the account twice and left an empty screen.
- A typed key showed for most of a second while the unlock screen faded in.
- A save cancelled by going back reached the file but not the memory, so the next save erased it.
- Restoring replaced the vault without asking, and left no word about the passphrase the backup needs.
- A copied code stayed on the clipboard when the app was left. It now goes on time, unless Android ends the app first.
- Writing over a longer backup or export could leave the end of the old one in place. No test yet.
- A full phone crashed creating a vault, deleting and copying a counter-based code.
- An import lowered the counter of an account that was already there.

## Open faults

- Vault writes aren't flushed to disk, and no earlier copy is kept. Restore checks only the header of the file.
- A written backup is not read back to check it.
- The bin icon in the list deletes at once.
- The passphrase can't be changed, and a one-character one is accepted.
- An exported link repeats the issuer in the name.
- Codes of counter-based accounts are copied but not shown for long.
- The time-drift switch does nothing, and the backup reminder is never scheduled.
- The store text promises image import and a watch app that don't exist.

## Decisions

| Date | Decision |
|---|---|
| 2026-12-29 | Opens with a fingerprint. The passphrase stays behind it, and is asked for after a restart, after a new fingerprint and every 2 weeks. |
| 2026-12-29 | Locks as soon as the app is left. |
| 2026-12-29 | Automatic encrypted backup to Google Drive through Android's file picker, so the app needs no internet permission. To be proven on the phone. |
| 2026-12-29 | Built for 20 to 50 accounts. |
| 2026-12-29 | Look A with real service icons, bundled in the app. Services without one show letters or a picture chosen from the phone. |
| 2026-12-29 | What is typed in the Add form is kept in memory while the app is locked, so switching apps to copy a key doesn't lose it. |
| 2026-12-29 | Debug builds install as "Tessera test" beside a release, with their own vault. |
| 2027-01-01 | A forgotten passphrase is replaced by a recovery key on paper. |
| 2027-01-01 | The fingerprint is asked for again before an account's key is shown. |

## Tests

`./gradlew testFossDebugUnitTest :core:model:test :core:otp:test` runs everything that needs no phone. Argon2 is native
code, so creating and unlocking a real vault, the camera and the fingerprint are only proven on a phone.
