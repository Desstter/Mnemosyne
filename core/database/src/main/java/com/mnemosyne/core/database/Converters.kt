package com.mnemosyne.core.database

import androidx.room.TypeConverter
import org.json.JSONArray
import org.json.JSONObject

/**
 * JSON-backed converters for open property bags and id lists. Using JSON keeps
 * these columns directly exportable (and future-proof for Neo4j properties).
 */
class Converters {

    @TypeConverter
    fun mapToJson(value: Map<String, String>?): String {
        if (value.isNullOrEmpty()) return "{}"
        val json = JSONObject()
        value.forEach { (k, v) -> json.put(k, v) }
        return json.toString()
    }

    @TypeConverter
    fun jsonToMap(value: String?): Map<String, String> {
        if (value.isNullOrBlank() || value == "{}") return emptyMap()
        val json = JSONObject(value)
        val result = mutableMapOf<String, String>()
        json.keys().forEach { key -> result[key] = json.optString(key) }
        return result
    }

    @TypeConverter
    fun listToJson(value: List<String>?): String {
        if (value.isNullOrEmpty()) return "[]"
        val json = JSONArray()
        value.forEach { json.put(it) }
        return json.toString()
    }

    @TypeConverter
    fun jsonToList(value: String?): List<String> {
        if (value.isNullOrBlank() || value == "[]") return emptyList()
        val json = JSONArray(value)
        return List(json.length()) { index -> json.optString(index) }
    }
}
