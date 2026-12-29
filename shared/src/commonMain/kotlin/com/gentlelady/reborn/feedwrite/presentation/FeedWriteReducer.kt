package com.gentlelady.reborn.feedwrite.presentation

object FeedWriteReducer {
    /** 화면 입력(동기) 인텐트. Submit 은 ViewModel 이 UseCase 결과로 [reduce] 한다. */
    fun reduce(state: FeedWriteState, intent: FeedWriteIntent): FeedWriteState =
        // 업로드 중 본문·사진을 바꾸면 결과가 화면과 어긋난다 → 제출이 끝날 때까지 무시
        if (state.isSubmitting && intent.editsContent()) state else reduceInput(state, intent)

    private fun FeedWriteIntent.editsContent(): Boolean =
        this is FeedWriteIntent.ChangeCaption || this is FeedWriteIntent.AddImage || this is FeedWriteIntent.RemoveImage

    private fun reduceInput(state: FeedWriteState, intent: FeedWriteIntent): FeedWriteState = when (intent) {
        is FeedWriteIntent.SelectScheduleOption -> state.copy(scheduleOption = intent.option)
        is FeedWriteIntent.SelectCustomDate -> state.copy(customDate = intent.date)
        is FeedWriteIntent.SelectVisibility -> state.copy(visibility = intent.visibility)
        is FeedWriteIntent.ToggleFollower -> {
            val ids = state.selectedFollowerIds
            state.copy(selectedFollowerIds = if (intent.id in ids) ids - intent.id else ids + intent.id)
        }
        is FeedWriteIntent.ChangeCaption -> {
            if (intent.index !in state.paragraphs.indices) state
            else state.copy(
                paragraphs = state.paragraphs.mapIndexed { i, text -> if (i == intent.index) intent.caption else text },
                requestId = newRequestId(),
                submitError = null,
            )
        }
        is FeedWriteIntent.AddImage -> {
            val i = intent.index ?: state.paragraphs.lastIndex
            if (state.images.size >= MAX_POST_IMAGES || i !in state.paragraphs.indices) state
            else {
                val text = state.paragraphs[i]
                val cut = (intent.offset ?: text.length).coerceIn(0, text.length)
                state.copy(
                    paragraphs = state.paragraphs.toMutableList().apply {
                        set(i, text.take(cut))
                        add(i + 1, text.drop(cut))
                    },
                    images = state.images.toMutableList().apply { add(i, intent.jpeg) },
                    uploadedImageUrls = null,
                    requestId = newRequestId(),
                    submitError = null,
                )
            }
        }
        is FeedWriteIntent.RemoveImage -> {
            val i = intent.index
            if (i !in state.images.indices) state
            else state.copy(
                paragraphs = state.paragraphs.toMutableList().apply {
                    set(i, get(i) + removeAt(i + 1))
                },
                images = state.images.filterIndexed { index, _ -> index != i },
                uploadedImageUrls = null,
                requestId = newRequestId(),
                submitError = null,
            )
        }
        is FeedWriteIntent.Submit -> state
    }

    fun reduce(state: FeedWriteState, result: FeedWriteResult): FeedWriteState = when (result) {
        is FeedWriteResult.Submitting -> state.copy(isSubmitting = true, submitError = null)
        is FeedWriteResult.Submitted -> state.copy(isSubmitting = false, isSubmitted = true)
        is FeedWriteResult.SubmitFailed -> state.copy(
            isSubmitting = false,
            submitError = result.message,
            uploadedImageUrls = result.uploadedImageUrls,
        )
    }
}
