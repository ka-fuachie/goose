# Next version

## Fix

- **Mac, picking apps:** scrolling down to the phone's apps jumps back to the first of them near the bottom. Seen in v0.4.0. Probably the two lazy grids in `PickerSheet` guessing their height while the window draws again every second. Reproduce it first.
- **Joining the first device:** the phone asks for a link and the Mac for a code from the phone, and neither says how to start.
  - Both ask first whether Goose is already sharing on another device. If so, a code and the server's address. If not, the server's join page and how to get there.
  - The phone takes a code too, not only a link.
  - The join page has an "Open in Goose" button on a Mac, under the QR code. Goose still asks before it shares.
  - `scripts/join.sh` opens that page with the key in `~/goose-key`, without setting up the server again.
- **Settings that were not taken:** when the server refuses them, neither app says so, and each goes on with its own. Seen on 25 December, when they were over 64 KB. The server takes 1 MB now. Still to do: say so on the Devices screen, and send fewer versions of the last 48 hours.
- **Icons and "+N" of a group say different things:** seen with Essentials on 25 December.
  - The list on Limits shows what applies now (`standings` uses `config`), and the editor what was saved (`wanted`). What waits until 04:00 is only in the second. Show the saved ones, or say that some are still to come.
  - The phone shows three icons before the "+N" and the Mac two.
  - The phone counts an app that is on both devices once (`own`), and the Mac counts it twice. The picker counts it once on both.
- **Mac, one minute notice:** it always counts from 60 seconds, also when less is left. It may go altogether if it annoys.

## Not built yet

Order suggested, not decided: wind-down, close something now and 25 / 5 first, then the scratchpad, then AI.

- Wind-down: groups close at a set time until morning
- Close something now, for a while or until morning
- Breaks and 25 / 5
- Scratchpad, later with voice and images
- Quick add on the Mac from any app
- Limits on certain days or hours
- Ask before opening
- One group closing another. The rules can do it, no screen can set it
- Closing by place
- Goals that tasks belong to
- Weekly report
- AI: writing the report, sorting and looking up notes, checking the change log
- Backup and restore. It adds history and never gives time back, and looser limits in it wait until 04:00

## Ideas to work out

Neither is decided. Write down how it works before building it.

**The same app can be useful or draining.** Reading an article on Twitter, looking something up on Reddit or learning from YouTube is not the same as getting lost there. It mostly happens in the phone apps, so addresses do not help much. They also only say what kind of page it is and not what it is about, and rules for each site have to be kept up.

- Say what you came for when you open it, in a few words. That time comes out of a limit of its own, with a total that cannot be talked up. Works for any app and needs no AI.
- Then AI compares what is on screen with what you came for, now and then, and says when you have drifted. After that the normal limit counts. The rules still open and close, and when it is unsure or offline the normal limit counts too.
- The accessibility service can read the text on screen. Only in groups where this is turned on, and only the text goes out, to the model you chose. For video, what is playing (`MediaSessionManager`) may be enough. Test on the phone what YouTube, Twitter and Reddit really give.
- Closing only the feed, Shorts or Reels is an extra for a few apps, not the base.

**Things to do, and what to do next.** A list of what you want to do, with a deadline, how long it takes or why, where you know it.

- It holds everything beyond today's three. The scratchpad can feed it.
- Without AI: what is due soon, and what fits in the time there is.
- AI suggests what to do today, breaks it into a first small step, and offers one on the block screen. It suggests, and you choose.

**Room for fun.** Watching a movie, or a day without limits.

- A long pass: one app for as long as a movie, without a break in the middle. Everything else keeps its limits. One a week, or whatever is set.
- A day off: no limits from 04:00 to 04:00. It has to be chosen the day before, like any looser change, so it is a plan and not a way out. A few a month. The Essentials, focus and the count of what was used stay as they are.
