package com.kopanathi.fitx

import android.app.Application
import com.kopanathi.fitx.data.Cloud
import com.kopanathi.fitx.data.Db
import com.kopanathi.fitx.data.State
import com.kopanathi.fitx.data.Store
import com.kopanathi.fitx.notify.Reminders
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class FitxApp : Application() {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val db by lazy { Db.open(this) }
    val store by lazy { Store(db.docs()) }
    val cloud by lazy { Cloud(this, db.docs(), store, scope) }

    override fun onCreate() {
        super.onCreate()
        Reminders.channel(this)
        store.onChange = { cloud.soon() }
        scope.launch {
            val me = cloud.owner
            if (me != Store.LOCAL) store.adopt(Store.LOCAL, me)
            store.load(me)
            if (cloud.account.value != null) cloud.soon()
        }
    }

    suspend fun loaded(): State = store.state.first { it.ready }
}
