package dev.parcel.installer.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class HistoryStore(context: Context) {
    private val file = File(context.filesDir, "install_history.json")

    fun load(): List<InstallHistoryItem> {
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            buildList {
                for (i in 0 until array.length()) {
                    val obj = array.optJSONObject(i) ?: continue
                    add(
                        InstallHistoryItem(
                            id = obj.getString("id"),
                            appName = obj.getString("appName"),
                            packageName = obj.getString("packageName"),
                            versionName = obj.getString("versionName"),
                            versionCode = obj.getLong("versionCode"),
                            format = runCatching { PackageFormat.valueOf(obj.getString("format")) }
                                .getOrDefault(PackageFormat.APK),
                            splitCount = obj.optInt("splitCount", 1),
                            sizeBytes = obj.optLong("sizeBytes", 0L),
                            timestampMillis = obj.optLong("timestampMillis", System.currentTimeMillis()),
                            success = obj.optBoolean("success", true),
                            statusMessage = obj.optString("statusMessage", "")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun save(items: List<InstallHistoryItem>) {
        val array = JSONArray()
        items.take(100).forEach { item ->
            val obj = JSONObject()
                .put("id", item.id)
                .put("appName", item.appName)
                .put("packageName", item.packageName)
                .put("versionName", item.versionName)
                .put("versionCode", item.versionCode)
                .put("format", item.format.name)
                .put("splitCount", item.splitCount)
                .put("sizeBytes", item.sizeBytes)
                .put("timestampMillis", item.timestampMillis)
                .put("success", item.success)
                .put("statusMessage", item.statusMessage)
            array.put(obj)
        }
        runCatching { file.writeText(array.toString()) }
    }

    fun clear() {
        runCatching { if (file.exists()) file.delete() }
    }
}
