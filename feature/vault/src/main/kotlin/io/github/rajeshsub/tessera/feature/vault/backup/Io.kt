package io.github.rajeshsub.tessera.feature.vault.backup

import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier

/** For reading files that a person has chosen. A cloud drive can take its time. */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class Io

@Module
@InstallIn(SingletonComponent::class)
internal object IoModule {
    @Provides
    @Io
    @Suppress("InjectDispatcher")
    fun dispatcher(): CoroutineDispatcher = Dispatchers.IO
}
