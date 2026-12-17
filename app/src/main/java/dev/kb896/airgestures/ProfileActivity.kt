package dev.kb896.airgestures

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.ImageView
import android.widget.LinearLayout

/**
 * One profile's settings (Gestures › Profile settings): its name, the apps that switch to it (and
 * the phone being locked), sending everything to automation, and deleting it. Its gestures are on
 * the Gestures tab.
 */
class ProfileActivity : GestureScreen() {
    private lateinit var profileId: String
    private lateinit var apps: LinearLayout
    private lateinit var automation: LinearLayout
    private lateinit var actions: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profileId = intent.getStringExtra(EXTRA_PROFILE) ?: Profiles.load(this).picked
        apps = list()
        automation = column()
        actions = column()
        show(pageColumn().apply {
            addView(card("Switches here when you open", apps))
            addView(note("Next and Previous profile don't switch away while one of these is open."))
            addView(card("Automation", automation))
            addView(actions)
        }, title = Profiles.load(this).profile(profileId)?.name ?: "Profile")
        titleButton(R.drawable.ic_pencil, "Rename") { rename() }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    private fun rename() {
        val name = Profiles.load(this).profile(profileId)?.name ?: return
        ask("Rename", name, "Save") { new ->
            Profiles.update(applicationContext) { it.renamed(profileId, new) }
            BandService.instance?.remap()
            render()
        }
    }

    override fun render() {
        val list = Profiles.load(this)
        val profile = list.profile(profileId) ?: return finish()
        titleView?.text = profile.name

        apps.removeAllViews()
        val mine = list.apps.filterValues { it == profileId }.keys.sortedBy { appName(it).lowercase() }
        for (pkg in mine) apps.addView(appRow(pkg))
        apps.addView(navRow(R.drawable.ic_plus, "Add app") {
            pickApp("Add an app", exclude = mine.toSet()) { pkg ->
                // An app belongs to one profile: this moves it from another.
                Profiles.update(applicationContext) { it.assigned(pkg, profileId) }
                BandService.instance?.remap()
            }
        })
        // BandDroid: this profile while the phone is locked (it moves here from another profile).
        if (Profiles.LOCKED !in mine) apps.addView(row(gap = 12f).apply {
            minimumHeight = dpi(54f)
            setPadding(0, dpi(6f), 0, dpi(6f))
            addView(leadIcon(R.drawable.ic_lock))
            addView(column(gap = 2f).apply {
                addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = "Add Phone locked" })
                addView(Cb.text(context, 13f, color = Cb.INK_500).apply { text = "Use this profile while the phone is locked" })
            }, weighted())
            isClickable = true
            background = ripple()
            setOnClickListener {
                Profiles.update(applicationContext) { it.assigned(Profiles.LOCKED, profileId) }
                BandService.instance?.remap()
                render()
            }
        })

        automation.removeAllViews()
        automation.addView(toggleRow("Send everything to automation", "Tasker gets each gesture, dial, drag and drawing", profile.sendAll) { on ->
            Profiles.update(applicationContext) { it.withSendAll(profileId, on) }
            BandService.instance?.remap()
            if (on) automationGuide(firstTime = true)
        })

        actions.removeAllViews()
        if (list.profiles.size > 1) {
            actions.addView(pill("Delete profile") {
                confirm(
                    "Delete ${profile.name}?",
                    "Its gestures are gone, and its apps go back to the profile you pick.",
                    "Delete",
                ) {
                    Profiles.update(applicationContext) { it.deleted(profileId) }
                    BandService.instance?.remap()
                    finish()
                }
            }.first.apply { setTextColor(Cb.STOP_TEXT) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        }
    }

    /** An app that switches here (or the phone being locked), with × to take it off. */
    private fun appRow(pkg: String) = row(gap = 12f).apply {
        minimumHeight = dpi(54f)
        setPadding(0, dpi(6f), 0, dpi(6f))
        if (pkg == Profiles.LOCKED) addView(leadIcon(R.drawable.ic_lock)) else addView(ImageView(context).apply {
            runCatching { setImageDrawable(packageManager.getApplicationIcon(pkg)) }
            layoutParams = LinearLayout.LayoutParams(dpi(34f), dpi(34f))
        })
        addView(Cb.text(context, 16f, color = Cb.INK_900).apply { text = appName(pkg) }, weighted())
        addView(iconButton(R.drawable.ic_x, "Remove ${appName(pkg)}", filled = false) {
            Profiles.update(applicationContext) { it.unassigned(pkg) }
            BandService.instance?.remap()
            render()
        })
    }

    companion object {
        const val EXTRA_PROFILE = "profile"

        fun open(context: Context, profile: String) =
            context.startActivity(Intent(context, ProfileActivity::class.java).putExtra(EXTRA_PROFILE, profile))
    }
}
