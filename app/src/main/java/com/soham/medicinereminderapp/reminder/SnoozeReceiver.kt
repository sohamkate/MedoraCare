
package com.soham.medicinereminderapp.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class SnoozeReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val medicineTimeId = intent.getIntExtra(
            "medicineTimeId",
            -1
        )

        val medicineId = intent.getIntExtra(
            "medicineId",
            -1
        )

        val medicineName = intent.getStringExtra(
            "medicineName"
        ) ?: return

        val dosage = intent.getStringExtra(
            "dosage"
        ) ?: return

        if (medicineTimeId == -1 || medicineId == -1) {
            return
        }

        val pendingResult = goAsync()
        val appContext = context.applicationContext

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ReminderScheduler.scheduleSnooze(
                    context = appContext,
                    medicineTimeId = medicineTimeId,
                    medicineId = medicineId,
                    medicineName = medicineName,
                    dosage = dosage
                )
            } finally {
                pendingResult.finish()
            }
        }
    }
}
