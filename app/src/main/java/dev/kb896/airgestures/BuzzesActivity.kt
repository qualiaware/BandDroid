package dev.kb896.airgestures

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast

/**
 * BandDroid: Buzzes. What the band plays for notifications (a default, and per app) and for a
 * ringing call, and the patterns you make yourself. Picking one plays it on the band.
 */
class BuzzesActivity : Screen() {
    private lateinit var switches: LinearLayout
    private lateinit var everyApp: LinearLayout
    private lateinit var calls: LinearLayout
    private lateinit var apps: LinearLayout
    private lateinit var yours: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        switches = list()
        everyApp = column()
        calls = column()
        apps = list()
        yours = list()
        show(pageColumn().apply {
            addView(card(null, switches))
            addView(card("Every app", everyApp))
            addView(card("Phone calls", calls))
            addView(card("Apps", apps))
            addView(card("Your buzzes", yours))
        }, title = "Buzzes")
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun render() {
        // BandDroid 0.11: the two switches that were in Setup.
        val prefs = Prefs(this)
        switches.removeAllViews()
        switches.addView(toggleRow("Band vibration", "The band's buzzes for the app's own feedback", prefs.bandVibration) { on ->
            prefs.bandVibration = on
            BandService.instance?.setBandVibration(on)
            render()
        })
        switches.addView(toggleRow("Notifications", "Buzz for new phone notifications; needs notification access", prefs.notificationVibration) { on ->
            prefs.notificationVibration = on
            render()
        })
        everyApp.removeAllViews()
        everyApp.addView(navRow(R.drawable.ic_bell, "Default", detail = Buzz.label(this, Buzz.defaultChoice(this))) {
            pick("Every app", Buzz.defaultChoice(this), withDefault = false, withPhone = true) {
                Buzz.setDefaultChoice(this, it)
                render()
            }
        })
        if (!prefs.notificationVibration) everyApp.addView(note("Notifications is off above, so these don't play."))

        calls.removeAllViews()
        calls.addView(navRow(R.drawable.ic_phone, "While ringing", detail = Buzz.label(this, Buzz.callChoice(this))) {
            pick("While ringing", Buzz.callChoice(this), withDefault = false, withPhone = false) {
                Buzz.setCallChoice(this, it)
                render()
            }
        })
        calls.addView(note("Repeats until you answer. Needs Setup's Phone calls step."))

        apps.removeAllViews()
        val choices = Buzz.appChoices(this)
        val listed = (choices.keys + Buzz.seen(this).entries.sortedByDescending { it.value }.map { it.key })
            .distinct().filter { it != packageName && installed(it) }
        if (listed.isEmpty()) apps.addView(note("Apps show up here once they've sent a notification. Or add one."))
        for (app in listed) apps.addView(appRow(app, choices[app] ?: Buzz.DEFAULT))
        apps.addView(navRow(R.drawable.ic_plus, "Add app") { addApp() })

        yours.removeAllViews()
        for (pattern in Buzz.custom(this)) {
            yours.addView(navRow(R.drawable.ic_activity, pattern.name, detail = describe(pattern)) {
                startActivity(Intent(this, BuzzEditorActivity::class.java).putExtra(BuzzEditorActivity.EXTRA_ID, pattern.id))
            })
        }
        yours.addView(navRow(R.drawable.ic_plus, "New buzz") { open<BuzzEditorActivity>() })
    }

    private fun installed(app: String) = runCatching { packageManager.getApplicationInfo(app, 0) }.isSuccess

    private fun appRow(app: String, choice: String) = row(gap = 12f).apply {
        minimumHeight = dpi(54f)
        setPadding(0, dpi(8f), 0, dpi(8f))
        val info = packageManager.getApplicationInfo(app, 0)
        addView(ImageView(context).apply {
            setImageDrawable(packageManager.getApplicationIcon(info))
            layoutParams = LinearLayout.LayoutParams(dpi(34f), dpi(34f))
        })
        val name = packageManager.getApplicationLabel(info).toString()
        addView(Cb.text(context, 16f, color = Cb.INK_900).apply {
            text = name
            isSingleLine = true
            ellipsize = android.text.TextUtils.TruncateAt.END
        }, weighted())
        addView(Cb.text(context, 14f, color = if (choice == Buzz.DEFAULT) Cb.INK_400 else Cb.INK_500).apply {
            text = if (choice == Buzz.DEFAULT) "Default" else Buzz.label(context, choice)
        })
        addView(icon(R.drawable.ic_chevron_right, 16f, Cb.INK_400))
        isClickable = true
        background = ripple()
        setOnClickListener {
            pick(name, choice, withDefault = true, withPhone = true) {
                Buzz.setAppChoice(context, app, it)
                render()
            }
        }
    }

    /** The picker: Default (for an app), Same as phone, Off, the built-in patterns, yours. Picking one plays it. */
    private fun pick(title: String, current: String, withDefault: Boolean, withPhone: Boolean, chosen: (String) -> Unit) {
        val ids = buildList {
            if (withDefault) add(Buzz.DEFAULT)
            if (withPhone) add(Buzz.PHONE)
            add(Buzz.OFF)
            Buzz.all(this@BuzzesActivity).forEach { add(it.id) }
        }
        val options = ids.map { id ->
            val pattern = Buzz.pattern(this, id)
            Option(
                label = Buzz.label(this, id),
                selected = id == current,
                iconRes = when (id) {
                    Buzz.OFF -> R.drawable.ic_bell_off
                    Buzz.PHONE -> R.drawable.ic_phone
                    Buzz.DEFAULT -> R.drawable.ic_bell
                    else -> R.drawable.ic_activity
                },
                detail = pattern?.let(::describe),
            )
        }
        choose(title, options, heading = "Buzz") { index ->
            val id = ids[index]
            chosen(id)
            Buzz.pattern(this, id)?.let(::preview)
        }
    }

    private fun preview(pattern: Buzz.Pattern) {
        if (BandService.instance?.previewBuzz(pattern) != true) {
            Toast.makeText(this, "Connect the band to feel it", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addApp() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val found = packageManager.queryIntentActivities(launcher, PackageManager.MATCH_ALL)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != packageName }
            .sortedBy { packageManager.getApplicationLabel(it).toString().lowercase() }
        val options = found.map { Option(packageManager.getApplicationLabel(it).toString(), false, image = packageManager.getApplicationIcon(it)) }
        choose("Add an app", options, heading = "Buzzes") { index ->
            val app = found[index].packageName
            Buzz.noteSeen(this, app)
            render()
        }
    }

    companion object {
        /** "2 pulses · 0.4 s". */
        fun describe(pattern: Buzz.Pattern): String {
            val n = pattern.pulses.size
            return "$n ${if (n == 1) "pulse" else "pulses"} · %.1f s".format(pattern.lengthMs / 1000.0)
        }
    }
}
