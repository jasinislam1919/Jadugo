package com.jadugo.fb

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class AccountProfile(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val appPackage: String
) {
    val appLabel: String
        get() = if (appPackage == FACEBOOK_LITE_PACKAGE) "Facebook Lite" else "Facebook"
}

data class PublishDraft(
    val id: String = UUID.randomUUID().toString(),
    val caption: String,
    val mediaUri: String,
    val mimeType: String,
    val profileId: String,
    val scheduledAt: Long = 0L,
    val createdAt: Long = System.currentTimeMillis()
)

const val FACEBOOK_PACKAGE = "com.facebook.katana"
const val FACEBOOK_LITE_PACKAGE = "com.facebook.lite"

object AppStore {
    private const val PREFS = "jadugo_fb_store"
    private const val PROFILES = "profiles"
    private const val DRAFTS = "drafts"

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun profiles(context: Context): MutableList<AccountProfile> {
        val raw = prefs(context).getString(PROFILES, null)
        if (raw.isNullOrBlank()) {
            val defaults = mutableListOf(
                AccountProfile(name = "Facebook • Primary", appPackage = FACEBOOK_PACKAGE),
                AccountProfile(name = "Facebook Lite • Primary", appPackage = FACEBOOK_LITE_PACKAGE)
            )
            saveProfiles(context, defaults)
            return defaults
        }
        return try {
            val array = JSONArray(raw)
            MutableList(array.length()) { i ->
                val item = array.getJSONObject(i)
                AccountProfile(
                    id = item.optString("id", UUID.randomUUID().toString()),
                    name = item.optString("name", "My profile"),
                    appPackage = item.optString("appPackage", FACEBOOK_PACKAGE)
                )
            }
        } catch (_: Exception) {
            mutableListOf(AccountProfile(name = "Facebook • Primary", appPackage = FACEBOOK_PACKAGE))
        }
    }

    fun saveProfiles(context: Context, profiles: List<AccountProfile>) {
        val array = JSONArray()
        profiles.forEach { profile ->
            array.put(JSONObject().put("id", profile.id).put("name", profile.name).put("appPackage", profile.appPackage))
        }
        prefs(context).edit().putString(PROFILES, array.toString()).apply()
    }

    fun drafts(context: Context): MutableList<PublishDraft> {
        val raw = prefs(context).getString(DRAFTS, "[]") ?: "[]"
        return try {
            val array = JSONArray(raw)
            MutableList(array.length()) { i -> fromJson(array.getJSONObject(i)) }
        } catch (_: Exception) {
            mutableListOf()
        }
    }

    fun draft(context: Context, id: String): PublishDraft? = drafts(context).firstOrNull { it.id == id }

    fun saveDraft(context: Context, draft: PublishDraft) {
        val all = drafts(context)
        val index = all.indexOfFirst { it.id == draft.id }
        if (index >= 0) all[index] = draft else all.add(draft)
        // Keep local storage bounded and predictable.
        val trimmed = all.sortedByDescending { it.createdAt }.take(100)
        val array = JSONArray()
        trimmed.forEach { array.put(toJson(it)) }
        prefs(context).edit().putString(DRAFTS, array.toString()).apply()
    }


    fun exportBackup(context: Context): String {
        val profileArray = JSONArray()
        profiles(context).forEach { profile ->
            profileArray.put(JSONObject().put("id", profile.id).put("name", profile.name).put("appPackage", profile.appPackage))
        }
        val draftArray = JSONArray()
        drafts(context).forEach { draft -> draftArray.put(toJson(draft)) }
        return JSONObject()
            .put("format", "jadugo-fb-backup")
            .put("version", 1)
            .put("exportedAt", System.currentTimeMillis())
            .put("profiles", profileArray)
            .put("drafts", draftArray)
            .toString(2)
    }

    fun importBackup(context: Context, raw: String): Boolean = try {
        val root = JSONObject(raw)
        require(root.optString("format") == "jadugo-fb-backup")
        val profileArray = root.optJSONArray("profiles") ?: JSONArray()
        val importedProfiles = MutableList(profileArray.length()) { i ->
            val item = profileArray.getJSONObject(i)
            AccountProfile(
                id = item.optString("id", UUID.randomUUID().toString()),
                name = item.optString("name", "Imported profile"),
                appPackage = item.optString("appPackage", FACEBOOK_PACKAGE)
            )
        }
        if (importedProfiles.isNotEmpty()) saveProfiles(context, importedProfiles)
        val draftArray = root.optJSONArray("drafts") ?: JSONArray()
        for (i in 0 until draftArray.length()) {
            val item = draftArray.getJSONObject(i)
            saveDraft(context, fromJson(item))
        }
        true
    } catch (_: Exception) { false }

    fun deleteDraft(context: Context, id: String) {
        val array = JSONArray()
        drafts(context).filterNot { it.id == id }.forEach { array.put(toJson(it)) }
        prefs(context).edit().putString(DRAFTS, array.toString()).apply()
    }

    fun scheduledDrafts(context: Context): List<PublishDraft> =
        drafts(context).filter { it.scheduledAt > System.currentTimeMillis() }

    private fun toJson(draft: PublishDraft) = JSONObject()
        .put("id", draft.id)
        .put("caption", draft.caption)
        .put("mediaUri", draft.mediaUri)
        .put("mimeType", draft.mimeType)
        .put("profileId", draft.profileId)
        .put("scheduledAt", draft.scheduledAt)
        .put("createdAt", draft.createdAt)

    private fun fromJson(item: JSONObject) = PublishDraft(
        id = item.optString("id", UUID.randomUUID().toString()),
        caption = item.optString("caption", ""),
        mediaUri = item.optString("mediaUri", ""),
        mimeType = item.optString("mimeType", "text/plain"),
        profileId = item.optString("profileId", ""),
        scheduledAt = item.optLong("scheduledAt", 0L),
        createdAt = item.optLong("createdAt", System.currentTimeMillis())
    )
}