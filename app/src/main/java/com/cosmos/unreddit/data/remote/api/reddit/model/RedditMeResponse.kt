package com.cosmos.unreddit.data.remote.api.reddit.model

import com.squareup.moshi.Json
import com.squareup.moshi.JsonClass

@JsonClass(generateAdapter = true)
data class RedditMeResponse(
    @Json(name = "name") val name: String,
    @Json(name = "over_18") val isOver18: Boolean = false,
)
