package fr.ambre.babyphone

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.ContactsContract
import android.text.InputType
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SwitchCompat
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat

class MainActivity : AppCompatActivity() {

    private var permissionRequestHandled = false
    private var pendingContactsAction: (() -> Unit)? = null
    private var suppressUiUpdates = false

    private val prefsListener =
        android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
            onPrefsChanged()
        }

    private lateinit var pinSetupPanel: View
    private lateinit var mainPanel: View
    private lateinit var pinInput: EditText
    private lateinit var pinConfirmInput: EditText
    private lateinit var pinSaveButton: Button
    private lateinit var pinCancelButton: Button
    private lateinit var pinSetupTitle: TextView
    private lateinit var autoAnswerSwitch: SwitchCompat
    private lateinit var approvedOnlyRadio: RadioButton
    private lateinit var everyoneRadio: RadioButton
    private lateinit var contactsRadio: RadioButton
    private lateinit var starredRadio: RadioButton
    private lateinit var busyAnswerSwitch: SwitchCompat
    private lateinit var companionSwitch: SwitchCompat
    private lateinit var a11ySwitch: SwitchCompat
    private lateinit var nextSpkSwitch: SwitchCompat
    private lateinit var approvedListContainer: LinearLayout
    private lateinit var approvedListEmpty: TextView
    private lateinit var numberInput: EditText
    private lateinit var pickContactLauncher: ActivityResultLauncher<Intent>
    private lateinit var roleLauncher: ActivityResultLauncher<Intent>
    private lateinit var diagLog: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        pinSetupPanel = findViewById(R.id.pin_setup_panel)
        mainPanel = findViewById(R.id.main_panel)
        pinInput = findViewById(R.id.pin_input)
        pinConfirmInput = findViewById(R.id.pin_confirm_input)
        pinSaveButton = findViewById(R.id.pin_save_button)
        pinCancelButton = findViewById(R.id.pin_cancel_button)
        pinSetupTitle = findViewById(R.id.pin_setup_title)
        autoAnswerSwitch = findViewById(R.id.switch_autoanswer)
        approvedOnlyRadio = findViewById(R.id.radio_approved_only)
        everyoneRadio = findViewById(R.id.radio_everyone)
        contactsRadio = findViewById(R.id.radio_contacts)
        starredRadio = findViewById(R.id.radio_starred)
        busyAnswerSwitch = findViewById(R.id.switch_busy_answer)
        companionSwitch = findViewById(R.id.switch_companion)
        a11ySwitch = findViewById(R.id.switch_a11y)
        nextSpkSwitch = findViewById(R.id.switch_nextspk)
        approvedListContainer = findViewById(R.id.approved_list_container)
        approvedListEmpty = findViewById(R.id.approved_list_empty)
        numberInput = findViewById(R.id.number_input)

        pinInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        pinConfirmInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD

        pickContactLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                handlePickedContact(result.data?.data)
            }
        }

        roleLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            val held = companionRoleHeld()
            suppressUiUpdates = true
            companionSwitch.isChecked = held
            suppressUiUpdates = false
            if (held) {
                Diagnostics.log("COMPANION role granted")
                Toast.makeText(this, R.string.companion_role_granted, Toast.LENGTH_SHORT).show()
            } else {
                Diagnostics.log("COMPANION role denied")
                Toast.makeText(this, R.string.companion_role_denied, Toast.LENGTH_LONG).show()
            }
        }

        requestCorePermissions()

        pinSaveButton.setOnClickListener { savePin() }
        pinCancelButton.setOnClickListener { showMainScreen() }

        autoAnswerSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressUiUpdates) return@setOnCheckedChangeListener
            Prefs.setAutoAnswerEnabled(this, checked)
        }
        approvedOnlyRadio.setOnClickListener { setAnswerMode(Prefs.MODE_APPROVED) }
        everyoneRadio.setOnClickListener { setAnswerMode(Prefs.MODE_ALL) }
        contactsRadio.setOnClickListener {
            withContactsPermission { setAnswerMode(Prefs.MODE_CONTACTS) }
        }
        starredRadio.setOnClickListener {
            withContactsPermission { setAnswerMode(Prefs.MODE_STARRED) }
        }
        busyAnswerSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressUiUpdates) return@setOnCheckedChangeListener
            Prefs.setAnswerNewCallWhenBusy(this, checked)
        }
        a11ySwitch.isChecked = a11yServiceEnabled()
        a11ySwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressUiUpdates) return@setOnCheckedChangeListener
            if (checked && !a11yServiceEnabled()) {
                Toast.makeText(this, R.string.a11y_enable_instructions, Toast.LENGTH_LONG).show()
                startActivity(Intent(android.provider.Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            suppressUiUpdates = true
            a11ySwitch.isChecked = a11yServiceEnabled()
            suppressUiUpdates = false
        }
        companionSwitch.isChecked = companionRoleHeld()
        companionSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressUiUpdates) return@setOnCheckedChangeListener
            if (checked) {
                requestCompanionRole()
            } else {
                Toast.makeText(this, R.string.companion_disable_hint, Toast.LENGTH_LONG).show()
                suppressUiUpdates = true
                companionSwitch.isChecked = companionRoleHeld()
                suppressUiUpdates = false
            }
        }
        nextSpkSwitch.setOnCheckedChangeListener { _, checked ->
            if (suppressUiUpdates) return@setOnCheckedChangeListener
            Prefs.setSpeakerForNextCall(this, checked)
        }

        findViewById<Button>(R.id.add_number_button).setOnClickListener { addNumberFromInput() }
        findViewById<Button>(R.id.pick_contact_button).setOnClickListener {
            withContactsPermission { launchContactPicker() }
        }

        buildCommandsList()
        setupDiagnostics()
        showAppropriateScreen()

        if (!Prefs.languageChosen(this)) {
            showLanguageDialog()
        }
    }

    private fun setupDiagnostics() {
        diagLog = findViewById(R.id.diag_log)
        refreshDiagnostics()
        findViewById<Button>(R.id.diag_copy_button).setOnClickListener {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(
                ClipData.newPlainText(
                    "Ambre audio diagnostics",
                    Diagnostics.snapshot().joinToString(separator = "\n")
                )
            )
            Toast.makeText(this, R.string.diag_copied, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onStart() {
        super.onStart()
        Prefs.sharedPrefs(this).registerOnSharedPreferenceChangeListener(prefsListener)
    }

    override fun onStop() {
        Prefs.sharedPrefs(this).unregisterOnSharedPreferenceChangeListener(prefsListener)
        super.onStop()
    }

    private fun onPrefsChanged() {
        runOnUiThread {
            if (mainPanel.visibility == View.VISIBLE) {
                loadSettingsIntoUi()
                refreshApprovedList()
            }
        }
    }

    private fun buildCommandsList() {
        val container = findViewById<LinearLayout>(R.id.commands_container)
        val commands = listOf(
            getString(R.string.cmd_name_help) to getString(R.string.cmd_desc_help),
            getString(R.string.cmd_name_spk) to getString(R.string.cmd_desc_spk),
            getString(R.string.cmd_name_nextspk) to getString(R.string.cmd_desc_nextspk),
            getString(R.string.cmd_name_add) to getString(R.string.cmd_desc_add),
            getString(R.string.cmd_name_remove) to getString(R.string.cmd_desc_remove),
            getString(R.string.cmd_name_list) to getString(R.string.cmd_desc_list),
            getString(R.string.cmd_name_status) to getString(R.string.cmd_desc_status),
            getString(R.string.cmd_name_autoanswer) to getString(R.string.cmd_desc_autoanswer)
        )
        commands.forEach { (name, desc) ->
            val row = layoutInflater.inflate(R.layout.command_row, container, false)
            row.findViewById<TextView>(R.id.command_name).text = name
            row.findViewById<TextView>(R.id.command_desc).text = desc
            container.addView(row)
        }
    }

    private fun showLanguageDialog() {
        val choices = arrayOf(
            getString(R.string.language_system),
            getString(R.string.language_french),
            getString(R.string.language_english)
        )
        AlertDialog.Builder(this)
            .setTitle(R.string.language_title)
            .setItems(choices) { _, which ->
                val locales = when (which) {
                    1 -> LocaleListCompat.forLanguageTags("fr")
                    2 -> LocaleListCompat.forLanguageTags("en")
                    else -> LocaleListCompat.getEmptyLocaleList()
                }
                AppCompatDelegate.setApplicationLocales(locales)
                Prefs.setLanguageChosen(this, true)
            }
            .setCancelable(false)
            .show()
    }

    override fun onResume() {
        super.onResume()
        refreshApprovedList()
        loadSettingsIntoUi()
        if (::diagLog.isInitialized) {
            refreshDiagnostics()
        }
    }

    private fun refreshDiagnostics() {
        diagLog.text = Diagnostics.snapshot().reversed().joinToString(separator = "\n")
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.language -> {
                showLanguageDialog()
                true
            }
            R.id.change_pin -> {
                showPinChangeScreen()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun requestCorePermissions() {
        val needed = REQUIRED_PERMISSIONS.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (needed.isNotEmpty()) {
            ActivityCompat.requestPermissions(this, needed.toTypedArray(), PERMISSION_REQUEST_CODE)
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            PERMISSION_REQUEST_CODE -> {
                if (permissionRequestHandled) return
                permissionRequestHandled = true

                if (grantResults.any { it != PackageManager.PERMISSION_GRANTED }) {
                    AlertDialog.Builder(this)
                        .setTitle(R.string.permissions_needed)
                        .setMessage(R.string.permissions_restricted_message)
                        .setPositiveButton(R.string.retry) { _, _ -> requestCorePermissions() }
                        .setNegativeButton(R.string.close) { _, _ -> finish() }
                        .setCancelable(false)
                        .show()
                }
            }
            CONTACTS_REQUEST_CODE -> {
                val action = pendingContactsAction
                pendingContactsAction = null
                val granted = grantResults.isNotEmpty() &&
                    grantResults.all { it == PackageManager.PERMISSION_GRANTED }
                if (granted) {
                    action?.invoke()
                } else {
                    Toast.makeText(
                        this,
                        R.string.contacts_permission_denied,
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun hasContactsPermission(): Boolean =
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

    private fun withContactsPermission(action: () -> Unit) {
        if (hasContactsPermission()) {
            action()
            return
        }
        pendingContactsAction = action
        ActivityCompat.requestPermissions(
            this,
            arrayOf(Manifest.permission.READ_CONTACTS),
            CONTACTS_REQUEST_CODE
        )
    }

    private fun a11yServiceEnabled(): Boolean {
        val manager = getSystemService(Context.ACCESSIBILITY_SERVICE)
            as android.view.accessibility.AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_GENERIC
        ).any {
            it.resolveInfo.serviceInfo.packageName == packageName
        }
    }

    private fun companionRoleHeld(): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        val roleManager = getSystemService(RoleManager::class.java) ?: return false
        return roleManager.isRoleHeld(COMPANION_ROLE)
    }

    private fun requestCompanionRole() {
        if (Build.VERSION.SDK_INT < 29) {
            Toast.makeText(this, R.string.companion_role_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        val roleManager = getSystemService(RoleManager::class.java)
        if (roleManager == null || !roleManager.isRoleAvailable(COMPANION_ROLE)) {
            Toast.makeText(this, R.string.companion_role_unavailable, Toast.LENGTH_LONG).show()
            return
        }
        val intent = roleManager.createRequestRoleIntent(COMPANION_ROLE)
        roleLauncher.launch(intent)
    }

    private fun launchContactPicker() {
        val intent = Intent(
            Intent.ACTION_PICK,
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI
        )
        pickContactLauncher.launch(intent)
    }

    private fun handlePickedContact(uri: Uri?) {
        if (uri == null) return
        var picked: String? = null
        contentResolver.query(
            uri,
            arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
            null,
            null,
            null
        )?.use { cursor: Cursor ->
            if (cursor.moveToFirst()) {
                picked = cursor.getString(0)
            }
        }
        val number = picked?.trim().orEmpty()
        if (number.none { it.isDigit() }) {
            Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show()
            return
        }
        Prefs.addApprovedNumber(this, number)
        refreshApprovedList()
        Toast.makeText(this, R.string.sms_added_short, Toast.LENGTH_SHORT).show()
    }

    private fun showAppropriateScreen() {
        if (Prefs.isPinSet(this)) {
            showMainScreen()
        } else {
            showPinSetupScreen()
        }
    }

    private fun showPinSetupScreen() {
        mainPanel.visibility = View.GONE
        pinSetupPanel.visibility = View.VISIBLE
        pinSetupTitle.setText(R.string.pin_setup_title)
        pinCancelButton.visibility = View.GONE
        pinInput.setText("")
        pinConfirmInput.setText("")
    }

    private fun showPinChangeScreen() {
        mainPanel.visibility = View.GONE
        pinSetupPanel.visibility = View.VISIBLE
        pinSetupTitle.setText(R.string.pin_change_title)
        pinCancelButton.visibility = View.VISIBLE
        pinInput.setText("")
        pinConfirmInput.setText("")
    }

    private fun showMainScreen() {
        pinSetupPanel.visibility = View.GONE
        mainPanel.visibility = View.VISIBLE
        refreshApprovedList()
        loadSettingsIntoUi()
    }

    private fun savePin() {
        val pin = pinInput.text.toString()
        val confirm = pinConfirmInput.text.toString()

        if (pin.length < MIN_PIN_LENGTH) {
            Toast.makeText(this, R.string.pin_too_short, Toast.LENGTH_SHORT).show()
            return
        }
        if (pin != confirm) {
            Toast.makeText(this, R.string.pin_mismatch, Toast.LENGTH_SHORT).show()
            return
        }

        Prefs.setPin(this, pin)
        Toast.makeText(this, R.string.pin_saved, Toast.LENGTH_SHORT).show()
        showMainScreen()
    }

    private fun loadSettingsIntoUi() {
        suppressUiUpdates = true
        autoAnswerSwitch.isChecked = Prefs.autoAnswerEnabled(this)
        busyAnswerSwitch.isChecked = Prefs.answerNewCallWhenBusy(this)
        nextSpkSwitch.isChecked = Prefs.speakerForNextCall(this)
        approvedOnlyRadio.isChecked = Prefs.answerMode(this) == Prefs.MODE_APPROVED
        everyoneRadio.isChecked = Prefs.answerMode(this) == Prefs.MODE_ALL
        contactsRadio.isChecked = Prefs.answerMode(this) == Prefs.MODE_CONTACTS
        starredRadio.isChecked = Prefs.answerMode(this) == Prefs.MODE_STARRED
        companionSwitch.isChecked = companionRoleHeld()
        a11ySwitch.isChecked = a11yServiceEnabled()
        suppressUiUpdates = false
    }

    private fun setAnswerMode(mode: String) {
        Prefs.setAnswerMode(this, mode)
        loadSettingsIntoUi()
    }

    private fun addNumberFromInput() {
        val number = numberInput.text.toString().trim()
        if (number.none { it.isDigit() }) {
            Toast.makeText(this, R.string.invalid_number, Toast.LENGTH_SHORT).show()
            return
        }
        Prefs.addApprovedNumber(this, number)
        numberInput.setText("")
        refreshApprovedList()
    }

    private fun refreshApprovedList() {
        approvedListContainer.removeAllViews()
        val numbers = Prefs.approvedNumbers(this).sorted()

        approvedListEmpty.visibility = if (numbers.isEmpty()) View.VISIBLE else View.GONE

        numbers.forEach { number ->
            val row = layoutInflater.inflate(R.layout.approved_number_row, approvedListContainer, false)
            row.findViewById<TextView>(R.id.number_text).text = number
            row.findViewById<Button>(R.id.remove_button).setOnClickListener {
                Prefs.removeApprovedNumber(this, number)
                refreshApprovedList()
            }
            approvedListContainer.addView(row)
        }
    }

    companion object {
        private const val COMPANION_ROLE = "android.app.role.call_companion"

        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.READ_CALL_LOG,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS
        )
        private const val PERMISSION_REQUEST_CODE = 1
        private const val CONTACTS_REQUEST_CODE = 2
        private const val MIN_PIN_LENGTH = 4
    }
}
