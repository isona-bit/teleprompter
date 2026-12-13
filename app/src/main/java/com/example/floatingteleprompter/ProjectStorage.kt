package com.example.floatingteleprompter

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class PrompterProject(
    val id: String,
    val title: String,
    val script: String,
    val updatedAt: Long
)

object ProjectStorage {
    private const val PREFS_NAME = "prompter_projects_db"
    private const val KEY_PROJECTS = "projects_json"

    fun getAllProjects(context: Context): List<PrompterProject> {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_PROJECTS, "[]") ?: "[]"
        val list = mutableListOf<PrompterProject>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                list.add(
                    PrompterProject(
                        id = obj.optString("id"),
                        title = obj.optString("title", "제목 없음"),
                        script = obj.optString("script", ""),
                        updatedAt = obj.optLong("updatedAt", 0L)
                    )
                )
            }
        } catch (_: Exception) {
        }
        return list.sortedByDescending { it.updatedAt }
    }

    fun saveProject(context: Context, projectId: String?, title: String, script: String): PrompterProject {
        val cleanTitle = title.trim().ifBlank { "제목 없는 프로젝트" }
        val id = projectId?.takeIf { it.isNotBlank() } ?: "proj_${System.currentTimeMillis()}"
        val now = System.currentTimeMillis()
        val saved = PrompterProject(id = id, title = cleanTitle, script = script, updatedAt = now)

        val current = getAllProjects(context).filterNot { it.id == id }.toMutableList()
        current.add(0, saved)
        persistList(context, current)
        return saved
    }

    fun deleteProject(context: Context, projectId: String) {
        val current = getAllProjects(context).filterNot { it.id == projectId }
        persistList(context, current)
    }

    private fun persistList(context: Context, items: List<PrompterProject>) {
        val arr = JSONArray()
        for (item in items) {
            val obj = JSONObject().apply {
                put("id", item.id)
                put("title", item.title)
                put("script", item.script)
                put("updatedAt", item.updatedAt)
            }
            arr.put(obj)
        }
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs.edit().putString(KEY_PROJECTS, arr.toString()).apply()
    }
}
