# Tessera

Two Android apps that share their look and their rules.

**Tessera** shows what installed apps can reach, how much data they use and what changed. It also finds photos, videos and apps that only take up space. It has no internet permission, deletes nothing without asking, and keeps its history on the phone only.

**Tessera Guardian** lets a parent's phone tell the family when something needs them: the "Call me" button, a call from an unknown number, a low battery, a phone nobody has used for hours, or an app that didn't come from a store. The parent agrees first, sees everything that is sent, and can pause or stop it.
People pick one of three designs in Settings: Daylight, Grid or Mosaic.

| Folder | What it holds |
| --- | --- |
| `core` | The rules of both apps: levels of access, comparing two checks, "Worth a look", data totals, the history on disk. No Android in it, so it is tested on any computer. |
| `reader` | The only code that asks Android anything. |
| `ui` | Every screen, in all three designs. It is given facts and never fetches any. |
| `app` | The app: the 15-minute check, alerts, widgets, reports, and the way to Android's own settings. |
| `photos` | Only the permission to see photos. `-Pphotos=false` builds Tessera without it and without photo cleanup. |
| `guardian` | Tessera Guardian: `src/screens` draws, `src/main` does. |
| `server` | The alert service between the two phones, and its installer for an Ubuntu server. |
| `probe` | A plain test app that shows Android's raw answers, and tests that switch real permissions and check what is read. |
| `fixture` | An app that asks for every kind of access and can download one file. Used only by tests. |
| `bait` | An app that does nothing but look like the kind a scammer asks for. Used only by tests. |

## Build

```sh
./gradlew -p core test              # the rules, on any computer with Java 17 or newer
./gradlew :app:assembleRelease      # Tessera
./gradlew :guardian:assembleRelease # Tessera Guardian
python3 server/test_server.py       # the alert service
```

On every change GitHub runs both, switches real permissions on five versions of Android, then uses the finished apps there like people would (`.github/walk.py`, `.github/guardian.py`). The apps are under **Actions > the latest run**, as `tessera.apk` and `tessera-guardian.apk`.

`app/test-builds.keystore` is public on purpose. It lets one test build replace another without losing its history, and nothing more. It must never sign a version for a store.

## How an alert travels

1. The family's phone makes a code of 16 letters and digits. The parent types it in. Everything else, such as the key, is worked out from it on both phones.
2. The parent's phone locks each note with that key (AES-256-GCM) and leaves it with the alert service.
3. The service asks Firebase to wake the family's phone. That message is empty.
4. The family's phone fetches the note and opens it.

The service knows a random-looking name for each pair of phones, when a note came in and how long it is. It can't read one, and neither can Firebase. Notes are deleted after 14 days.

To run your own: `sudo bash server/install.sh guardian.example.com firebase-key.json`. Then build with `-PguardianServer=https://guardian.example.com` and, for alerts within seconds, `-PfirebaseApp=… -PfirebaseKey=… -PfirebaseProject=… -PfirebaseSender=…`. Without Firebase the family's phone asks about every 15 minutes. `-Pstore=true` makes the build for Google Play, where the unlock has to be paid for. Its product is called `guardian_unlock`.

## Known limits

- Nobody can tell for certain that a call is a scam. Guardian says what is known about the number: another country, hidden, or not confirmed by the network. It can't see calls inside WhatsApp or other apps. Android 10 doesn't say whether a caller is in the contacts, so there only calls from abroad, hidden numbers and numbers the network rejects count.
- Android 10 has no bin for photos, so there Tessera asks once more and then deletes for good.

- Apps in a work profile or private space can't be seen from outside it.
- A change that was made and undone between two checks leaves no trace.
- Apps that only read which accounts are on the phone, or emergency alerts, are not listed under Contacts or SMS here. Android's settings do list them there.
- Android 10 to 12 can't tell a downloaded file from other files, only that Android's own installer was used.
