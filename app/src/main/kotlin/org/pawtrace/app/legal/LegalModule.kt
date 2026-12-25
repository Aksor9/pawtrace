package org.pawtrace.app.legal

import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import org.pawtrace.core.domain.legal.LegalTexts

@Module
@InstallIn(SingletonComponent::class)
interface LegalModule {
    @Binds
    fun texts(texts: AssetLegalTexts): LegalTexts
}
