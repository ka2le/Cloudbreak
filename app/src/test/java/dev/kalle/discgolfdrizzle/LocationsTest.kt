package dev.kalle.discgolfdrizzle

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class LocationsTest {
    private val north=PlaceResult(Point("Sundsvall",62.39,17.31),"Västernorrland, Sverige")
    private val south=PlaceResult(Point("Stockholm",59.33,18.07),"Stockholm, Sverige")
    private val orebro = PlaceResult(Point("Uppsala", 58.81667, 15.03333), "Örebro län, Sverige")

    @Test fun legacySelectionMigratesWithoutOpeningAPicker() {
        val legacy=Point("My course",59.9,17.6)
        val book=LocationBook.decode(null,legacy)
        assertEquals(legacy,book.point)
        assertEquals(book.selectedId,book.favouriteId)
        assertEquals(legacy,LocationBook.decode("broken",legacy).point)
    }

    @Test fun lastPickAndFavouriteAreIndependentAndSurviveReopening() {
        val book=LocationBook.initial().add(north).add(south)
        val favourite=book.places[1].id
        val saved=book.favourite(favourite).rename(favourite,"Home")
        val restored=LocationBook.decode(saved.encode())
        assertEquals(saved,restored)
        assertEquals("Stockholm",restored.point.name)
        assertEquals("Home",restored.ordered().first().point.name)
        assertEquals(north.point.key,restored.ordered().first().point.key)
    }

    @Test fun addingTheSameCoordinatesSelectsTheExistingCustomName() {
        val book=LocationBook.initial().add(north)
        val renamed=book.rename(book.selectedId,"Family").add(south).add(north)
        assertEquals(3,renamed.places.size)
        assertEquals("Family",renamed.point.name)
        assertEquals(north.point.key,renamed.point.key)
    }

    @Test fun deletingSelectedFavouriteUsesASavedFallbackAndRetainsOnePlace() {
        val book=LocationBook.initial().add(north)
        val remaining=book.favourite(book.selectedId).remove(book.selectedId)
        assertEquals("Uppsala",remaining.point.name)
        assertEquals(remaining.selectedId,remaining.favouriteId)
        assertEquals(remaining,remaining.remove(remaining.selectedId))
    }

    @Test fun undoMergesRenamedPlaceAndPreservesLaterChoices() {
        val book = LocationBook.initial().add(north).add(south)
        val id = book.places[1].id
        val original = book.rename(id, "Family").favourite(id).select(id)
        val deleted = LocationState(original, query = "Fa").removePlace(id)
        val fallback = deleted.book.selectedId
        val latest = deleted.copy(book = deleted.book.select(book.selectedId)).favouritePlace(fallback)
        val restored = latest.undoRemoval()
        assertEquals(original.places, restored.book.places)
        assertEquals(book.selectedId, restored.book.selectedId)
        assertEquals(fallback, restored.book.favouriteId)
        assertEquals("Fa", restored.query)
        assertNull(restored.removedPlace)
        assertEquals(id, deleted.undoRemoval().book.favouriteId)
        assertEquals(fallback, deleted.undoRemoval().book.selectedId)
        val added = deleted.book.add(north)
        assertEquals(added, deleted.copy(book = added).undoRemoval().book)
        assertNull(LocationState().removePlace("initial").removedPlace)
    }

    @Test fun matchingRowsKeepTheirOwnDetailThroughRemovalAndLaterFavouriteChanges() {
        val book = LocationBook.initial().add(orebro)
            .add(PlaceResult(Point("Uppsala", 59.85882, 17.63889), "Uppsala län, Sverige"))
            .add(south)
        val expected = listOf("59.8586, 17.6389", "Örebro län", "Uppsala län", null)
        assertEquals(expected, book.ordered().map(book::distinguishingDetail))
        book.places.forEachIndexed { index, place ->
            val removed = LocationState(book, query = "Örebro").removePlace(place.id)
            assertEquals(expected[index], removed.removedPlace!!.distinguishingDetail)
        }
        val deleted = LocationState(book).removePlace(book.places[1].id)
        val starred = deleted.favouritePlace(book.places[2].id)
        assertEquals("Örebro län", starred.removedPlace!!.distinguishingDetail)
        val restored = starred.undoRemoval().book
        assertEquals(book.places, restored.places)
        assertEquals(book.places[2], restored.ordered().first())
        assertEquals(south.point, restored.point)
    }

    @Test fun removalKeepsTheCountyEvenWhenOneMatchingNameRemains() {
        val book = LocationBook.initial().add(orebro).rename("initial", "UPPSALA")
        val removed = LocationState(book).removePlace(book.selectedId)
        assertEquals("Örebro län", removed.removedPlace!!.distinguishingDetail)
        assertNull(removed.book.headerDetail())
        assertNull(removed.book.distinguishingDetail(removed.book.places.single()))
    }

    @Test fun matchingRegionsUseFullDetailThenCoordinatesIfStillAmbiguous() {
        val book = LocationBook.initial()
            .add(PlaceResult(Point("Park", 50.0, 10.0), "North, A"))
            .add(PlaceResult(Point("Park", 51.0, 11.0), "North, B"))
            .add(PlaceResult(Point("Park", 52.0, 12.0), "North, B"))
        assertEquals("North, A", book.distinguishingDetail(book.places[1]))
        assertEquals("51.0000, 11.0000", book.distinguishingDetail(book.places[2]))
        assertEquals("52.0000, 12.0000", book.headerDetail())
    }

    @Test fun currentLocationReopensWithItsLastActualFixAndSavedPlacesRemain() {
        val saved=LocationBook.initial().add(north)
        val book=saved.current(Point("Phone fix",59.87,17.64),12345)
        val restored=LocationBook.decode(book.encode())
        assertEquals(CURRENT_LOCATION,restored.selectedId)
        assertEquals("Current location",restored.point.name)
        assertEquals(12345L,restored.currentFixed)
        assertEquals(saved.places,restored.places)
        assertEquals(saved.favouriteId,restored.favouriteId)
        assertEquals(north.point,restored.select(saved.selectedId).point)
    }

    @Test fun deletedOrInvalidSelectionsRecoverToAnExistingFavourite() {
        val book=LocationBook.initial().add(north)
        val json=JSONObject(book.encode()).put("selected","missing")
        assertEquals("Uppsala",LocationBook.decode(json.toString()).point.name)
        json.put("selected",CURRENT_LOCATION).put("current",JSONObject.NULL)
        assertEquals("Uppsala",LocationBook.decode(json.toString()).point.name)
        assertEquals(book,book.rename(book.selectedId,"   "))
    }

    @Test fun providerSearchPreservesNamesCoordinatesAndDisambiguatingRegion() {
        val body=javaClass.classLoader!!.getResourceAsStream("fixtures/geocoding-uppsala.json")!!.bufferedReader().use {it.readText()}
        val results=PlaceParser.parse(body)
        assertTrue(results.any {it.point.name=="Uppsala" && it.point.lat in 59.8..59.9 && it.detail.contains("Sverige")})
        assertEquals(results.size,results.distinctBy {it.point.key}.size)
    }

    @Test fun emptyAndMalformedSearchResultsCannotSaveAnInventedPoint() {
        assertTrue(PlaceParser.parse("{}").isEmpty())
        val bad=JSONObject().put("name","Bad").put("latitude",999).put("longitude",17)
        val missing=JSONObject().put("name","Missing")
        assertTrue(PlaceParser.parse(JSONObject().put("results",JSONArray(listOf(bad,missing))).toString()).isEmpty())
        try {PlaceParser.parse("{\"error\":true}");fail("Provider errors must not become no matches")}
        catch(_: IllegalStateException) {}
    }
}
