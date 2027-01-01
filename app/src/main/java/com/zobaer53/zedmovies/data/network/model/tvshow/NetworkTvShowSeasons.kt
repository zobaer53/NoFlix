package com.zobaer53.zedmovies.data.network.model.tvshow

import com.zobaer53.zedmovies.data.network.util.Constants
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** The part of TMDB's TV details that lists the seasons. */
@Serializable
data class NetworkTvShowSeasons(
    @SerialName(Constants.Fields.SEASONS)
    val seasons: List<NetworkSeason> = emptyList()
)

@Serializable
data class NetworkSeason(
    @SerialName(Constants.Fields.SEASON_NUMBER)
    val seasonNumber: Int = 0,

    @SerialName("episode_count")
    val episodeCount: Int = 0
)
