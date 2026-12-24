package com.waktu.app

import android.app.Application
import android.content.Context
import com.waktu.app.alarm.AlarmCoordinator
import com.waktu.app.alarm.AlarmDeliveryStore
import com.waktu.app.alarm.AlarmLedger
import com.waktu.app.alarm.AlarmManagerScheduler
import com.waktu.app.alarm.AlarmNotifications
import com.waktu.app.alarm.AlarmPermissions
import com.waktu.app.alarm.AlarmScheduler
import com.waktu.app.alarm.AzanAudioStore
import com.waktu.app.alarm.DataStoreAlarmSettingsStore
import com.waktu.app.alarm.DataStoreAzanAudioStore
import com.waktu.app.alarm.SharedPreferencesAlarmLedger
import com.waktu.app.data.local.RoomAlarmDeliveryStore
import com.waktu.app.data.local.RoomTimetableStore
import com.waktu.app.data.local.WaktuDatabase
import com.waktu.app.data.preferences.DataStoreAppearanceStore
import com.waktu.app.data.preferences.DataStoreFavouriteZonesStore
import com.waktu.app.data.preferences.SelectedZoneStore
import com.waktu.app.data.places.DataStoreLegacyPlacesSource
import com.waktu.app.data.places.PlacesMigration
import com.waktu.app.data.places.PlacesReadiness
import com.waktu.app.data.places.PlacesRepository
import com.waktu.app.data.places.PlacesZoneSelectionStore
import com.waktu.app.data.remote.HttpTimetableRemote
import com.waktu.app.data.timetable.MalaysiaTime
import com.waktu.app.data.timetable.TimetableRepository
import com.waktu.app.work.RefreshScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Clock

class AppContainer(context: Context) {
    private val appContext = context.applicationContext
    private val database = WaktuDatabase.create(appContext)
    private val timetableStore = RoomTimetableStore(database)
    private val remote = HttpTimetableRemote()

    val clock: Clock = MalaysiaTime.clock()
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val timetableRepository = TimetableRepository(
        remote = remote,
        store = timetableStore,
        clock = clock,
    )
    val placesReadiness = PlacesReadiness()
    val placesRepository = PlacesRepository(
        database,
        clock = clock,
        readiness = placesReadiness,
    )
    private val legacyZones = SelectedZoneStore(appContext)
    private val legacyFavourites = DataStoreFavouriteZonesStore(appContext)
    val placesMigration = PlacesMigration(
        legacySource = DataStoreLegacyPlacesSource(legacyZones, legacyFavourites),
        importer = placesRepository,
        readiness = placesReadiness,
    )
    val selectedZoneStore = PlacesZoneSelectionStore(placesRepository)
    val appearanceStore = DataStoreAppearanceStore(appContext)
    val alarmSettingsStore = DataStoreAlarmSettingsStore(appContext)
    val azanAudioStore: AzanAudioStore = DataStoreAzanAudioStore(appContext)
    val alarmLedger: AlarmLedger = SharedPreferencesAlarmLedger(appContext)
    val alarmDeliveryStore: AlarmDeliveryStore = RoomAlarmDeliveryStore(database.alarmDeliveryDao())
    val alarmScheduler: AlarmScheduler = AlarmManagerScheduler(appContext)
    val alarmCoordinator = AlarmCoordinator(
        scheduler = alarmScheduler,
        ledger = alarmLedger,
        repository = timetableRepository,
        zoneStore = selectedZoneStore,
        settingsSource = alarmSettingsStore,
        clock = clock,
        appScope = appScope,
        capabilities = { AlarmPermissions.read(appContext) },
    )
    val refreshScheduler = RefreshScheduler(appContext)
}

class WaktuApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        AlarmNotifications.createChannel(this)
        container = AppContainer(this)
        container.appScope.launch { container.placesMigration.migrate() }
        container.alarmCoordinator.start()
        container.refreshScheduler.schedulePeriodic()
        container.refreshScheduler.refreshNow()
    }
}
