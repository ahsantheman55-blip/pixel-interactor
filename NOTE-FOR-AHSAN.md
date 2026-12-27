# Note for Ahsan: Watson phase 2

Watson, version 0.3.0, is ready as a debug APK named `watson-0.3.0-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This is a navigator. It is not a screen reader.

This build was not tested on your phone.

## What phase 2 does

Phase 1 still works: listening starts at once, stay awake until you say go to sleep, app switcher, sandbox if TalkBack looks off, page mapping, form fill without passwords, edit-box takeover, text-box return, navigation phrases, home pages, 5 percent jumps, YouTube by link, and Tasker detection.

Phase 2 adds the day-research workflow.

Acrobat mode sits beside sandbox mode. With TalkBack on, say acrobat mode, then long jump, high jump, backwards, or somersault. Watson moves focus. TalkBack can keep reading. Watson does not take over touch, and it will not switch TalkBack off.

Watson keeps a store on the phone for websites, articles, media, course materials, favourites, and bookmarks. Say save this, or bookmark this in, then a category such as world food recipes or entertainment hall of fame.

Say save this position in a long article or a saved Project Gutenberg book. Say return to my place to come back. That return uses Watson's own saved text or a 5 percent jump. It does not need a screen reader.

Say I'm in trouble with an app. Watson makes a spoken replica of the screen, names difficult controls, tries a screenshot and text recognition, and looks up known issues only if the phone has a network. If there is no network, it says so. It may say the screen is too hard.

Say recommend music. The starter list can be taught with I like, or I don't like. Say take a note, read my notes, or previous day's notes. Say day journal, or bookmark the day.

Say find a really good accessible introduction to C++, or another research request. Watson gives a short opinion, then five to ten snappy summaries. With TalkBack on, the list sits at the top of the Watson screen. In sandbox mode the list is voice only. Say choose this one, next one, save where we were, or can we carry on with that research. Different disciplines are kept apart.

You can enter a Grok API key later on the Watson screen. No key is built into the app. Without a key, Watson still works from saved notes. Say ask Grok when a key is stored and the phone is online.

Say I'm lost. Watson keeps the journal and position, asks Grok if it can, and otherwise uses saved downloads and notes.

If you say I like this and then move on without saving, Watson says you haven't saved that.

Watson speech uses the phone's text-to-speech voices. Say list voices or next voice. Watson speech uses the media volume. TalkBack uses the accessibility volume, where Android allows the two to stay separate.

## How to install

Copy `watson-0.3.0-debug.apk` to the Pixel, open it, and allow the install. This should update the installed `uk.pixelinteractor.app`. Open Watson and allow the microphone. Then turn on Watson navigator in Accessibility. On newer Android, you may first need App info, then Allow restricted settings.

Leave TalkBack on, unless you choose sandbox mode and turn TalkBack off yourself.

If you want Grok later, paste the key into the Grok box on the Watson screen and save it. Watson does not need the key for ordinary use.

## What it cannot do

A normal app cannot switch TalkBack off. Watson will not try. Background listening while another app is in front is not reliable. Watson does not press YouTube buttons, open History or Library, or read watch history. It never fills passwords, and it never clicks yes on terms for you.

Watson cannot mute TalkBack. Separate volumes do not make the two voices take turns. Screenshots fail on some secure screens. Text recognition can miss icons with no words. Internet research needs a network. Grok needs a network and a key you enter yourself. Offline judgment uses saved notes and a small starter catalogue. It is not a copy of the forums, and it can be wrong.

A full screen reader is still a future request and is not in this app. Chess engines, live finger guidance, and YouTube history are not in this build.

This build was not tested on your phone.
