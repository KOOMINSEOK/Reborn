package com.gentlelady.reborn.management

import com.gentlelady.reborn.core.auth.CurrentUserIdUseCase
import com.gentlelady.reborn.core.auth.Session
import com.gentlelady.reborn.core.auth.SessionStore
import com.gentlelady.reborn.core.network.RebornApi
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledFeedAction
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledFeedIntent
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledFeedViewModel
import com.gentlelady.reborn.management.scheduled_feed.presentation.scheduleLabel
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.MockEngineConfig
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpMethod
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.datetime.TimeZone
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ScheduledFeedViewModelTest {

    private val dispatcher = StandardTestDispatcher()

    @BeforeTest fun setUp() = Dispatchers.setMain(dispatcher)
    @AfterTest fun tearDown() = Dispatchers.resetMain()

    /** 예약 글 a·b 를 가진 가짜 서버 */
    private inner class FakeServer(var actionStatus: HttpStatusCode = HttpStatusCode.NoContent) {
        val ids = mutableListOf("a", "b")
        val calls = mutableListOf<String>()
        private val engine = MockEngine(
            MockEngineConfig().apply {
                dispatcher = this@ScheduledFeedViewModelTest.dispatcher
                addHandler { req ->
                    if (req.method == HttpMethod.Get) {
                        val items = ids.joinToString(",") {
                            """{"id":"$it","authorId":"me","authorName":"나","authorHandle":"me","caption":"\n글 $it\n둘째 줄",
                            "isPosthumous":true,"status":"scheduled","likeCount":0,"commentCount":0,
                            "createdAt":"2026-12-19T00:00:00Z","publishAt":"2029-08-14T15:00:00Z"}"""
                        }
                        respond("""{"items":[$items],"nextOffset":null}""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                    } else {
                        calls += "${req.method.value} ${req.url.encodedPath}"
                        if (actionStatus == HttpStatusCode.NoContent) ids.removeAll { it in req.url.encodedPath.split("/") }
                        respond("", actionStatus)
                    }
                }
            },
        )
        private val client = HttpClient(engine) {
            expectSuccess = true
            install(ContentNegotiation) { json() }
        }
        val api = RebornApi(client, uploadClient = client)
    }

    private fun vm(server: FakeServer, me: String?) = ScheduledFeedViewModel(
        server.api,
        CurrentUserIdUseCase(SessionStore().apply { if (me != null) current = Session("AT", "RT", 0, userId = me) }),
    )

    @Test
    fun askFirstThenDeleteOnServer() = runTest(dispatcher) {
        val server = FakeServer()
        val vm = vm(server, "me")
        advanceUntilIdle()
        assertEquals(listOf("글 a", "글 b"), vm.state.value.feeds.map { it.title })
        assertTrue(vm.state.value.reminders.isEmpty()) // 로그인한 화면에 목업 리마인드가 섞이지 않는다

        vm.handleIntent(ScheduledFeedIntent.ClickFeedAction("a", ScheduledFeedAction.DELETE))
        advanceUntilIdle()
        assertTrue(server.calls.isEmpty()) // 확인 전엔 아무 일도 없다

        vm.handleIntent(ScheduledFeedIntent.ConfirmFeedAction)
        advanceUntilIdle()
        assertEquals(listOf("DELETE /me/scheduled/a"), server.calls.map { it.replace(Regex(" .*/me/"), " /me/") })
        assertEquals(listOf("b"), vm.state.value.feeds.map { it.id })
        assertEquals(1, vm.state.value.changedToken)
        assertNull(vm.state.value.confirm)
    }

    @Test
    fun publishNowCallsPublish() = runTest(dispatcher) {
        val server = FakeServer()
        val vm = vm(server, "me")
        advanceUntilIdle()
        vm.handleIntent(ScheduledFeedIntent.ClickFeedAction("b", ScheduledFeedAction.PUBLISH_NOW))
        vm.handleIntent(ScheduledFeedIntent.ConfirmFeedAction)
        advanceUntilIdle()
        assertTrue(server.calls.single().startsWith("POST") && server.calls.single().endsWith("/me/scheduled/b/publish"))
        assertEquals("게시물을 올렸어요.", vm.state.value.message)
        assertEquals(listOf("a"), vm.state.value.feeds.map { it.id })
    }

    @Test
    fun failedActionBringsTheItemBack() = runTest(dispatcher) {
        val server = FakeServer(actionStatus = HttpStatusCode.InternalServerError)
        val vm = vm(server, "me")
        advanceUntilIdle()
        vm.handleIntent(ScheduledFeedIntent.ClickFeedAction("a", ScheduledFeedAction.DELETE))
        vm.handleIntent(ScheduledFeedIntent.ConfirmFeedAction)
        advanceUntilIdle()
        assertEquals(listOf("a", "b"), vm.state.value.feeds.map { it.id })
        assertEquals("지우지 못했어요. 잠시 후 다시 시도해 주세요.", vm.state.value.message)
        assertEquals(0, vm.state.value.changedToken)
    }

    @Test
    fun labelUsesLocalDate() {
        assertEquals("2029/08/15 예약됨", scheduleLabel("2029-08-14T15:00:00Z", null, TimeZone.of("Asia/Seoul")))
        assertEquals("예약됨", scheduleLabel(null, null, TimeZone.UTC))
        assertEquals("사망 후 7일 뒤 예약됨", scheduleLabel(null, 7, TimeZone.UTC))
    }
}
