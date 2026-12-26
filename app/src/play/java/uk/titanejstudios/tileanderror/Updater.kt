package uk.titanejstudios.tileanderror

/** Google Play updates its own apps and doesn't allow another way, so here this does nothing. */
class Updater(@Suppress("UNUSED_PARAMETER") activity: MainActivity) {
    val supported = false
    fun checkOnOpen() = Unit
    fun checkOnReturn() = Unit
    fun check() = Unit
    fun install() = Unit
    fun close() = Unit
}
