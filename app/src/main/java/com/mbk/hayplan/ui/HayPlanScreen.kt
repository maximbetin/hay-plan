package com.mbk.hayplan.ui

import android.Manifest
import android.app.NotificationManager
import android.app.TimePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.core.content.edit
import com.mbk.hayplan.R
import com.mbk.hayplan.data.*
import com.mbk.hayplan.domain.*
import com.mbk.hayplan.notification.DailyNotificationPreferences
import com.mbk.hayplan.notification.DailyNotificationSettings
import com.mbk.hayplan.notification.DailyPlanScheduler
import com.mbk.hayplan.ui.theme.HayPlanTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

@Composable
fun HayPlanApp(notificationPlace: String? = null, notificationActivity: String? = null) {
    val context = LocalContext.current.applicationContext
    val preferences = remember(context) { context.getSharedPreferences("settings", 0) }
    var languageOverride by remember { mutableStateOf(preferences.getString("language", null)?.let(AppLanguage::fromCode)) }
    val language = languageOverride ?: AppLanguage.fromSystem()
    var dailyNotification by remember { mutableStateOf(DailyNotificationPreferences.read(context)) }
    var notificationsAllowed by remember { mutableStateOf(canPostNotifications(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()) { granted ->
        notificationsAllowed = canPostNotifications(context)
        if (granted) {
            val updated = DailyNotificationPreferences.setEnabled(context, true)
            dailyNotification = updated
            DailyPlanScheduler.replace(context, updated)
        }
    }
    val factory = remember(context) {
        val notified = LocationCatalog.locations.find { it.id == notificationPlace }
        val mine = LocationCatalog.locations.find { it.id == preferences.getString("place", null) }
        val requested = ActivityType.entries.find {
            it.name == (if (notified != null) notificationActivity else preferences.getString("activity", null))
        } ?: ActivityType.BEACH
        val activity = if (notified != null && !pickable(notified, requested)) ActivityType.HIKING else requested
        val area = notified?.area
            ?: initialArea(preferences.getString("area", null) ?: mine?.area?.name, ZoneId.systemDefault())
        viewModelFactory {
            initializer {
                HayPlanViewModel(ForecastRepository(OpenMeteoClient(
                    ForecastCache(File(context.noBackupFilesDir, "forecasts")),
                )), initialArea = area, myPlace = mine?.id, initialActivity = activity, openedPlace = notified?.id)
            }
        }
    }
    val model: HayPlanViewModel = viewModel(factory = factory)
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (isActive) {
                model.onVisibleTick()
                notificationsAllowed = canPostNotifications(context)
                delay(60_000)
            }
        }
    }
    LaunchedEffect(Unit) {
        DailyPlanScheduler.ensure(context, dailyNotification)
    }
    CompositionLocalProvider(LocalUiStrings provides UiStrings(language)) {
        HayPlanScreen(
            state = model.uiState,
            onDateSelected = model::selectDate,
            onActivitySelected = { activity ->
                model.selectActivity(activity)
                preferences.edit { putString("activity", activity.name) }
            },
            onAreaSelected = { area ->
                model.useArea(area)
                preferences.edit { putString("area", area.name) }
            },
            onLocationSelected = model::openLocation,
            onMyPlaceChanged = { id ->
                model.markMyPlace(id)
                preferences.edit { putString("place", id) }
            },
            onBack = model::closeLocation,
            onRefresh = model::refresh,
            language = language,
            dailyNotification = dailyNotification,
            notificationsAllowed = notificationsAllowed,
            onDailyNotificationEnabled = { enabled ->
                if (!enabled) {
                    val updated = DailyNotificationPreferences.setEnabled(context, false)
                    dailyNotification = updated
                    DailyPlanScheduler.replace(context, updated)
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                ) {
                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else if (!canPostNotifications(context)) {
                    val updated = DailyNotificationPreferences.setEnabled(context, true)
                    dailyNotification = updated
                    DailyPlanScheduler.replace(context, updated)
                    context.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
                        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    })
                } else {
                    val updated = DailyNotificationPreferences.setEnabled(context, true)
                    dailyNotification = updated
                    DailyPlanScheduler.replace(context, updated)
                }
            },
            onDailyNotificationTimeSelected = { time ->
                val updated = DailyNotificationPreferences.setTime(context, time)
                dailyNotification = updated
                DailyPlanScheduler.replace(context, updated)
            },
            followsSystem = languageOverride == null,
            onLanguageSelected = { selected ->
                preferences.edit { putString("language", selected?.code) }
                languageOverride = selected
            },
            onNotificationPlace = { id ->
                dailyNotification = DailyNotificationPreferences.setPlace(context, id)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HayPlanScreen(
    state: HayPlanUiState,
    onDateSelected: (LocalDate) -> Unit = {},
    onActivitySelected: (ActivityType) -> Unit = {},
    onLocationSelected: (String) -> Unit = {},
    onMyPlaceChanged: (String?) -> Unit = {},
    onBack: () -> Unit = {},
    onRefresh: () -> Unit = {},
    language: AppLanguage = AppLanguage.ENGLISH,
    dailyNotification: DailyNotificationSettings = DailyNotificationSettings(),
    notificationsAllowed: Boolean = true,
    onDailyNotificationEnabled: (Boolean) -> Unit = {},
    onDailyNotificationTimeSelected: (LocalTime) -> Unit = {},
    onAreaSelected: (PlaceArea) -> Unit = {},
    onNotificationPlace: (String?) -> Unit = {},
    followsSystem: Boolean = true,
    onLanguageSelected: (AppLanguage?) -> Unit = {},
    deviceZone: ZoneId = ZoneId.systemDefault(),
) {
    val opened = state.opened
    val activity = state.activity
    val date = state.planDate
    val today = state.now.toLocalDate()
    val homeScroll = rememberLazyListState()
    var showAll by rememberSaveable(activity, state.area, date) { mutableStateOf(false) }
    LaunchedEffect(activity, state.area, date) { homeScroll.scrollToItem(0) }
    BackHandler(enabled = opened != null, onBack = onBack)
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (opened != null) DetailHeader(opened.location, activity, opened.location.id == state.myPlaceId, onBack) {
                onMyPlaceChanged(if (it) opened.location.id else null)
            } else HomeHeader(state.area, onAreaSelected) {
                SettingsMenu(state, onRefresh, language, followsSystem, onLanguageSelected, dailyNotification,
                    notificationsAllowed, onDailyNotificationEnabled, onDailyNotificationTimeSelected, onNotificationPlace)
            }
            // An inland place has nothing to compare: it is offered for walks only.
            if (opened == null || opened.location.coast != null)
                ActivitySwitch(activity, Modifier.padding(horizontal = 16.dp), onActivitySelected)
            Spacer(Modifier.height(8.dp))
            val days = remember(state.week, activity, state.openedLocationId, state.myPlaceId, state.forecasts) { state.stripDays() }
            DayStrip(days, date, today, onDateSelected)
            val zone = opened?.location?.zone ?: state.area.zone
            if (zone.rules.getOffset(state.nowInstant) != deviceZone.rules.getOffset(state.nowInstant))
                Text(localizedString(if (zone == PlaceArea.GRAN_CANARIA.zone) R.string.canary_time else R.string.mainland_time),
                    Modifier.padding(start = 18.dp, top = 6.dp), style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.message?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.padding(top = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(LocalUiStrings.current(it), Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            PullToRefreshBox(isRefreshing = state.isLoading, onRefresh = onRefresh, modifier = Modifier.weight(1f)) {
                // The detail slides over the overview so a tap answers at once, and the overview keeps its scroll.
                AnimatedContent(
                    targetState = opened?.location?.id,
                    transitionSpec = {
                        if (targetState != null) slideInHorizontally { it / 3 } + fadeIn() togetherWith fadeOut()
                        else fadeIn() togetherWith slideOutHorizontally { it / 3 } + fadeOut()
                    },
                    label = "location",
                ) { openedId ->
                    val detail = openedId?.let { id -> state.forecasts.find { it.location.id == id } }
                    if (detail != null) DetailPane(state, detail, date, language)
                    else HomeOverview(state, homeScroll, showAll, { showAll = !showAll }, onLocationSelected)
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(area: PlaceArea, onAreaSelected: (PlaceArea) -> Unit, settings: @Composable () -> Unit) {
    var choosing by remember { mutableStateOf(false) }
    val change = localizedString(R.string.change_area)
    val colors = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 8.dp, end = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Box {
            Surface(onClick = { choosing = true }, shape = RoundedCornerShape(50), color = colors.surface,
                border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
                modifier = Modifier.semantics { onClick(label = change) { choosing = true; true } }) {
                Row(Modifier.heightIn(min = 48.dp).padding(start = 12.dp, end = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(painterResource(R.drawable.ic_place), contentDescription = null, Modifier.size(22.dp), tint = colors.primary)
                    Text(areaLabel(area), Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold, maxLines = 1)
                    Icon(painterResource(R.drawable.ic_expand), contentDescription = null, Modifier.size(24.dp),
                        tint = colors.onSurfaceVariant)
                }
            }
            DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                PlaceArea.entries.forEach { option ->
                    DropdownMenuItem(text = { Text(areaLabel(option)) },
                        leadingIcon = { RadioButton(selected = option == area, onClick = null) },
                        onClick = { choosing = false; onAreaSelected(option) })
                }
            }
        }
        Spacer(Modifier.weight(1f))
        settings()
    }
}

/** The place, what its forecast refers to, and the star that makes it the user's own. */
@Composable
private fun DetailHeader(place: HayPlanLocation, activity: ActivityType, isMine: Boolean, onBack: () -> Unit,
                         onMineChanged: (Boolean) -> Unit) {
    val reference = (if (activity == ActivityType.BEACH) place.coast?.name else place.weatherReference)?.takeIf { it != place.name }
    Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconButton(onClick = onBack) {
            Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = localizedString(R.string.back))
        }
        Column(Modifier.weight(1f).padding(horizontal = 4.dp)) {
            Text(place.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(reference ?: place.region, style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconToggleButton(checked = isMine, onCheckedChange = onMineChanged) {
            Icon(painterResource(if (isMine) R.drawable.ic_star else R.drawable.ic_star_outline),
                contentDescription = localizedString(R.string.my_place),
                tint = if (isMine) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActivitySwitch(activity: ActivityType, modifier: Modifier, onSelected: (ActivityType) -> Unit) {
    val strings = LocalUiStrings.current
    SingleChoiceSegmentedButtonRow(modifier.fillMaxWidth()) {
        ActivityType.entries.forEachIndexed { index, option ->
            SegmentedButton(selected = option == activity, onClick = { onSelected(option) },
                shape = SegmentedButtonDefaults.itemShape(index, ActivityType.entries.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    activeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                    inactiveContainerColor = Color.Transparent),
                icon = { Icon(painterResource(option.icon), contentDescription = null, Modifier.size(18.dp)) },
                label = { Text(strings.activity(option), fontWeight = FontWeight.SemiBold) })
        }
    }
}

@Composable
private fun SettingsMenu(
    state: HayPlanUiState,
    onRefresh: () -> Unit,
    language: AppLanguage,
    followsSystem: Boolean,
    onLanguageSelected: (AppLanguage?) -> Unit,
    dailyNotification: DailyNotificationSettings,
    notificationsAllowed: Boolean,
    onDailyNotificationEnabled: (Boolean) -> Unit,
    onDailyNotificationTimeSelected: (LocalTime) -> Unit,
    onNotificationPlace: (String?) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val notificationTime = dailyNotification.time.format(CLOCK)
    val alertPlace = LocationCatalog.locations.find { it.id == dailyNotification.placeId }
    val mine = LocationCatalog.locations.find { it.id == state.myPlaceId }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(painterResource(R.drawable.ic_settings), contentDescription = localizedString(R.string.settings))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(text = { Text(localizedString(R.string.refresh)) }, enabled = !state.isLoading,
                leadingIcon = { Icon(painterResource(R.drawable.ic_refresh), contentDescription = null) },
                onClick = { expanded = false; onRefresh() })
            HorizontalDivider()
            DropdownMenuItem(
                text = {
                    Column {
                        Text(localizedString(R.string.daily_notification))
                        Text(alertPlace?.name ?: localizedString(R.string.alert_default), style = MaterialTheme.typography.bodySmall)
                        Text(when {
                            notificationsAllowed -> localizedString(R.string.daily_notification_around, notificationTime)
                            dailyNotification.enabled -> localizedString(R.string.notification_blocked)
                            else -> localizedString(R.string.notification_permission_required)
                        }, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                },
                trailingIcon = { Switch(checked = dailyNotification.enabled, onCheckedChange = null) },
                onClick = { expanded = false; onDailyNotificationEnabled(!dailyNotification.enabled) },
            )
            DropdownMenuItem(text = { Text(localizedString(R.string.daily_notification_time, notificationTime)) }, onClick = {
                expanded = false
                TimePickerDialog(context, { _, hour, minute -> onDailyNotificationTimeSelected(LocalTime.of(hour, minute)) },
                    dailyNotification.time.hour, dailyNotification.time.minute, true).show()
            })
            if (mine != null && mine.id != alertPlace?.id) DropdownMenuItem(
                text = { Text(localizedString(R.string.alert_here, mine.name)) }, onClick = { onNotificationPlace(mine.id) })
            if (alertPlace != null) DropdownMenuItem(
                text = { Text(localizedString(R.string.alert_reset)) }, onClick = { onNotificationPlace(null) })
            HorizontalDivider()
            Text(localizedString(R.string.language), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            (listOf(null) + AppLanguage.entries).forEach { option ->
                DropdownMenuItem(
                    text = { Text(option?.displayName ?: localizedString(R.string.system_language)) },
                    leadingIcon = { RadioButton(selected = if (option == null) followsSystem
                        else !followsSystem && language == option, onClick = null) },
                    onClick = { expanded = false; onLanguageSelected(option) },
                )
            }
        }
    }
}

@Composable
internal fun OverviewFooter(state: HayPlanUiState, reference: LocationForecast?) {
    Column {
        if (state.forecasts.isNotEmpty()) Text(localizedString(R.string.comfort_disclaimer),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SourceLine(reference, state.activity)
    }
}

/** When the forecast was fetched and the attribution its licence asks for. */
@Composable
private fun SourceLine(place: LocationForecast?, activity: ActivityType) {
    val uriHandler = LocalUriHandler.current
    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), itemVerticalAlignment = Alignment.CenterVertically) {
        place?.forActivity(activity)?.sources?.minOfOrNull { it.fetchedAt }?.let {
            Text(updatedLabel(it, LocalUiStrings.current, place.location.zone), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/") }, contentPadding = PaddingValues(horizontal = 4.dp)) {
            Text("Open-Meteo · CC BY 4.0", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun DetailPane(state: HayPlanUiState, opened: LocationForecast, date: LocalDate, language: AppLanguage) {
    val activity = state.activity
    val isToday = date == state.now.toLocalDate()
    val coastal = opened.location.coast != null
    val outlook = remember(state.week, activity, date, opened.location.id) { state.outlooksOn(date)[opened.location.id] }
    val label = if (isToday) R.string.remaining_daylight else R.string.daylight_overall
    val data = opened.forActivity(activity)
    val byTime = remember(data.hours) { data.hours.associateBy { it.time } }
    val target = remember(opened.location.id, date, activity) { mutableStateOf<DetailTarget?>(null) }
    val summary = remember(outlook, data.hours, coastal) { outlook?.let { dayWeatherSummary(it, data.hours, coastal) } }
    val glance = remember(outlook, data.hours) { outlook?.let { weatherGlance(it.hourly, data.hours) } }
    val context = listOfNotNull(if (isToday) localizedString(label) else formatDate(date, state.now.toLocalDate(), language),
        localizedString(R.string.later_outlook).takeIf { isLaterOutlook(date, state.now.toLocalDate()) }).joinToString(" · ")
    val scroll = rememberLazyListState()
    LaunchedEffect(date, activity) { scroll.scrollToItem(0) }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 24.dp)) {
        if (outlook == null) item {
            Text(localizedString(if (state.isLoading || state.needsPlanning) R.string.loading_forecasts else R.string.no_forecasts))
        } else {
            outlookDetails(outlook, glance, isToday, context, byTime, notices = { DataNotice(data, state.nowInstant) }, target = target)
        }
        if (activity == ActivityType.BEACH && coastal) item {
            Text(localizedString(R.string.sea_estimate), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { SourceLine(opened, activity) }
    }
    if (outlook != null) DetailSheet(target, outlook, summary, label,
        forecastContextLabel(opened.location, activity, date, language), coastal)
}

private fun canPostNotifications(context: android.content.Context): Boolean {
    val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return permissionGranted && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
}

@Composable
internal fun DataNotice(data: ActivityForecastData, now: Instant) {
    val strings = LocalUiStrings.current
    val warnings = buildList<Pair<String, Boolean>> {
        addAll(data.errors.map { strings(it) to true })
        if (data.sources.any { it.refreshFailed }) add(localizedString(R.string.refresh_failed) to false)
        else if (data.sources.any { !ForecastCache.isFresh(it.fetchedAt, now) }) add(localizedString(R.string.forecast_outdated) to false)
        if (data.sources.any { it.persistenceFailed }) add(localizedString(R.string.save_failed) to false)
    }
    warnings.forEach { (text, error) ->
        val description = localizedString(R.string.notice_description, text)
        Text(text, Modifier.semantics { contentDescription = description },
            style = MaterialTheme.typography.bodySmall,
            color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary)
    }
}

@Preview(showBackground = true, widthDp = 390, heightDp = 850)
@Composable
private fun HayPlanScreenPreview() {
    val date = LocalDate.of(2026, 9, 3)
    val data = ActivityForecastData(SampleForecast.forDate(date))
    val forecasts = LocationCatalog.locations.map { location ->
        val weather = data.copy(hours = data.hours.map { it.copy(seaTemperatureC = null, waveHeightM = null) })
        LocationForecast(location, weather, if (location.coast != null) data else weather)
    }
    HayPlanTheme {
        HayPlanScreen(HayPlanUiState(forecasts = forecasts, dates = listOf(date), selectedDate = date,
            now = date.atTime(11, 0), isLoading = false).planned())
    }
}

/** A picture for each activity, so the choice reads without the (playful, per-language) name. */
internal val ActivityType.icon: Int get() = when (this) {
    ActivityType.BEACH -> R.drawable.ic_beach
    ActivityType.HIKING -> R.drawable.ic_walk
}

@Composable
internal fun canaryLabel(place: HayPlanLocation): String? =
    if (place.zone != place.area.zone) localizedString(R.string.canary_time) else null

@Composable
internal fun areaLabel(area: PlaceArea) = localizedString(when (area) {
    PlaceArea.ASTURIAS -> R.string.area_asturias
    PlaceArea.GRAN_CANARIA -> R.string.area_gran_canaria
    PlaceArea.SPAIN -> R.string.area_spain
})
