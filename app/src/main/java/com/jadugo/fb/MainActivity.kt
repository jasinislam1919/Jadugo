package com.jadugo.fb

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.UUID

class MainActivity : Activity() {
    private lateinit var rootContent: LinearLayout
    private lateinit var captionInput: EditText
    private lateinit var mediaLabel: TextView
    private lateinit var statusLabel: TextView
    private lateinit var accountSpinner: Spinner
    private lateinit var newProfileName: EditText
    private lateinit var platformSpinner: Spinner
    private lateinit var scheduleTimeLabel: TextView
    private lateinit var draftsContainer: LinearLayout

    private var mediaUri: Uri? = null
    private var mediaMime: String = ""
    private var selectedScheduleAt: Long = 0L
    private var profiles: MutableList<AccountProfile> = mutableListOf()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        profiles = AppStore.profiles(this)
        buildUi()
        refreshAccessibilityStatus()
        refreshDrafts()
        handleDraftIntent(intent)
        askNotificationPermissionIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleDraftIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        if (::statusLabel.isInitialized) refreshAccessibilityStatus()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.rgb(8, 13, 31))
            isFillViewport = true
        }
        rootContent = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(16), dp(16), dp(28))
        }
        scroll.addView(rootContent)
        setContentView(scroll)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(12))
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.jadugo_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        header.addView(logo, LinearLayout.LayoutParams(dp(68), dp(68)))
        val titleBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, 0, 0) }
        titleBox.addView(text("Jadugo FB", 25, Color.WHITE, true))
        titleBox.addView(text("Creator assistant • Draft • Schedule • Share", 12, Color.rgb(164, 184, 224)))
        header.addView(titleBox, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        rootContent.addView(header)

        statusLabel = text("Ready", 13, Color.rgb(174, 205, 255))
        card().addView(statusLabel)

        addMediaCard()
        addCaptionCard()
        addProfileCard()
        addScheduleCard()
        addHelperCard()
        addDraftsCard()
        addQueueBackupCard()

        rootContent.addView(text(
            "Important: Jadugo FB prepares content and opens Facebook/Facebook Lite for you. Choose Reel/Post and tap Publish yourself. Account entries are local labels; sign in to the matching account inside Facebook. No passwords are collected.",
            11,
            Color.rgb(145, 157, 184)
        ).apply { setPadding(dp(4), dp(8), dp(4), 0) })
    }

    private fun addMediaCard() {
        val box = card()
        box.addView(sectionTitle("1. Media for Reel / Post"))
        mediaLabel = text("No media selected", 13, Color.rgb(190, 202, 226))
        box.addView(mediaLabel)
        val row = horizontalRow()
        row.addView(actionButton("Choose video", false) { chooseMedia("video/*", REQ_VIDEO) }, weightedParams())
        row.addView(actionButton("Choose photo", false) { chooseMedia("image/*", REQ_IMAGE) }, weightedParams())
        box.addView(row)
        val shareRow = horizontalRow()
        shareRow.addView(actionButton("Prepare Reel", true) { shareCurrent(forReel = true) }, weightedParams())
        shareRow.addView(actionButton("Share media", false) { shareCurrent(forReel = false) }, weightedParams())
        box.addView(shareRow)
    }

    private fun addCaptionCard() {
        val box = card()
        box.addView(sectionTitle("2. Caption / Description"))
        captionInput = EditText(this).apply {
            hint = "Write your Reel or post caption…"
            setHintTextColor(Color.rgb(117, 132, 164))
            setTextColor(Color.WHITE)
            textSize = 14f
            minLines = 3
            maxLines = 8
            gravity = Gravity.TOP
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = rounded(Color.rgb(12, 19, 39), 10)
        }
        box.addView(captionInput, matchWrap())
        val row = horizontalRow()
        row.addView(actionButton("Save draft", false) { saveCurrentDraft() }, weightedParams())
        row.addView(actionButton("Copy caption", false) { copyCaption() }, weightedParams())
        box.addView(row)
    }

    private fun addProfileCard() {
        val box = card()
        box.addView(sectionTitle("3. Multi-account profiles"))
        box.addView(text("Choose a saved profile label and target app. Facebook login is managed by Facebook itself.", 11, Color.rgb(145, 157, 184)))
        accountSpinner = Spinner(this)
        box.addView(accountSpinner, matchWrap())
        val deleteRow = horizontalRow()
        deleteRow.addView(actionButton("Remove selected", false) { removeSelectedProfile() }, weightedParams())
        box.addView(deleteRow)

        newProfileName = EditText(this).apply {
            hint = "Profile label (e.g. Page Admin / Account 2)"
            setHintTextColor(Color.rgb(117, 132, 164))
            setTextColor(Color.WHITE)
            textSize = 13f
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = rounded(Color.rgb(12, 19, 39), 10)
        }
        box.addView(newProfileName, matchWrap())
        platformSpinner = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item, listOf("Facebook", "Facebook Lite"))
        }
        box.addView(platformSpinner, matchWrap())
        box.addView(actionButton("+ Add profile", true) { addProfile() })
        refreshProfileSpinner()
    }

    private fun addScheduleCard() {
        val box = card()
        box.addView(sectionTitle("4. Schedule by date & time"))
        scheduleTimeLabel = text("No schedule time selected", 13, Color.rgb(190, 202, 226))
        box.addView(scheduleTimeLabel)
        box.addView(actionButton("Choose date & time", false) { chooseScheduleTime() })
        box.addView(actionButton("Schedule reminder", true) { scheduleCurrentDraft() })
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarm = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!alarm.canScheduleExactAlarms()) {
                box.addView(actionButton("Allow exact-time reminders in Settings", false) { requestExactAlarmPermission() })
                box.addView(text("Without exact-alarm access, Android may deliver reminders a little later.", 10, Color.rgb(145, 157, 184)))
            }
        }
    }

    private fun addHelperCard() {
        val box = card()
        box.addView(sectionTitle("5. Facebook / FB Lite helper mode"))
        box.addView(text("Optional Accessibility helper only detects whether Facebook or Facebook Lite is in the foreground. It does not read screen text, click buttons, like, comment, follow, or publish automatically.", 11, Color.rgb(145, 157, 184)))
        box.addView(actionButton("Open Accessibility settings", false) {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        box.addView(actionButton("Open Facebook", false) { openFacebook(FACEBOOK_PACKAGE) })
        box.addView(actionButton("Open Facebook Lite", false) { openFacebook(FACEBOOK_LITE_PACKAGE) })
        box.addView(actionButton("Open legacy FBX control panel", true) {
            startActivity(Intent(this, LegacyAutomationActivity::class.java))
        })
    }

    private fun addDraftsCard() {
        val box = card()
        box.addView(sectionTitle("6. Saved drafts & scheduled reminders"))
        draftsContainer = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        box.addView(draftsContainer, matchWrap())
    }

    private fun addQueueBackupCard() {
        val box = card()
        box.addView(sectionTitle("7. Smart Queue • Backup & Safety"))
        val all = AppStore.drafts(this)
        val queued = all.count { it.scheduledAt > System.currentTimeMillis() }
        box.addView(text("Queue: $queued scheduled • ${all.size} saved drafts", 12, Color.rgb(190, 202, 226)))
        box.addView(text("Scheduled items remain reminders for you to review and publish. Jadugo FB does not silently publish.", 10, Color.rgb(145, 157, 184)))
        box.addView(actionButton("Refresh queue", false) {
            refreshDrafts()
            toast("Queue refreshed")
        })
        box.addView(actionButton("Export backup (profiles + drafts)", true) {
            try {
                val send = Intent(Intent.ACTION_SEND).apply {
                    type = "application/json"
                    putExtra(Intent.EXTRA_SUBJECT, "Jadugo FB backup")
                    putExtra(Intent.EXTRA_TEXT, AppStore.exportBackup(this@MainActivity))
                }
                startActivity(Intent.createChooser(send, "Save or send Jadugo FB backup"))
            } catch (_: Exception) { toast("Could not create backup") }
        })
        box.addView(actionButton("Emergency stop / open control panel", false) {
            startActivity(Intent(this, LegacyAutomationActivity::class.java))
            toast("Use the red Stop button in the FBX control panel to stop its active run")
        })
        box.addView(text("Backup contains local profile labels and draft metadata. Media files are not embedded; Android media permissions and original files remain on your device.", 10, Color.rgb(145, 157, 184)))
    }

    private fun card(): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(14))
            background = rounded(Color.rgb(20, 29, 54), 16)
        }
        rootContent.addView(box, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        })
        return box
    }

    private fun sectionTitle(value: String) = text(value, 16, Color.WHITE, true).apply { setPadding(0, 0, 0, dp(8)) }

    private fun text(value: String, size: Int, color: Int, bold: Boolean = false) = TextView(this).apply {
        text = value
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, Typeface.BOLD)
        setPadding(0, dp(3), 0, dp(3))
    }

    private fun actionButton(label: String, primary: Boolean, action: () -> Unit) = Button(this).apply {
        text = label
        isAllCaps = false
        textSize = 13f
        setTextColor(Color.WHITE)
        background = rounded(if (primary) Color.rgb(36, 101, 235) else Color.rgb(42, 56, 86), 10)
        setPadding(dp(8), dp(2), dp(8), dp(2))
        setOnClickListener { action() }
    }

    private fun horizontalRow() = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(0, dp(5), 0, dp(5))
    }

    private fun weightedParams() = LinearLayout.LayoutParams(0, dp(48), 1f).apply {
        marginEnd = dp(6)
    }

    private fun matchWrap() = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
        topMargin = dp(5)
        bottomMargin = dp(5)
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun chooseMedia(mime: String, requestCode: Int) {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = mime
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        }
        try {
            startActivityForResult(intent, requestCode)
        } catch (_: ActivityNotFoundException) {
            toast("No file picker found on this device")
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data?.data == null) return
        if (requestCode != REQ_VIDEO && requestCode != REQ_IMAGE) return
        mediaUri = data.data
        mediaMime = contentResolver.getType(mediaUri!!) ?: if (requestCode == REQ_VIDEO) "video/*" else "image/*"
        val readFlag = data.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
        try {
            contentResolver.takePersistableUriPermission(mediaUri!!, readFlag)
        } catch (_: Exception) {
            // Some document providers return a temporary URI grant only.
        }
        mediaLabel.text = "Selected: ${mediaUri?.lastPathSegment ?: "media"}\nType: $mediaMime"
        setStatus("Media selected. Add a caption, then share or schedule a reminder.")
    }

    private fun chooseScheduleTime() {
        val initial = Calendar.getInstance().apply { add(Calendar.HOUR_OF_DAY, 1) }
        DatePickerDialog(this, { _, year, month, day ->
            val date = Calendar.getInstance().apply {
                set(Calendar.YEAR, year)
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            TimePickerDialog(this, { _, hour, minute ->
                date.set(Calendar.HOUR_OF_DAY, hour)
                date.set(Calendar.MINUTE, minute)
                selectedScheduleAt = date.timeInMillis
                scheduleTimeLabel.text = "Scheduled for: ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(selectedScheduleAt))}"
            }, initial.get(Calendar.HOUR_OF_DAY), initial.get(Calendar.MINUTE), false).show()
        }, initial.get(Calendar.YEAR), initial.get(Calendar.MONTH), initial.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun selectedProfile(): AccountProfile? {
        if (profiles.isEmpty()) return null
        val position = accountSpinner.selectedItemPosition.coerceIn(0, profiles.lastIndex)
        return profiles[position]
    }

    private fun refreshProfileSpinner(selectId: String? = null) {
        if (!::accountSpinner.isInitialized) return
        profiles = AppStore.profiles(this)
        val labels = profiles.map { "${it.name}  ·  ${it.appLabel}" }
        accountSpinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        val wanted = profiles.indexOfFirst { it.id == selectId }
        if (wanted >= 0) accountSpinner.setSelection(wanted)
    }

    private fun addProfile() {
        val name = newProfileName.text.toString().trim()
        if (name.isBlank()) {
            toast("Enter a profile label first")
            return
        }
        val pkg = if (platformSpinner.selectedItemPosition == 1) FACEBOOK_LITE_PACKAGE else FACEBOOK_PACKAGE
        val profile = AccountProfile(name = name, appPackage = pkg)
        profiles.add(profile)
        AppStore.saveProfiles(this, profiles)
        newProfileName.setText("")
        refreshProfileSpinner(profile.id)
        setStatus("Profile saved: ${profile.name}")
    }

    private fun removeSelectedProfile() {
        val current = selectedProfile() ?: return
        if (profiles.size <= 1) {
            toast("Keep at least one profile")
            return
        }
        profiles.removeAll { it.id == current.id }
        AppStore.saveProfiles(this, profiles)
        refreshProfileSpinner()
        setStatus("Removed profile: ${current.name}")
    }

    private fun saveCurrentDraft() {
        val profile = selectedProfile() ?: run { toast("Add a profile first"); return }
        val draft = PublishDraft(
            caption = captionInput.text.toString(),
            mediaUri = mediaUri?.toString().orEmpty(),
            mimeType = mediaMime.ifBlank { "text/plain" },
            profileId = profile.id
        )
        if (draft.caption.isBlank() && draft.mediaUri.isBlank()) {
            toast("Choose media or write a caption first")
            return
        }
        AppStore.saveDraft(this, draft)
        refreshDrafts()
        setStatus("Draft saved on this device")
    }

    private fun scheduleCurrentDraft() {
        val profile = selectedProfile() ?: run { toast("Add a profile first"); return }
        if (selectedScheduleAt <= System.currentTimeMillis()) {
            toast("Choose a future date and time")
            return
        }
        if (captionInput.text.isNullOrBlank() && mediaUri == null) {
            toast("Choose media or write a caption first")
            return
        }
        val draft = PublishDraft(
            caption = captionInput.text.toString(),
            mediaUri = mediaUri?.toString().orEmpty(),
            mimeType = mediaMime.ifBlank { "text/plain" },
            profileId = profile.id,
            scheduledAt = selectedScheduleAt
        )
        AppStore.saveDraft(this, draft)
        val exact = DraftScheduler.schedule(this, draft)
        refreshDrafts()
        selectedScheduleAt = 0L
        scheduleTimeLabel.text = "No schedule time selected"
        setStatus(if (exact) "Exact reminder scheduled. You will confirm publishing in Facebook." else "Reminder scheduled; Android may deliver it slightly later.")
    }

    private fun shareCurrent(forReel: Boolean) {
        val profile = selectedProfile() ?: run { toast("Add a profile first"); return }
        shareDraft(
            PublishDraft(
                caption = captionInput.text.toString(),
                mediaUri = mediaUri?.toString().orEmpty(),
                mimeType = mediaMime.ifBlank { "text/plain" },
                profileId = profile.id
            ),
            forReel
        )
    }

    private fun shareDraft(draft: PublishDraft, forReel: Boolean = false) {
        val profile = profiles.firstOrNull { it.id == draft.profileId } ?: selectedProfile()
        if (profile == null) {
            toast("No account profile is available")
            return
        }
        val uri = draft.mediaUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        val mime = draft.mimeType.ifBlank { "text/plain" }
        if (forReel && (uri == null || !mime.startsWith("video/"))) {
            toast("Choose a video first to prepare a Reel")
            return
        }
        val share = Intent(Intent.ACTION_SEND).apply {
            type = if (uri == null) "text/plain" else mime
            if (draft.caption.isNotBlank()) putExtra(Intent.EXTRA_TEXT, draft.caption)
            if (uri != null) {
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newUri(contentResolver, "Jadugo FB media", uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        }
        try {
            val targeted = Intent(share).setPackage(profile.appPackage)
            if (targeted.resolveActivity(packageManager) != null) {
                startActivity(targeted)
                setStatus("Opened ${profile.appLabel}. Review the content and publish manually.")
            } else {
                startActivity(Intent.createChooser(share, "Share with ${profile.appLabel} or another app"))
                setStatus("Choose Facebook/Facebook Lite in the Android share sheet.")
            }
        } catch (_: ActivityNotFoundException) {
            try {
                startActivity(Intent.createChooser(share, "Share with Facebook"))
            } catch (_: Exception) {
                toast("No compatible sharing app was found")
            }
        } catch (e: SecurityException) {
            toast("Facebook could not access this media. Select it again and retry.")
        }
    }

    private fun copyCaption() {
        val value = captionInput.text.toString()
        if (value.isBlank()) {
            toast("Caption is empty")
            return
        }
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("Jadugo FB caption", value))
        toast("Caption copied")
    }

    private fun refreshDrafts() {
        if (!::draftsContainer.isInitialized) return
        draftsContainer.removeAllViews()
        val items = AppStore.drafts(this).sortedByDescending { it.createdAt }.take(12)
        if (items.isEmpty()) {
            draftsContainer.addView(text("No drafts yet. Save content or schedule a reminder above.", 12, Color.rgb(145, 157, 184)))
            return
        }
        items.forEach { draft ->
            val profileName = profiles.firstOrNull { it.id == draft.profileId }?.name ?: "Saved profile"
            val details = if (draft.scheduledAt > 0L) {
                "Reminder: ${DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(draft.scheduledAt))}"
            } else "Saved draft"
            val caption = draft.caption.ifBlank { "Media draft" }.take(72)
            val group = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(9), dp(8), dp(9), dp(8))
                background = rounded(Color.rgb(12, 19, 39), 9)
            }
            group.addView(text(caption, 12, Color.WHITE, true))
            group.addView(text("$profileName • $details", 10, Color.rgb(145, 157, 184)))
            val row = horizontalRow()
            row.addView(actionButton("Load / Share", false) {
                loadDraftToEditor(draft)
                shareDraft(draft, forReel = draft.mimeType.startsWith("video/"))
            }, weightedParams())
            row.addView(actionButton("Delete", false) {
                if (draft.scheduledAt > 0L) DraftScheduler.cancel(this, draft.id)
                AppStore.deleteDraft(this, draft.id)
                refreshDrafts()
                setStatus("Draft deleted")
            }, weightedParams())
            group.addView(row)
            draftsContainer.addView(group, matchWrap())
        }
    }

    private fun loadDraftToEditor(draft: PublishDraft) {
        captionInput.setText(draft.caption)
        mediaUri = draft.mediaUri.takeIf { it.isNotBlank() }?.let { Uri.parse(it) }
        mediaMime = draft.mimeType
        mediaLabel.text = if (mediaUri == null) "No media attached" else "Selected: ${mediaUri?.lastPathSegment ?: "saved media"}\nType: $mediaMime"
        refreshProfileSpinner(draft.profileId)
        setStatus("Draft loaded into editor")
    }

    private fun handleDraftIntent(intent: Intent?) {
        val id = intent?.getStringExtra(ScheduleReceiver.EXTRA_DRAFT_ID) ?: return
        val draft = AppStore.draft(this, id) ?: return
        loadDraftToEditor(draft)
        setStatus("Scheduled draft is ready. Review it and tap Share when ready.")
    }

    private fun refreshAccessibilityStatus() {
        if (!::statusLabel.isInitialized) return
        val component = android.content.ComponentName(this, FacebookAccessibilityService::class.java).flattenToString()
        val enabled = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?.split(':')?.any { it.equals(component, ignoreCase = true) } == true
        val last = getSharedPreferences("jadugo_fb_store", MODE_PRIVATE).getString("last_facebook_app", "")
        val lastLabel = when (last) {
            FACEBOOK_PACKAGE -> "Facebook"
            FACEBOOK_LITE_PACKAGE -> "Facebook Lite"
            else -> "not detected yet"
        }
        statusLabel.text = "Accessibility helper: ${if (enabled) "ON" else "OFF"} • Last detected: $lastLabel"
    }

    private fun requestExactAlarmPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:$packageName")))
            } catch (_: Exception) {
                startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
            }
        }
    }

    private fun askNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
        }
    }

    private fun openFacebook(packageName: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch == null) toast(if (packageName == FACEBOOK_LITE_PACKAGE) "Facebook Lite is not installed" else "Facebook is not installed")
        else startActivity(launch)
    }

    private fun setStatus(message: String) {
        if (::statusLabel.isInitialized) {
            statusLabel.text = message
        }
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    companion object {
        private const val REQ_VIDEO = 2201
        private const val REQ_IMAGE = 2202
        private const val REQ_NOTIFICATIONS = 2203
    }
}