package com.gentlelady.reborn.management.scheduled_feed.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gentlelady.reborn.core.auth.CurrentUserIdUseCase
import com.gentlelady.reborn.core.network.RebornApi
import com.gentlelady.reborn.core.network.dto.PostDto
import com.gentlelady.reborn.core.network.dto.toAbsoluteServerUrl
import com.gentlelady.reborn.data.ScheduledFeedMockData
import com.gentlelady.reborn.management.scheduled_feed.domain.model.ScheduledFeedItem
import io.ktor.client.plugins.ResponseException
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** 예약 글 관리. 앱 전체에서 하나 — 들어올 때마다 새로, 계정이 바뀌면 비운다. 둘러보기면 목업. */
class ScheduledFeedViewModel(
    private val api: RebornApi,
    private val currentUserId: CurrentUserIdUseCase,
) : ViewModel() {

    private val _state = MutableStateFlow(ScheduledFeedState())
    val state: StateFlow<ScheduledFeedState> = _state.asStateFlow()
    private var loadJob: Job? = null

    init {
        viewModelScope.launch {
            currentUserId.changes.collect {
                // changedToken 은 남긴다 — 0 으로 돌아가면 다음 +1 이 이전 값과 같아져 신호가 사라질 수 있다
                _state.update { ScheduledFeedState(changedToken = it.changedToken) }
                load()
            }
        }
    }

    fun handleIntent(intent: ScheduledFeedIntent) {
        when (intent) {
            is ScheduledFeedIntent.LoadScheduledFeed -> load()
            is ScheduledFeedIntent.ClickBack -> Unit // 상위 네비게이션에서 처리
            is ScheduledFeedIntent.ClickFeedAction -> _state.update { s ->
                s.copy(confirm = s.feeds.firstOrNull { it.id == intent.feedId }?.let { ScheduledFeedConfirm(it, intent.action) })
            }
            is ScheduledFeedIntent.DismissFeedAction -> _state.update { it.copy(confirm = null) }
            is ScheduledFeedIntent.ConfirmFeedAction -> runConfirmed()
            is ScheduledFeedIntent.MessageShown -> _state.update { it.copy(message = null) }
            is ScheduledFeedIntent.ClickReminderAction -> handleReminderAction(intent)
        }
    }

    private fun load() {
        loadJob?.cancel()
        if (currentUserId() == null) {
            loadMockData()
            return
        }
        loadJob = viewModelScope.launch {
            val posts = try {
                api.allPages { o -> api.scheduledPosts(o).let { it.items to it.nextOffset } }
            } catch (e: CancellationException) {
                throw e // 새 요청에 밀린 것 — 실패로 보여 주지 않는다
            } catch (e: Exception) {
                null
            }
            _state.update {
                if (posts == null) it.copy(isLoading = false, isServerData = true, loadFailed = true)
                else it.copy(
                    isLoading = false,
                    isServerData = true,
                    loadFailed = false,
                    feeds = posts.map(PostDto::toScheduledItem),
                    reminders = emptyList(),
                )
            }
        }
    }

    /** 바로 목록에서 빼고 서버에 보낸다. 끝나면 (실패해도) 서버 목록으로 맞춘다 */
    private fun runConfirmed() {
        val (item, action) = _state.value.confirm ?: return
        val me = currentUserId()
        _state.update { s -> s.copy(confirm = null, feeds = s.feeds.filterNot { it.id == item.id }) }
        if (me == null) return // 둘러보기: 화면에서만
        loadJob?.cancel() // 이미 출발한 조회가 뺀 글을 되살리지 않게
        viewModelScope.launch {
            val error = runCatching {
                when (action) {
                    ScheduledFeedAction.DELETE -> api.deleteScheduledPost(item.id)
                    ScheduledFeedAction.PUBLISH_NOW -> api.publishScheduledPost(item.id)
                }
            }.exceptionOrNull()
            if (currentUserId() != me) return@launch // 그 사이 계정이 바뀜 — 남의 화면에 알리지 않는다
            _state.update {
                it.copy(
                    message = when {
                        error == null && action == ScheduledFeedAction.PUBLISH_NOW -> "게시물을 올렸어요."
                        error == null -> "예약한 게시물을 지웠어요."
                        (error as? ResponseException)?.response?.status == HttpStatusCode.NotFound ->
                            "이미 공개됐거나 지워진 게시물이에요."
                        action == ScheduledFeedAction.DELETE -> "지우지 못했어요. 잠시 후 다시 시도해 주세요."
                        else -> "올리지 못했어요. 잠시 후 다시 시도해 주세요."
                    },
                    changedToken = it.changedToken + if (error == null) 1 else 0,
                )
            }
            load()
        }
    }

    /** 리마인드는 서버가 아직 없다 — 둘러보기 목업에서만 온다 */
    private fun handleReminderAction(intent: ScheduledFeedIntent.ClickReminderAction) {
        if (intent.action == ScheduledReminderAction.DELETE) {
            _state.update { s -> s.copy(reminders = s.reminders.filterNot { it.id == intent.reminderId }) }
        }
    }

    private fun loadMockData() {
        _state.update {
            it.copy(
                // 💡 "사망 후 N일 뒤" 같은 상대 예약이 "YYYY/MM/DD" 지정일 예약보다 앞에 오도록 정렬
                feeds = ScheduledFeedMockData.scheduledFeeds.sortedByDescending { feed -> isRelativeSchedule(feed.scheduleLabel) },
                reminders = ScheduledFeedMockData.scheduledReminders.sortedByDescending { reminder -> isRelativeSchedule(reminder.scheduleLabel) },
                isLoading = false,
                isServerData = false,
            )
        }
    }

    private fun isRelativeSchedule(scheduleLabel: String): Boolean = scheduleLabel.contains("후")
}

/** 제목 = 본문 첫 줄 (사진만 있는 글이면 "사진 게시물") */
private fun PostDto.toScheduledItem() = ScheduledFeedItem(
    id = id,
    title = caption.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: "사진 게시물",
    scheduleLabel = scheduleLabel(publishAt, publishAfterDays, TimeZone.currentSystemDefault()),
    imageUrl = imageUrls.firstOrNull().toAbsoluteServerUrl(),
)

/** "사망 후 7일 뒤 예약됨", 날짜로 예약했으면 서버 시각(UTC) → 이 폰의 날짜로 "2029/08/15 예약됨" */
internal fun scheduleLabel(publishAt: String?, publishAfterDays: Int?, zone: TimeZone): String {
    if (publishAfterDays != null) return "사망 후 ${publishAfterDays}일 뒤 예약됨"
    val date = publishAt?.let { runCatching { Instant.parse(it) }.getOrNull() }?.toLocalDateTime(zone)?.date ?: return "예약됨"
    return "${date.year}/${date.monthNumber.toString().padStart(2, '0')}/${date.dayOfMonth.toString().padStart(2, '0')} 예약됨"
}
