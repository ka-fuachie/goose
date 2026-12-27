# Asking about apps nobody sorted

A group with everything in it also has apps nobody thought of. Goose asks about those, one time for each.

## What belongs to it

- An app is unsorted when only groups with everything in them have it, nobody left it out, and it was never answered for. Without such a group nobody sees any of this.
- The question comes when an unsorted app is opened, and in place of the closed screen when the group is closed.
- Let it count, leave it out, or never close it. The answer applies at once, also when that opens the app. Changing it later waits until 04:00 when that is looser.
- Time stands still for the app while the question is there.
- Closing the question is not an answer. The app counts, and is asked about the next time it is opened.
- One answer is for the same app on every device.
- The list on the phone goes through all of them, also those of the Mac. Only the last answer can be undone.
- Never about a website, a video in a small window, or an app without an icon. On a Mac only about the app in front.

`Sorting.kt` says what is unsorted, `strictest` in `Changes.kt` what may open at once, `Question.kt` what is asked.

## How somebody gets there

By opening an app after making a group with Everything. The list is in Limits on the phone, "Sort your apps", for as long as there are any.

## Checking it

| | Part | True at the end |
| --- | --- | --- |
| Phone | `sort` | each of the three answers, when the group is open, used up and during focus, and the list with Undo |
| Phone | `rest` | an app that was let to count closes with the group |
| Mac | `sort` | each of the three answers, the last one while the group is closed |

Pictures: `ask`, `ask-closed`, `ask-focus`, `sort` and `sort-answered` on the phone, `ask`, `ask-counted` and `ask-closed` on the Mac. The film of the Mac is `sort.mp4`.

The rules, and that changing an answer waits, are in `SortingTest`. The wording for the morning is in `FaceTest`.

## What goes wrong

- On the phone the question is an activity over the app, so `in_app` is false while it is there. `asked` says whether it is.
- Any part with everything in a group gets a question for each app it opens first. Answer it, or leave the app out in the settings.
- On a Mac the question does not take the front from the app, so the log is what says that it came: `ask mac:...`.
- Going back to an app within five seconds of closing the question is not opening it again.

Only on the owner's devices: his real list, and how Samsung draws an app behind the question.
