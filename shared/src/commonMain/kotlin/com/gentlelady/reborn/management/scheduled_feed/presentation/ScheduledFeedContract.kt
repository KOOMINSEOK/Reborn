package com.gentlelady.reborn.management.scheduled_feed.presentation

import com.gentlelady.reborn.management.scheduled_feed.domain.model.ScheduledFeedItem
import com.gentlelady.reborn.management.scheduled_feed.domain.model.ScheduledReminderItem

data class ScheduledFeedState(
    val feeds: List<ScheduledFeedItem> = emptyList(),
    val reminders: List<ScheduledReminderItem> = emptyList(),
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    /** 정말 할지 묻는 중인 동작 (삭제·지금 올리기는 되돌릴 수 없다) */
    val confirm: ScheduledFeedConfirm? = null,
    val message: String? = null,
    /** 지우거나 지금 올릴 때마다 +1 → 홈 피드와 프로필(사후 게시물 수)을 다시 받는다 */
    val changedToken: Int = 0,
    /** 로그인한 계정이면 true. 리마인드는 아직 서버가 없어 둘러보기에서만 목업을 보여 준다 */
    val isServerData: Boolean = false,
)

data class ScheduledFeedConfirm(val item: ScheduledFeedItem, val action: ScheduledFeedAction)

// ponytail: "수정"은 글쓰기 화면이 기존 글을 여는 기능이 생기면 추가 — 지금은 지우고 다시 쓴다
enum class ScheduledFeedAction { DELETE, PUBLISH_NOW }
enum class ScheduledReminderAction { EDIT, DELETE, SEND_NOW }

sealed interface ScheduledFeedIntent {
    object LoadScheduledFeed : ScheduledFeedIntent
    object ClickBack : ScheduledFeedIntent
    data class ClickFeedAction(val feedId: String, val action: ScheduledFeedAction) : ScheduledFeedIntent
    object ConfirmFeedAction : ScheduledFeedIntent
    object DismissFeedAction : ScheduledFeedIntent
    object MessageShown : ScheduledFeedIntent
    data class ClickReminderAction(val reminderId: String, val action: ScheduledReminderAction) : ScheduledFeedIntent
}
