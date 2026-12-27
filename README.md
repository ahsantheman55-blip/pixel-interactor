# Pixel Interactor: first version note

This is a navigator for your Pixel. It is not a screen reader. TalkBack stays in charge. The full NVDA-style reader is parked and is not in this app.

## What works in this version

- Large labelled buttons, spoken feedback, British English speech.
- Speak a command, or type a command.
- Familiarisation lists the commands aloud. Next and previous move through the list.
- YouTube searches, videos, and playlists open by link. The app does not press buttons inside YouTube.
- Day log, stored on the phone, grouped by day. You can mark an entry as enjoyed.
- Ship's log and missions. Dictate a note in the app, or share text to Pixel Interactor from another app. Notes stay on the phone, by day. The day plan uses those notes and open missions.
- Directory, about 80 percent serious and 20 percent fun, from the 27 December design categories.
- Website plan of about 10 places, with a short spoken map. Next and previous open the next link.
- Deep-dive research across YouTube, official sites, Project Gutenberg, and similar public sources.
- Serious research mode. It stays with serious sources. It can offer a break. Say yes, or carry on. If yes, it parks in serious audio. The next study command resumes. It cannot sense tiredness by itself.
- Learning loop: starting source, examples, a small project, next topic, short quiz.
- Play Store: opens a specific app page. You tap Install yourself.
- Optional emergency scanner, if you turn on the accessibility service. It tries to name the foreground app and read visible labels. It can try a screenshot and OCR, and speak rough positions such as top left.
- Distinct vibration patterns for stop, go, next, previous, scan, and corner.
- Corner guidance. Recommended start is bottom left, inset from the edges. If the scanner can see a control there, it suggests another corner. Guidance only. It does not tap.
- When Pixel Interactor is in front, it tries to raise its own speech. It also tries to lower accessibility speech volume. If Android refuses, it says so.

## Permissions

- Microphone: spoken commands and dictation. You can type instead.
- Internet: short website maps.
- Vibration: navigation patterns.
- Optional accessibility service, named Pixel Interactor scanner. You turn it on yourself. It is not required for YouTube links, logs, or the directory.
- On Android 13 and later, a sideloaded app may need Allow restricted settings before the accessibility service can be turned on. Open App info, then the menu, then Allow restricted settings.
- Camera is not used.

## What Android cannot do, or this version does not do

- It cannot start a new YouTube video or search reliably while the screen is locked. Unlock first. Already-playing Premium audio is a YouTube matter, not this app.
- It cannot press YouTube buttons, or add to a playlist by a reliable public method. It can open the video. You confirm the playlist.
- It cannot read YouTube history or other apps' private history.
- It cannot always know that TalkBack has stopped.
- It does not read passwords.
- It cannot remap TalkBack gestures.
- It cannot change TalkBack volume on every phone. If that fails, only Pixel Interactor speech is raised.
- A single vibrator cannot point left or right by itself. Direction is spoken when a scan can describe positions.
- Live finger closer or farther guidance is not in this version. Taking over touch would fight TalkBack.
- The front camera cannot see the screen without a mirror. Mirror hover is not built.
- It does not auto-pause navigation apps. The parked sit-and-stand pause is not built.
- It cannot install Play Store apps for you.
- It cannot complete sign-in on websites. Ask Work Mate for sign-in advice.
- Background listening while another app is in front is not reliable. Return to Pixel Interactor, or share text to it.
- This build was not tested on your phone. Speech, TalkBack, YouTube, and the scanner need a check on the Pixel.

## How to install

1. Copy `pixel-interactor-debug.apk` to the phone.
2. Open the file. Allow install from this source if Android asks.
3. Open Pixel Interactor. Allow the microphone if you want speech.
4. Leave TalkBack on.
5. Optional: Settings, Accessibility, Pixel Interactor scanner. Turn it on only if you want emergency scans.

The debug APK is for sideloading. It is not a Play Store release.
