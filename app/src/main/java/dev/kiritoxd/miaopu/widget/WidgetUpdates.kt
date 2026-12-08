package dev.kiritoxd.miaopu.widget

import android.content.Context
import dev.kiritoxd.miaopu.data.Esport
import dev.kiritoxd.miaopu.data.Schedule
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal object WidgetUpdates {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var queue: WidgetRenderQueue? = null

    @Synchronized
    private fun enqueueRender(context: Context) {
        val app = context.applicationContext
        val worker = queue ?: WidgetRenderQueue(scope) {
            try {
                val matches = WidgetRenderer.renderAll(app)
                if (WidgetLogoStore(app).load(matches)) WidgetRenderer.renderAll(app)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                android.util.Log.w("MiaopuWidget", "Widget update did not complete", error)
            }
        }.also { queue = it }
        worker.request()
    }

    suspend fun publish(context: Context, sport: Esport, schedule: Schedule?, startedAt: Long) = withContext(Dispatchers.IO) {
        WidgetScheduleStore(context).record(sport, schedule, startedAt)
        if (WidgetRenderer.ids(context).isNotEmpty()) enqueueRender(context)
    }

    suspend fun onAppForeground(context: Context) = withContext(Dispatchers.IO) {
        if (WidgetRenderer.ids(context).isEmpty()) return@withContext
        enqueueRender(context)
        WidgetRefreshService.enqueue(context)
    }

    suspend fun subscriptionsChanged(context: Context) = withContext(Dispatchers.IO) {
        enqueueRender(context)
        WidgetRefreshService.enqueue(context)
    }
}
