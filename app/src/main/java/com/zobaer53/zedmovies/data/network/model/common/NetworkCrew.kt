

package com.zobaer53.zedmovies.data.network.model.common

import com.zobaer53.zedmovies.data.network.util.Constants
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class NetworkCrew(
    @SerialName(Constants.Fields.ID)
    val id: Int,

    @SerialName(Constants.Fields.ADULT)
    val adult: Boolean = false,

    @SerialName(Constants.Fields.CREDIT_ID)
    val creditId: String = "",

    @SerialName(Constants.Fields.DEPARTMENT)
    val department: String = "",

    @SerialName(Constants.Fields.GENDER)
    val gender: Int? = null,

    @SerialName(Constants.Fields.JOB)
    val job: String = "",

    @SerialName(Constants.Fields.KNOWN_FOR_DEPARTMENT)
    val knownForDepartment: String = "",

    @SerialName(Constants.Fields.NAME)
    val name: String = "",

    @SerialName(Constants.Fields.ORIGINAL_NAME)
    val originalName: String = "",

    @SerialName(Constants.Fields.POPULARITY)
    val popularity: Double = 0.0,

    @SerialName(Constants.Fields.PROFILE_PATH)
    val profilePath: String? = null
)
