package androidx.preference

import android.content.Context
import android.content.SharedPreferences

open class Preference(val context: Context) {
    fun interface OnPreferenceChangeListener {
        fun onPreferenceChange(preference: Preference, newValue: Any?): Boolean
    }

    fun interface OnPreferenceClickListener {
        fun onPreferenceClick(preference: Preference): Boolean
    }

    var key: String? = null
    var title: CharSequence? = null
    var summary: CharSequence? = null
    var isEnabled: Boolean = true
    var isVisible: Boolean = true
    var isPersistent: Boolean = true
    var defaultValue: Any? = null
    var onPreferenceChangeListener: OnPreferenceChangeListener? = null
    var onPreferenceClickListener: OnPreferenceClickListener? = null
    var sharedPreferences: SharedPreferences? = null

    fun setTitle(resId: Int) { this.title = "" }
    fun setSummary(resId: Int) { this.summary = "" }

    open fun callChangeListener(newValue: Any?): Boolean =
        onPreferenceChangeListener?.onPreferenceChange(this, newValue) ?: true
}

open class PreferenceGroup(context: Context) : Preference(context) {
    private val children = mutableListOf<Preference>()

    val preferenceCount: Int get() = children.size
    fun getPreference(index: Int): Preference = children[index]
    fun getPreferences(): List<Preference> = children.toList()

    open fun addPreference(preference: Preference): Boolean {
        if (preference.sharedPreferences == null) preference.sharedPreferences = sharedPreferences
        return children.add(preference)
    }

    open fun removePreference(preference: Preference): Boolean = children.remove(preference)
    open fun removeAll() { children.clear() }
    open fun findPreference(key: CharSequence): Preference? =
        children.firstOrNull { it.key == key.toString() }
}

open class PreferenceScreen(context: Context) : PreferenceGroup(context)

open class DialogPreference(context: Context) : Preference(context) {
    var dialogTitle: CharSequence? = null
    var dialogMessage: CharSequence? = null
    var positiveButtonText: CharSequence? = "OK"
    var negativeButtonText: CharSequence? = "Cancelar"
}

open class EditTextPreference(context: Context) : DialogPreference(context) {
    fun interface OnBindEditTextListener {
        fun onBindEditText(editText: Any)
    }

    var text: String? = null
    var onBindEditTextListener: OnBindEditTextListener? = null
}

open class ListPreference(context: Context) : DialogPreference(context) {
    var entries: Array<out CharSequence>? = null
    var entryValues: Array<out CharSequence>? = null
    var value: String? = null

    val entry: CharSequence?
        get() {
            val idx = findIndexOfValue(value)
            return if (idx >= 0 && entries != null && idx < entries!!.size) entries!![idx] else null
        }

    fun findIndexOfValue(value: String?): Int {
        val vals = entryValues ?: return -1
        if (value == null) return -1
        return vals.indexOfFirst { it.toString() == value }
    }
}

open class MultiSelectListPreference(context: Context) : DialogPreference(context) {
    var entries: Array<out CharSequence>? = null
    var entryValues: Array<out CharSequence>? = null
    var values: MutableSet<String> = LinkedHashSet()
}

open class TwoStatePreference(context: Context) : Preference(context) {
    var isChecked: Boolean = false
    var summaryOn: CharSequence? = null
    var summaryOff: CharSequence? = null
}

open class SwitchPreferenceCompat(context: Context) : TwoStatePreference(context)

open class CheckBoxPreference(context: Context) : TwoStatePreference(context)
