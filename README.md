# Ludo – Team Sloth

Educational Ludo game, Software Engineering course project (University of Haifa).
Built with Java 21 and JavaFX.

Version 1.0.0 (final version) has the Easy, Medium and Hard difficulties. Medium adds an outer path, the Boost die,
question squares and surprise squares. Hard adds the largest board, with three paths and the UltraBoost die.
An administrator can manage the questions from the main menu.

## Requirements
- Java 21 or newer
- Put the JAR in a folder whose path has English letters only (non-English folder names stop the game from starting on Windows)
- Macs: Apple Silicon only (Intel Macs are not supported in this version)

## Download
Get `ludo-1.0.0.jar` from the [Releases](../../releases) page.

## How to start
| System | How |
|---|---|
| Windows | Double-click the JAR |
| macOS | Double-click the JAR. The first time, macOS blocks it: open System Settings → Privacy & Security and click "Open Anyway" |
| Linux | Run `java -jar ludo-1.0.0.jar` in the JAR's folder |

`java -jar ludo-1.0.0.jar` works on every system.

## Game history
Finished games are saved to `Ludo Sloth/history.csv` in your home folder
(e.g. `C:\Users\<name>\Ludo Sloth\history.csv` on Windows, `~/Ludo Sloth/history.csv` on macOS and Linux).
The folder and file are created automatically.

## Appearance
"Appearance" on the Main Menu changes the game's colours and turns the dark theme on or off.
"My desktop" takes the colours from your wallpaper; it works on Windows, macOS, GNOME and the Dux shell, and is on
from the first start except on macOS, which may ask for permission to control Finder. There are also three palettes.
Your choice is saved to `Ludo Sloth/appearance.properties` in the same folder; delete that file to go back to the original look.

## Sounds
The dice, steps, captures, questions and wins have short sounds. The loudspeaker on the Main Menu and the game screen
mutes them all, and the arrow beside it chooses which kinds you hear. They are separate from the background music.
Your choices are saved to `Ludo Sloth/sounds.properties` in the same folder; delete that file to hear everything again.

The game makes the sounds itself. To replace one with a recording, add a WAV file named after it in
`View/sound/SoundEffect.java`, such as `src/main/resources/sounds/dice_roll.wav`, and build the game.

## Master Sloth
The old master sleeps beside the board. He kicks captured pieces home, holds the gift at a surprise and bows to the
winner, and when you click him he shares a fact from the course. The facts are lines of
`src/main/resources/sloth/facts.txt`. A narrow window has no room for him beside the board, but he still comes to kick.

## Question bank
Medium and Hard games ask questions from an encrypted file, `Ludo Sloth/questions.enc`, in the same folder.
The game creates it on first start. If the file is missing it is restored silently; if it is damaged,
the game restores the original questions and tells you.

Upgrading from 0.2.0: the game keeps your existing `questions.enc` (30 questions). To get the 40-question bank
of this version, move that file out of the `Ludo Sloth` folder before starting the game.

## Question administration
Choose **Question Administration** in the main menu and enter the administrator password.
The initial password is `Sloth-Tree-Claws-2026!`. You can change it with **Change Password** on the administration screen.
The bank always keeps at least 30 questions and at least one question per difficulty.
If the question bank file is restored (see above), the initial password is restored with it.

## Building from source
```
./mvnw package       # builds target/ludo-1.0.0.jar
./mvnw test          # runs the unit tests
./mvnw javafx:run    # runs the game without building a JAR
```

## Background music (optional)
New installations start with an empty playlist. No songs are included in the application or JAR.
Each player can add their own MP3 files; existing personal playlists and volume are preserved.
Use **Add MP3** in the music bar to copy local songs into `~/Ludo Sloth/music/tracks`
(`%USERPROFILE%\Ludo Sloth\music\tracks` on Windows). Originals are never modified.
The playlist and volume are saved to `Ludo Sloth/music/settings.properties` in your home folder.
The seek bar above the controls supports dragging, clicking and keyboard navigation. Elapsed and total
time appear beside the volume icon; hover over it or focus/click it to reveal the volume slider.
Use **Remove song** in the expanded playlist to remove an entry; the audio copy is retained on disk.
A damaged settings file is backed up as `settings-corrupt-*.properties` before new preferences replace it.
Music never starts automatically at launch. Playback/import failures do not interrupt the game;
failed songs are skipped with bounded retries, and full error details are available in the tooltip.

Real MP3 playback has been verified on macOS (Apple Silicon). Windows and Linux playback have not
been manually verified. Native JavaFX/UI/audio tests are opt-in (they require a graphical session):
```
./mvnw -Dsloth.fx.tests=true -DreuseForks=false test
```
To include the local MP3 fixture tests, also provide
`-Dsloth.music.test.first=/absolute/path/first.mp3` and
`-Dsloth.music.test.second=/absolute/path/second.mp3` (quote arguments containing spaces). The first song must be longer than 20 seconds
so the seek test can verify forward and backward playback positions. Test songs remain outside the
repository and distribution artifacts.
Audio tests use player volume zero and do not change system volume.

The game includes the Inter typeface and shapes from Material Design 3. Sources and licences: [THIRD_PARTY.md](THIRD_PARTY.md).
