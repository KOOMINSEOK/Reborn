package com.gentlelady.reborn.management.scheduled_feed.domain.model

import org.jetbrains.compose.resources.DrawableResource

/**
 * 공개 예약된 피드 한 건.
 */
data class ScheduledFeedItem(
    val id: String,
    val title: String,
    val scheduleLabel: String, // 예: "사망 후 7일 뒤 예약됨", "2029/08/15 예약됨"
    val thumbnail: DrawableResource? = null,
    /** 서버 사진 (첫 장). 사진 없는 글이면 null */
    val imageUrl: String? = null,
)
