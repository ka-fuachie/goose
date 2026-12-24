package dev.kwabena.focus.page

import dev.kwabena.focus.rules.Reason
import dev.kwabena.focus.ui.ANYTHING
import dev.kwabena.focus.ui.Blocked
import dev.kwabena.focus.ui.DotFont
import dev.kwabena.focus.ui.countUp
import dev.kwabena.focus.ui.countdown
import dev.kwabena.focus.ui.explain
import dev.kwabena.focus.ui.headline

/** The block screen as a web page, for a website that is closed. [name] is what to call it and [host] where it is. */
fun blockPage(state: Blocked, name: String, host: String): String {
    val (quiet, loud) = state.headline(name)
    val reason = state.reason
    val clock = when {
        state.focused != null -> state.focused.let { done ->
            if (done < state.focusLength) clock(countdown(state.focusLength - done), state.focusLength - done, down = true)
            else clock(countUp(done), done, down = false)
        }
        reason is Reason.Break || reason is Reason.Window -> clock(countdown(reason.until!! - state.now), reason.until!! - state.now, down = true)
        else -> null
    }
    val focusing = state.focused != null || state.paused
    val task = if (focusing) state.focusTask else state.tasks.firstOrNull()
    val label = if (state.paused) "You paused" else if (focusing) "You are on" else "Meanwhile"
    // Running already, so the button leads to it instead of starting anything.
    val button = if (state.focused != null) "aria-label=\"Back to the timer\"" to "<path d=\"M6 4l4 4-4 4\" fill=none stroke=currentColor stroke-width=1.6 stroke-linecap=round stroke-linejoin=round></path>"
    else "aria-label=Start" to "<path d=\"M4.5 2.5v11l9-5.5z\" fill=currentColor></path>"
    val next = task?.next.orEmpty().let { if (it.isEmpty()) "" else "<span class=muted>${it.safe()}</span>" }
    val go = "https://$host/"
    val link = when {
        reason == null -> "<a href=\"${go.safe()}\">Go to ${host.safe()}</a>"
        !focusing && state.passesLeft > 0 -> "<button class=link data-do=pass data-go=\"${go.safe()}\">Use a pass, ${state.passesLeft} left</button>"
        else -> ""
    }
    return """<!doctype html>
<html lang=en>
<meta charset=utf-8>
<meta name=viewport content="width=device-width, initial-scale=1">
<meta name=color-scheme content=dark>
<meta name=theme-color content="#11100e">
<meta name=referrer content=no-referrer>
<title>${"$quiet $loud".safe()}</title>
<style>$STYLE</style>
<main>
<section>
<h1><span>${quiet.safe().replace(".", ".<wbr>")}</span><br>${loud.safe()}</h1>
${clock.orEmpty()}
<p class=why>${stars(state.explain())}</p>
</section>
<div class=card>
<div><span class=muted>$label</span><strong>${(task?.title ?: ANYTHING).safe()}</strong>$next</div>
<button class=play data-do=start ${button.first}><svg viewBox="0 0 16 16" width=20 height=20 aria-hidden=true>${button.second}</svg></button>
</div>
<nav>$link</nav>
</main>
<script>const font = ${DotFont.json()}$SCRIPT</script>
</html>
"""
}

private fun clock(text: String, millis: Long, down: Boolean) =
    "<div class=dots data-ms=$millis data-down=$down role=img aria-label=\"$text\"></div>"

private fun String.safe() = replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

private fun stars(text: String) = text.safe().split('*')
    .mapIndexed { index, part -> if (index % 2 == 1) "<em>$part</em>" else part }.joinToString("").replace("\n", "<br>")

private const val STYLE = """
@font-face { font-family: Geist; src: url(/fonts/geist_regular); font-weight: 400 }
@font-face { font-family: Geist; src: url(/fonts/geist_medium); font-weight: 500 }
@font-face { font-family: Newsreader; src: url(/fonts/newsreader) }
* { box-sizing: border-box; -webkit-tap-highlight-color: transparent }
body { margin: 0; color: #ede8de; font: 16px/1.4 Geist, sans-serif;
  background: #11100e radial-gradient(120% 340px at 50% -60px, #2b2621, #11100e) no-repeat }
main { min-height: 100dvh; max-width: 480px; margin: auto; padding: 24px; display: flex; flex-direction: column }
section { flex: 1; display: flex; flex-direction: column; justify-content: center }
h1 { margin: 0; font: 400 clamp(32px, 10.4vw, 46px)/1.07 Newsreader, serif; letter-spacing: -.022em; overflow-wrap: anywhere }
h1 span, .muted, .why { color: #a59d91 }
.why { margin: 34px 0; font-size: 17px; line-height: 1.5 }
em { color: #ede8de; font-style: normal }
.dots { margin-top: 34px; height: 64px }
.dots svg { display: block; height: 100%; overflow: visible; fill: #ede8de }
.dots .off { opacity: .12 }
.card { display: flex; gap: 12px; align-items: center; padding: 14px 14px 14px 18px; border-radius: 20px;
  background: linear-gradient(#24211d, #1a1815); border: 1px solid #ffffff14 }
.card div { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 2px }
.card strong { font-weight: 500 }
.card .muted { font-size: 14px }
button { border: 0; font: inherit; cursor: pointer }
button:active { transform: scale(.94) }
:focus-visible { outline: 2px solid #ede8de; outline-offset: 3px }
.play { flex: none; width: 48px; height: 48px; border-radius: 50%; background: #ede8de; color: #11100e; display: grid; place-items: center }
nav { min-height: 58px; padding-top: 10px; display: flex; justify-content: flex-end }
nav a, .link { min-height: 48px; padding: 0; display: flex; align-items: center; background: none; color: #a59d91; font-weight: 500; text-decoration: none }
@media (min-width: 800px) {
  main { max-width: 720px; justify-content: center; align-items: center; text-align: center }
  section { flex: none }
  h1 { font-size: 58px }
  .dots { height: 84px }
  .dots svg { margin: auto }
  .card { min-width: 380px; text-align: left }
}
"""

/** Counts along, looks again when the time is up or the tab comes back, and passes button presses on. */
private const val SCRIPT = """
const dots = document.querySelector('.dots')
if (dots) {
  const from = performance.now(), start = +dots.dataset.ms, down = dots.dataset.down === 'true'
  const show = () => {
    const gone = performance.now() - from
    const left = down ? Math.ceil((start - gone) / 1000) : Math.floor((start + gone) / 1000)
    if (left <= 0) return location.reload()
    const text = [left / 60 | 0, left % 60].map(n => String(n).padStart(2, '0')).join(':')
    if (text !== dots.ariaLabel || !dots.firstChild) {
      dots.ariaLabel = text
      let left = 0, cells = ''
      for (const letter of text) {
        const rows = font[letter].split(' ')
        rows.forEach((line, y) => [...line].forEach((dot, x) => {
          if (dot === '1' || letter !== ':') cells += `<rect x="${'$'}{left + x}" y="${'$'}{y}" width=".86" height=".86" rx=".1"${'$'}{dot === '1' ? '' : ' class=off'} />`
        }))
        left += rows[0].length + 1
      }
      dots.innerHTML = `<svg viewBox="0 0 ${'$'}{left - 1} 7" aria-hidden="true">${'$'}{cells}</svg>`
    }
    setTimeout(show, 250)
  }
  show()
}
document.addEventListener('visibilitychange', () => { if (!document.hidden) location.reload() })
for (const button of document.querySelectorAll('[data-do]')) button.onclick = async () => {
  await fetch(location.pathname + '/' + button.dataset.do, { method: 'POST' })
  if (button.dataset.go) location.href = button.dataset.go
  else location.reload()
}
"""
