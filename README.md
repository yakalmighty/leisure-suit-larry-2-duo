# Leisure Suit Larry 2 Duo

Play the original Sierra adventure on the top screen of a Retroid dual-screen handheld and keep Larry's pocket organizer on the touchscreen below. The organizer talks to the running game, so its room suggestions, inventory, and story hints follow your progress.

## Features

- **Built-in walkthrough and manuals.** Read the step-by-step guide on the lower screen while you play. Pinch to zoom, bookmark a page, or pin it in place as Larry moves between rooms.
- **Autosave and resume.** When the handheld sleeps, the app goes into the background, or you choose **Save & quit**, the game attempts a resume save. Reopen the app to pick up where you left off. If a cutscene or prompt interrupts the save, a cold launch uses the last safe checkpoint.
- **Controller support.** Walk with the D-pad or left stick and steer the cursor with the right stick. The controller stays with the game while you use the organizer's touchscreen. On a single-screen device, the shoulder buttons switch layouts.
- **53 achievements.** Earn trophies for story milestones and hidden discoveries. Scratch a covered card to reveal its goal, and watch for a trophy pop-up when you unlock one.
- **Scratch-off commands.** Rub a card to see a suggested action for your current room, then tap it to send the command through the original parser. You can still type any command on the full touchscreen keyboard.
- **A.I Lowe.** An animated Al Lowe opens with a room-specific joke. Tap for a clue and then your current walkthrough objective. The Play tab reveals that objective once you've heard it.
- **Live inventory.** Tap a carried item to insert its name into your parser command.

## Retroid screenshots

[Watch Leisure Suit Larry 2 Duo gameplay on YouTube](https://www.youtube.com/watch?v=HJSLJFjx6vY).

| Play and scratch-off commands | A.I Lowe room hints | Manual alongside gameplay |
| --- | --- | --- |
| [![Play tab with scratch-off cards at Eve's house](docs/screenshots/play.jpg)](docs/screenshots/play.jpg) | [![A.I Lowe and a speech bubble at the music shop](docs/screenshots/ai-lowe.jpg)](docs/screenshots/ai-lowe.jpg) | [![Game manual open below the street scene](docs/screenshots/manual.jpg)](docs/screenshots/manual.jpg) |

| Achievements | Opening phone book |
| --- | --- |
| [![An unlocked achievement and covered achievement cards](docs/screenshots/achievements.jpg)](docs/screenshots/achievements.jpg) | [![Opening photo prompt above a tappable phone book](docs/screenshots/phone-check.jpg)](docs/screenshots/phone-check.jpg) |

This debug build runs the original DOS/English game in ScummVM's SCI engine. It targets arm64 handhelds with Android 8 or later. Android places the game on the primary display and the organizer on the first active presentation display. **Settings → Switch physical screens** reverses the assignment. **Use single screen** enables the game-only, organizer-only, and side-by-side views.

## Install and import

1. Download [**Leisure suit Larry 2 Duo beta 0.1.0.apk**](https://github.com/yakalmighty/leisure-suit-larry-2-duo/releases/download/retroid-preview-1/Leisure.suit.Larry.2.Duo.beta.0.1.0.apk). Open the APK on the handheld to install it, or run `adb install -r "Leisure.suit.Larry.2.Duo.beta.0.1.0.apk"` from your computer.
2. The APK contains no playable game data. From your own English DOS GOG installation, copy **RESOURCE.MAP**, **RESOURCE.001**, **RESOURCE.002**, and **RESOURCE.003** to one folder on the handheld. Open **Play → Import game folder** and select that folder. The app checks all four files against the supported release before starting. Previously imported matching files work after an update. The check identifies the supported data and cannot establish who owns a copy.
3. **Manual** includes the game manual, Greatest Hits and Misses manual, and the supplied walkthrough. Pinch to zoom, drag to pan, and use Previous and Next to turn pages. Each PDF remembers its own page and bookmarks.
4. At the matching-photo prompt, the phone book fills the organizer automatically. Tap the matching portrait to enter its number, or tap **Skip phone check** at the top. Pinch to zoom. The organizer tabs come back after the check.

## Controls

- **Skip phone check** appears while the original matching prompt is on-screen and uses the alternate number documented in the GOG phone book. The app hides Android system bars during gameplay.

- Move Larry with the left stick or D-pad. The right stick moves the game cursor. Press the right stick to left-click. Hold **L1** for a short movement pulse. **A** acknowledges game prompts and **B** sends Escape.
- Controller input stays with the original game even after a touch on the organizer. **Y** opens the game's inventory. **X** or **L2** retypes the last parser command in the game. Use the touchscreen to open the organizer's **Keyboard** tab.
- Submit text with **Send** or the keyboard's **Enter**. Tap a word from the organizer's submitted-command history to append it to the draft.
- Use **Save (F5)** and **Restore (F7)** in the keyboard's scrollable controls. The original game and ScummVM manage the save slots.
- Android Home, sleep, and **Settings → Save & quit** hide the organizer and request a private resume save. Reopening continues the live game or loads the resume save after a process restart. If SCI is busy with a cutscene or modal prompt, a cold launch uses the last safe checkpoint. Manual save slots are independent.
- **Settings** mirrors the original speed controls, volume, sound toggle, Filth Level and Trite Phrase. Settings with a dialog open the original prompt on the game display. **Restart from intro** replaces automatic resume and keeps manual saves and achievements.
- In single-screen mode, **L1** switches between the game and the organizer. **R1** switches between the game and a side-by-side layout. **Manual** is displayed without the CRT filter so its PDFs stay legible.
- **Achievements** unlock from actual SCI inventory, chapter progress, and verified one-time game flags. Scratch a locked card to reveal its name and requirement. **Reset achievements** at the bottom clears unlocks and scratch reveals while keeping game saves.
- The inventory strip stays below the tabs. Tap an item to insert its name into your parser draft. Open **Inventory** for the full list and command editor.
- **A.I Lowe** opens with a joke about the current room. Tap once for a local clue and again for the explicit walkthrough objective. The sequence starts over when Larry changes rooms. The final objective stays on screen until the game records progress or Larry changes rooms. Ten rapid taps play a bonus joke on its own, then Al automatically returns to the objective. Fresh lines trigger the talking animation, with or without Android text-to-speech.

## Play command catalog and organizer styling

Play lists the general room scratch-offs first. Rub sideways to uncover one, then tap to send it. Below those hints, **Next step → Ask A.i Lowe** opens Al's hint sequence. When Al reveals the objective, Play shows it and any matching commands for the current room. For example, **GET DOLLAR** appears at Eve's house after reaching that objective in A.I Lowe. Larry may need to walk closer first. The browsable command catalog uses examples from the GOG manual and walkthrough. The verbs under **Build a command** insert into the draft without sending.

The organizer uses the blue and cyan EGA colors and VT323, an open-licensed terminal-style pixel font. Its font license ships with the app. All keyboard rows, including Save and Restore, fit within the keyboard panel without horizontal scrolling.

- [Later-scene command reference](https://allowe.com/images/Larry/WalkThrus/LSL2%20Walkthru.pdf#page=11)
- [VT323 source and license](https://github.com/google/fonts/tree/main/ofl/vt323)

## Scope of this build

The SCI runtime exposes the current room, carried items, and original item ownership to the organizer. A.I Lowe derives its checkpoint from that game state, including after a save restore. Edit **src/main/java/org/pocketorganizer/Walkthrough.java** to revise the checkpoints and **src/main/assets/room-jokes.tsv** to revise the room comments. Some non-inventory objectives, including haircuts and scripted interactions, share a checkpoint with the next pickup or section transition.

Play updates its scratch-offs on room changes. Edit **src/main/assets/room-hints.tsv** to revise the 74 room entries. Some entries contain a clue without a tap-to-run command. The Play catalog still uses room-based conditions. Rotating checkpoint saves and a live description feed are pending.

Physical Retroid testing used USB ADB to exercise actual display, touch, and key event handling. The Android emulator and manually pressed Retroid buttons were not used.

## Build from source

Use PowerShell, JDK 17, Android platform 35, Android build-tools 35.0.0 and NDK r27c for Windows. **build.ps1** accepts paths for those tools, the arm64 libretro core, and its API header. It creates and verifies **out/Leisure suit Larry 2 Duo beta 0.1.0.apk**. The default local development paths correspond to the extracted tools under **.local**.

Use the provided build input **scummvm-room-android.so** with `./build.ps1 -Core ./out/scummvm-room-android.so`. Its SHA-256 is **77a9afed5ad4629ac770a202049e5cc4dc7c2c6da474ad001f0bc72883a2c649**. To build the core from source, use the exact upstream revision and the included **runtime/room-id.patch**. Game resources are imported separately. The four owner-supplied PDFs are bundled in this local build.

- [Corresponding ScummVM runtime source](https://github.com/libretro/scummvm/tree/e0ddc60bfabb1efdf1e135006c8914ca59d0596c)
- [Official ScummVM libretro core documentation](https://docs.libretro.com/library/scummvm/)
- [Libretro API header](https://raw.githubusercontent.com/libretro/RetroArch/master/libretro-common/include/libretro.h)

### Retroid test results

| Check | Result |
| --- | --- |
| USB install and both physical displays | Passed |
| Phone-book entry and `LOOK` by lower-screen touch | Passed on the Retroid using ADB-injected taps |
| Opening phone book and Play objective card | Verified tapping a matching portrait, using Skip, and revealing the gray Next step card by reaching Al's objective. |
| Left stick, D-pad, and right-stick cursor | Verified independent movement and cursor input on the Retroid with injected Android events |
| Controller after lower-screen touch | Verified button, D-pad and stick input reached the game while the Manual stayed open on the lower screen. |
| Built-in PDFs, pinch, and hint card | Opened all four PDFs and pinched to zoom the walkthrough. Verified the next-step hint and an 11-tap joke at Eve's house. Audible speech was not verified. |
| User save and restore | Created `retroid-test` and restored it to the starting area |
| Android resume | On the physical Retroid via ADB, Home hid the organizer and reopening brought it back. Verified resume after sleep and wake, force-stopping the backgrounded process, and **Save & quit**. The original manual slot remained present. |
| Physical screen swap and single-screen layout | Both verified on the Retroid |
| Room-specific hints | Verified Eve's house, the street near the park, the park clue in A.I Lowe, and the return to Eve's house on save restore. Other rooms and in-room state changes were not exhaustively tested. |
| Live inventory and walkthrough checkpoints | On the physical Retroid via ADB, verified the inventory and hint after restoring saves with the ticket carried and handed in, then restoring the earlier save again. Tapping a carried item inserted it into the parser draft. The Retroid has no Android text-to-speech service. |
| Fresh device file-picker import and emulator | Not exercised. The Retroid test used ADB to stage the same files in app storage |

## Credits

- **Original game** — Al Lowe and the Sierra On-Line team created *Leisure Suit Larry 2: Goes Looking for Love (in Several Wrong Places)*.
- **Creator of this port is me** — [yakalmighty](https://github.com/yakalmighty). If you would like to support me on more projects like these here is my Ko-fi https://ko-fi.com/yakalmighty
- **Game runtime** — The ScummVM contributors maintain the SCI engine. The Libretro contributors provide the core used by the Android project. [ScummVM Libretro source](https://github.com/libretro/scummvm) 
- **Reference material** — Sierra On-Line's original manuals and the [walkthrough hosted on Al Lowe's site](https://allowe.com/images/Larry/WalkThrus/LSL2%20Walkthru.pdf). http://larrylaffer.net/lslgames/lsl2-general/lsl2-walk-thru
- **Organizer font** — The VT323 Project Authors. [VT323 source and license](https://github.com/google/fonts/tree/main/ofl/vt323)
