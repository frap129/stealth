package com.cosmos.unreddit.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStore
import com.cosmos.unreddit.data.local.account.AccountStatus
import com.cosmos.unreddit.data.local.account.KeystoreSecretCipher
import com.cosmos.unreddit.data.local.account.RedditAccountStore
import com.cosmos.unreddit.data.local.account.SecretCipher
import com.cosmos.unreddit.data.remote.api.reddit.auth.SessionCookieSource
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class RedditAccountDataStore

private const val ACCOUNT_PREFERENCES_NAME: String = "reddit_account"

private val Context.redditAccountDataStore: DataStore<Preferences> by preferencesDataStore(name = ACCOUNT_PREFERENCES_NAME)

@InstallIn(SingletonComponent::class)
@Module
object AccountModule {
    @RedditAccountDataStore
    @Provides
    @Singleton
    fun provideRedditAccountDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = context.redditAccountDataStore
}

@InstallIn(SingletonComponent::class)
@Module
abstract class AccountBindingModule {
    @Binds
    @Singleton
    abstract fun bindSecretCipher(cipher: KeystoreSecretCipher): SecretCipher

    @Binds
    abstract fun bindSessionCookieSource(store: RedditAccountStore): SessionCookieSource

    @Binds
    abstract fun bindAccountStatus(store: RedditAccountStore): AccountStatus
}
