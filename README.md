# Latch

A free Android app that bolts the apps that eat your time. When one is closed, you have to tell the Gatekeeper why
you want in, and it decides whether you get a few minutes. No account and no ads. In English and Spanish.

**[Download the latest version](https://github.com/framacia/latch/releases/latest)** (Android 8 or newer, 64-bit phones)

> **This is an early version.** So far it has been tried on emulators and on one real phone, a Poco M4 Pro. If
> something goes wrong on yours, please [open an issue](https://github.com/framacia/latch/issues) and say which phone
> and Android version you have.

<table>
  <tr>
    <td><img src="docs/images/door.png" width="155" alt="A closed door: TikTok's 30 minutes are used up"></td>
    <td><img src="docs/images/check-in.png" width="155" alt="A check-in with the Gatekeeper that ends in a 10-minute Pass"></td>
    <td><img src="docs/images/today.png" width="155" alt="Today: time left and how much of each limit is used"></td>
    <td><img src="docs/images/focus.png" width="155" alt="A Focus session counting down over a sunset landscape"></td>
    <td><img src="docs/images/insights.png" width="155" alt="Insights: screen time per day and the most used apps"></td>
  </tr>
  <tr>
    <td>An app is closed</td>
    <td>Checking in, with Claude</td>
    <td>Today</td>
    <td>Focus</td>
    <td>Insights</td>
  </tr>
</table>

## What it does

- **Limits:** daily minutes per app or shared between several, and blocked hours.
- **Check in:** give a reason, and get a Pass for a few minutes or a five-minute Hold.
- **Emergency Pass:** 30 minutes to 24 hours, no questions. It ends the day's streak.
- **Focus:** a timer or Pomodoro that closes the apps you choose.
- **Insights:** daily use and most used apps.

A limit that is closing something right now can't be edited until it opens again.

## Install

1. On your phone, open the [latest release](https://github.com/framacia/latch/releases/latest) and download the `.apk` file.
2. Open it. Android asks you to allow installs from your browser or file manager, because Latch isn't on Google Play.
3. Open Latch and follow the setup screen. It explains each permission.
4. Go to **Limits** and add your first one.

**A switch is greyed out?** Try it once, then open phone Settings > Apps > Latch > ⋮ > *Allow restricted settings*.

**Xiaomi, Redmi or Poco?** These phones close background apps, so the setup screen adds two steps:

- *Other permissions > Display pop-up windows while running in the background.* Without it the door can't appear.
- *Autostart.* Without it, blocking stops when the phone restarts.

**Blocking stops after a while?** Set phone Settings > Apps > Latch > *Battery* to *No restrictions* or *Unrestricted*.

**To update,** install the newer file over the old one. Your limits stay.

## Choose who decides

It starts with **No AI**. You can change that in **Gatekeeper > Choose how it thinks**.

| Choice | Cost | Internet | What it's like |
|---|---|---|---|
| **No AI** | Free | No | Write your reason, wait a minute, get 5 minutes. |
| **On this phone** | Free | Only for the download | A small model sorts your reason (urgent, a task, passing time, unclear), fixed rules decide, and replies are ready-made. |
| **Claude** | Your own API key, billed per use | Yes | Real conversation and better judgement. |

If the AI can't answer, you get the one-minute wait instead.

**On this phone** offers two models. Latch suggests one that suits your phone's memory, and tests it after the download.

| Model | Download | Storage | Phone memory | Reasons sorted correctly |
|---|---|---|---|---|
| Qwen3 1.7B | 977 MB | about 2 GB | 6 GB or more | 27 of 30 |
| Qwen3.5 0.8B | 487 MB | 0.5 GB | 4 GB or more | 21 of 30 |

That was a small test on a computer, half in English and half in Spanish. Expect mistakes. Words such as "hospital"
always count as urgent.

**Claude** needs a [key from the Claude Console](https://platform.claude.com/settings/keys), which is billed separately
from a Claude subscription. The default model, Opus 5.6, needs an account with 30-day data retention. If it declines a
request, another Claude model answers.

## Privacy

- Latch has no server, no account, no analytics and no ads.
- Your limits, your log and your screen time stay on the phone.
- With **No AI** or **On this phone**, nothing you write leaves the phone. The model comes from Hugging Face.
- With **Claude**, each check-in sends Anthropic the app's name, why it's closed, the time, today's Passes and Holds for
  it, your goals and instructions, and what you write. Your key is encrypted on the phone.

Latch asks for *usage access*, to see which app is open, and *display over other apps*, to show the door. It doesn't use
an accessibility service, so it can't read what's on your screen.

## Good to know

- The door can take a second or two to close.
- Video in a floating window (picture-in-picture) isn't counted or blocked.
- Whoever holds the phone can always uninstall Latch or take its permissions away.

## Build it yourself

Needs JDK 21 and the Android SDK (API 36).

```bash
./gradlew :app:testDebugUnitTest
./gradlew :app:assembleRelease
```

Release builds are signed with the key named in `signing.properties` (`storeFile`, `storePassword`, `keyAlias`,
`keyPassword`), or with the debug key if that file is missing. Android only installs an update over an app signed
with the same key, so a build of your own can't replace the one from the releases page.

`PhoneModelTest` is skipped unless three variables are set: `LATCH_MODELS` (a folder with the model files),
`LATCH_NATIVE` (the library's `liblitertlm_jni.so` for your computer, from the `litertlm-jvm` package) and
`LATCH_JAVA` (Java 25).

## Credits and license

The code is under the [MIT License](LICENSE). Fonts and libraries keep their own; see [licenses](licenses/README.md).

Latch is inspired by *Threshold: AI App Blocker* for iPhone. It isn't connected to it, and has its own name, artwork and code.
