package dev.kalle.discgolfdrizzle

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

const val CURRENT_LOCATION = "current"
data class SavedPlace(val id: String, val point: Point, val detail: String = "")
data class PlaceResult(val point: Point, val detail: String)

/** One persisted document keeps selection, names and the favourite consistent. */
data class LocationBook(
    val places: List<SavedPlace>, val selectedId: String, val favouriteId: String? = null,
    val currentPoint: Point? = null, val currentFixed: Long? = null
) {
    val point: Point get() = if(selectedId==CURRENT_LOCATION) currentPoint ?: places.first().point
        else places.find {it.id==selectedId}?.point ?: places.first().point
    fun select(id: String): LocationBook = if(places.any {it.id==id}) copy(selectedId=id) else this
    fun add(result: PlaceResult): LocationBook {
        val existing=places.find {it.point.key==result.point.key}
        if(existing!=null) return select(existing.id)
        val place=SavedPlace(UUID.randomUUID().toString(),result.point,result.detail)
        return copy(places=places+place,selectedId=place.id)
    }
    fun rename(id: String, name: String): LocationBook {
        val label=name.trim().take(60)
        return if(label.isEmpty()) this else copy(places=places.map {if(it.id==id) it.copy(point=it.point.copy(name=label)) else it})
    }
    fun favourite(id: String): LocationBook = if(places.any {it.id==id}) copy(favouriteId=id) else this
    fun remove(id: String): LocationBook {
        val remaining=places.filterNot {it.id==id}
        // Always retain a saved fallback, even before any phone fix is available.
        if(remaining.isEmpty()) return this
        val favourite=favouriteId?.takeIf {it!=id} ?: remaining.first().id
        return copy(places=remaining,favouriteId=favourite,
            selectedId=if(selectedId==id) favourite ?: remaining.first().id else selectedId)
    }
    fun current(point: Point, fixed: Long) = copy(selectedId=CURRENT_LOCATION,
        currentPoint=point.copy(name="Current location"),currentFixed=fixed)
    fun ordered(): List<SavedPlace> = places.sortedBy {if(it.id==favouriteId) 0 else 1}
    fun headerDetail(): String? = places.find { it.id == selectedId }?.let(::distinguishingDetail)

    /** Compare against all saved places, even when search hides a matching name. */
    fun distinguishingDetail(place: SavedPlace): String? {
        val peers = places.filter { it.point.name.equals(place.point.name, ignoreCase = true) }
        if (peers.size < 2) return null
        val region = place.detail.substringBefore(',')
        if (region.isNotBlank() && peers.count { it.detail.substringBefore(',') == region } == 1) return region
        if (place.detail.isNotBlank() && peers.count { it.detail == place.detail } == 1) return place.detail
        return place.point.key.replace("_", ", ")
    }
    fun encode(): String {
        fun pointJson(point: Point) = JSONObject().put("name",point.name).put("lat",point.lat).put("lon",point.lon)
        val list=JSONArray()
        places.forEach {list.put(pointJson(it.point).put("id",it.id).put("detail",it.detail))}
        return JSONObject().put("places",list).put("selected",selectedId).put("favourite",favouriteId)
            .put("current",currentPoint?.let(::pointJson)).put("fixed",currentFixed).toString()
    }
    companion object {
        fun initial(legacy: Point = Point()): LocationBook {
            val place=SavedPlace("initial",legacy)
            return LocationBook(listOf(place),place.id,place.id)
        }
        fun decode(body: String?, legacy: Point = Point()): LocationBook = runCatching {
            val root=JSONObject(body ?: error(uiText("No saved locations", "Inga sparade platser")))
            fun point(json: JSONObject) = Point(json.getString("name"),json.getDouble("lat"),json.getDouble("lon"))
            val array=root.getJSONArray("places")
            val places=(0 until array.length()).mapNotNull {i -> runCatching {
                val item=array.getJSONObject(i)
                SavedPlace(item.getString("id").also {require(it.isNotBlank() && it!=CURRENT_LOCATION)},point(item),item.optString("detail"))
            }.getOrNull()}.distinctBy {it.id}
            require(places.isNotEmpty())
            val current=root.optJSONObject("current")?.let {runCatching {point(it).copy(name="Current location")}.getOrNull()}
            val favourite=root.optString("favourite").takeIf {id -> places.any {it.id==id}} ?: places.first().id
            val selected=root.optString("selected").takeIf {id -> places.any {it.id==id} || (id==CURRENT_LOCATION && current!=null)}
                ?: favourite ?: places.first().id
            LocationBook(places,selected,favourite,current,if(root.isNull("fixed")) null else root.getLong("fixed"))
        }.getOrElse {initial(legacy)}
    }
}

enum class LocationIssue(private val messageEn: String, private val actionEn: String) {
    PERMISSION("Location permission is off", "Allow location"),
    APP_PERMISSION("Location permission blocked", "App permissions"),
    SERVICES("Phone location is turned off", "Turn on location"),
    TIMEOUT("Couldn’t get a location fix", "Try again"),
    UNAVAILABLE("No location provider is available", "Try again");

    val message: String get() = enumText(messageEn)
    val action: String get() = enumText(actionEn)
}

class PhoneLocationException(val issue: LocationIssue) : IllegalStateException(issue.message)

data class RemovedPlace(
    val place: SavedPlace, val index: Int, val restoreFavourite: Boolean, val distinguishingDetail: String?
)

data class LocationState(
    val book: LocationBook = LocationBook.initial(), val query: String = "",
    val results: List<PlaceResult> = emptyList(), val searching: Boolean = false,
    val searchError: String? = null, val locating: Boolean = false, val locationError: LocationIssue? = null,
    val removedPlace: RemovedPlace? = null
) {
    fun removePlace(id: String): LocationState {
        val index = book.places.indexOfFirst { it.id == id }
        if (index < 0 || book.places.size == 1) return this
        val place = book.places[index]
        val removed = RemovedPlace(place, index, book.favouriteId == id, book.distinguishingDetail(place))
        return copy(book = book.remove(id), removedPlace = removed)
    }

    fun favouritePlace(id: String) = copy(book = book.favourite(id),
        removedPlace = removedPlace?.copy(restoreFavourite = false))

    fun undoRemoval(): LocationState {
        val removed = removedPlace ?: return this
        val place = removed.place
        if (book.places.any { it.id == place.id || it.point.key == place.point.key })
            return copy(removedPlace = null)
        val places = book.places.toMutableList()
        places.add(removed.index.coerceAtMost(places.size), place)
        return copy(book = book.copy(places = places,
            favouriteId = if (removed.restoreFavourite) place.id else book.favouriteId), removedPlace = null)
    }
}

object PlaceParser {
    fun parse(body: String): List<PlaceResult> {
        val root=JSONObject(body.removePrefix("\uFEFF"))
        check(!root.optBoolean("error")) {uiText("Location search unavailable", "Platssökning är inte tillgänglig")}
        val results=root.optJSONArray("results") ?: return emptyList()
        return (0 until results.length()).mapNotNull {i -> runCatching {
            val item=results.getJSONObject(i)
            val name=item.getString("name").trim().also {require(it.isNotEmpty())}
            PlaceResult(Point(name,item.getDouble("latitude"),item.getDouble("longitude")),
                listOf("admin1","country").mapNotNull {key -> item.optString(key).takeIf {it.isNotBlank() && it!="null"}}
                    .distinct().joinToString(", "))
        }.getOrNull()}.distinctBy {it.point.key}
    }
}
