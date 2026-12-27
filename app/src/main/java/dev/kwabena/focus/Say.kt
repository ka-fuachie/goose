package dev.kwabena.focus

import dev.kwabena.focus.data.Data
import dev.kwabena.focus.data.zone
import dev.kwabena.focus.rules.at
import dev.kwabena.focus.rules.wanted
import dev.kwabena.focus.rules.zone
import dev.kwabena.focus.ui.Blocked
import dev.kwabena.focus.ui.Question
import dev.kwabena.focus.ui.Standing
import dev.kwabena.focus.ui.blocked
import dev.kwabena.focus.ui.question
import dev.kwabena.focus.ui.standings

fun Core.standings(data: Data, now: Long): List<Standing> = standings(rules, data.configs.at(now), data.history, clock.zone.zone(), now, data.configs.wanted())

fun Core.blocked(app: String, data: Data, now: Long): Blocked = blocked(app, rules, data.configs.at(now), data.history, data.tasks, clock.zone.zone(), now)

/** What to ask about [app], which is called [name], or null when somebody said something about it already. */
fun Core.question(app: String, name: String, data: Data, now: Long): Question? =
    if (unsorted(app)) question(app, name, rules, data.configs.at(now), data.history, clock.zone.zone(), now) else null
