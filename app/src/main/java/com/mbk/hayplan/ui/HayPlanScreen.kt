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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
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
import androidx.compose.ui.semantics.clearAndSetSemantics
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
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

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
        val requested = ActivityType.entries.find {
            it.name == (if (notified != null) notificationActivity else preferences.getString("activity", null))
        } ?: ActivityType.BEACH
        val activity = if (notified != null && !pickable(notified, requested)) ActivityType.HIKING else requested
        val place = notified ?: LocationCatalog.locations.find {
            it.id == preferences.getString("place", null) && pickable(it, activity)
        }
        viewModelFactory {
            initializer {
                HayPlanViewModel(ForecastRepository(OpenMeteoClient(
                    ForecastCache(File(context.noBackupFilesDir, "forecasts")),
                )), initialArea = place?.area ?: initialArea(preferences.getString("area", null), ZoneId.systemDefault()),
                    initialPlace = place?.id, initialActivity = activity, fromNotification = notified != null)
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
            onWeekSelected = model::showWeek,
            onDayOpened = model::openDay,
            onActivitySelected = { activity ->
                model.selectActivity(activity)
                preferences.edit { putString("activity", activity.name) }
            },
            onAreaSelected = { area ->
                model.useArea(area)
                preferences.edit { putString("area", area.name); remove("place") }
            },
            onLocationSelected = model::openLocation,
            onPlaceSelected = { id ->
                model.selectLocation(id)
                preferences.edit {
                    putString("area", model.uiState.area.name)
                    putString("place", id)
                    putString("activity", model.uiState.activity.name)
                }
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

@Composable
fun HayPlanScreen(
    state: HayPlanUiState,
    onDateSelected: (LocalDate) -> Unit = {},
    onWeekSelected: () -> Unit = {},
    onDayOpened: (String, LocalDate) -> Unit = { _, _ -> },
    onActivitySelected: (ActivityType) -> Unit = {},
    onLocationSelected: (String) -> Unit = {},
    onPlaceSelected: (String) -> Unit = {},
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
) {
    val strings = LocalUiStrings.current
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val notificationTime = dailyNotification.time.format(SETTINGS_TIME)
    val notificationSubtitle = when {
        notificationsAllowed -> localizedString(R.string.daily_notification_around, notificationTime)
        dailyNotification.enabled -> localizedString(R.string.notification_blocked)
        else -> localizedString(R.string.notification_permission_required)
    }
    val showTimePicker = {
        showSettings = false
        TimePickerDialog(context, { _, hour, minute ->
            onDailyNotificationTimeSelected(LocalTime.of(hour, minute))
        }, dailyNotification.time.hour, dailyNotification.time.minute, true).show()
    }
    val opened = state.opened
    val activity = state.activity
    val date = state.planDate
    val plan = state.plan?.takeIf { it.date == date && it.activity == activity }
    val outlooks = plan?.outlooks.orEmpty()
    val precision = scorePrecision(date, state.now.toLocalDate())
    val weekScroll = rememberLazyListState()
    val dayScroll = rememberLazyListState()
    val gridScroll = rememberScrollState()
    var weekAll by rememberSaveable(activity, state.area) { mutableStateOf(false) }
    var dayAll by rememberSaveable(activity, state.area, date) { mutableStateOf(false) }
    LaunchedEffect(activity, state.area, state.selectedLocationId) {
        weekScroll.scrollToItem(0)
        gridScroll.scrollTo(0)
    }
    LaunchedEffect(activity, state.area, date, state.selectedLocationId) { dayScroll.scrollToItem(0) }
    var choosingPlace by rememberSaveable { mutableStateOf(false) }
    val weekRanked = remember(state.week, state.area, activity, state.forecasts, state.selectedLocationId) {
        state.rankedPlaces(state.area).distinctDestinations(activity, state.selectedLocationId)
    }
    val chosen = state.forecasts.find { it.location.id == state.selectedLocationId && pickable(it.location, activity) }
    val selectedPlace = chosen ?: weekRanked.firstOrNull()
    val current = opened ?: chosen
    val alertPlace = LocationCatalog.locations.find { it.id == dailyNotification.placeId }
    BackHandler(enabled = opened == null && !state.weekView, onBack = onWeekSelected)
    BackHandler(enabled = opened != null, onBack = onBack)
    Scaffold(containerColor = MaterialTheme.colorScheme.background) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Row(Modifier.fillMaxWidth().padding(start = if (opened != null) 6.dp else 18.dp, top = 8.dp, end = 6.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                if (opened != null) IconButton(onClick = onBack) {
                    Icon(painterResource(R.drawable.ic_arrow_back), contentDescription = localizedString(R.string.back))
                }
                Box(Modifier.weight(1f)) {
                    PlaceSwitcher(current?.location, state.area, heading = true) { choosingPlace = true }
                }
                Box {
                    IconButton(onClick = { showSettings = true }) {
                        Icon(painterResource(R.drawable.ic_settings), contentDescription = localizedString(R.string.settings))
                    }
                    DropdownMenu(expanded = showSettings, onDismissRequest = { showSettings = false }) {
                        DropdownMenuItem(
                            text = {
                                Column {
                                    Text(localizedString(R.string.daily_notification))
                                    Text(alertPlace?.name ?: localizedString(R.string.alert_default),
                                        style = MaterialTheme.typography.bodySmall)
                                    Text(notificationSubtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            },
                            trailingIcon = { Switch(checked = dailyNotification.enabled, onCheckedChange = null) },
                            onClick = {
                                showSettings = false
                                onDailyNotificationEnabled(!dailyNotification.enabled)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text(localizedString(R.string.daily_notification_time, notificationTime)) },
                            onClick = showTimePicker,
                        )
                        if (current != null && current.location.id != alertPlace?.id) DropdownMenuItem(
                            text = { Text(localizedString(R.string.alert_here, current.location.name)) },
                            onClick = { onNotificationPlace(current.location.id) },
                        )
                        if (alertPlace != null) DropdownMenuItem(
                            text = { Text(localizedString(R.string.alert_reset)) },
                            onClick = { onNotificationPlace(null) },
                        )
                        HorizontalDivider()
                        Text(localizedString(R.string.language), Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                        DropdownMenuItem(
                            text = { Text(localizedString(R.string.system_language)) },
                            leadingIcon = { RadioButton(selected = followsSystem, onClick = null) },
                            onClick = { onLanguageSelected(null); showSettings = false },
                        )
                        AppLanguage.entries.forEach { option ->
                            DropdownMenuItem(
                                text = { Text(option.displayName) },
                                leadingIcon = { RadioButton(selected = !followsSystem && language == option, onClick = null) },
                                onClick = {
                                    onLanguageSelected(option)
                                    showSettings = false
                                },
                            )
                        }
                    }
                }
                IconButton(onClick = onRefresh, enabled = !state.isLoading) {
                    if (state.isLoading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Icon(painterResource(R.drawable.ic_refresh), contentDescription = localizedString(R.string.refresh))
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActivityType.entries.forEach { option ->
                    FilterChip(selected = state.activity == option,
                        onClick = { onActivitySelected(option) },
                        label = { ChipLabel(strings.activity(option)) },
                        leadingIcon = { Icon(painterResource(option.icon), contentDescription = null,
                            Modifier.size(18.dp)) },
                        colors = choiceChipColors(),
                        modifier = Modifier.weight(1f))
                }
            }
            DateStrip(state, onDateSelected, onWeekSelected)
            if (state.area == PlaceArea.GRAN_CANARIA || opened?.location?.zone == PlaceArea.GRAN_CANARIA.zone)
                Text(localizedString(R.string.canary_time), Modifier.padding(horizontal = 18.dp),
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            state.message?.let {
                Surface(color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) {
                    Text(strings(it), Modifier.fillMaxWidth().padding(16.dp))
                }
            }
            // The detail slides over the overview so a card tap answers at once, and the overview keeps its scroll.
            AnimatedContent(
                targetState = opened?.location?.id,
                modifier = Modifier.weight(1f),
                transitionSpec = {
                    if (targetState != null) slideInHorizontally { it / 3 } + fadeIn() togetherWith fadeOut()
                    else fadeIn() togetherWith slideOutHorizontally { it / 3 } + fadeOut()
                },
                label = "location",
            ) { openedId ->
                val detail = openedId?.let { id -> state.forecasts.find { it.location.id == id } }
                when {
                    state.forecasts.isNotEmpty() && plan == null ->
                        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(localizedString(R.string.loading_forecasts))
                        }
                    detail != null ->
                        DetailPane(state, detail, outlooks[detail.location.id], date, activity, precision, language)
                    state.weekView -> WeekOverview(state, activity, selectedPlace, weekRanked, weekScroll, onDayOpened,
                        gridScroll, weekAll, { weekAll = !weekAll }, onActivitySelected) {
                        overviewFooter(state, activity, selectedPlace)
                    }
                    else -> OverviewList(state, plan, outlooks, date, activity, precision, dayScroll,
                        onDateSelected, onLocationSelected, dayAll, { dayAll = !dayAll }, chosen)
                }
            }
        }
    }
    if (choosingPlace) {
        PlacePicker(state, current?.location,
            onArea = { choosingPlace = false; onAreaSelected(it) },
            onDismiss = { choosingPlace = false },
            onSelected = { id -> choosingPlace = false; onPlaceSelected(id) })
    }
}

/**
 * The place name as an obvious control in the app's own teal: an outlined pill with a pin, the region
 * underneath and a chevron, so it never reads as a plain title. Opens [PlacePicker].
 */
@Composable
private fun PlaceSwitcher(place: HayPlanLocation?, area: PlaceArea, modifier: Modifier = Modifier, heading: Boolean = false,
    onClick: () -> Unit) {
    val changePlace = localizedString(R.string.change_place)
    val colors = MaterialTheme.colorScheme
    Surface(onClick = onClick, shape = RoundedCornerShape(50), color = colors.surface,
        contentColor = colors.onSurface, border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
        modifier = modifier.semantics { onClick(label = changePlace) { onClick(); true } }) {
        Row(Modifier.heightIn(min = 48.dp).padding(start = 12.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(painterResource(R.drawable.ic_place), contentDescription = null, Modifier.size(22.dp),
                tint = colors.primary)
            Column(Modifier.weight(1f, fill = !heading)) {
                Text(place?.name ?: areaLabel(area), if (heading) Modifier.semantics { heading() } else Modifier,
                    style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(place?.region ?: localizedString(R.string.auto_places), style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(painterResource(R.drawable.ic_expand), contentDescription = null, Modifier.size(24.dp),
                tint = colors.onSurfaceVariant)
        }
    }
}

/**
 * Places grouped by area, each ranked by its best day this week. The list opens
 * on the current place's group; picking a place swaps the week or the detail in place.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlacePicker(
    state: HayPlanUiState,
    current: HayPlanLocation?,
    onArea: (PlaceArea) -> Unit,
    onDismiss: () -> Unit,
    onSelected: (String) -> Unit,
) {
    val week = state.week
    var area by rememberSaveable { mutableStateOf(current?.area ?: state.area) }
    val byDate = !state.weekView || state.opened != null
    val today = state.nowIn(area).toLocalDate()
    val places = remember(week, state.plan, area, state.activity, byDate, state.forecasts) {
        state.rankedPlaces(area, byDate)
    }
    val listState = rememberLazyListState()
    LaunchedEffect(area) { listState.scrollToItem(0) }
    val locale = if (LocalUiStrings.current.language == AppLanguage.SPANISH) Locale.forLanguageTag("es-ES")
        else Locale.ENGLISH
    ModalBottomSheet(onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Text(localizedString(R.string.choose_place), Modifier.padding(horizontal = 22.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        FlowRow(Modifier.fillMaxWidth().padding(start = 18.dp, top = 8.dp, end = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PlaceArea.entries.forEach { option ->
                FilterChip(selected = area == option, onClick = { area = option },
                    colors = choiceChipColors(), label = {
                        Text(areaLabel(option), fontWeight = FontWeight.SemiBold)
                    })
            }
        }
        TextButton(onClick = { onArea(area) }, enabled = places.isNotEmpty(), modifier = Modifier.fillMaxWidth()) {
            Text(localizedString(R.string.compare_area, areaLabel(area)))
        }
        Text(if (byDate) formatDate(state.planDate, today, LocalUiStrings.current.language)
            else localizedString(R.string.week_best), Modifier.padding(horizontal = 22.dp),
            style = MaterialTheme.typography.labelMedium)
        if (places.isEmpty()) Text(localizedString(if (state.isLoading) R.string.loading_forecasts
            else R.string.no_forecasts), Modifier.padding(22.dp))
        LazyColumn(state = listState, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 24.dp)) {
            items(places, key = { it.location.id }) { forecast ->
                val location = forecast.location
                val best = if (byDate) state.plan?.outlooks?.get(location.id)?.let { DatedOutlook(state.planDate, it) }
                    else week?.outlooks?.get(location.id)?.let { bestDay(it, today) }
                val day = best?.outlook?.day
                val isCurrent = location.id == current?.id
                // Which beach or town the forecast is for; inland towns only appear when walking.
                val detail = if (week?.activity == ActivityType.BEACH) location.coast?.name
                    else location.weatherReference ?: location.region.takeIf { location.area == PlaceArea.SPAIN }
                Surface(onClick = { onSelected(location.id) }, shape = RoundedCornerShape(14.dp),
                    color = if (isCurrent) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                    modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) { selected = isCurrent }) {
                    Row(Modifier.heightIn(min = 56.dp).padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Icon(painterResource(R.drawable.ic_place), contentDescription = null, Modifier.size(20.dp),
                            tint = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline)
                        Column(Modifier.weight(1f)) {
                            Text(location.name, style = MaterialTheme.typography.bodyLarge,
                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1, overflow = TextOverflow.Ellipsis)
                            detail?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        best?.takeIf { !byDate && day != null }?.let {
                            Text(it.date.dayOfWeek.getDisplayName(TextStyle.SHORT, locale).removeSuffix("."),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                        }
                        RatingValue(day?.rating, day?.score,
                            showExactScore = best?.date?.let { scorePrecision(it, today) == ScorePrecision.EXACT } == true,
                            compact = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewList(
    state: HayPlanUiState,
    plan: DayPlan?,
    outlooks: Map<String, ActivityOutlook>,
    date: LocalDate,
    activity: ActivityType,
    precision: ScorePrecision,
    scroll: LazyListState,
    onDateSelected: (LocalDate) -> Unit,
    onLocationSelected: (String) -> Unit,
    showAll: Boolean, onToggleAll: () -> Unit, chosen: LocationForecast?,
) {
    val strings = LocalUiStrings.current
    val today = state.now.toLocalDate()
    val ranked = if (plan == null) emptyList() else state.rankedPlaces(state.area, true)
        .distinctDestinations(activity, chosen?.location?.id)
    val daylightFinished = daylightHasEnded(date, state.now, ranked.mapNotNull { outlooks[it.location.id] })
    val tomorrow = state.dates.firstOrNull { it.isAfter(date) }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)) {
        forecastConfidenceLabel(date, today)?.let { confidence -> item {
            Text(strings(confidence), style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
        if (ranked.isEmpty() && state.message == null) item {
            Text(localizedString(if (state.isLoading) R.string.loading_forecasts else R.string.no_forecasts))
        }
        if (daylightFinished) item {
            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(localizedString(R.string.no_daylight_remains),
                        Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold)
                    tomorrow?.let { next ->
                        TextButton(onClick = { onDateSelected(next) }) {
                            Text(localizedString(R.string.view_tomorrow))
                        }
                    }
                }
            }
        } else {
            if (chosen != null && chosen in ranked) item(key = "chosen") {
                TownCard(chosen, outlooks.getValue(chosen.location.id), activity, state.nowInstant, precision,
                    pinned = true) { onLocationSelected(chosen.location.id) }
            }
            val visible = (if (showAll) ranked else ranked.take(VISIBLE_LOCATION_LIMIT)).filterNot { it == chosen }
            if (visible.isNotEmpty()) item { SectionHeading(localizedString(R.string.places_ranked)) }
            items(visible,
                key = { it.location.id }) { forecast ->
                TownCard(forecast, outlooks.getValue(forecast.location.id), activity,
                    state.nowInstant, precision) { onLocationSelected(forecast.location.id) }
            }
            if (ranked.size > VISIBLE_LOCATION_LIMIT) item {
                TextButton(onClick = onToggleAll, modifier = Modifier.fillMaxWidth()) {
                    Text(if (showAll) localizedString(R.string.show_top_ten)
                        else localizedString(R.string.show_all_places))
                }
            }
        }
        overviewFooter(state, activity, chosen ?: ranked.firstOrNull())
    }
}

private fun LazyListScope.overviewFooter(state: HayPlanUiState, activity: ActivityType, reference: LocationForecast?) = item(key = "footer") {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        if (state.forecasts.isNotEmpty()) {
            Text(localizedString(R.string.comfort_disclaimer),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp),
            itemVerticalAlignment = Alignment.CenterVertically) {
            if (reference != null) UpdatedLabel(reference.forActivity(activity).sources.minOfOrNull { it.fetchedAt },
                reference.location.zone)
            AttributionLink()
        }
    }
}

@Composable
private fun DetailPane(
    state: HayPlanUiState,
    opened: LocationForecast,
    outlook: ActivityOutlook?,
    date: LocalDate,
    activity: ActivityType,
    precision: ScorePrecision,
    language: AppLanguage,
) {
    val strings = LocalUiStrings.current
    val today = state.now.toLocalDate()
    val remaining = date == today
    val coastal = opened.location.coast != null
    val label = if (remaining) R.string.remaining_daylight else R.string.daylight_overall
    val data = opened.forActivity(activity)
    val byTime = remember(data.hours) { data.hours.associateBy { it.time } }
    val target = remember(opened.location.id, date, activity) { mutableStateOf<DetailTarget?>(null) }
    val summary = remember(outlook, data.hours, coastal) { outlook?.let { dayWeatherSummary(it, data.hours, coastal) } }
    val scroll = rememberLazyListState()
    LaunchedEffect(date, activity) { scroll.scrollToItem(0) }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(18.dp)) {
        item {
            Text(listOfNotNull(formatDate(date, today, language),
                opened.location.coast?.name.takeIf { activity == ActivityType.BEACH }).joinToString(" · "),
                Modifier.padding(bottom = 8.dp), style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold)
        }
        forecastConfidenceLabel(date, today)?.let { confidence -> item {
            Text(strings(confidence), Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } }
        if (outlook != null) {
            val sourceLine = listOfNotNull(
                sourceLabel(opened.location, activity, outlook.marineCoverage, strings),
                data.sources.minOfOrNull { it.fetchedAt }?.let { updatedLabel(it, strings, opened.location.zone) },
            ).joinToString(" · ").ifEmpty { null }
            outlookDetails(outlook, summary, label, remaining, coastal, precision,
                byTime, sourceLine,
                notices = {
                    DataNotice(data, state.nowInstant)
                }, target = target)
        }
        if (activity == ActivityType.BEACH && coastal) item {
            Text(localizedString(R.string.sea_estimate), style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        item { Box(Modifier.padding(top = 14.dp)) { AttributionLink() } }
    }
    if (outlook != null) DetailSheet(target, outlook, summary, label,
        forecastContextLabel(opened.location, activity, date, language), coastal, precision)
}

@Composable
private fun AttributionLink() {
    val uriHandler = LocalUriHandler.current
    TextButton(onClick = { uriHandler.openUri("https://open-meteo.com/") },
        contentPadding = PaddingValues(horizontal = 4.dp)) {
        Text("Open-Meteo · CC BY 4.0", style = MaterialTheme.typography.bodySmall)
    }
}

private fun canPostNotifications(context: android.content.Context): Boolean {
    val permissionGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return permissionGranted && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()
}

private val SETTINGS_TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

@Composable
private fun DateStrip(state: HayPlanUiState, onDateSelected: (LocalDate) -> Unit, onWeekSelected: () -> Unit) {
    val strings = LocalUiStrings.current
    val scroll = rememberLazyListState()
    // The grid is an overview; once a place is open, the strip shows the day that place is showing.
    val weekShown = state.weekView && state.openedLocationId == null
    LaunchedEffect(state.selectedDate, weekShown) {
        // Item 0 is the Week chip, so each date sits one position later.
        val index = if (weekShown) 0 else state.dates.indexOf(state.selectedDate).takeIf { it >= 0 }?.plus(1)
        if (index != null && scroll.layoutInfo.visibleItemsInfo.none { it.index == index && it.offset >= 0 &&
            it.offset + it.size <= scroll.layoutInfo.viewportEndOffset }) scroll.scrollToItem(index)
    }
    LazyRow(state = scroll, contentPadding = PaddingValues(horizontal = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (state.dates.isNotEmpty()) item(key = "week") {
            FilterChip(selected = weekShown, onClick = onWeekSelected,
                label = { ChipLabel(localizedString(R.string.week)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                ))
        }
        items(state.dates, key = { it.toString() }) { date ->
            FilterChip(selected = !weekShown && date == state.selectedDate, onClick = { onDateSelected(date) },
                label = { ChipLabel(formatDate(date, state.now.toLocalDate(), strings.language)) },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    selectedLabelColor = MaterialTheme.colorScheme.onSurface,
                ))
        }
    }
}

/** Dates stay neutral because they are position, not a choice; activity uses the selected tint. */
@Composable
private fun choiceChipColors() = FilterChipDefaults.filterChipColors(
    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
)

@Composable
private fun ChipLabel(text: String) {
    Text(text, Modifier.padding(vertical = 6.dp), fontWeight = FontWeight.SemiBold)
}

@Composable
private fun SectionHeading(text: String) {
    Text(text, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold)
}

/** Name and one rating pill, then only what changes a decision: conditions, the best window, a warning. */
@Composable
private fun TownCard(forecast: LocationForecast, outlook: ActivityOutlook, activity: ActivityType,
                     now: Instant, scorePrecision: ScorePrecision, pinned: Boolean = false, onOpen: () -> Unit) {
    val strings = LocalUiStrings.current
    val data = forecast.forActivity(activity)
    val coastal = forecast.location.coast != null
    val summary = remember(outlook, data.hours, coastal) { dayWeatherSummary(outlook, data.hours, coastal) }
    Card(onClick = onOpen, modifier = Modifier.fillMaxWidth().semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val place = forecast.location
                val name = if (activity == ActivityType.BEACH) place.coast?.name else place.weatherReference
                Text(listOfNotNull(place.name.takeUnless { pinned }, name?.takeUnless { !pinned && it == place.name },
                    canaryLabel(place)).joinToString(" · ").ifEmpty { localizedString(R.string.daylight_overall) },
                    Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                RatingValue(outlook.day?.rating, outlook.day?.score,
                    showExactScore = scorePrecision == ScorePrecision.EXACT, compact = true)
                Text("›", Modifier.clearAndSetSemantics { }, style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (outlook.day == null) Text(strings.dayUnavailable(outlook.dayUnavailableReason),
                style = MaterialTheme.typography.bodySmall)
            // The best hours are a highlight: worth a line only when they are worth going for.
            val window = outlook.bestWindow
            if (window != null && window.rating >= Rating.GOOD) Row(Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(localizedString(R.string.best_three_hours), Modifier.weight(1f),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                run {
                    val windowSummary = when {
                        // When only the window's hours remain, repeating the identical range and score reads as an error.
                        scorePrecision != ScorePrecision.HIDDEN && windowCoversAllHours(outlook) ->
                            localizedString(R.string.window_all_remaining_daylight)
                        scorePrecision == ScorePrecision.EXACT ->
                            "${timeRange(window.start, window.end)} · ${window.score}"
                        scorePrecision == ScorePrecision.BAND ->
                            "${timeRange(window.start, window.end)} · ${strings.rating(window.rating)}"
                        else -> strings.rating(window.rating)
                    }
                    Text(windowSummary, style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold, color = currentRatingColor(window.score))
                }
            }
            val primaryPeriod = primaryWarningPeriod(outlook.warningPeriods)
            (primaryPeriod?.warning ?: outlook.day?.warnings?.let(::primaryWarning))?.let { warning ->
                WarningLine(primaryPeriod?.let(strings::warningPeriod) ?: strings(warning), warning)
            }
            summary?.let { DaylightConditions(it, activity) }
            ShortDay(outlook, scorePrecision)
            if (activity == ActivityType.BEACH && coastal && outlook.marineCoverage != MarineCoverage.FULL &&
                ForecastIssue.SEA_UNAVAILABLE !in data.errors)
                Text(strings.coverage(outlook.marineCoverage), style = MaterialTheme.typography.bodySmall)
            DataNotice(data, now)
        }
    }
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

@Composable
private fun UpdatedLabel(updatedAt: Instant?, zone: ZoneId) {
    updatedAt?.let {
        Text(updatedLabel(it, LocalUiStrings.current, zone),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            now = date.atStartOfDay(), isLoading = false).planned())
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
private fun areaLabel(area: PlaceArea) = localizedString(when (area) {
    PlaceArea.ASTURIAS -> R.string.area_asturias
    PlaceArea.GRAN_CANARIA -> R.string.area_gran_canaria
    PlaceArea.SPAIN -> R.string.area_spain
})
