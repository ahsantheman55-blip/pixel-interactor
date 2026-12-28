# Note for Ahsan: Watson 0.8.4

Watson, version 0.8.4, is ready as a debug APK named `watson-0.8.4-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

## What changed

You can now follow one research path: Wikipedia, then a YouTube lecture, then back to the same Wikipedia article.

Say go on Wikipedia about Saladin, search Wikipedia for Saladin, look up Saladin on Wikipedia, or read about Saladin on Wikipedia. Watson opens the article, speaks the title and a short opening, and keeps your place. Say read more or next section to continue. Say go on Wikipedia with no topic if you want to choose the subject after the home page opens.

Say find a lecture on YouTube, YouTube lecture about this, or go to YouTube. If a Wikipedia article is open, Watson uses the article title plus university lecture. It saves your place first, then opens YouTube.

Say back to the article, back to Wikipedia, return to the article, resume the article, or go back to where we were. Watson restores the article and reads from where you left off.

These phrases work even if Gemini Nano is still downloading. Nano can also start the same actions from ordinary speech.

All 0.8.3 conversation and Nano fixes stay. Watson does not switch TalkBack off.

## Limits

This build was not tested on a physical Pixel 11 Pro. Wikipedia lookup needs the network. YouTube opens in the YouTube app or Chrome.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
