# Groups and the app picker

Limits belong to groups. A group is made of apps, websites and other groups, and the picker is where they are chosen.

## What belongs to it

- Three kinds: only some, everything but some, and never close. Never close wins.
- Breaks, a time every hour and a daily total, each or together.
- The picker finds apps by name, takes the address of a website, and shows what is only on the other device below the rest.
- An app on both devices is one app to pick.
- What is not in the app drawer is not in the picker either, and nothing closes it. Samsung's Digital Wellbeing is one.
- The list of groups shows what was picked, with the same icons and number on both devices. When some of it starts at 04:00 the list says so.
- Stricter starts now and looser waits until 04:00, and Changes says what changed.

## How somebody gets there

Limits, then a group, or the plus. The picker opens from the name of what is limited in the sentence. That says "Pick apps" as long as nothing was picked.

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `groups` | a group with a time every so often closes by itself, and the other one stays open |
| Phone | `rest` | everything but some closes what nobody picked, and never a call, Settings or an app without an icon |
| Phone | `demo-group demo-rest` | films of making each kind of group through the screens |
| Mac | `picker` | long lists scroll to their end, the title of a group is never cut off, and a group that is made is kept and counts |

Pictures: `picker-essentials` and `picker-social` are the ends of the long lists, `picker-typed`, `picker-group` and `picker-saved` the way through. On the phone `demo-picker` and `rest-essentials`.

On the Mac in steps:

```sh
window; press "Limits"; press "New group"; press "Name it"; type_ "News"; press "Pick apps"
type_ "example.net"; press "example.net"; press "Done"; press "Save"
```

On the phone, after `fresh`, with a group that is there already:

```sh
open_ $APP; sleep 5; press "Limits"; press "Social"; press "Social" 3
press "@"; type_ "news.ycombinator.com"; press "news.ycombinator.com"; shot picker; press "Done"; press "Save"
```

## What goes wrong

- Only long lists went wrong in the picker, and only while the window was drawn again: 83 apps on the Mac and 75 on the phone. A Mac at GitHub has about 70 and no phone. `Goose --scroll` makes up the rest.
- The title of a group's page is a box to type in, and went wrong in two ways. Its letters can be drawn too high, which `Goose --titles <folder>` sees, and so do the picture `limits` and the film `picker`, with a group that has no name yet. One of SwiftUI's own was also cut in half about once in twenty times, going there from Today or right after Goose started, because it got the height of a smaller box. `--titles` hardly ever sees that one: 80 windows without the fix were all right. So the title has to go on saying itself how high it is (`TitleEntry`).
- macOS 26 and 27 draw lists differently. Check anything about scrolling on both.
- A change that is looser does not show in what is closed until 04:00. A group made today is free to change, so a new group shows a change at once.
- The picker counts a group inside as one. The icons next to it, and those in the list, are of the apps in it.
- Several things can have the same name. On the Mac `press "Social#2"` is the second.

Only on the owner's devices: his real list, with icons that arrive late.
