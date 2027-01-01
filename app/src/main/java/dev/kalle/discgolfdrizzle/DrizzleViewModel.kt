package dev.kalle.discgolfdrizzle

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class DrizzleViewModel(app: Application): AndroidViewModel(app) {
    private val prefs = app.getSharedPreferences("settings",0)
    private val repository = WeatherRepository(app)
    private val forecasts = (app as WeatherApplication).forecasts
    private val savedPoint = runCatching { Point(prefs.getString("name","Uppsala")!!,prefs.getString("lat","59.8586")!!.toDouble(),prefs.getString("lon","17.6389")!!.toDouble()) }.getOrDefault(Point())
    private val locationMutable = MutableStateFlow(LocationState(book=LocationBook.decode(prefs.getString("locations-v1",null),savedPoint)))
    val locations = locationMutable.asStateFlow()
    private val mutable = MutableStateFlow(ScreenState(point=locationMutable.value.book.point))
    val state = mutable.asStateFlow()
    private var job: Job? = null
    private var searchJob: Job? = null
    private var locationJob: Job? = null
    private var foreground = false
    fun updateClock() { mutable.update {it.copy(clock=epoch())} }
    fun start() {
        if(foreground) return
        foreground=true
        refresh()
        if(locations.value.book.selectedId==CURRENT_LOCATION) useCurrentLocation()
        if(locations.value.query.trim().length>=2) searchPlaces(locations.value.query)
    }
    fun stop() {
        foreground=false; job?.cancel(); job=null; searchJob?.cancel(); locationJob?.cancel()
        mutable.update {it.copy(refreshing=false)}
        locationMutable.update {it.copy(searching=false,locating=false)}
    }
    private fun saveLocations(book: LocationBook, removedPlace: RemovedPlace? = locations.value.removedPlace) {
        val previous = locations.value.book
        prefs.edit().putString("locations-v1",book.encode()).apply()
        if ((previous.selectedId != book.selectedId || previous.point != book.point) &&
            CalendarSharing.enabled(getApplication())) CalendarSharing.notifyChanged(getApplication())
        locationMutable.update {it.copy(book=book, removedPlace=removedPlace)}
        if(state.value.point.key==book.point.key) {
            mutable.update {it.copy(point=book.point)}
        } else {
            job?.cancel(); job=null
            mutable.value=ScreenState(point=book.point)
            if(foreground) refresh()
        }
    }
    private fun cancelLocation() {
        locationJob?.cancel(); locationJob=null
        locationMutable.update {it.copy(locating=false,locationError=null)}
    }
    fun selectPlace(id: String) {cancelLocation(); saveLocations(locations.value.book.select(id))}
    fun addPlace(result: PlaceResult) {cancelLocation(); saveLocations(locations.value.book.add(result))}
    fun renamePlace(id: String, name: String) {saveLocations(locations.value.book.rename(id,name))}
    fun favouritePlace(id: String) {
        val updated = locations.value.favouritePlace(id)
        saveLocations(updated.book, updated.removedPlace)
    }
    fun removePlace(id: String) {
        val updated = locations.value.removePlace(id)
        if (updated === locations.value) return
        cancelLocation()
        saveLocations(updated.book, updated.removedPlace)
    }
    fun undoPlaceRemoval() {
        val updated = locations.value.undoRemoval()
        saveLocations(updated.book, updated.removedPlace)
    }
    fun searchPlaces(query: String) {
        searchJob?.cancel()
        val text=query.take(100)
        locationMutable.update {it.copy(query=text,results=emptyList(),searchError=null,searching=text.trim().length>=2)}
        if(text.trim().length<2) return
        searchJob=viewModelScope.launch {
            delay(400)
            try {
                val results=repository.searchPlaces(text)
                locationMutable.update {if(it.query==text) it.copy(results=results,searching=false) else it}
            } catch(e: CancellationException) {throw e} catch(_: Exception) {
                locationMutable.update {if(it.query==text) it.copy(searching=false,searchError=uiText("Search unavailable. Check your connection and try again.", "Sökningen är inte tillgänglig. Kontrollera anslutningen och försök igen.")) else it}
            }
        }
    }
    fun locationDenied(canRequest: Boolean = true) {
        locationMutable.update {it.copy(locating=false,locationError=if(canRequest) LocationIssue.PERMISSION else LocationIssue.APP_PERMISSION)}
    }
    fun useCurrentLocation() {
        cancelLocation()
        if(!hasLocationPermission(getApplication())) {locationDenied(); return}
        locationMutable.update {it.copy(locating=true,locationError=null)}
        locationJob=viewModelScope.launch {
            try {
                val fix=phoneLocation(getApplication())
                ensureActive()
                saveLocations(locations.value.book.current(Point("Current location",fix.latitude,fix.longitude),fix.time/1000))
                locationMutable.update {it.copy(locating=false,locationError=null)}
            } catch(_: TimeoutCancellationException) {
                val issue = when {
                    !hasLocationPermission(getApplication()) -> LocationIssue.PERMISSION
                    !getApplication<Application>().getSystemService(android.location.LocationManager::class.java).isLocationEnabled -> LocationIssue.SERVICES
                    else -> LocationIssue.TIMEOUT
                }
                locationMutable.update {it.copy(locating=false,locationError=issue)}
            } catch(e: CancellationException) {throw e} catch(e: Exception) {
                android.util.Log.w("CloudbreakLocation", uiText("Foreground location fix failed", "Det gick inte att fastställa positionen i förgrunden"), e)
                val issue = when {
                    !hasLocationPermission(getApplication()) -> LocationIssue.PERMISSION
                    e is PhoneLocationException -> e.issue
                    else -> LocationIssue.UNAVAILABLE
                }
                locationMutable.update {it.copy(locating=false,locationError=issue)}
            }
        }
    }
    fun refreshSelected() {
        if(locations.value.book.selectedId==CURRENT_LOCATION) useCurrentLocation()
        refresh()
    }
    fun refresh() {
        if(state.value.refreshing) return
        job?.cancel()
        job = viewModelScope.launch {
            do {
                val point = state.value.point
                mutable.update { it.copy(refreshing=true,clock=epoch()) }
                val cached = forecasts.history(point)
                if(state.value.point.key == point.key) mutable.update { it.copy(forecast=it.forecast ?: cached.first,previous=cached.second) }
                supervisorScope {
                    launch {
                        try {
                            val (forecast, source) = withContext(Dispatchers.IO) { repository.forecast(point) }
                            val history = forecasts.history(point,forecast)
                            val current = history.first ?: forecast
                            mutable.update { if(it.point.key==point.key) it.copy(forecast=current,previous=history.second,
                                forecastSource=source.copy(fetched=current.fetched)) else it }
                        } catch(e: CancellationException) { throw e } catch(e: Exception) {
                            mutable.update { it.copy(forecastSource=SourceInfo(if(it.forecast!=null) "Cached" else "Unavailable",it.forecast?.fetched,e.message)) }
                        }
                    }
                    launch {
                        if(BuildConfig.MET_CONTACT.isBlank()) { mutable.update { it.copy(metSource=SourceInfo("Contact not configured")) }; return@launch }
                        try { val (data,source) = withContext(Dispatchers.IO) { repository.met(point) }; mutable.update { if(it.point.key==point.key) it.copy(nowcast=data,metSource=source) else it } }
                        catch(e: CancellationException) { throw e } catch(e: Exception) { mutable.update { it.copy(metSource=SourceInfo(if(it.nowcast!=null) "Cached" else "Unavailable",it.nowcast?.fetched,e.message)) } }
                    }
                    launch {
                        try { repository.radar(point, state.value.radar) { frames, source -> mutable.update { if(it.point.key==point.key) it.copy(radar=frames,radarSource=source) else it } } }
                        catch(e: CancellationException) { throw e } catch(e: Exception) { mutable.update { it.copy(radarSource=SourceInfo(if(it.radar.isNotEmpty()) "Cached" else "Unavailable",it.radar.lastOrNull()?.fetched,e.message)) } }
                    }
                }
                mutable.update { it.copy(refreshing=false,clock=epoch()) }
                if(!foreground) break
                delay(60_000)
            } while(foreground)
        }
    }
}
