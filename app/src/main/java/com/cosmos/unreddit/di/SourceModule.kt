package com.cosmos.unreddit.di

import com.cosmos.unreddit.data.remote.api.reddit.source.AccountAwareRedditSource
import com.cosmos.unreddit.data.remote.api.reddit.source.BaseRedditSource
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class SourceModule {

    @Binds
    @Singleton
    abstract fun bindBaseRedditSource(source: AccountAwareRedditSource): BaseRedditSource
}
