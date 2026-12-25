# Latch

An Android app that puts a bolt on the apps that take too much of your time. When an app is closed you can
ask the Gatekeeper to open it, and say why. English and Spanish, following the phone's language.

It's a personal build inspired by *Threshold: AI App Blocker* for iPhone, with its own name, artwork and code.

## What it does

- **Limits:** daily minutes per app or shared between several, and blocked hours.
- **Check in:** give a reason, and get a Pass for a few minutes or a five-minute Hold.
- **Emergency Pass:** 30 minutes to 24 hours, no questions. It ends the day's streak.
- **Focus:** a timer or Pomodoro that closes the apps you choose.
- **Insights:** daily use and most used apps. This never leaves the phone.

A limit that is closing something right now can't be edited until it opens again.

## Who decides

| Choice | Cost | Internet | What it's like |
|---|---|---|---|
| **On this phone** | Free | Only for the download | A small model sorts your reason (urgent, a task, passing time, unclear), fixed rules decide, and replies are ready-made. |
| **Claude** | Your own API key, billed per use | Yes | Real conversation and better judgement. Also gives you a chat, and reads your goals. |
| **No AI** | Free | No | Write your reason, wait a minute, get 5 minutes. |

Any of them falls back to the one-minute wait if it can't answer.

The two on-device models come from Hugging Face, under Apache 2.0, and need no account:

| Model | Download | Storage | Phone memory | Right in our test |
|---|---|---|---|---|
| Qwen3 1.7B | 977 MB | about 2 GB | 6 GB or more | 27 of 30 |
| Qwen3.5 0.8B | 487 MB | 0.5 GB | 4 GB | 21 of 30 |

The test is 30 short reasons, half in Spanish, in `PhoneModelTest`. It ran on a computer, not a phone. The app
tells you how long an answer takes on yours. Words such as "hospital" always count as urgent.

With Claude, each check-in sends the app's name, why it's closed, the time, today's Passes and Holds for it, your
goals and what you type. Get a key at <https://platform.claude.com/settings/keys>. Opus 5.6, the default, needs an
account with 30-day data retention. If it declines a request, another Claude model answers.

## Install

1. Open the APK on the phone and allow installing from that app.
2. Follow the setup screen. If a switch is greyed out: phone Settings > Apps > Latch > ⋮ > *Allow restricted settings*.

**Xiaomi, Redmi and Poco** close background apps, so the setup screen adds two steps:

- **Other permissions > Display pop-up windows while running in the background.** Without it the door can't appear.
- **Autostart.** Without it, blocking stops when the phone restarts.

If blocking still stops after a while, set Settings > Apps > Latch > *Battery saver* to *No restrictions*.

## Good to know

- The door can take a second or two to close.
- Video in a floating window (picture-in-picture) isn't counted or blocked.
- Whoever holds the phone can always uninstall Latch or take its permissions away.

## Build

Needs JDK 21 and the Android SDK (API 36).

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Release builds are signed with the key named in `signing.properties` (`storeFile`, `storePassword`, `keyAlias`,
`keyPassword`), or with the debug key if that file is missing. Android only installs an update over an app signed
with the same key, so keep it safe.

`PhoneModelTest` is skipped unless three variables are set: `LATCH_MODELS` (a folder with the model files),
`LATCH_NATIVE` (the library's `liblitertlm_jni.so` for your computer, from the `litertlm-jvm` package) and
`LATCH_JAVA` (Java 25).

## License

The code is under the [MIT License](LICENSE). The fonts, Young Serif and Schibsted Grotesk, are under the SIL Open
Font License; see `licenses/`.
