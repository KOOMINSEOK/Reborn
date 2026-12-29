package com.gentlelady.reborn.core.network.dto

import kotlinx.serialization.Serializable

/** 서버 `GET /feed`, `GET /posts/{id}` 응답. 서버 PostResponse 와 1:1. */
@Serializable
data class PostDto(
    val id: String,
    val authorId: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatarUrl: String? = null,
    val caption: String,
    val imageUrls: List<String> = emptyList(),
    val paragraphs: List<String> = emptyList(),
    val isPosthumous: Boolean,
    val status: String,
    val likeCount: Int,
    val commentCount: Int,
    val liked: Boolean = false,
    val saved: Boolean = false,
    val archived: Boolean = false,
    val mine: Boolean = false,
    val createdAt: String,
    val source: String = "following",
    /** 예약 글의 공개 시각 (ISO-8601). 발행된 글이면 null */
    val publishAt: String? = null,
    /** 예약 글: 사망 확인 후 며칠 뒤 공개. 날짜로 예약한 글이면 null */
    val publishAfterDays: Int? = null,
)

@Serializable
data class FeedDto(
    val items: List<PostDto>,
    val nextOffset: Int? = null,
)
