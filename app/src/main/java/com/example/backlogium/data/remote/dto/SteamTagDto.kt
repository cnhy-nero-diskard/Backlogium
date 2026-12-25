package com.example.backlogium.data.remote.dto

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Response envelope for `IStoreService/GetTagList`. */
@Serializable
data class TagListResponse(
    val response: TagListResult = TagListResult(),
)

@Serializable
data class TagListResult(
    val tags: List<TagNameDto> = emptyList(),
)

/** One tag Steam knows. Some names end in a space, so readers trim [name]. */
@Serializable
data class TagNameDto(
    @SerialName("tagid") val tagId: Long = 0,
    val name: String = "",
)
