package com.focus.app

import android.content.Context
import android.os.StrictMode
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.focus.app.data.local.FocusDatabase
import com.focus.app.data.local.SettingsDataStore
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * WO-3 冷启动策略回归（#13 §1.8）：AppContainer 构造期不得在主线程做同步磁盘读。
 *
 * 本 instrumented 测试在 StrictMode 磁盘读/写惩罚下，仅构造新持久化栈
 * （Room 持有者 + DataStore 封装），不触发首次查询 / 首次收集；
 * 首次读取在后台协程内异步发生。旧 core FileStore 门面为 WO-5 退役项，不在此断言范围内。
 */
@RunWith(AndroidJUnit4::class)
class ColdStartInstrumentedTest {

    private lateinit var ctx: Context

    @Before
    fun setUp() {
        ctx = ApplicationProvider.getApplicationContext()
        StrictMode.setThreadPolicy(
            StrictMode.ThreadPolicy.Builder()
                .detectDiskReads()
                .detectDiskWrites()
                .penaltyLog()
                .penaltyDeath()
                .build(),
        )
    }

    @After
    fun tearDown() {
        StrictMode.setThreadPolicy(StrictMode.ThreadPolicy.LAX)
    }

    @Test
    fun newStackConstruction_performsNoSynchronousDiskIo() {
        // 仅构造持有者：Room 延迟打开；DataStore 委托惰性访问；迁移在后台 IO 线程执行。
        val database = FocusDatabase.build(ctx)
        val settingsDataStore = SettingsDataStore(ctx)

        // 构造未抛 StrictMode 违规即通过；持有引用避免被提前回收。
        assertTrue(database != null && settingsDataStore != null)
    }
}
