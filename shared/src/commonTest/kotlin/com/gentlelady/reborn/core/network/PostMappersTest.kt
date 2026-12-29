package com.gentlelady.reborn.core.network

import com.gentlelady.reborn.core.network.dto.toAbsoluteServerUrl
import com.gentlelady.reborn.core.network.dto.PostDto
import com.gentlelady.reborn.core.network.dto.toHomePost
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PostMappersTest {
    @Test
    fun legacyPhotosPrecedeCaptionAndNewPostsKeepOrder() {
        val post = PostDto(
            id = "p", authorId = "a", authorName = "나", authorHandle = "me",
            caption = "내용", imageUrls = listOf("/1", "/2"), isPosthumous = false,
            status = "published", likeCount = 0, commentCount = 0, createdAt = "2026-12-29",
        )
        assertEquals(listOf("", "", "내용"), post.toHomePost().paragraphs)
        val parts = listOf("", "내용", "")
        assertEquals(parts, post.copy(paragraphs = parts).toHomePost().paragraphs)
    }


    @Test
    fun prefixesRelativePathsWithBaseUrl() {
        assertEquals(ApiConfig.BASE_URL + "/static/seed/x.png", "/static/seed/x.png".toAbsoluteServerUrl())
    }

    @Test
    fun leavesAbsoluteUrlsAndNullUntouched() {
        assertEquals("https://cdn.example.com/x.png", "https://cdn.example.com/x.png".toAbsoluteServerUrl())
        assertNull(null.toAbsoluteServerUrl())
    }
}
