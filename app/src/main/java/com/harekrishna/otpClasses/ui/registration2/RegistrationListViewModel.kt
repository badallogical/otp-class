package com.harekrishna.otpClasses.ui.registration2

import androidx.lifecycle.ViewModel
import com.harekrishna.otpClasses.domain.repository.RegistrationRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import javax.inject.Inject

data class RankingEntry(
    val rank: Int,
    val name: String,
    val count: Int
)

data class RegistrationEntry(
    val dayLabel: String,   // e.g. "Sun, Jul 12, 2026"
    val count: Int,
    val verified: Boolean = true
)

data class RegistrationListUiState(
    val isLoading: Boolean = false,
    val searchQuery: String = "",
    val todayCount: Int = 0,
    val rankings: List<RankingEntry> = emptyList(),
    val entries: List<RegistrationEntry> = emptyList(),
    val showLeaderboard: Boolean = false
)

@HiltViewModel
class RegistrationListViewModel @Inject constructor(
    registrationRepository: RegistrationRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(RegistrationListUiState())
    val uiState: StateFlow<RegistrationListUiState> = _uiState.asStateFlow()

    init {
        loadDummyData()
    }

    fun onSearchQueryChange(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun onToggleLeaderboard() {
        _uiState.update { it.copy(showLeaderboard = !it.showLeaderboard) }
    }

    fun onRefresh() {
        // In a real app: re-fetch from repository. Here we just reload dummy data.
        loadDummyData()
    }

    private fun loadDummyData() {
        _uiState.update {
            it.copy(
                isLoading = false,
                todayCount = 14,
                rankings = listOf(
                    RankingEntry(1, "Amit Sharma", 6),
                    RankingEntry(2, "Priya Singh", 4),
                    RankingEntry(3, "Rohit Kumar", 2),
                    RankingEntry(4, "Neha Gupta", 2)
                ),
                entries = listOf(
                    RegistrationEntry("Sun, Jul 12, 2026", 14),
                    RegistrationEntry("Sun, Jun 28, 2026", 6),
                    RegistrationEntry("Sun, Jun 21, 2026", 5),
                    RegistrationEntry("Sun, Jun 14, 2026", 2),
                    RegistrationEntry("Sun, May 31, 2026", 8)
                )
            )
        }
    }
}
