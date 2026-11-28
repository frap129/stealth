package com.cosmos.unreddit.data.local.account

interface AccountStatus {
    suspend fun isLoggedIn(): Boolean
}
