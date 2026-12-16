package com.tourisain.onenotes.di

import android.content.Context
import com.tourisain.onenotes.data.local.NotebookDao
import com.tourisain.onenotes.data.local.NotesDatabase
import com.tourisain.onenotes.data.local.NotesDatabaseFactory
import com.tourisain.onenotes.data.local.PaintDao
import com.tourisain.onenotes.data.repository.OfflinePaintRepository
import com.tourisain.onenotes.data.repository.PaintRepository
import com.tourisain.onenotes.data.settings.DataStoreSettingsRepository
import com.tourisain.onenotes.data.settings.SettingsRepository
import com.tourisain.onenotes.data.sync.DefaultWebDavSyncRepository
import com.tourisain.onenotes.data.sync.WebDavSyncRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): NotesDatabase =
        NotesDatabaseFactory.getDatabase(context)

    @Provides
    fun providePaintDao(database: NotesDatabase): PaintDao = database.paintDao()

    @Provides
    fun provideNotebookDao(database: NotesDatabase): NotebookDao = database.notebookDao()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    @Singleton
    abstract fun bindSettingsRepository(repository: DataStoreSettingsRepository): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindWebDavSyncRepository(repository: DefaultWebDavSyncRepository): WebDavSyncRepository

    @Binds
    @Singleton
    abstract fun bindPaintRepository(repository: OfflinePaintRepository): PaintRepository
}
