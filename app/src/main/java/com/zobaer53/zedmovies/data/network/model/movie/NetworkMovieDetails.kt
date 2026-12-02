

package com.zobaer53.zedmovies.data.network.model.movie

import com.zobaer53.zedmovies.data.network.model.common.NetworkCredits
import com.zobaer53.zedmovies.data.network.model.common.NetworkVideos
import com.zobaer53.zedmovies.data.network.model.common.NetworkGenre
import com.zobaer53.zedmovies.data.network.serializer.LocalDateSerializer
import com.zobaer53.zedmovies.data.network.util.Constants
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkMovieDetails(
    @SerialName(Constants.Fields.ID)
    val id: Int,

    @SerialName(Constants.Fields.ADULT)
    val adult: Boolean = false,

    @SerialName(Constants.Fields.BACKDROP_PATH)
    val backdropPath: String? = null,


    @SerialName(Constants.Fields.BUDGET)
    val budget: Int = 0,

    @SerialName(Constants.Fields.GENRES)
    val genres: List<NetworkGenre> = emptyList(),

    @SerialName(Constants.Fields.HOMEPAGE)
    val homepage: String? = null,

    @SerialName(Constants.Fields.IMDB_ID)
    val imdbId: String? = null,

    @SerialName(Constants.Fields.ORIGINAL_LANGUAGE)
    val originalLanguage: String = "",

    @SerialName(Constants.Fields.ORIGINAL_TITLE)
    val originalTitle: String = "",

    @SerialName(Constants.Fields.OVERVIEW)
    val overview: String = "",

    @SerialName(Constants.Fields.POPULARITY)
    val popularity: Double = 0.0,

    @SerialName(Constants.Fields.POSTER_PATH)
    val posterPath: String? = null,



    @Serializable(LocalDateSerializer::class)
    @SerialName(Constants.Fields.RELEASE_DATE)
    val releaseDate: LocalDate? = null,

    @SerialName(Constants.Fields.REVENUE)
    val revenue: Long = 0L,

    @SerialName(Constants.Fields.RUNTIME)
    val runtime: Int? = null,


    @SerialName(Constants.Fields.STATUS)
    val status: String = "",

    @SerialName(Constants.Fields.TAGLINE)
    val tagline: String? = null,

    @SerialName(Constants.Fields.TITLE)
    val title: String,

    @SerialName(Constants.Fields.VIDEO)
    val video: Boolean = false,

    @SerialName(Constants.Fields.VOTE_AVERAGE)
    val voteAverage: Double = 0.0,

    @SerialName(Constants.Fields.VOTE_COUNT)
    val voteCount: Int = 0,

    @SerialName(Constants.Fields.CREDITS)
    val credits: NetworkCredits = NetworkCredits(),

    @SerialName(Constants.Fields.VIDEOS)
    val videos: NetworkVideos? = null
)
