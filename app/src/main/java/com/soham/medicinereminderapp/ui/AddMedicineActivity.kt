package com.soham.medicinereminderapp

import android.Manifest
import android.annotation.SuppressLint
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.RadioGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.lifecycleScope
import com.soham.medicinereminderapp.data.AppDatabase
import com.soham.medicinereminderapp.data.Medicine
import com.soham.medicinereminderapp.data.MedicineScheduledDate
import com.soham.medicinereminderapp.data.MedicineTime
import com.soham.medicinereminderapp.reminder.LowStockWorkScheduler
import com.soham.medicinereminderapp.reminder.MedicineSchedule
import com.soham.medicinereminderapp.reminder.ReminderScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class AddMedicineActivity : AppCompatActivity() {

    private lateinit var etMedicineName: EditText
    private lateinit var etDosage: EditText
    private lateinit var etMedicineNotes: EditText
    private lateinit var etInitialStock: EditText
    private lateinit var etUnitsPerDose: EditText
    private lateinit var etStockUnit: EditText

    private lateinit var layoutSelectedTimes: LinearLayout
    private lateinit var tvSelectedDates: TextView
    private lateinit var ivMedicinePreview: ImageView

    private lateinit var btnSaveMedicine: Button
    private lateinit var btnAddTime: Button
    private lateinit var btnCaptureMedicine: Button
    private lateinit var btnStartDate: Button
    private lateinit var btnEndDate: Button
    private lateinit var btnAddSelectedDate: Button
    private lateinit var rgScheduleType: RadioGroup

    private val dao by lazy {
        AppDatabase.getDatabase(applicationContext).medicineDao()
    }

    private data class ReminderTime(
        val hour: Int,
        val minute: Int
    )

    private data class StockInputs(
        val currentStock: Double?,
        val unitsPerDose: Double?,
        val stockUnit: String
    )

    private val reminderTimes = mutableListOf<ReminderTime>()
    private val selectedDates = sortedSetOf<String>()

    private var medicineId = 0
    private var medicineImagePath: String? = null
    private var photoFile: File? = null
    private var isSaving = false
    private var isEditMode = false

    private var scheduleType = MedicineSchedule.DATE_RANGE
    private var startDate: String? = null
    private var endDate: String? = null

    private val dateFormat =
        SimpleDateFormat("yyyy-MM-dd", Locale.US)

    private val takePictureLauncher =
        registerForActivityResult(ActivityResultContracts.TakePicture()) { success ->
            if (success) {
                photoFile?.let { file ->
                    medicineImagePath = file.absolutePath
                    displayMedicineImage(file.absolutePath)
                }
            } else {
                showToast(getString(R.string.photo_not_captured))
            }
        }

    private val requestCameraPermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            if (granted) {
                openCamera()
            } else {
                showToast(getString(R.string.camera_permission_required))
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_add_medicine)

        initializeViews()
        setupCalendarControls()
        setupButtons()

        medicineId = intent.getIntExtra("medicineId", 0)
        isEditMode = medicineId > 0

        if (isEditMode) {
            btnSaveMedicine.text = getString(R.string.update_medicine)
            loadMedicineForEditing(medicineId)
        } else {
            setStockInputsEnabled(true)
            updateScheduleVisibility()
            displayReminderTimes()
            refreshSelectedDatesText()
        }
    }

    private fun initializeViews() {
        etMedicineName = findViewById(R.id.etMedicineName)
        etDosage = findViewById(R.id.etDosage)
        etMedicineNotes = findViewById(R.id.etMedicineNotes)
        etInitialStock = findViewById(R.id.etInitialStock)
        etUnitsPerDose = findViewById(R.id.etUnitsPerDose)
        etStockUnit = findViewById(R.id.etStockUnit)

        layoutSelectedTimes = findViewById(R.id.layoutSelectedTimes)
        tvSelectedDates = findViewById(R.id.tvSelectedDates)
        ivMedicinePreview = findViewById(R.id.ivMedicinePreview)

        btnSaveMedicine = findViewById(R.id.btnSaveMedicine)
        btnAddTime = findViewById(R.id.btnAddTime)
        btnCaptureMedicine = findViewById(R.id.btnCaptureMedicine)
        btnStartDate = findViewById(R.id.btnStartDate)
        btnEndDate = findViewById(R.id.btnEndDate)
        btnAddSelectedDate = findViewById(R.id.btnAddSelectedDate)
        rgScheduleType = findViewById(R.id.rgScheduleType)
    }

    private fun setupButtons() {
        btnAddTime.setOnClickListener {
            showTimePicker()
        }

        btnCaptureMedicine.setOnClickListener {
            if (
                ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.CAMERA
                ) == PackageManager.PERMISSION_GRANTED
            ) {
                openCamera()
            } else {
                requestCameraPermission.launch(Manifest.permission.CAMERA)
            }
        }

        btnSaveMedicine.setOnClickListener {
            saveMedicine()
        }
    }

    // Calendar scheduling

    private fun setupCalendarControls() {
        rgScheduleType.setOnCheckedChangeListener { _, checkedId ->
            scheduleType = if (checkedId == R.id.rbSelectedDates) {
                MedicineSchedule.SELECTED_DATES
            } else {
                MedicineSchedule.DATE_RANGE
            }

            updateScheduleVisibility()
        }

        btnStartDate.setOnClickListener {
            showDatePicker(startDate ?: todayString()) { date ->
                startDate = date
                updateDateButtonLabels()
            }
        }

        btnEndDate.setOnClickListener {
            showDatePicker(endDate ?: startDate ?: todayString()) { date ->
                endDate = date
                updateDateButtonLabels()
            }
        }

        btnAddSelectedDate.setOnClickListener {
            showDatePicker(todayString()) { date ->
                selectedDates.add(date)
                refreshSelectedDatesText()
            }
        }

        updateScheduleVisibility()
        updateDateButtonLabels()
    }

    private fun updateScheduleVisibility() {
        val isRange = scheduleType == MedicineSchedule.DATE_RANGE

        btnStartDate.visibility = if (isRange) View.VISIBLE else View.GONE
        btnEndDate.visibility = if (isRange) View.VISIBLE else View.GONE
        btnAddSelectedDate.visibility = if (isRange) View.GONE else View.VISIBLE
        tvSelectedDates.visibility = if (isRange) View.GONE else View.VISIBLE
    }

    private fun showDatePicker(
        initialDate: String,
        onSelected: (String) -> Unit
    ) {
        val calendar = parseCalendarDate(initialDate) ?: Calendar.getInstance()

        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val selected = Calendar.getInstance().apply {
                    set(Calendar.YEAR, year)
                    set(Calendar.MONTH, month)
                    set(Calendar.DAY_OF_MONTH, dayOfMonth)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }

                onSelected(MedicineSchedule.formatDate(selected))
            },
            calendar.get(Calendar.YEAR),
            calendar.get(Calendar.MONTH),
            calendar.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun todayString(): String =
        MedicineSchedule.formatDate(Calendar.getInstance())

    private fun parseCalendarDate(value: String): Calendar? {
        return try {
            val date = dateFormat.parse(value) ?: return null

            Calendar.getInstance().apply {
                time = date
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
        } catch (_: Exception) {
            null
        }
    }

    @SuppressLint("StringFormatInvalid")
    private fun updateDateButtonLabels() {
        btnStartDate.text = startDate?.let {
            getString(R.string.start_date_value, it)
        } ?: getString(R.string.choose_start_date)

        btnEndDate.text = endDate?.let {
            getString(R.string.end_date_value, it)
        } ?: getString(R.string.choose_end_date)
    }

    private fun refreshSelectedDatesText() {
        tvSelectedDates.text = if (selectedDates.isEmpty()) {
            getString(R.string.no_individual_dates_selected)
        } else {
            selectedDates.joinToString("\n") { "• $it" }
        }
    }

    private fun validateSchedule(): Boolean {
        if (scheduleType == MedicineSchedule.DATE_RANGE) {
            val start = startDate
            val end = endDate

            if (start == null || end == null) {
                showToast(getString(R.string.choose_both_dates))
                return false
            }

            if (start > end) {
                showToast(getString(R.string.end_date_invalid))
                return false
            }

            if (end < todayString()) {
                showToast(getString(R.string.choose_current_or_future_range))
                return false
            }
        } else {
            if (selectedDates.isEmpty()) {
                showToast(getString(R.string.select_at_least_one_date))
                return false
            }

            if (selectedDates.none { it >= todayString() }) {
                showToast(getString(R.string.select_current_or_future_date))
                return false
            }
        }

        return true
    }

    // Reminder times with individual delete buttons

    private fun showTimePicker() {
        val now = Calendar.getInstance()

        TimePickerDialog(
            this,
            { _, hour, minute ->
                val duplicate = reminderTimes.any {
                    it.hour == hour && it.minute == minute
                }

                if (duplicate) {
                    showToast(getString(R.string.reminder_time_already_added))
                    return@TimePickerDialog
                }

                reminderTimes.add(ReminderTime(hour, minute))

                reminderTimes.sortWith(
                    compareBy<ReminderTime> { it.hour }
                        .thenBy { it.minute }
                )

                displayReminderTimes()
            },
            now.get(Calendar.HOUR_OF_DAY),
            now.get(Calendar.MINUTE),
            false
        ).show()
    }

    private fun displayReminderTimes() {
        layoutSelectedTimes.removeAllViews()

        if (reminderTimes.isEmpty()) {
            val emptyText = TextView(this).apply {
                text = getString(R.string.no_reminder_times_added)
                setTextColor(android.graphics.Color.parseColor("#687086"))
                textSize = 14f
                setPadding(12, 12, 12, 12)
            }

            layoutSelectedTimes.addView(emptyText)
            return
        }

        val inflater = LayoutInflater.from(this)

        reminderTimes.forEach { time ->
            val row = inflater.inflate(
                R.layout.item_reminder_time,
                layoutSelectedTimes,
                false
            )

            val timeText = row.findViewById<TextView>(
                R.id.tvReminderTime
            )

            val deleteButton = row.findViewById<ImageButton>(
                R.id.btnDeleteReminderTime
            )

            val calendar = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, time.hour)
                set(Calendar.MINUTE, time.minute)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }

            timeText.text = SimpleDateFormat(
                "hh:mm a",
                Locale.getDefault()
            ).format(calendar.time)

            deleteButton.setOnClickListener {
                reminderTimes.remove(time)
                displayReminderTimes()
            }

            layoutSelectedTimes.addView(row)
        }
    }

    // Medicine photo

    private fun openCamera() {
        try {
            val imageDirectory = File(filesDir, "medicine_images")

            if (!imageDirectory.exists()) {
                imageDirectory.mkdirs()
            }

            photoFile = File(
                imageDirectory,
                "medicine_${System.currentTimeMillis()}.jpg"
            )

            val imageUri: Uri = FileProvider.getUriForFile(
                this,
                "$packageName.fileprovider",
                photoFile!!
            )

            takePictureLauncher.launch(imageUri)
        } catch (e: Exception) {
            android.util.Log.e(
                "AddMedicineActivity",
                "Could not open camera",
                e
            )
            showToast(getString(R.string.unable_to_open_camera))
        }
    }

    private fun displayMedicineImage(path: String?) {
        if (path.isNullOrBlank()) {
            ivMedicinePreview.setImageResource(
                android.R.drawable.ic_menu_gallery
            )
            return
        }

        val file = File(path)

        if (!file.exists()) {
            ivMedicinePreview.setImageResource(
                android.R.drawable.ic_menu_gallery
            )
            return
        }

        val bitmap = BitmapFactory.decodeFile(path)

        if (bitmap != null) {
            ivMedicinePreview.setImageBitmap(bitmap)
        } else {
            ivMedicinePreview.setImageResource(
                android.R.drawable.ic_menu_gallery
            )
        }
    }

    // Stock inputs

    private fun setStockInputsEnabled(enabled: Boolean) {
        etInitialStock.isEnabled = enabled
        etUnitsPerDose.isEnabled = enabled
        etStockUnit.isEnabled = enabled
    }

    private fun readStockInputs(): StockInputs? {
        val stockText = etInitialStock.text.toString().trim()
        val unitsText = etUnitsPerDose.text.toString().trim()
        val unit = etStockUnit.text.toString().trim()
            .ifBlank { getString(R.string.tablets_unit) }

        if (stockText.isBlank() && unitsText.isBlank()) {
            return StockInputs(null, null, unit)
        }

        if (stockText.isBlank() || unitsText.isBlank()) {
            showToast(getString(R.string.enter_stock_and_units))
            return null
        }

        val stock = stockText.toDoubleOrNull()
        val units = unitsText.toDoubleOrNull()

        if (stock == null || !stock.isFinite() || stock < 0.0) {
            showToast(getString(R.string.enter_valid_stock))
            return null
        }

        if (units == null || !units.isFinite() || units <= 0.0) {
            showToast(getString(R.string.units_per_dose_invalid))
            return null
        }

        return StockInputs(stock, units, unit)
    }

    // Load medicine for editing

    private fun loadMedicineForEditing(id: Int) {
        lifecycleScope.launch {
            try {
                val item = withContext(Dispatchers.IO) {
                    dao.getMedicineWithTimes(id)
                }

                if (item == null) {
                    showToast(getString(R.string.medicine_not_found))
                    finish()
                    return@launch
                }

                val medicine = item.medicine

                etMedicineName.setText(medicine.name)
                etDosage.setText(medicine.dosage)
                etMedicineNotes.setText(medicine.notes.orEmpty())

                medicineImagePath = medicine.imagePath
                displayMedicineImage(medicineImagePath)

                scheduleType = if (
                    medicine.scheduleType == MedicineSchedule.SELECTED_DATES
                ) {
                    MedicineSchedule.SELECTED_DATES
                } else {
                    MedicineSchedule.DATE_RANGE
                }

                startDate = medicine.startDate
                endDate = medicine.endDate

                selectedDates.clear()
                selectedDates.addAll(
                    withContext(Dispatchers.IO) {
                        dao.getScheduledDateStrings(id)
                    }
                )

                rgScheduleType.check(
                    if (scheduleType == MedicineSchedule.SELECTED_DATES) {
                        R.id.rbSelectedDates
                    } else {
                        R.id.rbDateRange
                    }
                )

                updateScheduleVisibility()
                updateDateButtonLabels()
                refreshSelectedDatesText()

                reminderTimes.clear()
                reminderTimes.addAll(
                    item.reminderTimes.map {
                        ReminderTime(it.hour, it.minute)
                    }
                )

                reminderTimes.sortWith(
                    compareBy<ReminderTime> { it.hour }
                        .thenBy { it.minute }
                )

                displayReminderTimes()

                etInitialStock.setText(
                    medicine.currentStock?.toString().orEmpty()
                )
                etUnitsPerDose.setText(
                    medicine.unitsPerDose?.toString().orEmpty()
                )
                etStockUnit.setText(medicine.stockUnit)

                // Stock is preserved while editing; use the refill screen to change it.
                setStockInputsEnabled(false)

            } catch (e: Exception) {
                android.util.Log.e(
                    "AddMedicineActivity",
                    "Failed to load medicine",
                    e
                )
                showToast(getString(R.string.unable_to_load_medicine))
            }
        }
    }

    // Save or update medicine

    @SuppressLint("StringFormatInvalid")
    private fun saveMedicine() {
        if (isSaving) return

        val name = etMedicineName.text.toString().trim()
        val dosage = etDosage.text.toString().trim()
        val notes = etMedicineNotes.text.toString().trim().ifBlank { null }

        if (name.isBlank()) {
            etMedicineName.error = getString(R.string.enter_medicine_name)
            etMedicineName.requestFocus()
            return
        }

        if (dosage.isBlank()) {
            etDosage.error = getString(R.string.enter_dosage)
            etDosage.requestFocus()
            return
        }

        if (reminderTimes.isEmpty()) {
            showToast(getString(R.string.add_at_least_one_reminder_time))
            return
        }

        if (!validateSchedule()) return

        val stockInputs = if (isEditMode) {
            null
        } else {
            readStockInputs() ?: return
        }

        isSaving = true
        btnSaveMedicine.isEnabled = false

        lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    if (isEditMode) {
                        updateExistingMedicine(name, dosage, notes)
                    } else {
                        insertNewMedicine(name, dosage, notes, stockInputs!!)
                    }
                }

                val savedItem = withContext(Dispatchers.IO) {
                    dao.getMedicineWithTimes(medicineId)
                }

                if (savedItem != null) {
                    savedItem.reminderTimes.forEach { time ->
                        if (time.isEnabled) {
                            ReminderScheduler.scheduleReminder(
                                this@AddMedicineActivity,
                                time,
                                savedItem.medicine.name,
                                savedItem.medicine.dosage
                            )
                        } else {
                            ReminderScheduler.cancelReminder(
                                this@AddMedicineActivity,
                                time.id
                            )
                        }
                    }
                }

                LowStockWorkScheduler.checkNow(applicationContext)

                showToast(
                    getString(
                        if (isEditMode) {
                            R.string.medicine_updated_successfully
                        } else {
                            R.string.medicine_saved_successfully
                        }
                    )
                )

                setResult(RESULT_OK)
                finish()

            } catch (e: Exception) {
                android.util.Log.e(
                    "AddMedicineActivity",
                    "Could not save medicine",
                    e
                )
                showToast(
                    getString(
                        R.string.could_not_save_medicine,
                        e.message ?: "unknown error"
                    )
                )
            } finally {
                isSaving = false
                btnSaveMedicine.isEnabled = true
            }
        }
    }

    private suspend fun insertNewMedicine(
        name: String,
        dosage: String,
        notes: String?,
        stockInputs: StockInputs
    ) {
        val medicine = Medicine(
            name = name,
            dosage = dosage,
            imagePath = medicineImagePath,
            notes = notes,
            weekdays = "1,2,3,4,5,6,7",
            scheduleType = scheduleType,
            startDate = if (
                scheduleType == MedicineSchedule.DATE_RANGE
            ) startDate else null,
            endDate = if (
                scheduleType == MedicineSchedule.DATE_RANGE
            ) endDate else null,
            currentStock = stockInputs.currentStock,
            unitsPerDose = stockInputs.unitsPerDose,
            stockUnit = stockInputs.stockUnit,
            lowStockDays = 3
        )

        medicineId = dao.insertMedicine(medicine).toInt()

        saveSelectedDates()
        saveReminderTimes()
    }

    private suspend fun updateExistingMedicine(
        name: String,
        dosage: String,
        notes: String?
    ) {
        val oldItem = dao.getMedicineWithTimes(medicineId)
            ?: throw IllegalStateException(
                getString(R.string.medicine_no_longer_exists)
            )

        oldItem.reminderTimes.forEach { time ->
            ReminderScheduler.cancelReminder(this, time.id)
            ReminderScheduler.cancelSnooze(this, time.id)
        }

        val updatedMedicine = oldItem.medicine.copy(
            name = name,
            dosage = dosage,
            imagePath = medicineImagePath,
            notes = notes,
            scheduleType = scheduleType,
            startDate = if (
                scheduleType == MedicineSchedule.DATE_RANGE
            ) startDate else null,
            endDate = if (
                scheduleType == MedicineSchedule.DATE_RANGE
            ) endDate else null
        )

        dao.updateMedicine(updatedMedicine)
        dao.deleteMedicineTimesForMedicine(medicineId)

        saveSelectedDates()
        saveReminderTimes()
    }

    private suspend fun saveSelectedDates() {
        dao.deleteScheduledDates(medicineId)

        if (scheduleType == MedicineSchedule.SELECTED_DATES) {
            val dateEntities = selectedDates.map { date ->
                MedicineScheduledDate(
                    medicineId = medicineId,
                    date = date
                )
            }

            if (dateEntities.isNotEmpty()) {
                dao.insertScheduledDates(dateEntities)
            }
        }
    }

    private suspend fun saveReminderTimes() {
        reminderTimes.forEach { time ->
            dao.insertMedicineTime(
                MedicineTime(
                    medicineId = medicineId,
                    hour = time.hour,
                    minute = time.minute,
                    isEnabled = true
                )
            )
        }
    }

    private fun showToast(message: String) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }
}