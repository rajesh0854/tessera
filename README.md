# Tessera

An Android app that shows what installed apps can reach, how much data they use and what changed. "Tessera" is a placeholder name.

It has no internet permission, changes nothing on the phone by itself, and keeps its history on the phone only. People pick one of three designs in Settings: Daylight, Grid or Mosaic.

| Folder | What it holds |
| --- | --- |
| `core` | The rules: levels of access, comparing two checks, "Worth a look", data totals, the history on disk. No Android in it, so it is tested on any computer. |
| `reader` | The only code that asks Android anything. |
| `ui` | Every screen, in all three designs. It is given facts and never fetches any. |
| `app` | The app: the 15-minute check, alerts, widgets, reports, and the way to Android's own settings. |
| `probe` | A plain test app that shows Android's raw answers, and tests that switch real permissions and check what is read. |
| `fixture` | An app that asks for every kind of access and can download one file. Used only by tests, and the only part with internet permission. |

## Build

```sh
./gradlew -p core test              # the rules, on any computer with Java 17 or newer
./gradlew :app:assembleRelease      # the app
```

On every change GitHub runs both, switches real permissions on five versions of Android, then uses the finished app there like a person would (`.github/walk.py`). The app is under **Actions > the latest run > tessera.apk**.

`app/test-builds.keystore` is public on purpose. It lets one test build replace another without losing its history, and nothing more. It must never sign a version for a store.

## Known limits

- Apps in a work profile or private space can't be seen from outside it.
- A change that was made and undone between two checks leaves no trace.
- Apps that only read which accounts are on the phone, or emergency alerts, are not listed under Contacts or SMS here. Android's settings do list them there.
- Android 10 to 12 can't tell a downloaded file from other files, only that Android's own installer was used.
