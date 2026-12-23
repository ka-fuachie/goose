package dev.kwabena.focus.data

data class Task(
    val id: String,
    val title: String,
    /** The one small thing to do next. */
    val next: String = "",
    val minutes: Int = 10,
    val goal: String? = null,
    val place: Int = 0,
    val doneAt: Long? = null,
)
