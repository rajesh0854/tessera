# Tessera

An Android app that shows what installed apps can reach, how much data they use and what changed. "Tessera" is a placeholder name.

This is step 1 of the build plan: a plain test app, **Tessera probe**, that shows what Android really answers on a phone. It has no internet permission and changes nothing.

| Folder | What it holds |
| --- | --- |
| `core` | The rules: levels of access, comparing two checks, "Worth a look", data totals. No Android in it, so it is tested on any computer. |
| `reader` | The only code that asks Android anything. |
| `probe` | The test app, and tests that switch real permissions on a running Android and check what is read. |
| `fixture` | An app that asks for every kind of access and can download one file. Used only by those tests, and the only part with internet permission. |

## Build

```sh
./gradlew -p core test              # the rules, on any computer with Java 17 or newer
./gradlew :probe:assembleDebug      # the test app
```

GitHub runs both on every change, runs the phone tests on five versions of Android, and keeps the test app under **Actions > the latest run > probe-debug.apk**.

## Try it on a phone

1. Install `probe-debug.apk` and open **Tessera probe**.
2. Tap **Allow usage access**, switch it on for Tessera probe, and go back.
3. Tap **Run every check** and compare each answer with the screen it names.
4. Tap **Start the 15-minute check test** and leave the phone alone for a day.
5. Tap **Save a report without app names**.

## Known limits

- Apps in a work profile or private space can't be seen from outside it.
- A change that was made and undone between two checks leaves no trace.
- Apps that only read which accounts are on the phone, or emergency alerts, are not listed under Contacts or SMS here. Android's settings do list them there.
- Android 10 to 12 can't tell a downloaded file from other files, only that Android's own installer was used.
