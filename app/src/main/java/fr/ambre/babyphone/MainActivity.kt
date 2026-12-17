package fr.ambre.babyphone

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import android.text.InputType
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private var permissionRequestHandled = false

    private lateinit var pinSetupPanel: View
    private lateinit var mainPanel: View
    private lateinit var pinInput: EditText
    private lateinit var pinConfirmInput: EditText
    private lateinit var pinSaveButton: Button
    private lateinit var pinCancelButton: Button
    private lateinit var pinSetupTitle: TextView
    private lateinit var autoAnswerSwitch: androidx.appcompat.widget.SwitchCompat
    private lateinit var approvedOnlyRadio: android.widget.RadioButton
    private lateinit var everyoneRadio: android.widget.RadioButton
    private lateinit var nextSpkSwitch: androidx.appcompat.widget.SwitchCompat
    private lateinit var approvedListContainer: LinearLayout
    private lateinit var approvedListEmpty: TextView
    private lateinit var numberInput: EditText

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
        nextSpkSwitch = findViewById(R.id.switch_nextspk)
        approvedListContainer = findViewById(R.id.approved_list_container)
        approvedListEmpty = findViewById(R.id.approved_list_empty)
        numberInput = findViewById(R.id.number_input)

        pinInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
        pinConfirmInput.inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD

        requestPermissions()

        pinSaveButton.setOnClickListener { savePin() }
        pinCancelButton.setOnClickListener { showMainScreen() }

        autoAnswerSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setAutoAnswerEnabled(this, checked)
        }
        approvedOnlyRadio.setOnClickListener { setAnswerMode(false) }
        everyoneRadio.setOnClickListener { setAnswerMode(true) }
        nextSpkSwitch.setOnCheckedChangeListener { _, checked ->
            Prefs.setSpeakerForNextCall(this, checked)
        }

        findViewById<Button>(R.id.add_number_button).setOnClickListener { addNumberFromInput() }

        showAppropriateScreen()
    }

    override fun onResume() {
        super.onResume()
        refreshApprovedList()
        loadSettingsIntoUi()
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.main_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.change_pin -> {
                showPinChangeScreen()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }

    private fun requestPermissions() {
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
        if (requestCode != PERMISSION_REQUEST_CODE || permissionRequestHandled) return
        permissionRequestHandled = true

        if (grantResults.any { it != PackageManager.PERMISSION_GRANTED }) {
            AlertDialog.Builder(this)
                .setTitle(R.string.permissions_needed)
                .setMessage(R.string.permissions_restricted_message)
                .setPositiveButton(R.string.retry) { _, _ -> requestPermissions() }
                .setNegativeButton(R.string.close) { _, _ -> finish() }
                .setCancelable(false)
                .show()
        }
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
        autoAnswerSwitch.isChecked = Prefs.autoAnswerEnabled(this)
        nextSpkSwitch.isChecked = Prefs.speakerForNextCall(this)
        if (Prefs.answerAllCallers(this)) {
            everyoneRadio.isChecked = true
        } else {
            approvedOnlyRadio.isChecked = true
        }
    }

    private fun setAnswerMode(all: Boolean) {
        Prefs.setAnswerAllCallers(this, all)
        if (all) {
            everyoneRadio.isChecked = true
        } else {
            approvedOnlyRadio.isChecked = true
        }
    }

    private fun addNumberFromInput() {
        val number = normalizeNumber(numberInput.text.toString())
        if (number.isEmpty()) {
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
        private val REQUIRED_PERMISSIONS = arrayOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.ANSWER_PHONE_CALLS,
            Manifest.permission.RECEIVE_SMS,
            Manifest.permission.SEND_SMS
        )
        private const val PERMISSION_REQUEST_CODE = 1
        private const val MIN_PIN_LENGTH = 4
    }
}
