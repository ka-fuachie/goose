# Closing a website

A website in a group closes like an app does. The browser stays open and shows Goose's page in its place.

## What belongs to it

- Only the chosen website counts, in every browser that Goose knows. Others on the same browser do not.
- It counts with the address bar scrolled away too.
- When its time is up the tab goes to Goose's own page, which says until when, and from which focus can be started.
- Opening it again is turned away again. A new tab is left alone.
- A website that has an app counts as that app (`Sites.kt`).

## How somebody gets there

By opening a website that was picked for a group, in Chrome on the phone or in Edge, Chrome or Safari on the Mac.

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `sites` | `it closes when its time is up`, `and the browser stays open, on another page`, `start on the page starts focus` |
| Phone | `demo-site` | a film with the notice and the page |
| Mac | `sites` | `closes a website`, `the browser shows the page`, `other sites stay open` |
| Mac | `slow` | `closes a website in a slow browser`, `and it shows the page`, with a browser that takes a second and a half to answer |

Pictures: `site-closed` on the phone, `page` on the Mac.

The website in the checks is example.com, with example.org and iana.org as the others. In steps of your own: `go https://example.com`.

## What goes wrong

- Android keeps an old copy of the address bar. When a website counts that is not there any more, look at `Browsers.kt` first. The end of the phone's log has a line `bar` for each time it looked.
- Chrome asks things when it starts for the first time. The part turns that off, so steps with a website need `sites` before them.
- The Mac asks the browser for its address and needs permission for that. On macOS 26 the check gives it. macOS 27 asks all the same, Goose waits for the answer, and `allow_` presses Allow. The picture `asked` shows whether that worked. When it did not, nothing about websites means anything. Apps are still seen, because nothing waits for a browser.
- `browser: -1712` in the Mac's log is a browser that did not answer within two seconds. One or two are normal while Edge starts. After five seconds without an answer the browser counts as an app without a page.
- The page is served on 127.0.0.1:46673 on the Mac. When another program has that number, Goose cannot show it.

Only on the owner's devices: browsers that are not at GitHub, and many tabs.
