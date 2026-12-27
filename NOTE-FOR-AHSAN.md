# Note for Ahsan: Watson 0.3.3

Watson, version 0.3.3, is ready as a debug APK named `watson-0.3.3-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This is a navigator. It is not a screen reader.

This build was not tested on your phone.

## What this update changes

Simple requests do not ring Grok. Watson handles them alone. Examples: play a song, shuffle a playlist, a YouTube search or link, change volume. YouTube still opens searches, videos, and playlists by link only. Watson does not press YouTube buttons, open History or Library, or read watch history. It cannot press shuffle inside YouTube.

Complex requests automatically ring Grok unless you say don't ask Grok or don't use Grok. The earlier don't-phrases still work. Examples: cross-disciplinary research, an app not working properly that needs internet research, anything mildly complicated that is off-phone.

You can force a Grok call with ask Grok, including for something that would otherwise be simple.

Offline, without a network or a Grok key, Watson keeps track of the day, what you enjoyed or did not enjoy, phone and app habits, and simple guesses about why. It can make its own recommendations. These are local stored guesses, not Grok-level reasoning. Say day track, what did I enjoy, recommend something, or phone habits.

The 0.3.2 features stay: auto-saved curated lists, offline day and multi-week recall, and stored plans.

The Grok key box is still on the Watson screen. No key is built into the app. This build still uses the model name grok-2-latest.

## How to install

Copy `watson-0.3.3-debug.apk` to the Pixel, open it, and allow the install. This should update the installed `uk.pixelinteractor.app`. Open Watson and allow the microphone. Then turn on Watson navigator in Accessibility. On newer Android, you may first need App info, then Allow restricted settings.

## What it cannot do

A normal app cannot switch TalkBack off. Watson will not try. Watson does not press YouTube buttons or read watch history. It never fills passwords, and it never clicks yes on terms for you.

Offline tracking keeps up to 200 enjoyed or disliked entries and 40 app habits, besides the earlier list, note, journal, turn, session, and plan limits. This build was not tested on your phone.
