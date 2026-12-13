package com.simorgh.customtasks.mobileactions

import com.simorgh.customtasks.common.CustomTask
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import dagger.multibindings.IntoSet

@Module
@InstallIn(SingletonComponent::class)
internal object MobileActionsModule {
  @Provides
  @IntoSet
  fun provideTask(): CustomTask {
    return TranslateTask()
  }
}


