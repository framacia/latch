# Latch: design

An Android app blocker for one person's own phone, inspired by the iPhone app shown in the
"Introducing Threshold" video. When a limit is reached you have to explain yourself to an AI
Gatekeeper, which grants a timed Pass or puts you on Hold. Approved in conversation 2026-12-25.

## Goals
- **Limits**: pick apps; a daily allowance per app or shared by a group, on chosen weekdays; blocked hours, including overnight.
- **Block screen**: "Check in" or "Not now", plus an Emergency Pass.
- **Gatekeeper chat**: give a reason, get a Pass ticket you pull to start, or a 5-minute Hold. Negotiable. Name, 8 personalities, strictness 1-5, goals and custom instructions.
- **Emergency Pass**: 30 min, 1 h, 5 h or 24 h for everything. No arguing. Logged.
- **Focus**: plain timer or Pomodoro (25/5) over a calm animated landscape; chosen apps blocked.
- **Insights**: daily usage by app, passes, holds, sessions, streak.

## Non-goals
Friends, subscriptions, accounts, a server, Play Store release, iOS.

## Anti-goals
- Locking someone out of the phone. Phone, launcher, system UI, Settings and Latch itself are never blocked.
- Being trivial to talk around: Pass length is capped in code by strictness, whatever the AI says.
- Sending usage reports to the AI.

## Constraints
- Native Kotlin and Compose, minSdk 26, targetSdk 36. Permissions: usage access and display over other apps. No accessibility service.
- Claude through the official Java SDK, default `claude-opus-5-6`, user's own API key encrypted with Android Keystore. Model is changeable in the app.
- Own name and artwork. Dark green and ticket stock; signature element is a sliding brass bolt.

## Approaches
1. **Usage access + overlay permission, polled by a foreground service** (picked). Needs only the two permissions discussed, works on current Android, reacts in about a second.
2. **Accessibility service.** Instant, but a far broader permission that newer Android versions increasingly restrict.
3. **VPN or device-owner blocking.** Cannot show a conversation, or needs the phone factory reset.

## Calls made by the builder
- A limit that is currently blocking cannot be loosened until it stops blocking; otherwise editing it beats the Gatekeeper.
- With no key or no connection, waiting 60 s earns a 5-minute Pass, so the app is usable and never a dead end.
- Longest Pass by strictness 1-5: 60, 45, 30, 15, 10 minutes.
- Streak: days in a row without going past a limit. Any Pass or Emergency Pass ends that day's streak.
- The AI sees: app name, why it is blocked, local time, today's Pass/Hold counts for that app, your goals and instructions, and the chat.
