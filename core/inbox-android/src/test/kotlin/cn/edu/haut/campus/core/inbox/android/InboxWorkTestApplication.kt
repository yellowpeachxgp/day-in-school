package cn.edu.haut.campus.core.inbox.android

import android.app.Application
import androidx.work.Configuration
import androidx.work.WorkManager

/** 库模块的测试宿主没有应用启动器。使用真实队列执行延时任务的登记、查询和撤销。 */
class InboxWorkTestApplication : Application(), Configuration.Provider {
    override val workManagerConfiguration = Configuration.Builder().build()

    override fun onCreate() {
        super.onCreate()
        if (!WorkManager.isInitialized()) WorkManager.initialize(this, workManagerConfiguration)
    }
}
