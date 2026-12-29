// Modified by Gianeuz for Brief Insight (2026). See NOTICE.
package com.kakao.taxi.di

import android.content.Context
import android.os.PowerManager
import org.koin.android.ext.koin.androidContext
import org.koin.dsl.module
import com.kakao.taxi.data.repository.DataStoreRepository
import com.kakao.taxi.data.repository.HealthConnectRepository
import com.kakao.taxi.data.repository.NowBriefRepository
import com.kakao.taxi.data.repository.dataStore

val appModule = module {
    single { androidContext().getSystemService(Context.POWER_SERVICE) as PowerManager }
    single { DataStoreRepository(androidContext().dataStore) }

    single { NowBriefRepository(androidContext(), get()) }
    single { HealthConnectRepository(androidContext()) }
}
