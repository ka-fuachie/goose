package dev.kwabena.focus.watch

import dev.kwabena.focus.Core

fun Watcher(core: Core, hands: Hands) = Watcher(object : Keeper {
    override fun now() = core.clock.now()
    override fun status(app: String, now: Long) = core.status(app, now)
    override fun asks(app: String, now: Long) = core.asks(app, now)
    override fun startUse(app: String, now: Long) = core.store.startUse(app, now)
    override fun extendUse(key: Int, now: Long) = core.store.extendUse(key, now)
    override fun endUse(key: Int, now: Long) = core.store.endUse(key, now)
    override fun stopped(app: String, now: Long) = core.store.stopped(app, now)
    override fun watched(now: Long) = core.store.watched(now)
}, hands)
