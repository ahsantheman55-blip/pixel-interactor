# Note for Ahsan: Watson phase 1

Watson, version 0.2.0, is ready as a debug APK named `watson-0.2.0-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed Pixel Interactor if that is the same package.

This is a navigator. It is not a screen reader.

## What it does

Open Watson and it starts listening straight away, in British English, with no wake word. It stays awake until you say go to sleep. You can say app switcher, what's the plan, back out, next one, skip this, stay here, read again, mark it, and take me home. You can ask it to map a page, jump to content, tap a named control, fill known non-secret form fields, and take over a text box: confirmed, dictate, stop dictating. You can ask it to go back to the previous text box. Home pages move by next page or previous page. Long documents jump by 5 percent. YouTube searches, videos, and playlists open by link.

If you turn TalkBack off yourself, sandbox mode opens with what's the plan and does not say the word link. Watson will not turn TalkBack off.

Gemini and ChatGPT stay as large launch buttons, as a backup.

## How to install

Copy the APK to the Pixel, open it, and allow the install. Open Watson and allow the microphone. Then turn on Watson navigator in Accessibility. On newer Android, you may first need App info, then Allow restricted settings.

## What it cannot do

A normal app cannot switch TalkBack off. Background listening while another app is in front is not reliable. Accessibility actions depend on the other app exposing controls. Watson does not press YouTube buttons, open History or Library, or read watch history. It never fills passwords, and it never clicks yes on terms for you. Tasker can be detected if installed, but using it needs Tasker's permission for outside apps to run tasks, which you turn on in Tasker.

This build was not tested on your phone.
