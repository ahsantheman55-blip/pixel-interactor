# Note for Ahsan: Watson 0.6.1

Watson, version 0.6.1, is ready as a debug APK named `watson-0.6.1-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

## What changed

Watson now keeps listening from its listening service, so a search or a note can be asked while another app is in front. A note asked for here is saved against the current app or page.

After the advise-first step, Watson presents the curated list and asks where you want to go. You can pick a lane, such as YouTube, then name a rough category. Watson narrows the list, discusses the best picks, and then takes you to that item's screen, as close to the play control as it can see. It mentions comments first if the screen exposes them.

Quiet mode is the name for the old continuous mode. Say done to seal a loop. If a question goes unanswered for ten seconds, Watson plays a short chime and says it is still waiting.

Take a note, make a plan, deep research, light research, curation, and music search can be combined in one ask.

The 0.4.1, 0.5.0, and 0.6.0 fixes stay. Watson will not switch TalkBack off.

## Limits

This build was not tested on your phone. Landing near the play control depends on the other app exposing that control. YouTube comments are often hidden from the screen text Watson can read. Android can still interrupt listening.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
