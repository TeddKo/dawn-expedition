[한국어](README.md) · [English](README.en.md) · [日本語](README.ja.md)

# Dawn Expedition

An idle fantasy RPG in your macOS menu bar or Windows tray, where your expedition grows as you use AI coding tools.

![The captain and beasts fighting monsters of the night](images/hero.png)

Belmor, lord of the night, has swallowed the stars. Your captain crosses six lands with a band of beasts to win them back. The hunt runs on its own. Click the icon whenever you like and take a look.

![The captain and a beast standing in the menu bar](images/statusbar.png)

- It reads the logs of Claude Code, Codex, Kimi Code, Grok Build CLI and Copilot CLI.
- A tool's limit becomes its character's energy.
- Conversation text is not saved, and usage records do not leave your computer.
- The installers are not signed, so your operating system warns you on first open.
- The app speaks Korean, English and Japanese. All art is draft.

## What your tokens do

### The hunt never stops

![The popup during a battle](images/en/popup-battle.png)

The expedition fights one battle a minute, even when you use no tokens. Using more tokens does not make the hunt faster. It slows down only when a character is resting because of a limit.

What you used in the last 10 minutes changes how the menu bar looks. More than usual shows Onslaught, a normal amount shows Hunting, and less shows Patrol. After a quiet spell the party does Upkeep at camp, and later it rests in the village. Only the picture changes. Rewards stay the same.

### Starlight

Tokens turn into starlight. Starlight gives your beasts experience, hatches new eggs and earns boss tickets.

- Each character's starlight for a day is `100 × √(tokens that day ÷ 2,000,000)`. 2 million tokens give 100. 8 million give 200.
- Tokens here means input, output and cache writes, plus one tenth of cache reads.
- Tokens used before you installed the app do not count.
- Tokens used while the app was closed are counted the next time you open it.
- Every 25 starlight gives 1 boss ticket. You can hold 10.
- After your first egg, eggs hatch at 60, 120 and 200 total starlight, then every 300.

### Limits are energy

A character's energy bar is what is left of its tool's limit. At first the captain follows the weekly limit and the beast follows the 5-hour limit. You can change this in Customize. For a tool that does not report what is left, the app only knows when you are blocked.

### When a limit runs out

When a shared limit of a tool is used up, its character retires to rest. This is a break, not a penalty. A 5-hour limit sends it to the infirmary, a weekly limit to the Starlight Hot Spring. It returns when the limit resets.

- Expedition speed is `characters not resting ÷ all characters`. If all of them rest, the expedition stops.
- If the captain rests, another character becomes acting captain.
- Running out on one model only does not retire anyone.
- If new tokens are logged more than 2 minutes after the block, the character returns at once.
- If the reset time is unknown, it returns when you use the tool again.

### Reset bundles

When a limit window ends you get a bundle, as long as you used the tool in that window. How much you used makes no difference.

| Window that ended | You get |
|---|---|
| 5 hours | 2 hours' worth of gold |
| Weekly or monthly | 12 hours' worth of gold, 3 boss tickets, 100 star shards (shards once a week) |

A tool with no limit information gives a weekly bundle after each week you used it (weeks start Monday 00:00 UTC).

### The 12-hour rule

Time spent with the app closed or the computer asleep is worked out the next time it runs. If you were away for more than 12 hours, time rewards such as hunting gold and experience cover only the first 12. Starlight and reset bundles are paid in full. Records older than 90 days are not counted.

## Supported tools

| Tool | What is read | Remaining limit | Not supported |
|---|---|---|---|
| Claude Code | Tokens, model, time, limit-reached records | 5-hour and weekly, once the status line is connected | Use of Claude on the web or in the desktop app |
| Codex | Tokens, model, time, limits, limit-reached records | As written in the logs | Compressed old logs |
| Kimi Code | Tokens, model, time, quota-exhausted records | Not available | Logs other than format version 1 |
| Grok Build CLI | Tokens, model, time, credit usage, limit-reached records | As written in the logs (weekly, monthly) | The Grok Build editor |
| Copilot CLI | Tokens, model, time, limit-reached records | Not available | Copilot in VS Code or other editors |

- Kimi Code, Grok Build CLI and Copilot CLI have not been tested with real logs. They were checked only with samples made to match the published formats. Numbers may be wrong, or the logs may not be read.
- The Codex limit-reached record has not been checked against a real file either.
- Claude limits arrive only when Claude Code runs its status line. The app shows how old the value is.
- While a Copilot CLI session is running, only output tokens are counted. The rest is added when the session ends.
- If a tool changes its format and the app cannot read it, it says "unreadable".

To see Claude limits, choose "Connect Claude limits" in Settings, Advanced tab. Nothing is connected until you agree. Your existing status line keeps running. Tokens are read even without the connection.

## Your expedition

![The popup with eight allies fighting together](images/en/popup-eight.png)

- Each tool that has usage logs opens one character slot. You decide whether to create it.
- The first character is the captain. The others are expedition members, with half the combat stats and half the time experience.
- Characters of tools used in the last 10 minutes fight. For each tool you can choose automatic, always fight, or rest.
- The captain is automatic at first: the character of the busiest tool leads, and does not change for 10 minutes. You can also pin one tool.
- The main beast comes from your first egg. It cannot be changed.
- There are two companion slots, opening at stages 5 and 15. Put a beast or a caught monster in them.
- The popup shows up to eight allies: five characters, one main beast and two companions.
- The macOS menu bar shows the captain and a beast side by side. The Windows tray is small, so it shows one.

![The Team screen](images/en/team.png)

## Growth

- **Jobs:** 12. A basic skill at Lv.5, a choice of two advanced classes at Lv.15 (24 in all), and awakening at Lv.30. You can change job once a day.
- **Traits:** chosen from 24. Slots open at Lv.1, 15 and 30.
- **Personality:** every beast is born with one of 20 natures.
- **Beasts:** 40 lines that grow through 3 stages, 120 forms. Elements are Forest, Crystal, Lightning, Wind and Flame. A repeat beast gets a breakthrough.
- **Gear:** eight slots, five grades. Enhance, reforge, combine, craft and sell.
- **Runes:** two kinds that change skills.
- **Gold:** spent on its own across team training, gear, village and supplies. You can change the shares.
- **Village:** eight buildings.
- **Monsters:** 48 kinds, caught from party Lv.10. Take them as companions or set them to one of eight jobs to earn gold.

An advanced class or trait you have not chosen within 24 hours is picked for you. You can switch it once afterwards.

## Expedition

![A fight with a land boss](images/en/boss.png)

The six lands are Whispering Woods, Crystal Canyon, Ashen Volcano, Sunken Capital, Rime Fortress and Castle of Night. Each has 20 stages, with a midboss at the 10th and a region boss at the 20th.

- After the six lands you face Belmor at the Throne of Night, in three gates.
- The difficulties are Easy, Normal, Hard and Hell. Winning the throne opens the next one. Levels, beasts, gear and village carry over.
- A region boss needs a ticket. Losing costs 1.
- Automatic attempts are on. The party rehearses 20 times and challenges when it wins at least 12. You can turn this off and challenge by hand.
- After a defeat the app tells you why and what to try.
- Winning the Easy throne starts rumors that open new lands. After the 6 written ones, new lands are assembled from parts.

## Adventure

| Place | Opens | What it is |
|---|---|---|
| Star Tower | After the first midboss | 100 floors, climbed on its own as far as the party can win. A relic every 10 floors and 12 hidden rooms. |
| Dungeons | After the first region boss | Three of them, giving gold, stones and gear, or skill books. One key every 8 hours, up to 9. |
| Labyrinth | After the second region boss | One entry a week, up to 3 saved. Gives runes. |
| Throne of Night | After the six lands | Three gates |
| Abyss | After the Hell throne | Goes down without end. |

There is nothing you must do every day.

## Dex

![The Dex screen](images/en/dex.png)

- [Beasts](dex/en/pets.md)
- [Captain](dex/en/heroes.md)
- [Monsters](dex/en/monsters.md)
- [Bosses](dex/en/bosses.md)
- [Lands](dex/en/lands.md)

The boss and land pages give away the ending of the story.

## Screens

Click the menu bar or tray icon to open the popup.

| Tab | Shows |
|---|---|
| Usage | Limits and reset times per tool, tokens (today, 7 days, 30 days) |
| Quest | Quest (map, bosses) and Adventure (tower, dungeons, labyrinth, Dex, achievements) |
| Team | Characters, jobs, traits, skills, companions |
| Bag | Gear, items, shop, crafting |
| Village | Work sites, monsters, buildings, gold |

Right-click the icon for Refresh, Settings and Quit. In Settings you can change language, theme, open at login, global shortcut, the menu bar number and alerts. All alerts start off. You can copy the usage screen as a picture.

![The popup on macOS and Windows](images/en/os-looks.png)

## Install

Download the file for your computer from the [Releases](../../releases) page.

| Computer | File |
|---|---|
| Mac with Apple silicon | `DawnExpedition-VERSION-macos-arm64.dmg` |
| Intel Mac | `DawnExpedition-VERSION-macos-x64.dmg` |
| Windows (64-bit Intel or AMD) | `DawnExpedition-VERSION-windows-x64.msi` |

On a Mac, macOS 14 or later is recommended.

**The installers have no developer signature.** They are not notarized by Apple either. Your operating system will warn you. First make sure the file came from this repository's Releases and that its checksum matches.

### Check the checksum

Download `SHA256SUMS.txt` from the same release. The result below must match the value in that file.

```sh
# macOS (Terminal)
shasum -a 256 ~/Downloads/DawnExpedition-*.dmg
```

```powershell
# Windows (PowerShell)
Get-FileHash $HOME\Downloads\DawnExpedition-*.msi -Algorithm SHA256
```

A checksum tells you the file was not damaged or changed on the way. It comes from the same release, so it does not prove who made the file.

### macOS

1. Open the dmg and drag DawnExpedition to the Applications folder.
2. Open the app once. When macOS says it cannot open it, press "Done". Do not press "Move to Trash".
3. Within an hour, open System Settings > Privacy & Security, scroll down and press "Open Anyway". If the button is gone, start again from step 2.
4. If macOS asks again, choose to open it. Enter your login password if it asks for one.
5. A character appears in the menu bar. There is no Dock icon.

Button names can differ slightly between macOS versions. See also [Apple's instructions](https://support.apple.com/en-us/102445).

### Windows

1. Run the msi. If your browser blocks the download, choose "Keep".
2. If "Windows protected your PC" appears, press "More info", then "Run anyway".
3. Finish the setup and start DawnExpedition from the Start menu. It installs for your account only.
4. If you do not see the tray icon, look under `^` on the taskbar and drag it out.

**If Smart App Control blocks it:** when it is on, it can block unsigned apps, and there is no way to allow just one ([Microsoft's explanation](https://support.microsoft.com/en-us/topic/what-is-smart-app-control-285ea03d-fa88-4d56-882e-6698afdb7003)). Check it under Windows Security > App & browser control > Smart App Control. Turning it off weakens protection for the whole computer, and on some computers you have to reset Windows to turn it on again. We do not recommend turning it off for this app.

## Update check

An app installed from a release asks GitHub once a day whether there is a new version. It sends no usage records, version or operating system information. As with any connection, GitHub can see your IP address. Turn it off with "Check for new versions" in Settings > General > Updates.

An installer is downloaded only when you press "Download and install". It is opened only if its SHA-256 matches, and then the app quits. You finish the installation yourself. The operating system warnings may appear again.

There is a limit to this. The installers are not signed and the checksums come from the same release. If the release itself were replaced, the app would not notice.

## Privacy

### Folders that are read

| Tool | Default folder | Variable that changes it |
|---|---|---|
| Claude Code | `~/.claude/projects` | `CLAUDE_CONFIG_DIR` |
| Codex | `~/.codex/sessions` | `CODEX_HOME` |
| Kimi Code | `~/.kimi-code/sessions` | `KIMI_CODE_HOME` |
| Grok Build CLI | `~/.grok/sessions`, `~/.grok/logs` | `GROK_HOME` |
| Copilot CLI | `~/.copilot/session-state` | `COPILOT_HOME` |

When you connect the Claude status line, the app also reads and writes Claude Code's `settings.json`. In the Accounts screen you can turn a tool off or pick another folder. An app started from Finder or the Start menu may not see variables set in your terminal.

### What is used

Log files contain your conversations. The app reads their lines to parse them, but uses only token counts, model names, times, ids, limit values and error types. It does not save conversation text. It does not read login credentials. It sends no usage records and no statistics anywhere.

### Where it is saved

- macOS: `~/Library/Application Support/DawnExpedition`
- Windows: `%APPDATA%\DawnExpedition`

The folder holds settings, the expedition save and its backups, and a usage cache. The cache records the paths of the log files that were read, and those paths can include your project folder names. Take care if you send this folder to someone.

### Remove it

Do these in order.

1. If you connected Claude, disconnect it in Settings > Advanced. If you skip this, your status line may stop working on Windows.
2. Turn off "Open at login" if you turned it on.
3. Quit the app.
4. On macOS, delete the app from Applications. On Windows, uninstall DawnExpedition in Settings > Apps.
5. Delete the folder above.
6. If you had connected Claude, delete the `dawn-statusline*` files in the Claude settings folder (`~/.claude`).

## Known limits

- The installers are not signed.
- The art is draft and numbers may change.
- Kimi Code, Grok Build CLI and Copilot CLI have not been checked with real logs.
- If a tool changes its log format, it may not be read.
- Claude limits grow old when you are not using Claude Code.
- One account per tool.
- The save file is not protected against editing. It is a single-player game.
- No server, account, ranking or payments.

## Build from source

You need JDK 21 and Python 3, plus Xcode on macOS. The global shortcut on Windows needs MSVC or gcc to build. An app you build yourself does not check for new versions.

```sh
./gradlew :desktopApp:run                   # run
./gradlew spotlessApply check               # format and test
python3 -m unittest discover -s tools       # tool tests
./gradlew :desktopApp:createDistributable   # runnable app
./gradlew :desktopApp:packageDmg            # macOS dmg
./gradlew :desktopApp:packageMsi            # Windows msi
```

On Windows use `gradlew.bat` and `python`. Output goes to `desktopApp/build/compose/binaries`. Check the new macOS look in the built app, not with `run`.

### Project layout

| Folder | Contents |
|---|---|
| `core` | Game rules and usage math. Plain Kotlin with no screens or files |
| `desktopApp` | Log reading, saving, menu bar, screens (Compose, SwiftUI on macOS) |
| `assets` | Data, art and translations for beasts, monsters, bosses and lands |
| `tools` | Art and Dex generation, checks (Python) |
| `dex` | The generated Dex |

### Add a beast

1. Add one entry to `assets/monsters/monsters.json`. Its key and three names must be unique.
2. In `tools/designs.py`, add a function with the same name as the key, marked `@d`. The argument `s` is the growth stage 0, 1 or 2.
3. Add the translations to `assets/i18n/en.json` and `ja.json`.
4. Run `python3 tools/build_dex.py` to make the art and Dex. Do not edit generated files by hand.

(In `assets`, the folder `monsters` holds beasts and `beasts` holds monsters.)

### Add a land

1. Run `python3 tools/world.py` and pick a rumor that has no land yet.
2. In `assets/world/lands.json`, add the land, its story and 2 or 3 next rumors, and put the new id in the `land` of the rumor you picked.
3. Add the bosses to `written` in `assets/bosses/bosses.json`, their art to `tools/boss_art.py` and translations to `assets/i18n`. A new terrain also needs `assets/world/parts.json` and backdrops.
4. Run `python3 tools/build_dex.py`, `python3 tools/world.py` and `./gradlew check`.

## License

[Apache License 2.0](LICENSE). See also [NOTICE](NOTICE). Notices for the bundled Java runtime, Kotlin, Compose and others are in [THIRD-PARTY-NOTICES.txt](THIRD-PARTY-NOTICES.txt).

Claude, Claude Code, Codex, Kimi, Grok, Copilot and other names and trademarks belong to their owners. This project is not affiliated with, endorsed by or sponsored by those companies.
