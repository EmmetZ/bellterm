package app.bellterm.data

/** Stable preference identities, independent of labels, key codes and enum ordinals. */
enum class ExtraKeyId(val preferenceId: String) {
    Escape("escape"), Tab("tab"), Ctrl("ctrl"), Alt("alt"), Shift("shift"),
    Left("left"), Up("up"), Down("down"), Right("right"),
    Pipe("pipe"), Slash("slash"), Minus("minus"), Tilde("tilde"),
    Home("home"), End("end"), PageUp("page_up"), PageDown("page_down");

    companion object {
        val defaults: List<ExtraKeyId> = entries.toList()

        /** Old installations and incomplete/future preferences still expose every key once. */
        fun fromPreference(value: String?): List<ExtraKeyId> {
            val byId = entries.associateBy { it.preferenceId }
            val saved = value.orEmpty().split(',').mapNotNull { byId[it] }.distinct()
            return saved + defaults.filterNot { it in saved }
        }
    }
}
