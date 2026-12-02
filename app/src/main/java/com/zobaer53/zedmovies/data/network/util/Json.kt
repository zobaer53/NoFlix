package com.zobaer53.zedmovies.data.network.util

import kotlinx.serialization.json.Json

/**
 * TMDB sends null for fields it hasn't filled in yet (a new episode's production code, a show's
 * tagline). [coerceInputValues] turns a null into the property's default, so one missing field
 * blanks only that part of a screen instead of failing the whole response.
 */
internal val defaultJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
}
