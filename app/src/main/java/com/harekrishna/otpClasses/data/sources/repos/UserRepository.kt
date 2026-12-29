package com.harekrishna.otpClasses.data.sources.repos

import com.harekrishna.otpClasses.domain.model.UserSummary
import kotlinx.coroutines.flow.Flow

interface UserRepository {
    fun getUserSummary() : Flow<UserSummary>
}