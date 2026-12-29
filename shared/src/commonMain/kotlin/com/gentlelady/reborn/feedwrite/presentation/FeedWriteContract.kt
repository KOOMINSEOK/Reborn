package com.gentlelady.reborn.feedwrite.presentation

import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

enum class FeedPostType { LIVING, POSTHUMOUS }

/** 사후 글 공개 시점. [afterDays] = 사망이 확인되고 며칠 뒤 (CUSTOM 은 날짜를 직접 고른다) */
enum class ScheduleOption(val label: String, val afterDays: Int?) {
    ONE_DAY("1일 후", 1),
    ONE_WEEK("1주 후", 7),
    THIRTY_DAYS("30일 후", 30),
    CUSTOM("사용자 지정", null)
}

enum class PostVisibility(val label: String) {
    PUBLIC("전체 공개"),
    FOLLOWERS("팔로워 공개"),
    PRIVATE("프라이빗 공개")
}

data class FollowerItem(
    val id: String,
    val name: String,
    val handle: String
)

// ponytail: 서버 팔로워 목록 API가 아직 없어 화면 시연용 고정 목록을 사용한다.
val MOCK_RECOMMENDED_FOLLOWERS = listOf(
    FollowerItem("1", "김철수", "@chulsoo_k"),
    FollowerItem("2", "이영희", "@younghee_l"),
    FollowerItem("3", "박지민", "@jimin_p"),
    FollowerItem("4", "최수아", "@sua_choi"),
    FollowerItem("5", "정우진", "@woojin_j")
)

/** 게시글 한 건에 붙일 수 있는 최대 사진 수. 서버 MAX_IMAGES 와 같게 유지. */
const val MAX_POST_IMAGES = 10

data class FeedWriteState(
    /** 사진 i는 문단 i와 i+1 사이에 놓인다. 빈 문단도 위치를 보존한다. */
    val paragraphs: List<String> = listOf(""),
    /** 첨부 사진(JPEG 바이트). 순서 = 게시글 표시 순서. */
    val images: List<ByteArray> = emptyList(),
    val scheduleOption: ScheduleOption = ScheduleOption.ONE_WEEK,
    val customDate: LocalDate? = null,
    // ponytail: 공개 범위·대상 팔로워는 서버 posts 에 아직 없음 → 화면에서만 고르고 전송하지 않는다.
    val visibility: PostVisibility = PostVisibility.FOLLOWERS,
    val selectedFollowerIds: Set<String> = emptySet(),
    /**
     * 멱등성 키. 같은 내용으로 재시도하면 그대로, 내용(본문·사진)을 고치면 새로 만든다 → 고친 내용이 옛 글로 덮이지 않는다.
     * ponytail: 응답만 유실된 뒤 내용을 고쳐 재시도하면 글이 두 개 생길 수 있다 (수정이 조용히 사라지는 것보단 낫다).
     */
    val requestId: String = newRequestId(),
    /** 지난 시도에서 다 올라간 사진 URL. 글 작성만 실패했을 때 재시도에서 재사용하고, 사진을 바꾸면 버린다. */
    val uploadedImageUrls: List<String>? = null,
    val isSubmitting: Boolean = false,
    val submitError: String? = null,
    /** true 가 되면 화면이 작성 플로우를 닫는다. */
    val isSubmitted: Boolean = false,
) {
    val caption: String get() = paragraphs.joinToString("\n")
}

@OptIn(ExperimentalUuidApi::class)
internal fun newRequestId(): String = Uuid.random().toString()

/** 사후 글을 직접 고른 날짜에 공개. 그날이 지나도 사망이 확인되기 전엔 서버가 공개하지 않는다. */
fun FeedWriteState.publishAt(type: FeedPostType, zone: TimeZone): Instant? =
    if (type == FeedPostType.POSTHUMOUS && scheduleOption == ScheduleOption.CUSTOM) customDate?.atStartOfDayIn(zone) else null

/** 사후 글을 사망 확인 후 며칠 뒤에 공개할지. 날짜를 고르지 않은 "사용자 지정" 은 1주 뒤. 생전 글은 null (즉시 공개). */
fun FeedWriteState.publishAfterDays(type: FeedPostType): Int? = when {
    type == FeedPostType.LIVING -> null
    scheduleOption == ScheduleOption.CUSTOM && customDate != null -> null
    else -> scheduleOption.afterDays ?: ScheduleOption.ONE_WEEK.afterDays
}

sealed interface FeedWriteIntent {
    data class SelectScheduleOption(val option: ScheduleOption) : FeedWriteIntent
    data class SelectCustomDate(val date: LocalDate) : FeedWriteIntent
    data class SelectVisibility(val visibility: PostVisibility) : FeedWriteIntent
    data class ToggleFollower(val id: String) : FeedWriteIntent
    data class ChangeCaption(val caption: String, val index: Int = 0) : FeedWriteIntent
    data class AddImage(val jpeg: ByteArray, val index: Int? = null, val offset: Int? = null) : FeedWriteIntent
    data class RemoveImage(val index: Int) : FeedWriteIntent
    data class Submit(val type: FeedPostType) : FeedWriteIntent
}

sealed interface FeedWriteResult {
    data object Submitting : FeedWriteResult
    data object Submitted : FeedWriteResult
    data class SubmitFailed(val message: String, val uploadedImageUrls: List<String>? = null) : FeedWriteResult
}
