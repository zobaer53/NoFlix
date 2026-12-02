

package com.zobaer53.zedmovies.data.network.model.tvshow

import com.zobaer53.zedmovies.data.network.model.common.NetworkCredits
import com.zobaer53.zedmovies.data.network.model.common.NetworkVideos
import com.zobaer53.zedmovies.data.network.model.common.NetworkGenre
import com.zobaer53.zedmovies.data.network.serializer.LocalDateSerializer
import com.zobaer53.zedmovies.data.network.util.Constants
import kotlinx.datetime.LocalDate
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkTvShowDetails(
    @SerialName(Constants.Fields.ID)
    val id: Int,

    @SerialName(Constants.Fields.NAME)
    val name: String,

    @SerialName(Constants.Fields.ADULT)
    val adult: Boolean,

    @SerialName(Constants.Fields.BACKDROP_PATH)
    val backdropPath: String?,


    @SerialName(Constants.Fields.CREDITS)
    val credits: NetworkCredits,

    @SerialName(Constants.Fields.VIDEOS)
    val videos: NetworkVideos? = null,

    @SerialName(Constants.Fields.EPISODE_RUN_TIME)
    val episodeRunTime: List<Int>,

    @Serializable(LocalDateSerializer::class)
    @SerialName(Constants.Fields.FIRST_AIR_DATE)
    val firstAirDate: LocalDate?,

    @SerialName(Constants.Fields.GENRES)
    val genres: List<NetworkGenre>,

    @SerialName(Constants.Fields.HOMEPAGE)
    val homepage: String,

    @SerialName(Constants.Fields.IN_PRODUCTION)
    val inProduction: Boolean,

    @SerialName(Constants.Fields.LANGUAGES)
    val languages: List<String>,

    @Serializable(LocalDateSerializer::class)
    @SerialName(Constants.Fields.LAST_AIR_DATE)
    val lastAirDate: LocalDate?,




    @SerialName(Constants.Fields.NUMBER_OF_EPISODES)
    val numberOfEpisodes: Int,

    @SerialName(Constants.Fields.NUMBER_OF_SEASONS)
    val numberOfSeasons: Int,

    @SerialName(Constants.Fields.ORIGIN_COUNTRY)
    val originCountry: List<String>,

    @SerialName(Constants.Fields.ORIGINAL_LANGUAGE)
    val originalLanguage: String,

    @SerialName(Constants.Fields.ORIGINAL_NAME)
    val originalName: String,

    @SerialName(Constants.Fields.OVERVIEW)
    val overview: String,

    @SerialName(Constants.Fields.POPULARITY)
    val popularity: Double,

    @SerialName(Constants.Fields.POSTER_PATH)
    val posterPath: String?,





    @SerialName(Constants.Fields.STATUS)
    val status: String,

    @SerialName(Constants.Fields.TAGLINE)
    val tagline: String,

    @SerialName(Constants.Fields.TYPE)
    val type: String,

    @SerialName(Constants.Fields.VOTE_AVERAGE)
    val voteAverage: Double,

    @SerialName(Constants.Fields.VOTE_COUNT)
    val voteCount: Int
)
