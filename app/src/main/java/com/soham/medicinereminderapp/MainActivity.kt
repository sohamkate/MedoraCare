
package com.soham.medicinereminderapp

import android.Manifest
import android.app.AlarmManager
import android.content.Intent
import android.content.pm.PackageManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.soham.medicinereminderapp.data.AppDatabase
import com.soham.medicinereminderapp.data.Medicine
import com.soham.medicinereminderapp.data.MedicineDao
import com.soham.medicinereminderapp.reminder.AdherenceWorkScheduler
import com.soham.medicinereminderapp.reminder.LowStockWorkScheduler
import com.soham.medicinereminderapp.reminder.ReminderScheduler
import com.soham.medicinereminderapp.repository.MedicineRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: MedicineAdapter
    private lateinit var repository: MedicineRepository
    private lateinit var medicineDao: MedicineDao
    private lateinit var bottomNavigation: BottomNavigationView

    companion object {
        private const val PREFS_NAME = "medora_alarm_preferences"
        private const val KEY_SETUP_COMPLETED = "first_launch_setup_completed"

        const val KEY_RINGTONE_URI = "selected_alarm_ringtone_uri"
    }

    private val alarmPreferences by lazy {
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
    }

    // Step 1: Request notification permission.
    private val notificationPermissionLauncher =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->

            if (granted) {
                LowStockWorkScheduler.checkNow(this)
            } else {
                Toast.makeText(
                    this,
                    getString(R.string.notifications_disabled),
                    Toast.LENGTH_LONG
                ).show()
            }

            // Continue setup even if permission is denied.
            showExactAlarmSetup()
        }

    // Step 2: Return from exact-alarm settings.
    private val exactAlarmSettingsLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) {
            checkExactAlarmAccess()
            showRingtoneSetup()
        }

    // Step 3: Open Android's ringtone picker.
    private val ringtonePickerLauncher =
        registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->

            if (result.resultCode == RESULT_OK) {

                val selectedUri: Uri? =
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        result.data?.getParcelableExtra(
                            RingtoneManager.EXTRA_RINGTONE_PICKED_URI,
                            Uri::class.java
                        )
                    } else {
                        @Suppress("DEPRECATION")
                        result.data?.getParcelableExtra(
                            RingtoneManager.EXTRA_RINGTONE_PICKED_URI
                        )
                    }

                if (selectedUri != null) {
                    alarmPreferences.edit()
                        .putString(
                            KEY_RINGTONE_URI,
                            selectedUri.toString()
                        )
                        .apply()
                }
            }

            // Do not repeatedly show onboarding if the picker is cancelled.
            completeFirstLaunchSetup()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        // Open the AI assistant from the dashboard card.
        findViewById<View>(R.id.cardAskAi).setOnClickListener {
            openAiAssistant()
        }

        // Open the AI assistant from the floating button.
        findViewById<FloatingActionButton>(R.id.fabAskAi).setOnClickListener {
            openAiAssistant()
        }

        val tvGreeting = findViewById<TextView>(R.id.tvGreeting)
        val tvEmptyMessage = findViewById<TextView>(R.id.tvEmptyMessage)
        val btnAddMedicine = findViewById<Button>(R.id.btnAddMedicine)
        val rvMedicines = findViewById<RecyclerView>(R.id.rvMedicines)
        val layoutEmptyState = findViewById<View>(R.id.layoutEmptyState)

        setupLanguageSpinner()

        medicineDao = AppDatabase.getDatabase(
            applicationContext
        ).medicineDao()

        repository = MedicineRepository(medicineDao)

        setupBottomNavigation()

        tvGreeting.text = getGreeting()

        // Start first-launch setup only once.
        startFirstLaunchSetup()

        LowStockWorkScheduler.schedulePeriodic(this)
        LowStockWorkScheduler.checkNow(this)

        AdherenceWorkScheduler.schedule(applicationContext)

        adapter = MedicineAdapter(

            onEditClick = { medicine ->
                val intent = Intent(
                    this,
                    AddMedicineActivity::class.java
                ).apply {
                    putExtra("medicineId", medicine.id)
                }

                startActivity(intent)
            },

            onDeleteClick = { medicine ->
                deleteMedicine(medicine)
            },

            onDoseAction = { doseLog, taken ->
                lifecycleScope.launch {
                    try {
                        withContext(Dispatchers.IO) {
                            if (taken) {
                                repository.markDoseAsTaken(
                                    doseLog.id,
                                    System.currentTimeMillis()
                                )
                            } else {
                                repository.markDoseAsNotTaken(
                                    doseLog.id
                                )
                            }
                        }

                        if (taken) {
                            LowStockWorkScheduler.checkNow(
                                this@MainActivity
                            )
                        }

                        Toast.makeText(
                            this@MainActivity,
                            getString(
                                if (taken) {
                                    R.string.dose_marked_taken
                                } else {
                                    R.string.dose_marked_not_taken
                                }
                            ),
                            Toast.LENGTH_SHORT
                        ).show()

                    } catch (e: Exception) {
                        Toast.makeText(
                            this@MainActivity,
                            getString(
                                R.string.could_not_update_dose,
                                e.message ?: ""
                            ),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },

            onRefillClick = { medicine ->
                val intent = Intent(
                    this,
                    RefillMedicineActivity::class.java
                ).apply {
                    putExtra("medicineId", medicine.id)
                }

                startActivity(intent)
            },

            // Enable or disable all reminders for this medicine.
            onMedicineEnabledChanged = { medicine, enabled ->
                updateMedicineEnabledState(medicine, enabled)
            }
        )

        rvMedicines.layoutManager = LinearLayoutManager(this)
        rvMedicines.adapter = adapter
        rvMedicines.isNestedScrollingEnabled = false

        btnAddMedicine.setOnClickListener {
            startActivity(
                Intent(
                    this,
                    AddMedicineActivity::class.java
                )
            )
        }

        observeMedicines(
            layoutEmptyState,
            tvEmptyMessage
        )

        observeTodayDoseLogs()
    }

    // ----------------------------------------------------
    // ENABLE / DISABLE MEDICINE REMINDERS
    // ----------------------------------------------------

    private fun updateMedicineEnabledState(
        medicine: Medicine,
        enabled: Boolean
    ) {
        lifecycleScope.launch {
            try {
                // Save the medicine-level switch state in Room.
                val updatedRows = withContext(Dispatchers.IO) {
                    medicineDao.setMedicineEnabled(
                        medicine.id,
                        enabled
                    )
                }

                if (updatedRows == 0) {
                    Toast.makeText(
                        this@MainActivity,
                        "Could not update medicine status.",
                        Toast.LENGTH_LONG
                    ).show()
                    return@launch
                }

                if (!enabled) {
                    // Cancel every reminder and snooze for this medicine.
                    ReminderScheduler.cancelMedicineReminders(
                        this@MainActivity,
                        medicine.id
                    )

                    Toast.makeText(
                        this@MainActivity,
                        "Medicine reminders paused.",
                        Toast.LENGTH_SHORT
                    ).show()

                } else {
                    // Load the latest medicine and its reminder times.
                    val medicineWithTimes = withContext(Dispatchers.IO) {
                        repository.getMedicineWithTimes(medicine.id)
                    }

                    if (medicineWithTimes == null) {
                        Toast.makeText(
                            this@MainActivity,
                            "Medicine not found.",
                            Toast.LENGTH_LONG
                        ).show()
                        return@launch
                    }

                    // Schedule only reminder times that are individually enabled.
                    medicineWithTimes.reminderTimes
                        .filter { reminderTime -> reminderTime.isEnabled }
                        .forEach { reminderTime ->

                            ReminderScheduler.scheduleReminder(
                                this@MainActivity,
                                reminderTime,
                                medicineWithTimes.medicine.name,
                                medicineWithTimes.medicine.dosage
                            )
                        }

                    Toast.makeText(
                        this@MainActivity,
                        "Medicine reminders enabled.",
                        Toast.LENGTH_SHORT
                    ).show()
                }

            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    "Could not update medicine reminders: " +
                            (e.message ?: "Unknown error"),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ----------------------------------------------------
    // FIRST-LAUNCH SETUP
    // ----------------------------------------------------

    private fun startFirstLaunchSetup() {
        if (
            alarmPreferences.getBoolean(
                KEY_SETUP_COMPLETED,
                false
            )
        ) {
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = Manifest.permission.POST_NOTIFICATIONS

            if (
                ContextCompat.checkSelfPermission(
                    this,
                    permission
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(permission)
                return
            }
        }

        showExactAlarmSetup()
    }

    private fun showExactAlarmSetup() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager =
                getSystemService(AlarmManager::class.java)

            if (!alarmManager.canScheduleExactAlarms()) {
                AlertDialog.Builder(this)
                    .setTitle("Enable exact alarms")
                    .setMessage(
                        "Medora Care uses exact alarms to remind " +
                                "you to take your medicine at the " +
                                "scheduled time. Please allow exact " +
                                "alarms in the next screen."
                    )
                    .setPositiveButton("Open settings") { _, _ ->
                        try {
                            val intent = Intent(
                                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                                Uri.parse("package:$packageName")
                            )

                            exactAlarmSettingsLauncher.launch(intent)

                        } catch (e: Exception) {
                            Toast.makeText(
                                this,
                                "Unable to open exact-alarm settings.",
                                Toast.LENGTH_LONG
                            ).show()

                            showRingtoneSetup()
                        }
                    }
                    .setNegativeButton("Skip for now") { _, _ ->
                        showRingtoneSetup()
                    }
                    .setOnCancelListener {
                        showRingtoneSetup()
                    }
                    .show()

                return
            }
        }

        showRingtoneSetup()
    }

    private fun checkExactAlarmAccess() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val alarmManager =
                getSystemService(AlarmManager::class.java)

            if (!alarmManager.canScheduleExactAlarms()) {
                Toast.makeText(
                    this,
                    "Exact alarms are not enabled. " +
                            "Medicine reminders may not be exact.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    private fun showRingtoneSetup() {
        if (
            alarmPreferences.getBoolean(
                KEY_SETUP_COMPLETED,
                false
            )
        ) {
            return
        }

        AlertDialog.Builder(this)
            .setTitle("Choose your medicine alarm")
            .setMessage(
                "Choose an alarm ringtone so you can hear " +
                        "your medicine reminders. You can also " +
                        "skip this step and use the default alarm sound."
            )
            .setPositiveButton("Choose ringtone") { _, _ ->
                openRingtonePicker()
            }
            .setNegativeButton("Skip for now") { _, _ ->
                completeFirstLaunchSetup()
            }
            .setOnCancelListener {
                completeFirstLaunchSetup()
            }
            .show()
    }

    private fun openRingtonePicker() {
        try {
            val currentUri = alarmPreferences.getString(
                KEY_RINGTONE_URI,
                null
            )

            val intent = Intent(
                RingtoneManager.ACTION_RINGTONE_PICKER
            ).apply {
                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TYPE,
                    RingtoneManager.TYPE_ALARM
                )

                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_TITLE,
                    "Select medicine alarm ringtone"
                )

                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT,
                    true
                )

                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT,
                    false
                )

                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI,
                    RingtoneManager.getDefaultUri(
                        RingtoneManager.TYPE_ALARM
                    )
                )

                putExtra(
                    RingtoneManager.EXTRA_RINGTONE_EXISTING_URI,
                    currentUri?.let { Uri.parse(it) }
                        ?: RingtoneManager.getDefaultUri(
                            RingtoneManager.TYPE_ALARM
                        )
                )
            }

            ringtonePickerLauncher.launch(intent)

        } catch (e: Exception) {
            Toast.makeText(
                this,
                "Unable to open ringtone picker. " +
                        "The default alarm sound will be used.",
                Toast.LENGTH_LONG
            ).show()

            completeFirstLaunchSetup()
        }
    }

    private fun completeFirstLaunchSetup() {
        alarmPreferences.edit()
            .putBoolean(KEY_SETUP_COMPLETED, true)
            .apply()
    }

    // ----------------------------------------------------
    // AI ASSISTANT
    // ----------------------------------------------------

    private fun openAiAssistant() {
        startActivity(
            Intent(
                this,
                AiAssistantActivity::class.java
            )
        )
    }

    // ----------------------------------------------------
    // BOTTOM NAVIGATION
    // ----------------------------------------------------

    private fun setupBottomNavigation() {
        bottomNavigation =
            findViewById(R.id.bottomNavigation)

        // Preserve the original navigation icon images.
        bottomNavigation.itemIconTintList = null

        bottomNavigation.selectedItemId = R.id.nav_home

        bottomNavigation.setOnItemSelectedListener { item ->
            when (item.itemId) {
                R.id.nav_home -> true

                R.id.nav_history -> {
                    navigateTo(HistoryActivity::class.java)
                    true
                }

                R.id.nav_analytics -> {
                    navigateTo(
                        AdherenceAnalyticsActivity::class.java
                    )
                    true
                }

                else -> false
            }
        }
    }

    private fun navigateTo(destination: Class<*>) {
        if (destination == this::class.java) return

        val intent = Intent(
            this,
            destination
        ).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP
        }

        startActivity(intent)
    }

    // ----------------------------------------------------
    // LANGUAGE SELECTION
    // ----------------------------------------------------

    private fun setupLanguageSpinner() {
        val spinnerLanguage =
            findViewById<Spinner>(R.id.spinnerLanguage)

        val languageAdapter =
            ArrayAdapter.createFromResource(
                this,
                R.array.app_languages,
                R.layout.item_language_selected
            )

        languageAdapter.setDropDownViewResource(
            android.R.layout.simple_spinner_dropdown_item
        )

        spinnerLanguage.adapter = languageAdapter

        val currentLanguage = AppCompatDelegate
            .getApplicationLocales()
            .get(0)?.language ?: "en"

        spinnerLanguage.setSelection(
            if (currentLanguage == "hi") 1 else 0,
            false
        )

        spinnerLanguage.onItemSelectedListener =
            object : AdapterView.OnItemSelectedListener {

                override fun onItemSelected(
                    parent: AdapterView<*>?,
                    view: View?,
                    position: Int,
                    id: Long
                ) {
                    val selectedLanguage =
                        when (position) {
                            0 -> "en"
                            1 -> "hi"
                            else -> return
                        }

                    val activeLanguage = AppCompatDelegate
                        .getApplicationLocales()
                        .get(0)?.language ?: "en"

                    if (selectedLanguage != activeLanguage) {
                        AppCompatDelegate.setApplicationLocales(
                            LocaleListCompat.forLanguageTags(
                                selectedLanguage
                            )
                        )
                    }
                }

                override fun onNothingSelected(
                    parent: AdapterView<*>?
                ) = Unit
            }
    }

    override fun onResume() {
        super.onResume()
        LowStockWorkScheduler.checkNow(this)
    }

    // ----------------------------------------------------
    // OBSERVE MEDICINES
    // ----------------------------------------------------

    private fun observeMedicines(
        emptyState: View,
        emptyMessage: TextView
    ) {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.getMedicinesWithTimes()
                    .collect { medicines ->

                        adapter.submitList(medicines)

                        val isEmpty = medicines.isEmpty()

                        emptyState.visibility =
                            if (isEmpty) {
                                View.VISIBLE
                            } else {
                                View.GONE
                            }

                        emptyMessage.text =
                            if (isEmpty) {
                                getString(
                                    R.string.no_medicines_added_yet_tap_add_medicine_to_get_started
                                )
                            } else {
                                getString(
                                    R.string.your_medicines_will_appear_here
                                )
                            }
                    }
            }
        }
    }

    // ----------------------------------------------------
    // OBSERVE TODAY'S DOSE LOGS
    // ----------------------------------------------------

    private fun observeTodayDoseLogs() {
        val calendar = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        val startOfDay = calendar.timeInMillis

        calendar.add(Calendar.DAY_OF_YEAR, 1)

        val endOfDay = calendar.timeInMillis

        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                repository.getDoseLogsForDay(
                    startOfDay,
                    endOfDay
                ).collect { logs ->
                    adapter.submitTodayDoseLogs(logs)
                }
            }
        }
    }

    // ----------------------------------------------------
    // DELETE MEDICINE
    // ----------------------------------------------------

    private fun deleteMedicine(medicine: Medicine) {
        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    val medicineWithTimes =
                        repository.getMedicineWithTimes(medicine.id)

                    medicineWithTimes?.reminderTimes
                        ?.forEach { reminderTime ->

                            ReminderScheduler.cancelReminder(
                                this@MainActivity,
                                reminderTime.id
                            )

                            ReminderScheduler.cancelSnooze(
                                this@MainActivity,
                                reminderTime.id
                            )
                        }

                    repository.deleteMedicine(medicine)
                }

                LowStockWorkScheduler.checkNow(
                    this@MainActivity
                )

                Toast.makeText(
                    this@MainActivity,
                    getString(R.string.medicine_deleted),
                    Toast.LENGTH_SHORT
                ).show()

            } catch (e: Exception) {
                Toast.makeText(
                    this@MainActivity,
                    getString(
                        R.string.could_not_delete_medicine,
                        e.message ?: ""
                    ),
                    Toast.LENGTH_LONG
                ).show()
            }
        }
    }

    // ----------------------------------------------------
    // GREETING
    // ----------------------------------------------------

    private fun getGreeting(): String {
        val hour = Calendar.getInstance()
            .get(Calendar.HOUR_OF_DAY)

        return when (hour) {
            in 5..11 -> getString(R.string.greeting_morning)
            in 12..16 -> getString(R.string.greeting_afternoon)
            in 17..20 -> getString(R.string.greeting_evening)
            else -> getString(R.string.greeting_hello)
        }
    }
}
