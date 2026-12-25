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

**The same site can be useful or draining.** Reading an article on Twitter, looking something up on Reddit or learning from YouTube is not the same as getting lost there.

- Without AI: tell pages apart by their address. A feed, Shorts or Explore closes, while a post, an article or a video you came for stays open. Easy on the Mac. Some phone browsers only show the site, and apps do not say which page they are on.
- Say what you came for, and get time for that.
- AI looks at the title of the page or video and says whether it fits. It only decides which limit the time counts towards. The rules still open and close, there is a total it cannot raise, and when it is unsure or offline the normal limit counts.

**Things to do, and what to do next.** A list of what you want to do, with a deadline, how long it takes or why, where you know it.

- It holds everything beyond today's three. The scratchpad can feed it.
- Without AI: what is due soon, and what fits in the time there is.
- AI suggests what to do today, breaks it into a first small step, and offers one on the block screen. It suggests, and you choose.
