# Note for Ahsan: Watson 0.3.1

Watson, version 0.3.1, is ready as a debug APK named `watson-0.3.1-debug.apk`. The package is `uk.pixelinteractor.app`, so it should update the installed app if that is the same package.

This is a navigator. It is not a screen reader.

This build was not tested on your phone.

## What this update changes

Ringing Grok is now the default for research. Any request that involves going on the internet or doing research automatically calls Grok, unless you say don't, for example don't ring Grok or don't use Grok.

Grok gives a little nudge of reasoning, then passes a plan back to Watson as structured detail. Watson holds that plan for the day in the day store, not only as speech. Later commands such as what's the plan, carry on with that research, choose this one, next one, and follow the plan can use it.

You can deviate by asking Grok again. That also turns Grok back on after a don't.

If Watson does not know how to finish a research project, Grok can give Watson instructions. Watson keeps those instructions and follows them where it can, such as opening a URL, opening a YouTube search by link, saving, or reading.

The Grok key box is still on the Watson screen. No key is built into the app. If there is no key or no network, Watson says so and continues from saved notes.

This build still uses the model name grok-2-latest.

## What phase 2 still does

Phase 1 still works: listening starts at once, stay awake until you say go to sleep, app switcher, sandbox if TalkBack looks off, page mapping, form fill without passwords, edit-box takeover, text-box return, navigation phrases, home pages, 5 percent jumps, YouTube by link, and Tasker detection.

Acrobat mode sits beside sandbox mode. Watson keeps a store for websites, articles, media, course materials, favourites, and bookmarks. Say save this position, then return to my place. Say I'm in trouble with an app. Say recommend music, take a note, previous day's notes, or day journal.

Research still gives five to ten snappy summaries. With TalkBack on, the list sits at the top of the Watson screen. In sandbox mode the list is voice only.

Say I'm lost. Watson keeps the journal and position. If you say I like this and then move on without saving, Watson says you haven't saved that.

## How to install

Copy `watson-0.3.1-debug.apk` to the Pixel, open it, and allow the install. This should update the installed `uk.pixelinteractor.app`. Open Watson and allow the microphone. Then turn on Watson navigator in Accessibility. On newer Android, you may first need App info, then Allow restricted settings.

Leave TalkBack on, unless you choose sandbox mode and turn TalkBack off yourself.

If you want Grok, paste the key into the Grok box on the Watson screen and save it. Research will then ring Grok by default.

## What it cannot do

A normal app cannot switch TalkBack off. Watson will not try. Background listening while another app is in front is not reliable. Watson does not press YouTube buttons, open History or Library, or read watch history. It never fills passwords, and it never clicks yes on terms for you.

Watson cannot mute TalkBack. Screenshots fail on some secure screens. Internet research needs a network. Grok needs a network and a key you enter yourself. If Grok is unavailable, Watson uses saved notes. Those notes are not a copy of the live internet, and they can be wrong.

Watson can follow Grok instructions only where the phone allows it. It cannot press YouTube buttons, and it cannot finish every project Grok describes.

A full screen reader is still a future request and is not in this app.

This build was not tested on your phone.
