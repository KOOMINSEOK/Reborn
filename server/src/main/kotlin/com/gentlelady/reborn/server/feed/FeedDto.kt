package com.gentlelady.reborn.server.feed

import kotlinx.serialization.Serializable

@Serializable
data class CreatePostRequest(
    val caption: String = "",
    /** POST /uploads 로 받은 imageUrl 들. 순서 = 표시 순서, 최대 10장. */
    val imageUrls: List<String> = emptyList(),
    val paragraphs: List<String> = emptyList(),
    /** false=생전, true=생후. */
    val isPosthumous: Boolean = false,
    /** ISO-8601. 지정하면 status=scheduled. 사후 글이면 이 날이 지나고 사망도 확인돼야 공개된다. */
    val publishAt: String? = null,
    /** 사후 글 전용: 사망이 확인되고 N일 뒤 공개. [publishAt] 과 함께 쓰지 않는다. */
    val publishAfterDays: Int? = null,
    /** 멱등성 키(UUID). 같은 작성자가 같은 키로 다시 보내면 새 글을 만들지 않고 기존 글을 돌려준다. */
    val clientRequestId: String? = null,
)

@Serializable
data class PostResponse(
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
    /** 내가 저장했나 */
    val saved: Boolean = false,
    /** 보관했나 (본인 글만 true 일 수 있다) */
    val archived: Boolean = false,
    /** 내 글인가 (··· 메뉴에 보관하기) */
    val mine: Boolean = false,
    val createdAt: String,
    /** "following" | "recommended" — 피드에 들어온 이유. */
    val source: String = "following",
    /** 예약 글의 공개 시각 (ISO-8601). 발행된 글이면 null */
    val publishAt: String? = null,
    /** 예약 글: 사망 확인 후 며칠 뒤 공개. 날짜로 예약했거나 발행된 글이면 null */
    val publishAfterDays: Int? = null,
)

@Serializable
data class FeedResponse(val items: List<PostResponse>, val nextOffset: Int? = null)

/** 팔로우/언팔로우 응답 — 앱이 다시 조회하지 않고 버튼·숫자를 맞춘다. */
@Serializable
data class FollowResponse(val following: Boolean, val followerCount: Int)

@Serializable
data class BlockedUserResponse(
    val id: String,
    val name: String,
    val handle: String,
    val avatarUrl: String? = null,
)

@Serializable
data class BlockedListResponse(val items: List<BlockedUserResponse>)
