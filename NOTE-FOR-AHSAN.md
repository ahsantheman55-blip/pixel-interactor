# Note for Ahsan: Watson 0.8.1

Watson, version 0.8.1, is ready as a debug APK named `watson-0.8.1-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

Speech recognition now ignores ordinary silence, avoids overlapping listen starts, and can use the phone's on-device recognizer. If recognition really fails, Watson names the cause.

## What changed

Say start multi-AI research on, then the topic. Or say ask the AIs about, then the topic.

Watson stays in front and asks one or two short questions to shape the prompt. It copies that prompt. ChatGPT, Claude, Grok, and Perplexity open inside Watson, so Watson stays in front. Focus moves to the input box. You submit with TalkBack. When the reply is ready, say capture. Watson then makes a short takeaway for that one site.

Gemini and YouTube open in Chrome, because those sites need Google sign-in. Say open in Chrome if a site will not work inside Watson. For Chrome, Watson lands focus on the input box, captures the reply, comes back to the front, and only then makes the takeaway.

After the chosen sites are collected, say compare them, shuffle answers, or what did Claude say.

The default sites are ChatGPT, Claude, Grok, Perplexity, and Gemini. Say use Claude, ChatGPT, and Grok to choose three. Say skip, then a site name, to leave one out, as long as at least three remain.

All 0.7.0 reading, brief, speech, and TalkBack fixes stay. Watson does not switch TalkBack off.

## Limits

This build was not tested on a physical Pixel 11 Pro. Finding the input box and reading the reply depend on Chrome exposing those controls. Gemini Nano runs only while Watson is in front. If Nano is busy, blocked, or over quota, Watson uses a local takeaway instead.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
