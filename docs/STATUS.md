# Status

Last updated: 1 January 2027

Tessera is being rebuilt into an authenticator that can replace 2FAS and Google Authenticator. Until this file says
otherwise, keep real accounts in the old apps.

## Next action

`feat/new-look` has the approved screens with their icons. It merges once the screens that weren't drawn before are
approved too: Backup, Settings, the bin, the export warning, the unlock messages and the phone on its side. Then phase 4,
which starts with the recovery key. The camera's light, a QR code from a picture and a picture as an icon still have to
be tried on a phone.

## Phases

| Phase | State |
|---|---|
| 1. A scan that works on the phone | Done on 1 January 2027. A Pixel 8 scans a code, saves it, locks when the app is left, opens again and shows the same code as 2FAS. |
| 2. Decisions | In progress, see "Decisions" and "Open decisions" |
| 3. Screens | Approved on 29 December 2026: look A, a list with a tile per account, with real service icons. Built, and opened on a Pixel 8. |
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

- No earlier copy of the vault is kept. Restore checks only the header of the file.
- A written backup is not read back to check it.
- The passphrase can't be changed.
- The app doesn't notice when the phone's clock is wrong, and it doesn't remind anyone to back up. The reminder that was
  never scheduled is gone, with its notification permission.
- A key can be shown on an account's page without the fingerprint or the passphrase.
- A QR code taken from a picture stays in the phone's gallery, and nothing says to delete the picture.
- Dependencies aren't checked against known checksums, and neither is the Gradle download.
- The store text promises image import and a watch app that don't exist.

## The new look

What was drawn is built, apart from these, which wait for something else:

- "The phone's clock is wrong" waits for a decision on how to learn the time without internet access.
- "Open the earlier copy" of a damaged vault waits for phase 4, which keeps one. The screen offers a backup.
- "Compare the codes" after an import is a button that shows the codes, until phase 6.
- "Move from another app" says "Move from Google Authenticator", the only one it can read so far.

Not drawn, and built in the same style: Backup, Settings, the bin and the export warning. They need approval.

Choices made while building:

- Adding an account opens the scanner. Typing a key and using a picture are one press away from it.
- Pressing a row copies its code. Pressing its tile, or holding the row, opens the account.
- Moving an account to the bin asks nothing, because it can be undone for 30 days. Deleting from the bin asks. The 30
  days are days on which Tessera is opened, so a wrong clock or an old backup can't empty the bin.
- The icon follows the service's name, and only an exact name matches. "github.com" counts as GitHub.
- Icons: 3,382 from Simple Icons 16.42.0 (CC0), written into the app by `tools/icons`. 98 were left out because their own
  license limits sharing. Tiles take the brand's color, moved until it stands out from the page, and a white or dark mark
  with a contrast of at least 3 to 1.
- An account's name and service are stored once each. An account whose key is here already isn't added again, whatever
  its name, because it makes the same codes. The message says which account has the key.
- A counter-based account shows no code on its own page or while it is added, because a code used there would be used
  twice.
- An export is written only after a yes, asked once Tessera is open again.
- Fonts: Atkinson Hyperlegible Next and Mono (SIL Open Font License), because they keep 0 and O apart.

`ScreensTest` draws every screen in light, dark, on a 320 dp wide phone, with text at twice the size, both together, and
on its side. The pictures are
in `feature/vault/build/screens`.

Found by a second review of this branch and fixed. Seventeen of the fixes were then taken out again, and a test caught
each one:

- A backup restored to get a binned account back lost it at the first unlock. A wrong clock emptied the bin.
- Saving a backup crashed when the storage app couldn't open the file, or failed without a word.
- With the fingerprint on, a damaged vault showed nothing, a changed fingerprint made the button do nothing, and a restored
  backup left the old passphrase behind it.
- The passphrase is now asked for after a restart and every two weeks, as decided. It never was.
- After Android ended the app, the add screens came back empty with no way on.
- An account that can't make codes crashed the app when it was renamed or removed. So did a counter at its highest value.
- A scanned key showed after choosing "Type a key". A double press on "Get code" used two codes.
- The keyboard could learn the passphrase from the dialog that turns the fingerprint on.
- Any app on the phone could crash Tessera or choose the screen it opened on.
- An export was written at the next unlock, whoever asked for it.
- A pasted key stayed on the clipboard after saving. Passphrases such as "123456789012" were accepted.
- Seven icons shared a name with another brand, and six of those showed the other brand's drawing.
- On its side, the phone showed no passphrase field and almost no camera. Search results hid behind the keyboard, and
  screen readers got no name for the tiles and read the label in place of what was typed. The last three have no test yet
  beyond the drawings and the tile's name.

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

## Open decisions

- Steam and counter-based accounts, who the app defends against, screenshots, and how to check the clock.
- Other apps to import from, sync, widget, browser extension and watch app.
- Where the app is installed from, the release key and its backup, the app's id, name and icon.

## Tests

`./gradlew testFossDebugUnitTest :core:model:test :core:otp:test` runs everything that needs no phone. Argon2 is native
code, so creating and unlocking a real vault, the camera and the fingerprint are only proven on a phone.
