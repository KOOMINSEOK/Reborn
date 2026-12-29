package com.gentlelady.reborn.feedwrite

import com.gentlelady.reborn.core.network.ImageUploader
import com.gentlelady.reborn.core.network.RebornApi
import com.gentlelady.reborn.feedwrite.data.repository.FeedWriteRepositoryImpl
import com.gentlelady.reborn.feedwrite.domain.repository.FeedWriteRepository
import com.gentlelady.reborn.feedwrite.domain.usecase.CreatePostUseCase
import com.gentlelady.reborn.feedwrite.presentation.FeedPostType
import com.gentlelady.reborn.feedwrite.presentation.FeedWriteIntent
import com.gentlelady.reborn.feedwrite.presentation.FeedWriteReducer
import com.gentlelady.reborn.feedwrite.presentation.FeedWriteResult
import com.gentlelady.reborn.feedwrite.presentation.FeedWriteState
import com.gentlelady.reborn.feedwrite.presentation.MAX_POST_IMAGES
import com.gentlelady.reborn.feedwrite.presentation.ScheduleOption
import com.gentlelady.reborn.feedwrite.presentation.publishAfterDays
import com.gentlelady.reborn.feedwrite.presentation.publishAt
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.plugins.defaultRequest
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class FeedWriteTest {

    private val json = headersOf(HttpHeaders.ContentType, "application/json")

    @Test
    fun uploadsEveryImageThenCreatesPostWithUrlsInOrder() = runTest {
        val lock = Mutex()
        var uploadSeq = 0
        val puts = mutableListOf<Pair<String, ByteArray>>()
        var postBody: String? = null

        val engine = MockEngine { req ->
            when {
                req.method == HttpMethod.Post && req.url.encodedPath.endsWith("/uploads") -> {
                    val n = lock.withLock { uploadSeq++ }
                    respond("""{"uploadUrl":"https://storage.test/put/$n","imageUrl":"https://storage.test/img/$n.jpg"}""", headers = json)
                }
                req.method == HttpMethod.Put -> {
                    val entry = req.url.toString() to req.body.toByteArray()
                    lock.withLock { puts += entry }
                    respond("{}", headers = json)
                }
                req.method == HttpMethod.Post && req.url.encodedPath.endsWith("/posts") -> {
                    postBody = req.body.toByteArray().decodeToString()
                    respond(
                        """{"id":"p","authorId":"a","authorName":"n","authorHandle":"h","caption":"c",
                        "isPosthumous":true,"status":"scheduled","likeCount":0,"commentCount":0,"createdAt":"2026-10-20T00:00:00Z"}""",
                        headers = json,
                    )
                }
                else -> error("unexpected ${req.method} ${req.url}")
            }
        }
        val apiClient = HttpClient(engine) {
            install(ContentNegotiation) { json() }
            defaultRequest { url("http://api.test/"); contentType(ContentType.Application.Json) }
        }
        val api = RebornApi(apiClient, uploadClient = HttpClient(engine))
        val images = listOf(byteArrayOf(1), byteArrayOf(2), byteArrayOf(3))
        val at = Instant.parse("2026-10-27T00:00:00Z")

        val repo = FeedWriteRepositoryImpl(api, ImageUploader(api))
        val uploaded = repo.uploadImages(images)
        val parts = listOf("첫 문단", "", "마지막 문단", "")
        repo.createPost(
            parts.joinToString("\n").trim(), uploaded, isPosthumous = true, publishAt = at,
            publishAfterDays = null, clientRequestId = "req-1", paragraphs = parts,
        )

        assertEquals(3, puts.size)
        // 업로드 URL n 에는 n 번째로 발급받은 이미지가 올라가야 하고, 글에는 사진 순서대로 imageUrl 이 들어간다
        val body = Json.parseToJsonElement(postBody!!).jsonObject
        val urls = body.getValue("imageUrls").jsonArray.map { it.jsonPrimitive.content }
        assertEquals(parts, body.getValue("paragraphs").jsonArray.map { it.jsonPrimitive.content })
        assertEquals(3, urls.size)
        urls.forEachIndexed { i, url ->
            val n = url.substringAfterLast('/').substringBefore('.')
            assertEquals(images[i].toList(), puts.first { it.first.endsWith("/put/$n") }.second.toList())
        }
        assertEquals("2026-10-27T00:00:00Z", body.getValue("publishAt").jsonPrimitive.content)
        assertEquals("req-1", body.getValue("clientRequestId").jsonPrimitive.content)
    }

    @Test
    fun retryReusesUploadedImagesAndRequestId() = runTest {
        val repo = object : FeedWriteRepository {
            var uploads = 0
            var postAttempts = 0
            val requestIds = mutableListOf<String>()
            override suspend fun uploadImages(images: List<ByteArray>): List<String> {
                uploads++
                return images.indices.map { "https://img/$it.jpg" }
            }
            override suspend fun createPost(
                caption: String, imageUrls: List<String>, isPosthumous: Boolean, publishAt: Instant?, publishAfterDays: Int?,
                clientRequestId: String,
                paragraphs: List<String>,
            ) {
                requestIds += clientRequestId
                if (postAttempts++ == 0) error("응답 유실")
            }
        }
        val useCase = CreatePostUseCase(repo)
        var state = FeedWriteReducer.reduce(FeedWriteState(), FeedWriteIntent.AddImage(byteArrayOf(1)))

        suspend fun submit() = FeedWriteReducer.reduce(
            state,
            useCase(state.caption, state.images, state.uploadedImageUrls, false, null, null, state.requestId),
        )
        state = submit()
        assertEquals(listOf("https://img/0.jpg"), state.uploadedImageUrls)
        state = submit()

        assertTrue(state.isSubmitted)
        assertEquals(1, repo.uploads)
        assertEquals(2, repo.requestIds.size)
        assertEquals(repo.requestIds[0], repo.requestIds[1])
    }

    @Test
    fun editsAreIgnoredWhileSubmittingAndRotateRequestIdOtherwise() {
        val submitting = FeedWriteReducer.reduce(FeedWriteState(paragraphs = listOf("a")), FeedWriteResult.Submitting)
        assertEquals(submitting, FeedWriteReducer.reduce(submitting, FeedWriteIntent.ChangeCaption("b")))
        assertEquals(submitting, FeedWriteReducer.reduce(submitting, FeedWriteIntent.AddImage(byteArrayOf(1))))

        val idle = FeedWriteState(paragraphs = listOf("a"))
        assertTrue(FeedWriteReducer.reduce(idle, FeedWriteIntent.ChangeCaption("b")).requestId != idle.requestId)
    }

    @Test
    fun changingImagesDropsUploadedUrls() {
        val draft = FeedWriteReducer.reduce(FeedWriteState(), FeedWriteIntent.AddImage(byteArrayOf(0)))
        val failed = FeedWriteReducer.reduce(draft, FeedWriteResult.SubmitFailed("x", listOf("u")))
        assertNull(FeedWriteReducer.reduce(failed, FeedWriteIntent.RemoveImage(0)).uploadedImageUrls)
        assertNull(FeedWriteReducer.reduce(failed, FeedWriteIntent.AddImage(byteArrayOf(1))).uploadedImageUrls)
    }

    @Test
    fun insertBetweenWordsAndRemoveWithoutLosingText() {
        var state = FeedWriteState(paragraphs = listOf("봄여름가을"))
        fun edit(intent: FeedWriteIntent) { state = FeedWriteReducer.reduce(state, intent) }
        edit(FeedWriteIntent.AddImage(byteArrayOf(2), 0, 3))
        edit(FeedWriteIntent.AddImage(byteArrayOf(1), 0, 1))
        assertEquals(listOf("봄", "여름", "가을"), state.paragraphs)
        assertEquals(listOf(1, 2), state.images.map { it.first().toInt() })
        edit(FeedWriteIntent.ChangeCaption("겨울", 2))
        edit(FeedWriteIntent.RemoveImage(0))
        assertEquals(listOf("봄여름", "겨울"), state.paragraphs)
        edit(FeedWriteIntent.RemoveImage(0))
        assertEquals("봄여름겨울", state.caption)
    }

    @Test
    fun reducerCapsImagesAtMax() {
        var state = FeedWriteState()
        repeat(MAX_POST_IMAGES + 3) { state = FeedWriteReducer.reduce(state, FeedWriteIntent.AddImage(byteArrayOf(it.toByte()))) }
        assertEquals(MAX_POST_IMAGES, state.images.size)
        state = FeedWriteReducer.reduce(state, FeedWriteIntent.RemoveImage(0))
        assertEquals(1.toByte(), state.images.first()[0])
    }

    @Test
    fun posthumousScheduleCountsFromDeathUnlessADateIsPicked() {
        val utc = TimeZone.UTC
        fun FeedWriteState.schedule(type: FeedPostType) = publishAfterDays(type) to publishAt(type, utc)
        val custom = FeedWriteState(scheduleOption = ScheduleOption.CUSTOM)
        val picked = custom.copy(customDate = LocalDate(2026, 12, 25))

        assertEquals(null to null, picked.schedule(FeedPostType.LIVING)) // 생전 글은 바로 공개
        assertEquals(1 to null, FeedWriteState(scheduleOption = ScheduleOption.ONE_DAY).schedule(FeedPostType.POSTHUMOUS))
        assertEquals(null to Instant.parse("2026-12-25T00:00:00Z"), picked.schedule(FeedPostType.POSTHUMOUS))
        assertEquals(7 to null, custom.schedule(FeedPostType.POSTHUMOUS)) // 날짜를 안 골랐어도 시점 없이 보내지 않는다
        // 날짜를 골랐다가 다른 항목으로 바꾸면 날짜는 쓰지 않는다
        assertEquals(30 to null, picked.copy(scheduleOption = ScheduleOption.THIRTY_DAYS).schedule(FeedPostType.POSTHUMOUS))
    }
}
