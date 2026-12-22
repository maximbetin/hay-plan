package com.mbk.hayplan.notification

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mbk.hayplan.MainActivity
import com.mbk.hayplan.R
import com.mbk.hayplan.data.ForecastCache
import com.mbk.hayplan.data.ForecastIssue
import com.mbk.hayplan.data.ForecastRepository
import com.mbk.hayplan.data.LocationCatalog
import com.mbk.hayplan.data.OpenMeteoClient
import com.mbk.hayplan.domain.ActivityType
import com.mbk.hayplan.domain.DailyRecommendations
import com.mbk.hayplan.domain.DailyRecommendationPlanner
import com.mbk.hayplan.domain.DayPlanner
import com.mbk.hayplan.domain.PlaceRecommendation
import com.mbk.hayplan.domain.RecommendedActivity
import com.mbk.hayplan.ui.AppLanguage
import com.mbk.hayplan.ui.DailyNotificationFormatter
import kotlinx.coroutines.CancellationException
import java.io.File
import java.time.Instant
import java.time.LocalDateTime

class DailyPlanWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        val settings = DailyNotificationPreferences.read(applicationContext)
        if (!settings.enabled) return Result.success()
        DailyPlanScheduler.enqueueNext(applicationContext, settings)

        val nowInstant = Instant.now()
        val language = selectedLanguage()
        val picked = LocationCatalog.locations.find { it.id == settings.placeId }
        val notificationLocations = if (picked != null) listOf(picked)
            else LocationCatalog.locations.filter { it.id == "gijon" || it.id == "oviedo" }
        val repository = ForecastRepository(OpenMeteoClient(
            ForecastCache(File(applicationContext.noBackupFilesDir, "forecasts"))), notificationLocations)
        val forecasts = try {
            repository.load()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList()
        }
        fun com.mbk.hayplan.data.LocationForecast.hasCoastalWeather() =
            location.coast != null && beach.hours.isNotEmpty() && ForecastIssue.BEACH_WEATHER_FALLBACK !in beach.errors
        val available = forecasts.size == notificationLocations.size && forecasts.all {
            it.weather.hours.isNotEmpty() && (it.location.coast == null || it.hasCoastalWeather())
        }
        if (DailyNotificationRetryPolicy.shouldRetry(runAttemptCount, available)) return Result.retry()

        val recommendations = notificationLocations.map { place ->
            val forecast = forecasts.find { it.location.id == place.id }
                ?: return@map PlaceRecommendation(RecommendedActivity.UNAVAILABLE)
            val now = LocalDateTime.ofInstant(nowInstant, place.zone)
            val walk = DayPlanner.forDate(forecast.weather.hours, now.toLocalDate(), now, ActivityType.HIKING)
            val beach = place.coast?.let {
                DayPlanner.forDate(forecast.beach.hours, now.toLocalDate(), now, ActivityType.BEACH)
            }
            DailyRecommendationPlanner.forPlace(beach, walk, forecast.hasCoastalWeather())
        }
        val saved = notificationLocations.zip(recommendations).any { (place, recommendation) ->
            val forecast = forecasts.find { it.location.id == place.id } ?: return@any false
            val data = if (recommendation.activity == RecommendedActivity.BEACH) forecast.beach else forecast.weather
            data.sources.any { it.refreshFailed || !ForecastCache.isFresh(it.fetchedAt, nowInstant) }
        }
        val text = if (picked != null) DailyNotificationFormatter.single(picked.name, recommendations.single(), language, saved)
            else DailyNotificationFormatter.format(DailyRecommendations(recommendations[0], recommendations[1]), language, saved)
        val index = recommendations.indexOfFirst { it.window != null }.coerceAtLeast(0)
        val activity = if (recommendations[index].activity == RecommendedActivity.BEACH) ActivityType.BEACH else ActivityType.HIKING
        showNotification(text.title, text.body, text.subText, language, notificationLocations[index].id, activity)
        return Result.success()
    }

    private fun selectedLanguage(): AppLanguage {
        val preferences = applicationContext.getSharedPreferences("settings", 0)
        return if (preferences.contains("language"))
            AppLanguage.fromCode(preferences.getString("language", null)) else AppLanguage.fromSystem()
    }

    private fun showNotification(title: String, body: String, subText: String?, language: AppLanguage,
                                 place: String, activity: ActivityType) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            applicationContext.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (!manager.areNotificationsEnabled()) return
        val channelName = if (language == AppLanguage.SPANISH) "Plan diario" else "Daily plan"
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, channelName, NotificationManager.IMPORTANCE_DEFAULT))
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            putExtra("plan_place", place)
            putExtra("plan_activity", activity.name)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(applicationContext, 0, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val notification = Notification.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setSubText(subText)
            .setStyle(Notification.BigTextStyle().bigText(body))
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_RECOMMENDATION)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    companion object {
        private const val CHANNEL_ID = "daily-outing-plan"
        private const val NOTIFICATION_ID = 1001
    }
}

object DailyNotificationRetryPolicy {
    const val MAX_RETRIES = 3

    fun shouldRetry(runAttemptCount: Int, essentialForecastAvailable: Boolean): Boolean =
        !essentialForecastAvailable && runAttemptCount < MAX_RETRIES
}
