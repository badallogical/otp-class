package com.harekrishna.otpClasses.data.sources.repos

import com.google.firebase.auth.FirebaseAuth
import com.harekrishna.otpClasses.data.sources.db.dao.UserEntityDao
import com.harekrishna.otpClasses.domain.model.UserSummary
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject

class UserRepositoryImpl @Inject constructor(
    private val userEntityDao: UserEntityDao,
    private val auth: FirebaseAuth
) : UserRepository {


    override fun getUserSummary(): Flow<UserSummary> {
        val uid: String = auth.currentUser?.uid
            ?: throw IllegalStateException("User not authenticated")

        return userEntityDao.getUserSummaryById(uid)
    }

}