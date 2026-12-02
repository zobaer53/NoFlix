package com.zobaer53.zedmovies.data.network.model

import com.zobaer53.zedmovies.data.network.model.movie.NetworkMovieDetails
import com.zobaer53.zedmovies.data.network.model.tvshow.NetworkTvShowDetails
import com.zobaer53.zedmovies.data.network.util.defaultJson
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerializationException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * TMDB fills in fields late and sends null meanwhile. A details response must still decode
 * as long as it has an id and a title, so the details screen shows what's there and Play works.
 */
class DetailsDecodingTest {

    private fun decodeTvShow(json: String) =
        defaultJson.decodeFromString(NetworkTvShowDetails.serializer(), json)

    private fun decodeMovie(json: String) =
        defaultJson.decodeFromString(NetworkMovieDetails.serializer(), json)

    @Test
    fun `tv show whose last episode has a null production code decodes`() {
        // Trimmed from /tv/42009 (Black Mirror) on 2026-12-02, which left the screen loading forever.
        val tvShow = decodeTvShow(
            """
            {
              "id": 42009, "name": "Black Mirror", "adult": false,
              "backdrop_path": "/backdrop.jpg", "poster_path": "/poster.jpg",
              "first_air_date": "2011-12-04", "last_air_date": "2025-04-10",
              "homepage": "https://www.netflix.com/title/70264888", "tagline": "",
              "overview": "Twisted tales.", "episode_run_time": [], "in_production": true,
              "number_of_episodes": 34, "number_of_seasons": 7, "status": "Returning Series",
              "type": "Scripted", "vote_average": 8.3, "vote_count": 5711, "popularity": 40.1,
              "genres": [{"id": 10765, "name": "Sci-Fi & Fantasy"}],
              "last_episode_to_air": {
                "id": 6016546, "name": "USS Callister: Into Infinity", "air_date": "2025-04-10",
                "episode_type": "finale", "production_code": null, "runtime": 91,
                "season_number": 7, "episode_number": 6, "show_id": 42009
              },
              "next_episode_to_air": null,
              "seasons": [{"id": 1, "name": "Series 1", "air_date": null, "episode_count": 3}],
              "credits": {"cast": [], "crew": []},
              "videos": {"results": []}
            }
            """
        )

        assertEquals(42009, tvShow.id)
        assertEquals("Black Mirror", tvShow.name)
        assertEquals(LocalDate(2011, 12, 4), tvShow.firstAirDate)
        assertEquals(7, tvShow.numberOfSeasons)
    }

    @Test
    fun `tv show with only an id and a name decodes with empty values`() {
        val tvShow = decodeTvShow(
            """
            {
              "id": 1, "name": "Brand New Show",
              "adult": null, "homepage": null, "tagline": null, "overview": null,
              "episode_run_time": null, "genres": null, "languages": null,
              "first_air_date": "", "last_air_date": "not a date",
              "number_of_episodes": null, "vote_average": null, "status": null,
              "credits": {
                "cast": [{"id": 7, "name": null, "character": null, "known_for_department": null,
                          "order": null, "popularity": null, "credit_id": null}],
                "crew": null
              },
              "videos": {"results": [{"key": null, "site": "YouTube", "type": null}]}
            }
            """
        )

        assertEquals("Brand New Show", tvShow.name)
        assertNull(tvShow.firstAirDate)
        assertNull(tvShow.lastAirDate)
        assertEquals("", tvShow.overview)
        assertEquals("", tvShow.homepage)
        assertTrue(tvShow.genres.isEmpty())
        assertEquals(0.0, tvShow.voteAverage, 0.0)
        assertEquals("", tvShow.credits.cast.single().character)
        assertTrue(tvShow.credits.crew.isEmpty())
    }

    @Test
    fun `tv show without credits or videos decodes`() {
        val tvShow = decodeTvShow("""{"id": 2, "name": "No Extras"}""")

        assertTrue(tvShow.credits.cast.isEmpty())
        assertNull(tvShow.videos)
    }

    @Test(expected = SerializationException::class)
    fun `tv show without a name still fails`() {
        decodeTvShow("""{"id": 3, "name": null}""")
    }

    @Test
    fun `movie with only an id and a title decodes with empty values`() {
        val movie = decodeMovie(
            """
            {
              "id": 10, "title": "Untitled Sequel",
              "adult": null, "budget": null, "revenue": null, "overview": null, "status": null,
              "release_date": "", "runtime": null, "video": null, "genres": null,
              "belongs_to_collection": {"id": 1, "name": null},
              "production_companies": [{"id": 1, "name": null, "origin_country": null}]
            }
            """
        )

        assertEquals("Untitled Sequel", movie.title)
        assertNull(movie.releaseDate)
        assertEquals(0L, movie.revenue)
        assertTrue(movie.credits.cast.isEmpty())
    }
}
