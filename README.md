# Watson 0.8.2

Watson is the voice navigator for your Pixel. It is not a screen reader. The full screen reader is a future request and is not in this app.

Application id: `uk.pixelinteractor.app`  
Version: `0.8.2`  
Debug APK: `watson-0.8.2-debug.apk`

This build was not tested on your phone. Speech, TalkBack, YouTube, screenshots, and the accessibility actions need a check on the Pixel.

## What phase 1 still does

- Speaks British English. Starts listening as soon as Watson opens. No wake word.
- Voice operation. Gemini and ChatGPT stay one-touch launchable as a backup.
- Stays awake until you say **go to sleep**. Say **wake up**, or open Watson again, to resume.
- **App switcher** opens the overview of recent apps.
- Sandbox mode: you turn TalkBack off yourself. Watson never tries to switch TalkBack off.
- Page mapping, form filling without passwords, edit-box takeover, and text-box return.
- Navigation phrases, home pages, and 5 percent jumps.
- YouTube searches, videos, and playlists by link only.
- Tasker detection. Using Tasker still needs Tasker's own permission.

## What phase 2 adds

- **Acrobat mode**, beside sandbox mode. TalkBack can stay on. Watson moves focus with long jump, high jump, backwards, and somersault. It does not take over touch.
- A **data store** on the phone for websites, articles, media, and course materials.
- **Favourites and bookmarks** by voice, organised by category.
- **Pinpoint bookmarks** in long articles or saved Project Gutenberg text, and return without a screen reader.
- **App-trouble**: I'm in trouble with an app. Screen replica, difficult controls, screenshot and text recognition, known issues if a network is present, or too hard.
- A **teachable starter music** list.
- **Saved lists** of up to seven links with notes. Curated research lists are saved automatically at whatever size the research produces, and can be recalled later by topic. The 80 limit is the number of saved lists, not the items inside one list.
- **Voice notes**, including previous day's notes.
- **Day journal**.
- **Judged shortlists** and a research companion, with the list at the top of the screen when TalkBack is on, and voice-only in sandbox.
- **Modes and advise-first actions.** Say quiet mode for musing, music, and reading. Say interactive mode when Watson should act. In interactive mode, deep research and phone or app actions look around, compare, advise, and wait for yes before opening or acting.
- **Deployment loops.** After advice, Watson presents a curated list, asks where you want to go, narrows by lane and category, discusses the best picks, and lands on the chosen screen. Loops can start while another app is in front. Say done to seal a loop.
- **Research-Friend and hands-free reading.** Watson builds a brief grouped into websites, audio, and video. Website sources are cleaned and read aloud inside Watson. Say read this page for the screen in front of you. Gemini Nano is used on-device when available.
- **Multi-AI research loop.** Say start multi-AI research on, then the topic. Watson shapes the question in the foreground and copies it. ChatGPT, Claude, Grok, and Perplexity open in Watson's embedded browser. Gemini and YouTube, or a blocked page, use Chrome. Say capture when the reply is ready. Takeaways and comparison use the short summaries while Watson is in front.
- **Grok stays optional.** Default research uses onboard reasoning. Say ask Grok to force a call if a key is saved. The API key is not in the app. If there is no key, no network, or Grok fails, Watson speaks its local thinking steps, then gives advice. After you say yes, research opens and reads the first source when a network is present. The model name is `grok-4.7`.
- **Offline tracking and deeper local reasoning** of the day, enjoyment, habits, lists, and plans. Local thinking uses the event log (launch, navigation, deliberate settings changes) and the cleaned journal (deliberate notes, bookmarks, saved items, and research points). Heard speech and Watson's own replies are not journal content. What's the plan works for the phone and apps, not only websites. Off-topic talk gets a way back. Guesses are written silently in notes and spoken only when really important. This needs no network or Grok key, and it is not a huge on-device language model.
- **Offline memory** across days and weeks: lists, notes, plans, journal, and conversation. Say where do things stand, this week, recall the pottery list, or where does the pottery project stand. This is stored recall, not Grok-style reasoning. Limits: 80 lists, 400 notes, 400 journal entries, 400 spoken turns, 40 sessions, 20 plans, 30 downloads, 200 saved items.
- **Lost and reroute**, keeping the journal and position, with an offline fallback from saved downloads.
- **Save reminder**: you haven't saved that.
- In-app speech voice choice. Watson uses media volume. TalkBack volume stays separate where Android allows.

## How to install

1. Copy `watson-0.8.2-debug.apk` to the phone.
2. Open the file. Allow install from this source if Android asks. This updates the installed `uk.pixelinteractor.app` if that is the package already on the phone.
3. Open Watson. Allow the microphone, and notifications if Android asks.
4. For app switcher, page mapping, form filling, acrobat jumps, screenshots, home-page swipes, and 5 percent jumps: Settings, Accessibility, Watson navigator. Turn it on yourself.
5. On Android 13 and later, a sideloaded app may need Allow restricted settings before the accessibility service can be turned on.
6. Leave TalkBack on, unless you choose sandbox mode and turn TalkBack off yourself.
7. Paste a Grok API key on the Watson screen if you want research to ring Grok. Leave it blank to stay with saved notes. Say don't ring Grok if you want a day without Grok.

The debug APK is for sideloading. It is not a Play Store release.

## Limits recorded for this build

- A normal app cannot switch TalkBack off or on. Watson will not try.
- Watson cannot mute TalkBack, and cannot always know that TalkBack has stopped.
- Background listening while another app is in front is not reliable.
- Accessibility actions depend on the other app exposing controls.
- Watson does not press YouTube buttons, does not open History or Library, and cannot read watch history.
- Watson never fills or stores passwords, and never clicks yes on terms.
- Screenshots need Android 11 or later, and secure screens can block them.
- Text recognition reads words. It does not explain an icon with no text.
- Internet research and Grok need a network. Grok also needs a key you enter. No key is embedded.
- Offline reasoning uses saved notes and a small starter catalogue. It is not a live forum search, and it can be wrong.
- Finding files in Downloads depends on Android storage access.
- Home-page swipes are gestures. The launcher does not tell Watson the page number.
- A 5 percent jump is a small scroll or swipe. Some apps do not report how far through a document you are.
- This is not a full screen reader, and it does not take over TalkBack touch exploration.
- Chess commentary, Stockfish, live finger guidance, and a full screen reader are not in phase 2.

## Permissions

- Microphone: spoken commands and dictation.
- Internet and network state: opening links, honest online research, optional Grok.
- Vibration: field, submit, and error haptics.
- Wake lock and a listening notification: stay awake until you say go to sleep.
- Optional storage read on older Android: looking for a named download.
- Optional accessibility service, named Watson navigator. You turn it on yourself.
