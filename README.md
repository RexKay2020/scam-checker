# Scam checker: offline core

The part of the scam checker app that works without internet: it reads a message (and, if known, who sent it) and gives
red ("Don't send money"), amber ("Check before you pay") or green ("No warning signs found"), with a reason and a safe
next step. It is plain Kotlin with no Android code, so the Android app can use it as it is. The plan is in the Claude Doc
"Scam checker app: build plan".

## What's here

| Folder | What it holds |
| --- | --- |
| `knowledge/rules.json` | 19 scam rules (PIN and code requests, "sent to you by mistake", prizes, fees, parcels, threats, friend emergencies, investments, sellers, payment prompts, remote-control apps, ID requests) |
| `knowledge/links.json` | Short-link services, risky web endings, and company names with their real websites (only ones checked so far) |
| `knowledge/contacts.json` | Official lines the app never flags and suggests in advice (Cyber Security Authority 292 and WhatsApp, MTN 100 and *170#), each with its source |
| `knowledge/explanations.json` | The words people read for each warning sign, in English. Twi is left empty on purpose until Twi speakers write and check it |
| `knowledge/scam_cards.md` | Ten "learn the common tricks" cards, each with its source |
| `testdata/seed_messages.csv` | 40 scam and 40 genuine example messages, written from official warnings and news (all made up, none real) |
| `core/` | The checker: rules, link checks, number checks, verdict, explanations, an evaluation tool and 20 unit tests |
| `app/` | The Android app: share a message or screenshot into it, or paste one, and see red, amber or green with reasons, read aloud; a seller check for online shopping; the common tricks cards; and a "was this wrong?" button that lets a tester send the result to you |
| `.github/workflows/android.yml` | GitHub builds and tests everything on each push and keeps the install file (`app-debug.apk`) for 30 days |

## How it decides

- Each warning sign has a weight. A weight of 3 (for example "asks for your PIN", "money alert from a personal number",
  a link pretending to be MTN's) is red on its own. Otherwise a total of 3 or more is red, 1 or 2 is amber, 0 is green.
- "Urgent", "keep this secret" and "I'll pay you back" only count when another sign is present, so a friend's
  "call me urgently" stays green.
- A "do not share this code" line in a genuine message doesn't set off the PIN rule, because that rule is checked one
  sentence at a time with its exceptions.
- Links: shortened links, bare number addresses, disguised letters (xn--), app files (.apk), risky web endings, and
  company names on websites that aren't the company's.
- Numbers: Ghana numbers are written one way (0244123456) so reports match; official lines are never flagged;
  reports from the shared list plug in through `ReportSource`, and the online bad-link list through `LinkReputation`.
- The on-device AI model will plug in as `extraSignals` once it is trained.
- A lone number or link with nothing wrong says what green means ("Nobody has reported this number in the app yet"),
  so a clean result isn't read as "safe".
- Seller check: six yes/no questions (payment first, no pay on delivery, very low price, rushing, new page, name
  mismatch) plus reports on the seller's number. The questions alone give amber; only most of them, or reports on
  the number, give red, because many honest sellers ask for payment first.

## Get the app on a phone

1. Open the repository's **Actions** tab on GitHub and the latest "Build the Android app" run.
2. Download **scam-checker-app** at the bottom of the run, unzip it, and copy `app-debug.apk` to an Android phone (Android 8 or newer).
3. Open it on the phone and allow installing from that source when Android asks. This is a test build, not a Play Store app.

The app asks for no permissions: no texts, contacts, calls or location, and it works without internet.

## Run it on a computer

Needs Java 17 or newer and Gradle 8. The app module is only built where the Android SDK is installed
(`ANDROID_HOME` set, or `sdk.dir` in `local.properties`); without it, Gradle builds and tests `core` only.

```
gradle :core:test
gradle -q :core:run --args="testdata/seed_messages.csv --verbose"
gradle -q :core:run --args="'--text=Please send me the code we just sent you' --sender=0244123456"
```

The evaluation tool reads any CSV with a `text` and a `label` column (scam/spam/smishing/1 or genuine/ham/0), so it can
be pointed at the open SMS Spam Collection or at messages donated in the user tests.

## Where it stands (25 Dec 2026)

- On the 80 seed messages: all 40 scams red or amber (35 red), and none of the 40 genuine messages red or amber.
- That number flatters it: the same person wrote the rules and the test messages. The real measure comes from
  messages that testers donate in the first user conversations, and from an independent open dataset. Downloads from
  Hugging Face and Mendeley were blocked in the build workspace, so run that check on your own computer.
- English only so far. No Twi rules or wording yet.

## Next

1. First user conversations (8 people) and donated example messages, which become the real test set.
2. Twi wording for every explanation and card, written and recorded by Twi speakers.
3. Fill in the real websites for AT and Ghana Post, and the fraud lines for Telecel and AT, from their own pages.
4. Android app shell: share menu, paste, screenshot reading, the verdict screen.
5. Train and compare the two AI model options on the real test set.
