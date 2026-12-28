# Note for Ahsan: Watson 0.7.0

Watson, version 0.7.0, is ready as a debug APK named `watson-0.7.0-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

## What changed

Watson now cleans website pages before reading them. Menus, cookie banners, and scripts are left out. If a site returns no readable text or blocks fetching, Watson says so and can open the page in the browser if you ask.

When you pick a website, Watson reads the cleaned article aloud inside Watson, paragraph by paragraph. Say next or keep reading to continue, next source to skip, pause to stop, or ask a question about what was read. Say open it or play it only when you want the browser or a video.

Say read this page to hear the article text from the screen in front of you.

Research-Friend mode builds a spoken brief grouped into websites, audio, and video. You can ask follow-up questions before choosing what to explore. On-device Gemini Nano is used if the phone makes it available. Otherwise Watson uses local reading of the cleaned pages. A Grok key is still optional.

TalkBack stays in charge. Watson does not switch TalkBack off, and it no longer turns TalkBack volume down.

## Limits

This build was not tested on a physical Pixel 11 Pro. Gemini Nano depends on AICore on the phone. Some sites still block fetching. Hands-free reading needs a network for websites that are not already open.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
