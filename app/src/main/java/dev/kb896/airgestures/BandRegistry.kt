package dev.kb896.airgestures

import android.content.Context
import org.json.JSONObject
import java.io.File

/**
 * BandDroid: every band this phone has known, in or out of a slot. A band's entry
 * (`files/bands/<id>/`) keeps a copy of its owner key and band.json, plus what was last seen of
 * it: name, address, wrist, battery, when. Bands in a slot are refreshed as they connect;
 * forgetting a band keeps its entry, so it can come back ([restore]) without a new claim.
 */
object BandRegistry {
    data class Entry(
        val id: String,
        val name: String,
        val address: String?,
        val wrist: String?,
        val battery: Int?,
        val lastSeen: Long,
    )

    private fun root(context: Context) = File(context.filesDir, "bands").apply { mkdirs() }

    private fun id(name: String?, address: String?) =
        (address ?: name ?: "band").replace(Regex("[^A-Za-z0-9]"), "").ifEmpty { "band" }

    /** The entry for the band now in [slot], if it has a key. */
    fun idOf(context: Context, slot: Int): String? {
        if (!Identity.keyFile(context, slot).exists()) return null
        return id(Identity.bandName(context, slot), Bands.address(context, slot))
    }

    /**
     * Copy [slot]'s band into its entry, with what's known now. [seen]: it's connected right now
     * (last seen moves to now).
     */
    @Synchronized
    fun remember(context: Context, slot: Int, seen: Boolean) {
        val key = Identity.keyFile(context, slot).takeIf { it.exists() } ?: return
        val id = idOf(context, slot) ?: return
        val dir = File(root(context), id).apply { mkdirs() }
        key.copyTo(File(dir, "owner.key"), overwrite = true)
        Identity.bandFile(context, slot).takeIf { it.exists() }?.copyTo(File(dir, "band.json"), overwrite = true)
        val old = read(dir)
        val state = BandService.stateOf(slot).value
        val meta = JSONObject()
            .put("name", Identity.bandName(context, slot) ?: old?.name ?: "Band")
            .put("address", Bands.address(context, slot) ?: old?.address)
            .put("wrist", Bands.wrist(context, slot) ?: old?.wrist)
            .put("battery", state.battery ?: old?.battery)
            .put("lastSeen", if (seen) System.currentTimeMillis() else old?.lastSeen ?: 0L)
        File(dir, "meta.json").writeText(meta.toString())
    }

    /** Every band known, the most recently seen first. */
    fun all(context: Context): List<Entry> =
        root(context).listFiles().orEmpty().filter { it.isDirectory }.mapNotNull(::read).sortedByDescending { it.lastSeen }

    /** Known bands not in a slot now. */
    fun stored(context: Context): List<Entry> {
        val inUse = Bands.slots(context).mapNotNull { idOf(context, it) }.toSet()
        return all(context).filter { it.id !in inUse }
    }

    private fun read(dir: File): Entry? = runCatching {
        if (!File(dir, "owner.key").exists()) return null
        val meta = JSONObject(File(dir, "meta.json").readText())
        Entry(
            dir.name,
            meta.optString("name").ifEmpty { "Band" },
            meta.optString("address").ifEmpty { null },
            meta.optString("wrist").ifEmpty { null },
            if (meta.isNull("battery")) null else meta.optInt("battery"),
            meta.optLong("lastSeen"),
        )
    }.getOrNull()

    /**
     * Put a known band in [slot] (empty, or just freed): its key and band.json, so it connects
     * as before. If the phone's Bluetooth pairing was removed, it needs pairing mode once.
     */
    @Synchronized
    fun restore(context: Context, id: String, slot: Int): Boolean {
        val dir = File(root(context), id)
        val key = File(dir, "owner.key").takeIf { it.exists() } ?: return false
        key.copyTo(Identity.keyFile(context, slot), overwrite = true)
        Identity.pendingFile(context, slot).delete()
        File(dir, "band.json").takeIf { it.exists() }?.copyTo(Identity.bandFile(context, slot), overwrite = true)
        Prefs(context, slot).bandAddress = read(dir)?.address
        return true
    }

    /** Forget a stored band on this phone for good. */
    fun delete(context: Context, id: String) {
        File(root(context), id).deleteRecursively()
    }
}
