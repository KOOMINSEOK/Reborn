package com.gentlelady.reborn.feature.management.scheduled_feed

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.gentlelady.reborn.Res
import com.gentlelady.reborn.core.designsystem.components.OverflowAction
import com.gentlelady.reborn.core.designsystem.components.RebornBackTopAppBar
import com.gentlelady.reborn.core.theme.RebornDividerGray
import com.gentlelady.reborn.feature.management.saved.EmptyNote
import com.gentlelady.reborn.feature.management.scheduled_feed.components.ScheduledFeedGridCard
import com.gentlelady.reborn.feature.management.scheduled_feed.components.ScheduledReminderRow
import com.gentlelady.reborn.img_memorial_bg_dummy
import com.gentlelady.reborn.img_memorial_profile_dummy
import com.gentlelady.reborn.management.scheduled_feed.domain.model.ScheduledFeedItem
import com.gentlelady.reborn.management.scheduled_feed.domain.model.ScheduledReminderItem
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledFeedAction
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledFeedIntent
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledFeedState
import com.gentlelady.reborn.management.scheduled_feed.presentation.ScheduledReminderAction
import org.jetbrains.compose.ui.tooling.preview.Preview

@Composable
fun ScheduledFeedScreen(
    state: ScheduledFeedState,
    onIntent: (ScheduledFeedIntent) -> Unit
) {
    // 들어올 때마다 서버 목록 (그 사이 예약 글을 썼거나 공개됐을 수 있다)
    LaunchedEffect(Unit) { onIntent(ScheduledFeedIntent.LoadScheduledFeed) }
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            onIntent(ScheduledFeedIntent.MessageShown)
        }
    }

    Scaffold(
        containerColor = Color.White,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            RebornBackTopAppBar(
                title = "예약된 피드 및 리마인드",
                onBackClick = { onIntent(ScheduledFeedIntent.ClickBack) }
            )
        }
    ) { paddingValues ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.White)
                .padding(paddingValues)
        ) {
            item {
                Text(
                    text = "예약된 사후 피드",
                    color = Color.Black,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp)
                )
            }

            if (!state.isLoading && state.loadFailed) {
                item {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        EmptyNote("예약한 게시물을 불러오지 못했어요.")
                        TextButton(onClick = { onIntent(ScheduledFeedIntent.LoadScheduledFeed) }) { Text("다시 시도") }
                    }
                }
            } else if (!state.isLoading && state.feeds.isEmpty()) {
                item { EmptyNote("예약한 게시물이 없어요.") }
            }

            items(state.feeds.chunked(2)) { rowFeeds ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    rowFeeds.forEach { feed ->
                        ScheduledFeedGridCard(
                            item = feed,
                            actions = listOf(
                                OverflowAction("삭제", isDestructive = true) {
                                    onIntent(ScheduledFeedIntent.ClickFeedAction(feed.id, ScheduledFeedAction.DELETE))
                                },
                                OverflowAction("지금 올리기") {
                                    onIntent(ScheduledFeedIntent.ClickFeedAction(feed.id, ScheduledFeedAction.PUBLISH_NOW))
                                }
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (rowFeeds.size < 2) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }

            item {
                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 16.dp),
                    thickness = 1.dp,
                    color = RebornDividerGray
                )
                Text(
                    text = "예약된 리마인드",
                    color = Color.Black,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp)
                )
            }

            if (state.isServerData) {
                item { EmptyNote("리마인드는 준비 중이에요.") }
            }

            items(state.reminders, key = { it.id }) { reminder ->
                ScheduledReminderRow(
                    item = reminder,
                    actions = listOf(
                        OverflowAction("수정") {
                            onIntent(ScheduledFeedIntent.ClickReminderAction(reminder.id, ScheduledReminderAction.EDIT))
                        },
                        OverflowAction("삭제", isDestructive = true) {
                            onIntent(ScheduledFeedIntent.ClickReminderAction(reminder.id, ScheduledReminderAction.DELETE))
                        },
                        OverflowAction("지금 보내기") {
                            onIntent(ScheduledFeedIntent.ClickReminderAction(reminder.id, ScheduledReminderAction.SEND_NOW))
                        }
                    ),
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp)
                )
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    state.confirm?.let { (item, action) ->
        val delete = action == ScheduledFeedAction.DELETE
        AlertDialog(
            onDismissRequest = { onIntent(ScheduledFeedIntent.DismissFeedAction) },
            containerColor = Color.White,
            title = { Text(if (delete) "예약한 게시물을 지울까요?" else "지금 바로 올릴까요?") },
            text = {
                Text(item.title + if (delete) "\n\n지우면 되돌릴 수 없어요." else "\n\n사후 게시글이 아니라 지금 쓴 글로 바로 공개돼요.")
            },
            confirmButton = {
                TextButton(onClick = { onIntent(ScheduledFeedIntent.ConfirmFeedAction) }) { Text(if (delete) "삭제" else "올리기") }
            },
            dismissButton = { TextButton(onClick = { onIntent(ScheduledFeedIntent.DismissFeedAction) }) { Text("취소") } }
        )
    }
}

// --- 프리뷰 규칙 준수: PreviewParameterProvider 차단 및 Direct Injection 데이터 적용 ---
@Preview
@Composable
private fun ScheduledFeedScreenPreview() {
    val previewState = ScheduledFeedState(
        feeds = listOf(
            ScheduledFeedItem("1", "가을 산책을 하며", "사망 후 일주일 뒤 예약됨", Res.drawable.img_memorial_bg_dummy),
            ScheduledFeedItem("2", "봄날의 인사", "2029/08/15 예약됨", Res.drawable.img_memorial_bg_dummy)
        ),
        reminders = listOf(
            ScheduledReminderItem("1", "박희옥", "사망 후 3일 뒤 예약됨", "늘 감사하고 사랑합니다...", Res.drawable.img_memorial_profile_dummy)
        )
    )
    MaterialTheme {
        ScheduledFeedScreen(state = previewState, onIntent = {})
    }
}
