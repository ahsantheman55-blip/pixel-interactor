# Note for Ahsan: Watson 0.3.2

Watson, version 0.3.2, is ready as a debug APK named `watson-0.3.2-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This is a navigator. It is not a screen reader.

This build was not tested on your phone.

## What this update changes

When you ask for a curated list of varied resources, Watson creates the list and saves it automatically. You do not have to say save. The list stays after the app is closed, and after the day it was made. Say recall the pottery list, or the pottery list, or saved lists.

Watson keeps offline memory of projects, lists, notes, plans, and conversation across days and weeks. Say where do things stand, this week, or where does the pottery project stand. This is stored recall. It is not a claim that the offline fallback reasons like Grok.

A held research plan does not disappear just because the date changed, if it belongs to an ongoing project.

Ringing Grok is still the default for research, including loosely phrased requests, unless you say don't ring Grok or don't use Grok. Asking Grok again, the stored plan, and follow the plan still work.

If there is no key or no network, Watson says it is using the offline fallback and answers from stored lists, notes, downloads, and conversation.

The Grok key box is still on the Watson screen. No key is built into the app. This build still uses the model name grok-2-latest.

## How to install

Copy `watson-0.3.2-debug.apk` to the Pixel, open it, and allow the install. This should update the installed `uk.pixelinteractor.app`. Open Watson and allow the microphone. Then turn on Watson navigator in Accessibility. On newer Android, you may first need App info, then Allow restricted settings.

## What it cannot do

A normal app cannot switch TalkBack off. Watson will not try. Watson does not press YouTube buttons or read watch history. It never fills passwords, and it never clicks yes on terms for you.

Offline memory is stored recall, with limits: 80 saved lists, 400 notes, 400 journal entries, 400 spoken turns, 40 research sessions, 20 held plans, 30 downloads, and 200 saved items. Older entries beyond those limits are dropped. This build was not tested on your phone.
