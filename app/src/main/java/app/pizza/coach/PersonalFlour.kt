package app.pizza.coach

import org.json.JSONArray
import org.json.JSONObject

/** Personal catalog only; every recipe takes its own name/strength snapshot. */
data class PersonalFlour(val id: String, val brand: String, val type: String, val name: String, val w: Int) {
    val label: String get() = "$brand $name"
    fun toJson(): JSONObject = JSONObject().put("id", id).put("brand", brand)
        .put("type", type).put("name", name).put("w", w)

    companion object {
        const val MAX_FIELD = 60
        const val MAX_CATALOG = 200

        fun validated(id: String, brand: String, type: String, name: String, strength: String): PersonalFlour? {
            val fields = listOf(brand.trim(), type.trim(), name.trim())
            val w = strength.trim().toIntOrNull()?.takeIf { it in 160..420 } ?: return null
            if (id.isBlank() || fields.any { it.isBlank() || it.length > MAX_FIELD || it.any(Char::isISOControl) }) return null
            return PersonalFlour(id, fields[0], fields[1], fields[2], w)
        }

        fun fromJson(raw: JSONArray?): List<PersonalFlour> {
            if (raw == null) return emptyList()
            return (0 until minOf(raw.length(), MAX_CATALOG)).mapNotNull { i ->
                val row = raw.optJSONObject(i) ?: return@mapNotNull null
                validated(row.optString("id"), row.optString("brand"), row.optString("type"),
                    row.optString("name"), row.optString("w"))
            }.distinctBy { it.id }
        }

        fun toJson(entries: List<PersonalFlour>): JSONArray =
            JSONArray().apply { entries.forEach { put(it.toJson()) } }
    }
}
