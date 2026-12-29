package com.harekrishna.otpClasses.domain

import android.content.Context
import com.harekrishna.otpClasses.data.models.StudentDTO
import com.harekrishna.otpClasses.data.sources.repos.StudentRepository
import com.harekrishna.otpClasses.domain.model.Student
import com.harekrishna.otpClasses.ui.registration2.RegistrationEvent
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale
import javax.inject.Inject

class RegistrationBackup @Inject constructor(
    private val studentRepository: StudentRepository,
    @ApplicationContext private val context: Context
) {
    suspend fun saveLocal(student: Student, isInvited: Boolean, photoUri: String?) =
        withContext(Dispatchers.IO) {
            // Keeps batch and photo when an existing student re-registers
            val previous = studentRepository.getStudentDTOByPhone(student.phone)

            val dto = StudentDTO(
                name = student.name,
                phone = student.phone,
                facilitator =  previous?.facilitator.orEmpty(),
                batch = previous?.batch.orEmpty(),
                profession = student.occupation.orEmpty(),
                address = student.address.orEmpty(),
                date = student.joinedOn,
                byDev = "${student.registeredBy?.phone}",
                sync = false,
                photoUri = photoUri ?: previous?.photoUri,
                event = RegistrationEvent.entries.firstOrNull { it.name == student.event }?.label
                    ?: "Temple Registration",
                category = student.category.name,
                interestLevel = student.interestLevel?.name ?: "MEDIUM"
            )

            studentRepository.insertStudent(dto, isInvited)
        }

    fun enqueueSheetSync(phone: String, updated: Boolean) =
        SheetSyncWorker.enqueue(context, phone, updated)
}