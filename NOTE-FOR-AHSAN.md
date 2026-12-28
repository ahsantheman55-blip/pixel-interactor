# Note for Ahsan: Watson 0.8.3

Watson, version 0.8.3, is ready as a debug APK named `watson-0.8.3-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

## What changed

Natural speech and questions now go to Gemini Nano. Watson no longer treats a long spoken question as a research request, and it no longer reads out a hardcoded directory list unless you ask for directories.

Say go on Wikipedia, go to Wikipedia, or open Wikipedia to open that site in Watson. The same works for other named sites such as Gutenberg, JSTOR, and the BBC.

Say nano status, check nano, or is nano ready to hear whether Gemini Nano is available, downloading, or unavailable. Say new conversation or clear chat to start again. Say stop to stop speaking. Go to sleep, read screen, and multi-AI commands still work as short controls.

Watson starts fetching Gemini Nano when it opens, if the phone says the model can be downloaded. If Nano is not ready, Watson says the real reason.

All 0.8.2 loop, list, and speech fixes stay. Watson does not switch TalkBack off.

## Limits

This build was not tested on a physical Pixel 11 Pro. Gemini Nano runs only while Watson is in front.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
