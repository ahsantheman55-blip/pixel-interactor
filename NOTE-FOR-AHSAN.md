# Note for Ahsan: Watson 0.8.7

Watson, version 0.8.7, is ready as a debug APK named `watson-0.8.7-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This build was not tested on your phone.

## What changed

Watson listens only when you tap Listen / Speak to Watson. A TalkBack double-tap is enough. Watson then opens the normal Google voice sheet. It does not keep listening in the background.

If listening fails, Watson says the reason once, then waits until you tap Listen again.

To test a microphone failure: open Android Settings, Apps, Watson, Permissions, and deny Microphone. Then open Watson and double-tap Listen. Watson should say the microphone permission is denied.

You can say must include and must not include in the same search. Watson searches with the clean question, then keeps and drops results by those rules. The rules stay in force.

If a search is stuck, Watson says why. Say come back to resume that stuck search with a different attempt.

This build does not use Gemini Nano. TalkBack stays in charge.

## Limits

This build was not tested on a physical Pixel 11 Pro.

Copy the APK to the Pixel, open it, allow the install, allow the microphone, and turn on Watson navigator.
