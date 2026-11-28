# WhatsApp Date Fixer

An Android app that restores the dates of WhatsApp photos and videos after a phone transfer.

> Not affiliated with, endorsed by or sponsored by WhatsApp or Meta. "WhatsApp" is a trademark of
> WhatsApp LLC, used here only to describe the files this app works with.

## The problem

After moving to a new phone (for example with Samsung Smart Switch), every received WhatsApp
photo and video ends up with the transfer day as its date. WhatsApp strips EXIF metadata from
media it receives, so these files have no "date taken". Gallery and other apps then fall back to
the file's **last-modified** time, which the transfer reset. The result: years of media piled up
on a single day.

## What the app does

1. **Scans** shared storage for files named `IMG-yyyyMMdd-WA*.*` and `VID-yyyyMMdd-WA*.*`.
   The scan changes nothing.
2. **Previews** what it will do:
   - files to change, each showing *current date → new date*
   - files that are already correct (left untouched)
   - files with an impossible date in the name (skipped)
   - a read-only EXIF count: how many files have an EXIF date, and how many of those differ
     from the filename date
3. **Applies** the changes only after you tap a button. Two buttons are available:
   - **Test on 5 files**
   - **Apply all**, which asks for confirmation first

### Exact rules

| Rule | Behaviour |
|---|---|
| What is changed | Only the file's last-modified time. File contents and EXIF are never written. |
| New time | Filename date at 12:00:00 local time, plus N seconds for sequence `WA000N`, so items keep their order within a day. Noon means the date doesn't shift when converted to UTC from European or American time zones. |
| Already correct | A file is skipped when its current last-modified falls on the filename date (local time; time of day ignored). |
| Filename vs EXIF | The filename date always wins. |
| Invalid names | Impossible dates (e.g. `20191345`), dates before 2009, and future dates are listed and skipped. |
| Media index | After changing, the app asks Android's MediaStore to re-index the changed files so other apps see the new date. |
| Log | Every run writes `Download/WhatsAppDateFixer/run-<timestamp>.csv` with the original and new time of every file, in readable form and in epoch millis. |

## Install

1. Download the APK from the latest [GitHub release](../../releases).
2. Open it on the phone and allow installing from that source.
3. Start the app and grant **All files access** when asked. Android requires this permission to
   change the date of files owned by WhatsApp.

> **Updating:** each release is signed with a throwaway key generated on the build machine, so a
> new version cannot be installed over an old one. Uninstall the old version first. Since this is a
> one-off tool, it's best to uninstall the app once you're done.

## Recommended way to use it

> **Back up your media first.** The app only changes file dates and logs every change, but a
> backup (for example a copy of `Android/media/com.whatsapp/WhatsApp/Media` on a computer) is
> the safest way to undo anything unexpected.

1. Run **Test on 5 files**.
2. Open Samsung Gallery and My Files and check that those 5 files moved to the right dates.
   - If Gallery doesn't update right away, give it a few minutes or restart the phone. Gallery
     keeps its own cache.
3. Tap **Scan again**. The 5 files now show as *already correct*.
4. Tap **Apply all**.

### Known limitation

MediaStore's **date added** column cannot be changed by any app. Apps that sort by "date added"
(rather than date taken or date modified) will still show the transfer day.

## Development

Tech stack: Kotlin, Jetpack Compose (Material 3), Gradle (Kotlin DSL), minSdk 30, targetSdk 37.

| Module | Contents |
|---|---|
| `core/` | Pure Kotlin/JVM logic: filename parsing, target time, change planning, applying with verification, file walking, the CSV log. Fully unit-tested with JUnit 5. |
| `app/` | Android UI, permission handling, EXIF reading, MediaStore re-index. Contains the instrumented end-to-end and Compose UI tests. |

```powershell
./gradlew :core:test :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

```powershell
./gradlew :app:connectedDebugAndroidTest   # needs a running emulator or connected device
```

The end-to-end test creates files in `Pictures/wadatefixer-e2e` that are owned by another user
(the shell), just like WhatsApp's files. It grants All files access via `appops`, runs the real
pipeline, and checks the file times, the MediaStore `DATE_MODIFIED` column, and that untouched
files stay untouched.

### CI / releases

- `.github/workflows/ci.yml` runs on every push and pull request. It runs unit tests, lint and the
  debug build, and a second job runs the instrumented tests on an emulator.
- `.github/workflows/release.yml` runs when you push a tag like `v1.0.0`. It tests, builds the
  release APK and publishes a GitHub release with the APK attached:

```powershell
git tag v1.0.0
```

```powershell
git push origin v1.0.0
```

## License

[MIT](LICENSE). Provided as is, without warranty of any kind.
