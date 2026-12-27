# Watson: Pixel Interactor phase 1

Watson is the voice navigator for your Pixel. It is not a screen reader. The full screen reader is a future request and is not in this app.

Application id: `uk.pixelinteractor.app`  
Version: `0.2.0`  
Debug APK: `watson-0.2.0-debug.apk`

This build was not tested on your phone. Speech, TalkBack, YouTube, and the accessibility actions need a check on the Pixel.

## What phase 1 does

- Speaks British English. Starts listening as soon as Watson opens. No wake word.
- Voice operation. Gemini and ChatGPT stay one-touch launchable as a backup.
- Stays awake until you say **go to sleep**. Say **wake up**, or open Watson again, to resume.
- **App switcher** opens the overview of recent apps, using Android's recent-apps action.
- Sandbox mode: you turn TalkBack off yourself. Watson never tries to switch TalkBack off. If TalkBack looks off, Watson opens with **what's the plan**, and reads pages without saying the word link.
- Page mapping: **map the page**, **jump to content**, **tap** a named control, **read** only what you ask.
- Form filling: fills known non-secret details such as name, email, date of birth, phone, address, city, and postcode. Never passwords. Stops at agreements and waits for your own yes. Never clicks yes on terms for you. A haptic for each filled field. A bigger haptic if submit is acknowledged and the page changes.
- Edit-box takeover: asks what you want to type. Say **confirmed**, dictate, then **stop dictating**. Watson types the text and moves on.
- Text-box return: say **please go back to the previous text box**, or name the box. Watson announces the return. Say **replace old with new**. Success haptic, or an error haptic if the edit is refused.
- Navigation phrases: **back out**, **next one**, **skip this**, **stay here**, **read again**, **mark it**, **take me home**.
- Home pages: **next page**, **previous page**, or **home page two**.
- Long documents: **jump forward** or **jump back** in 5 percent steps.
- YouTube: opens searches, videos, and playlists by link only.
- Tasker: Watson can detect whether Tasker is installed. Using it needs Tasker's permission for outside apps to run tasks, which you turn on in Tasker.
- Say **remember my name is**, then the value, to store a non-secret detail on the phone. Say **what can you do** to hear the command list.

## How to install

1. Copy `watson-0.2.0-debug.apk` to the phone.
2. Open the file. Allow install from this source if Android asks. This updates the installed `uk.pixelinteractor.app` if that is the package already on the phone.
3. Open Watson. Allow the microphone, and notifications if Android asks.
4. For app switcher, page mapping, form filling, home-page swipes, and 5 percent jumps: Settings, Accessibility, Watson navigator. Turn it on yourself.
5. On Android 13 and later, a sideloaded app may need Allow restricted settings before the accessibility service can be turned on. Open App info, then the menu, then Allow restricted settings.
6. Leave TalkBack on, unless you choose sandbox mode and turn TalkBack off yourself.

The debug APK is for sideloading. It is not a Play Store release.

## What Android cannot do, or this version does not do

- A normal app cannot switch TalkBack off or on. Watson will not try.
- Watson cannot always know that TalkBack has stopped.
- Background listening while another app is in front is not reliable. Return to Watson if it stops hearing you.
- Accessibility actions depend on the other app exposing controls. If a control has no label, Watson may not find it.
- Watson does not press YouTube buttons, does not open History or Library, and cannot read watch history.
- Home-page swipes are gestures. The launcher does not tell Watson the page number, so **home page two** moves one page at a time from home.
- A 5 percent jump is a small scroll or swipe. Some apps do not report how far through a document you are.
- Watson never fills or stores passwords.
- Watson never clicks yes on terms for you.
- This is not a full screen reader, and it does not take over TalkBack touch exploration.
- Later ideas from the design log, such as chess commentary, Stockfish, news curation, and a full screen reader, are not in phase 1.

## Permissions

- Microphone: spoken commands and dictation.
- Internet: opening YouTube and other links.
- Vibration: field, submit, and error haptics.
- Wake lock and a listening notification: stay awake until you say go to sleep.
- Optional accessibility service, named Watson navigator. You turn it on yourself.
