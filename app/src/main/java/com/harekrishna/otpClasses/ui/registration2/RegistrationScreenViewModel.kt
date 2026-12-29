package com.harekrishna.otpClasses.ui.registration2

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.firebase.Timestamp
import com.harekrishna.otpClasses.MyApplication.Companion.toCamelCase
import com.harekrishna.otpClasses.data.sources.repos.MessageType
import com.harekrishna.otpClasses.data.sources.repos.UserProfileRepository
import com.harekrishna.otpClasses.data.sources.repos.UserRepository
import com.harekrishna.otpClasses.domain.PrepareWhatsappMessageUseCase
import com.harekrishna.otpClasses.domain.RegistrationBackup
import com.harekrishna.otpClasses.domain.model.InterestLevel
import com.harekrishna.otpClasses.domain.model.Student
import com.harekrishna.otpClasses.domain.model.StudentCategory
import com.harekrishna.otpClasses.domain.model.StudentStatus
import com.harekrishna.otpClasses.domain.repository.RegistrationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.coroutines.cancellation.CancellationException


enum class RegistrationEvent(val label: String) {
    TEMPLE_REGISTRATION("Temple Registration"),
    BOOK_DISTRIBUTION("Book Distribution"),
    SANKIRTAN("Sankirtan")
}

enum class PhoneCheckStatus {
    IDLE,
    CHECKING,
    EXISTING,
    NEW
}

enum class RegDialogState {
    NONE,
    SENDING_INVITE,
    SUCCESS
}

data class RegistrationUiState(
    val photoUri: Uri? = null,
    val name: String = "",
    val phone: String = "",
    val address: String = "",
    val education: String = "",
    val occupation: String = "Student",
    val category: StudentCategory = StudentCategory.YOUTH,
    val interestLevel: InterestLevel = InterestLevel.MEDIUM,
    // inside the RegistrationUiState data class
    val event: RegistrationEvent = RegistrationEvent.TEMPLE_REGISTRATION,



    // Status & Flow controls
    val phoneCheckStatus: PhoneCheckStatus = PhoneCheckStatus.IDLE,
    val existingStudentId: String? = null,
    val dialogState: RegDialogState = RegDialogState.NONE,
    val isSubmitting: Boolean = false,
    val errorMessage: String? = null,

    // Captures generated/updated document ID
    val registeredUserID: String? = null
) {
    val isExistingStudent: Boolean
        get() = phoneCheckStatus == PhoneCheckStatus.EXISTING

    val isValid: Boolean
        get() = name.isNotBlank() && phone.filter { it.isDigit() }.length >= MIN_PHONE_DIGITS && address.isNotBlank()

    companion object {
        const val MIN_PHONE_DIGITS = 10
    }
}

sealed class RegistrationUiEvent {
    data class LaunchWhatsApp(
        val phoneNumber: String,
        val message: String
    ) : RegistrationUiEvent()
}
@HiltViewModel
class RegistrationScreenViewModel @Inject constructor(
    private val prepareWhatsappMessageUseCase: PrepareWhatsappMessageUseCase,
    private val userRepository: UserRepository,
    private val repository: RegistrationRepository,
    private val backup: RegistrationBackup
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegistrationUiState())
    val uiState: StateFlow<RegistrationUiState> = _uiState.asStateFlow()

    private val _uiEvent = Channel<RegistrationUiEvent>()
    val uiEvent = _uiEvent.receiveAsFlow()

    private var phoneCheckJob: Job? = null

    // Full record of an existing student, so an update doesn't lose fields like firstJoinedOn
    private var existingStudent: Student? = null

    companion object {
        private const val PHONE_DEBOUNCE_MS = 600L
        private const val MIN_PHONE_DIGITS = 10
    }

    fun onPhotoChange(uri: Uri?) = update { it.copy(photoUri = uri) }
    fun onNameChange(v: String) = update { it.copy(name = v, errorMessage = null) }
    fun onAddressChange(v: String) = update { it.copy(address = v, errorMessage = null) }
    fun onEducationChange(v: String) = update { it.copy(education = v) }
    fun onOccupationChange(v: String) = update { it.copy(occupation = v) }
    fun onCategoryChange(v: StudentCategory) = update { it.copy(category = v) }
    fun onInterestLevelChange(v: InterestLevel) = update { it.copy(interestLevel = v) }
    fun onEventChange(event: RegistrationEvent) = update { it.copy(event = event) }

    fun onPhoneChange(v: String) {
        phoneCheckJob?.cancel()
        existingStudent = null

        update {
            it.copy(
                phone = v,
                errorMessage = null,
                phoneCheckStatus = PhoneCheckStatus.IDLE,
                existingStudentId = null
            )
        }

        val digits = v.filter { it.isDigit() }
        if (digits.length < MIN_PHONE_DIGITS) return

        phoneCheckJob = viewModelScope.launch {
            delay(PHONE_DEBOUNCE_MS)
            update { it.copy(phoneCheckStatus = PhoneCheckStatus.CHECKING) }

            repository.fetchStudentByPhone(digits)
                .onSuccess { existing ->
                    existingStudent = existing
                    if (existing != null) {
                        update {
                            it.copy(
                                phoneCheckStatus = PhoneCheckStatus.EXISTING,
                                existingStudentId = existing.id,
                                name = existing.name,
                                address = existing.address ?: "",
                                education = existing.education ?: "",
                                occupation = existing.occupation ?: "Student",
                                category = existing.category,
                                interestLevel = existing.interestLevel ?: InterestLevel.MEDIUM
                            )
                        }
                    } else {
                        update {
                            it.copy(
                                phoneCheckStatus = PhoneCheckStatus.NEW,
                                existingStudentId = null
                            )
                        }
                    }
                }
                .onFailure { error ->
                    update {
                        it.copy(
                            phoneCheckStatus = PhoneCheckStatus.IDLE,
                            errorMessage = "Failed to verify phone: ${error.localizedMessage}"
                        )
                    }
                }
        }
    }

    fun onRegisterClick() {
        val state = _uiState.value
        if (!state.isValid) {
            update { it.copy(errorMessage = "Name, phone, and address are required.") }
            return
        }
        update { it.copy(dialogState = RegDialogState.SENDING_INVITE, errorMessage = null) }

        viewModelScope.launch {
            val message = prepareWhatsappMessageUseCase(state.phone, MessageType.WELCOME)
            _uiEvent.send(
                RegistrationUiEvent.LaunchWhatsApp(phoneNumber = state.phone, message = message)
            )
        }
    }

    fun onCancelSendingDialog() {
        update {
            it.copy(
                dialogState = RegDialogState.NONE,
                errorMessage = "Please double-check the details, then tap Register again."
            )
        }
    }

    fun onVerifyAndSubmit() = submitStudent(isWhatsappVerified = true)

    fun onNotVerifyAndSubmit() = submitStudent(isWhatsappVerified = false)

    /** Room -> Firestore -> success -> Sheet backup via WorkManager */
    private fun submitStudent(isWhatsappVerified: Boolean) {
        if (_uiState.value.isSubmitting) return   // blocks double taps
        val state = _uiState.updateAndGet { it.copy(isSubmitting = true, errorMessage = null) }

        viewModelScope.launch {
            try {
                val userSummary = userRepository.getUserSummary().firstOrNull()
                val digits = state.phone.filter { it.isDigit() }
                val isExisting = state.isExistingStudent
                val now = LocalDate.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd"))

                val student: Student
                val result: Result<String>

                if (isExisting) {
                    val studentId = requireNotNull(state.existingStudentId) { "Student ID missing" }
                    val old = requireNotNull(existingStudent) { "Student record missing" }

                    student = old.copy(
                        name = state.name.trim(),
                        phone = digits,
                        address = state.address.trim(),
                        education = state.education.trim().ifEmpty { null },
                        occupation = state.occupation.trim().ifEmpty { null },
                        category = state.category,
                        interestLevel = state.interestLevel,
                        event = state.event.name,
                        status = StudentStatus.ACTIVE,
                        joinedOn = now,
                        updatedAt = now,
                        isPhoneWhatsappVerified = isWhatsappVerified,
                        registeredBy = userSummary
                    )

                    val updates = mapOf<String, Any?>(
                        "name" to student.name,
                        "address" to student.address,
                        "education" to student.education,
                        "occupation" to student.occupation,
                        "category" to state.category.name,
                        "interestLevel" to state.interestLevel.name,
                        "event" to state.event.name,
                        "status" to StudentStatus.ACTIVE.name,
                        "inactiveReason" to null,
                        "updatedAt" to now,
                        "joinedOn" to now,
                        "isPhoneWhatsappVerified" to isWhatsappVerified,
                        "registeredBy" to userSummary
                    )

                    backup.saveLocal(student, isWhatsappVerified, state.photoUri?.toString())
                    result = repository.updateStudent(studentId, updates).map { studentId }
                } else {
                    student = Student(
                        name = state.name.trim().toCamelCase(),
                        phone = digits,
                        address = state.address.trim().toCamelCase(),
                        education = state.education.trim().ifEmpty { null }?.toCamelCase(),
                        occupation = state.occupation.trim().ifEmpty { null }?.toCamelCase(),
                        category = state.category,
                        registeredBy = userSummary,
                        interestLevel = state.interestLevel,
                        event = state.event.name,
                        firstJoinedOn = now,
                        status = StudentStatus.ACTIVE,
                        joinedOn = now,
                        updatedAt = now,
                        isPhoneWhatsappVerified = isWhatsappVerified
                    )

                    backup.saveLocal(student, isWhatsappVerified, state.photoUri?.toString())
                    result = repository.registerStudent(student)
                }

                val studentId = result.getOrThrow()
                backup.enqueueSheetSync(digits, isExisting)

                update {
                    it.copy(
                        dialogState = RegDialogState.SUCCESS,
                        registeredUserID = studentId,
                        isSubmitting = false
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                val action = if (state.isExistingStudent) "Update" else "Registration"
                update {
                    it.copy(
                        isSubmitting = false,
                        dialogState = RegDialogState.NONE, // so the error is visible
                        errorMessage = "$action failed: ${e.localizedMessage}"
                    )
                }
            }
        }
    }

    fun onRegisterAnother() {
        phoneCheckJob?.cancel()
        existingStudent = null
        _uiState.update { RegistrationUiState() }
    }

    private inline fun update(block: (RegistrationUiState) -> RegistrationUiState) = _uiState.update(block)
}