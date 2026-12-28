# Note for Ahsan: Watson 0.8.5

Watson, version 0.8.5, is ready as a debug APK named `watson-0.8.5-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

## What changed

If Watson does not wake, tap the large Listen / Speak to Watson button at the top of the screen. That stops any speech, asks for the microphone if needed, and starts listening. If Watson misses what you said, it says: Didn't catch that. Tap Listen and try again.

This build does not use Gemini Nano. Each thing you say is treated as one request.

Say Wikipedia search for Saladin, or search Wikipedia for Saladin. Watson reads a numbered list. Say number 2 to open that article. Say read more, next section, previous section, or stop reading. Say save this section or save the whole article to add it to your book. Say read my book to hear what is saved.

Say YouTube search for, then the words. Watson tries to read a numbered list. If YouTube blocks the list, Watson says so and opens the search. Say number 2 to play that video. If you then go to Wikipedia, Watson saves the video place. Say back to YouTube or resume video to continue five seconds earlier. Say back to the article to return to Wikipedia.

TalkBack stays in charge. Watson does not switch TalkBack off.

## Limits

This build was not tested on a physical Pixel 11 Pro. Wikipedia and YouTube lists need the network.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
