# What Goose does

Each page has the same four parts: what belongs to it, how somebody gets there, how to check it, and what goes wrong while checking.

| Page | Phone | Mac | When this changes |
| --- | --- | --- | --- |
| [Closing an app](closing-an-app.md) | `visits window split restart focus` | `limits slow clock` | `rules`, `Watcher`, `WatchService`, `Watch.swift`, the block screen, the notice |
| [Closing a website](closing-a-website.md) | `sites`, `demo-site` | `sites slow` | `Browsers`, `Sites.kt`, the block page |
| [Groups and the app picker](groups-and-picker.md) | `groups rest`, `demo-group demo-rest` | `picker` | `Config`, `Changes`, `Draft`, `Picking`, the Limits screens |
| [Closing in the evening](evenings.md) | `night` | `night` | `Night`, the page Mornings, the block screen |
| [Closing something now](closing-now.md) | `close share` | `close` | `Shut`, `closeUntil`, `keepShut`, the pages "Close something for a while", the block screen |
| [Breaks after focus](breaks.md) | `break share` | `break` | `Rest`, `Resting.kt`, `rest` in the settings, the focus timer, `Ring`, the page Mornings |
| [Going dark](going-dark.md) | `dim focus` | | `Dim.kt`, the block screen, the focus timer, the break |
| [Asking about apps nobody sorted](sorting-apps.md) | `sort rest` | `sort` | `Sorting.kt`, `Question.kt`, `Watcher`, `AskActivity`, `AskView`, a group with everything in it |
| [Joining and sharing](joining-and-sharing.md) | `share`, `demo-join demo-share` | `share` | `server`, `share`, `Wire`, `Desk`, the Devices screens |
| [Updating](updating.md) | `update screens`, `demo-update` | `update` | `Updates`, `goose.json`, signing, a new kind of table or column |

Use, `idle` on the Mac, says how much processor and memory Goose takes when nothing happens. Run it when something is done again and again, or more often than before.

No page of their own yet: tasks and the rest of the focus timer, usage, passes, the menu bar panel. The part `focus` on the phone does focus, the gate and passes, and every screen is drawn by `:app:testDebugUnitTest` and `Goose --shots`.
