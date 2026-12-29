# Maintaining COOP-Support-Melodies

How to change numbers, save them to GitHub and release a new version.
Run every command in PowerShell, from the project folder:

```powershell
cd C:\HytaleMods\SupportMelodies
```

## The two places numbers live

| File | What it controls | On GitHub? |
|---|---|---|
| `run-jar/mods/Aetherbard_COOP-Support-Melodies/COOP-Support-Melodies.json` | Your own test server | No |
| `src/main/java/dev/hytalemodding/config/CoopSupportMelodiesConfig.java` | The defaults everyone who downloads the mod starts with | Yes |

Try numbers out in the first file. When you like them, copy them into the second.

## 1. Try out numbers

Edit `COOP-Support-Melodies.json`, then start the test server:

```powershell
$env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
.\gradlew.bat runJarServer --no-daemon --console=plain
```

The `Settings in use` line shows the main values that loaded. Type `stop` to shut the server down,
and restart it after every edit.

### Change numbers without restarting

In game, type `/changeconfig <section> <setting> <value>`. The names match the settings file, and capital
letters don't matter:

```text
/changeconfig SpeedBuff SpeedMultiplier 3
/changeconfig MiningBuff DurationSeconds 10
```

The change applies straight away and is saved to the settings file. With a wrong section or setting name, the
command lists the right ones. A new `DurationSeconds` counts from the next time the buff is renewed.

Only operators can use it. In the server console, leave out the `/`.

## 2. Make them the defaults

In `CoopSupportMelodiesConfig.java`, find the section, such as `MiningBuff`, and change only the number:

```java
public double durationSeconds = 2.0;
```

Players get the new numbers when you release a new version (step 4). Whenever the mod's `version` changes,
each server replaces its whole settings file with the new defaults.

**Your test server does this too.** Copy the numbers you like into this file *before* you raise the version.
If you forget, your previous settings are in `COOP-Support-Melodies.old.json`, next to the settings file.

If you change defaults without raising the version, existing settings files keep their old numbers.

## 3. Save to GitHub

```powershell
git status
git add src/main/java/dev/hytalemodding/config/CoopSupportMelodiesConfig.java
git commit -m "Raise mining buff duration"
git push
```

- `status` lists what you changed.
- `add` picks what goes into the next save.
- `commit` saves it on your computer, with a note.
- `push` uploads your commits to GitHub.

## 4. Release a new version

GitHub can't build the mod, because the Ymmersive Melodies jar isn't ours to upload. So build it here
and upload the result.

1. Raise `version` in `gradle.properties`, for example from `0.1.1` to `0.1.2`.
2. Build the jar:

   ```powershell
   $env:JAVA_HOME = 'C:\Program Files\Eclipse Adoptium\jdk-25.0.5.10002-hotspot'
   .\gradlew.bat build
   ```

3. Commit and push. The build also updates `manifest.json`, so include it:

   ```powershell
   git add gradle.properties src/main/resources/manifest.json
   git commit -m "Release 0.1.2"
   git push
   ```

4. On the repository's GitHub page, open **Releases**, then **Draft a new release**.
5. Create a tag named after the version, such as `v0.1.2`.
6. Drag in `build/libs/COOP-Support-Melodies-0.1.2.jar` and publish.

## 5. Change the upload web page

`docs/index.html` is the page that players open from the game to upload a song:
<https://aetherbard.github.io/COOP-Support-Melodies/>

GitHub Pages publishes it from the `docs` folder on `main`. To set that up once:

1. The repository must be public. Free GitHub accounts can't publish a page from a private one.
2. On the repository's GitHub page, open **Settings**, then **Pages**.
3. Under **Deploy from a branch**, choose `main` and `/docs`, then save.

After that, any change to the page goes live a few minutes after you push it to `main`.

- **Try it first:** double-click `docs/index.html` to open it from your PC. It works the same there.
- **Keep the address.** Every copy of the mod that people have installed links to it, so renaming the repository
  or your GitHub account breaks their link.
- **Keep the text format.** `SongUpload.java` reads what this page makes, and older versions of the mod keep using
  the newest page.
