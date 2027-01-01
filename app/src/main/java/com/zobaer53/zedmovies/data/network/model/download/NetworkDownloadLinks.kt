package com.zobaer53.zedmovies.data.network.model.download

import kotlinx.serialization.Serializable

@Serializable
data class NetworkDownloadLinks(
    val links: List<NetworkDownloadLink> = emptyList()
)

/** The API also sends a source and a provider; neither is ever shown, so they aren't read. */
@Serializable
data class NetworkDownloadLink(
    val url: String? = null,
    val name: String? = null,
    val quality: String? = null,
    val size: String? = null,
    val filename: String? = null
)
