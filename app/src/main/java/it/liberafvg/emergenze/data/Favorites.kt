package it.liberafvg.emergenze.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Preferiti salvati solo sul telefono (SharedPreferences privata, esclusa dal backup). */
class Favorites(context: Context) {
    enum class Section(val key: String) { PS("ps"), GUARDIE("guardie"), FARMACIE("farmacie"), CARBURANTI("carburanti") }

    private val prefs = context.getSharedPreferences("preferiti", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(Section.entries.associateWith { prefs.getStringSet(it.key, emptySet())!!.toSet() })
    val state: StateFlow<Map<Section, Set<String>>> = _state

    fun toggle(section: Section, id: String) {
        val cur = _state.value[section].orEmpty()
        val next = if (id in cur) cur - id else cur + id
        prefs.edit().putStringSet(section.key, next).apply()
        _state.value = _state.value + (section to next)
    }
}
