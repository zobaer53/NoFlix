package com.zobaer53.zedmovies.domain.model.settings

/** Where the player streams from: "Server 1" ([Primary], the default) or "Server 2" ([Alt]). */
enum class StreamServer {
    Primary,
    Alt;

    val other: StreamServer get() = if (this == Primary) Alt else Primary
}
