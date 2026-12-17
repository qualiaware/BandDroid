package dev.kb896.airgestures

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import java.net.HttpURLConnection
import java.net.URL

/**
 * BandDroid: releases come from GitHub (qualiaware/BandDroid), not GitLab or the 896 Store.
 *
 * Every two hours at most, ask GitHub for the newest release. If it is newer than
 * this build, say so once, in a notification that carries the release notes; the
 * app also shows it at the top of the screen. Both update through the 896 Store
 * when it's on the phone, else offer to get the store or the APK's permanent
 * address (the same one the site's button uses). Nothing is downloaded by the
 * app itself.
 *
 * A dev build compares by its base version: 0.3.9-dev is the work after 0.3.8,
 * so a 0.3.9 release does not nag it, and a 0.4.0 does.
 */
object UpdateCheck {
    private const val TAG = "BandDroidUpdate"
    private const val PREFS = "update_check"
    private const val CHANNEL = "updates"
    const val NOTIFICATION_ID = 4711
    const val EVERY_MS = 2L * 60 * 60 * 1000
    private const val API = "https://api.github.com/repos/qualiaware/BandDroid/releases/latest"
    /** Where releases before 0.11.1 had to put the APK; still used if a release has no .apk asset listed. */
    const val APK = "https://github.com/qualiaware/BandDroid/releases/latest/download/banddroid.apk"
    const val RELEASES = "https://github.com/qualiaware/BandDroid/releases"
    /** The 896 Store, and the site to get it from. */
    const val STORE = "dev.kb896.store"
    const val STORE_SITE = "https://store.896.ro/"

    data class Release(val tag: String, val notes: String, val apk: String? = null)

    /** BandDroid isn't in the 896 Store, so it never counts as installed for this app. */
    @Suppress("UNUSED_PARAMETER")
    fun storeInstalled(context: Context) = false

    /** The store's page for this app, starting the update; a store too old for the link just opens. Null without the store. */
    @Suppress("UNUSED_PARAMETER")
    fun inStore(context: Context): Intent? = null

    fun version(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"

    /** Check in the background if it's time; [then] runs on that thread once a newer release is known. */
    fun maybe(context: Context, then: (() -> Unit)? = null) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (now - prefs.getLong("last_check", 0L) < EVERY_MS) return
        prefs.edit().putLong("last_check", now).apply()
        Thread {
            val release = runCatching { fetch() }.onFailure { Log.w(TAG, "check failed: ${it.message}") }.getOrNull()
                ?: return@Thread
            if (!newer(release.tag, version(app))) return@Thread
            val told = prefs.getString("notified", "") == release.tag
            prefs.edit().putString("notified", release.tag).putString("notes", release.notes).putString("apk", release.apk).apply()
            if (!told && Notice.UPDATES.on(app)) notify(app, release)
            then?.invoke()
        }.start()
    }

    /** The release the check last found, while it's still newer than this build. */
    fun available(context: Context): Release? {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val tag = prefs.getString("notified", "").orEmpty()
        if (tag.isEmpty() || !newer(tag, version(context))) return null
        return Release(tag, prefs.getString("notes", "").orEmpty(), prefs.getString("apk", null))
    }

    /** The APK to download for the release the check last found: its own asset, else the old fixed name. */
    fun apkUrl(context: Context): String = available(context)?.apk ?: APK

    /**
     * The release's APK among its assets, whatever it's named (BandDroid-0.11.1.apk, banddroid.apk):
     * an .apk that isn't an unsigned build, preferring one named for the app. Null without one.
     */
    fun pickApk(assets: List<Pair<String, String>>): String? {
        val apks = assets.filter { (name, _) -> name.endsWith(".apk", ignoreCase = true) && !name.contains("unsigned", ignoreCase = true) }
        return (apks.firstOrNull { it.first.contains("banddroid", ignoreCase = true) } ?: apks.firstOrNull())?.second
    }

    private fun fetch(): Release? {
        val connection = URL(API).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 15_000
        connection.setRequestProperty("User-Agent", "banddroid")
        connection.setRequestProperty("Accept", "application/vnd.github+json")
        val body = connection.run {
            try {
                if (responseCode == 200) inputStream.bufferedReader().readText() else null
            } finally {
                disconnect()
            }
        } ?: return null
        val latest = org.json.JSONObject(body)
        val tag = latest.optString("tag_name").ifEmpty { return null }
        // The notes are the changelog, then an install section the app doesn't need.
        val assets = latest.optJSONArray("assets")
        val apk = pickApk((0 until (assets?.length() ?: 0)).map {
            val asset = assets!!.getJSONObject(it)
            asset.optString("name") to asset.optString("browser_download_url")
        }.filter { it.second.isNotEmpty() })
        return Release(tag, latest.optString("body").substringBefore("## Install").trim(), apk)
    }

    /** "v0.3.9" against "0.3.8" or "0.3.9-dev": numerically, by the base version. */
    fun newer(remoteTag: String, local: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val r = parts(remoteTag)
        val l = parts(local)
        for (i in 0 until maxOf(r.size, l.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = l.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    /** The release notes as plain text: the markdown that reads badly in a notification stripped. */
    fun plain(notes: String): String = notes
        .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
        .replace(Regex("`([^`]*)`"), "$1")
        .replace(Regex("^#+[ \\t]*", RegexOption.MULTILINE), "")
        .replace(Regex("^[ \\t]*[-*][ \\t]+", RegexOption.MULTILINE), "• ")
        .replace(Regex("\\[([^\\]]+)\\]\\([^)]*\\)"), "$1")
        // A bullet's wrapped lines join back into one, so its first line is the whole bullet
        // (the card and the collapsed notification show only that).
        .replace(Regex("\\n[ \\t]{2,}"), " ")
        .trim()

    private fun notify(context: Context, release: Release) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Updates", NotificationManager.IMPORTANCE_DEFAULT)
                .apply { description = "A new release of this app, once, with its notes." },
        )
        fun open(intent: Intent, code: Int): PendingIntent = PendingIntent.getActivity(
            context, code, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        fun open(url: String, code: Int) = open(Intent(Intent.ACTION_VIEW, Uri.parse(url)), code)

        val version = release.tag.removePrefix("v")
        val text = plain(release.notes).ifBlank { "Tap to update." }
        val notification = Notification.Builder(context, CHANNEL)
            .setContentTitle("BandDroid $version is out, you have ${version(context)}")
            .setContentText(text.lineSequence().firstOrNull().orEmpty())
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setSmallIcon(R.drawable.ic_hand)
            .setContentIntent(open(RELEASES, 2))
            .addAction(Notification.Action.Builder(null, "Update", open(release.apk ?: APK, 1)).build())
            .setAutoCancel(true)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
        Log.i(TAG, "told about ${release.tag}")
    }
}
