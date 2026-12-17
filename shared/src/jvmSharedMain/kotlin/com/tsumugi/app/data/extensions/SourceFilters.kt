package com.tsumugi.app.data.extensions

import com.tsumugi.app.data.model.CatalogItem
import eu.kanade.tachiyomi.animesource.model.AnimeFilter as A
import eu.kanade.tachiyomi.animesource.model.AnimeFilterList
import eu.kanade.tachiyomi.source.model.Filter as M
import eu.kanade.tachiyomi.source.model.FilterList

internal enum class FieldKind { HEADER, LINE, GROUP, TEXT, CHECK, TRI, SELECT, SORT, YEAR }

internal data class FilterField(
    val key: String,
    val name: String,
    val kind: FieldKind,
    val initial: String = "",
    val choices: List<String> = emptyList(),
    val children: List<FilterField> = emptyList(),
    val write: (String) -> Unit = {}
)

internal typealias Picks = Map<String, String>
internal data class SourcePage(val items: List<CatalogItem>, val hasNext: Boolean)

internal class RepoOptions(
    val latest: Boolean,
    val anime: AnimeFilterList? = null,
    val manga: FilterList? = null
) {
    val fields = nativeFields(anime ?: manga ?: emptyList<Any>())
    val lock = kotlinx.coroutines.sync.Mutex()

    fun apply(values: Picks) {
        fun assign(field: FilterField) {
            field.write(values[field.key] ?: field.initial)
            field.children.forEach(::assign)
        }
        fields.forEach(::assign)
    }
}

// Keep extension-defined subclasses and groups intact. The extension often casts them back.
private fun nativeFields(list: List<*>, prefix: String = ""): List<FilterField> =
    list.mapIndexedNotNull { i, f ->
        val name = when (f) {
            is A<*> -> f.name
            is M<*> -> f.name
            else -> return@mapIndexedNotNull null
        }
        val key = "$prefix$i:$name"
        when (f) {
            is A.Header, is M.Header -> FilterField(key, name, FieldKind.HEADER)
            is A.Separator, is M.Separator -> FilterField(key, name, FieldKind.LINE)
            is A.Group<*> -> FilterField(key, name, FieldKind.GROUP, children = nativeFields(f.state, "$key/"))
            is M.Group<*> -> FilterField(key, name, FieldKind.GROUP, children = nativeFields(f.state, "$key/"))
            is A.Text -> FilterField(key, name, FieldKind.TEXT, f.state) { f.state = it }
            is M.Text -> FilterField(key, name, FieldKind.TEXT, f.state) { f.state = it }
            is A.CheckBox -> FilterField(key, name, FieldKind.CHECK, f.state.toString()) { f.state = it.toBoolean() }
            is M.CheckBox -> FilterField(key, name, FieldKind.CHECK, f.state.toString()) { f.state = it.toBoolean() }
            is A.TriState -> FilterField(key, name, FieldKind.TRI, f.state.toString()) { f.state = it.toInt() }
            is M.TriState -> FilterField(key, name, FieldKind.TRI, f.state.toString()) { f.state = it.toInt() }
            is A.Select<*> -> FilterField(key, name, FieldKind.SELECT, f.state.toString(), f.values.map { it.toString() }) { f.state = it.toInt() }
            is M.Select<*> -> FilterField(key, name, FieldKind.SELECT, f.state.toString(), f.values.map { it.toString() }) { f.state = it.toInt() }
            is A.Sort -> FilterField(key, name, FieldKind.SORT, f.state?.let { "${it.index}:${it.ascending}" }.orEmpty(), f.values.toList()) {
                f.state = if (it.isEmpty()) null else A.Sort.Selection(it.substringBefore(':').toInt(), it.substringAfter(':').toBoolean())
            }
            is M.Sort -> FilterField(key, name, FieldKind.SORT, f.state?.let { "${it.index}:${it.ascending}" }.orEmpty(), f.values.toList()) {
                f.state = if (it.isEmpty()) null else M.Sort.Selection(it.substringBefore(':').toInt(), it.substringAfter(':').toBoolean())
            }
            else -> null
        }
    }
