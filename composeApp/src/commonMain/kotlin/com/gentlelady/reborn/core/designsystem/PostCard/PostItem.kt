package com.gentlelady.reborn.core.designsystem.PostCard // 대문자 'C'로 정정

import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.material3.Text
import com.gentlelady.reborn.core.theme.RebornCobaltBlue
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.gentlelady.reborn.core.designsystem.components.RebornCard
import com.gentlelady.reborn.core.theme.RebornBackground
import com.gentlelady.reborn.home.domain.model.HomePost
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * 조립되어 외부로 공개되는 메인 피드 카드 아이템
 */
@Composable
fun PostItem(
    post: HomePost,
    modifier: Modifier = Modifier,
    onLikeClick: () -> Unit = {},
    onCommentClick: () -> Unit = {},
    /** 작성자를 눌렀을 때 (작성자 id). null 이면 누를 수 없다 */
    onAuthorClick: ((String) -> Unit)? = null,
    onSaveClick: () -> Unit = {},
    /** 내 글을 보관함으로. null 이면 ··· 메뉴 없음 (남의 글·목업) */
    onArchiveClick: (() -> Unit)? = null
) {
    val reading = remember(post.id) { mutableStateOf(false) }
    if (reading.value) PostReader(post) { reading.value = false }
    RebornCard(
        modifier = modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        contentPadding = 0.dp
    ) {
        val authorId = post.authorId
        PostHeader(
            post = post,
            modifier = Modifier.padding(top = 12.dp),
            onAuthorClick = if (authorId != null && onAuthorClick != null) ({ onAuthorClick(authorId) }) else null,
            onArchiveClick = onArchiveClick?.takeIf { post.mine }
        )
        if (post.isPosthumous) {
            PosthumousBanner()
        }
        if (post.imageUrls.isNotEmpty() || post.contentImageUrl != null) {
            PostImageArea(post, Modifier.clickable { reading.value = true })
        }
        PostActionRow(post = post, onLikeClick = onLikeClick, onCommentClick = onCommentClick, onSaveClick = onSaveClick)
        if (post.caption.isNotBlank()) PostCaption(post = post)
        TextButton(onClick = { reading.value = true }, modifier = Modifier.padding(horizontal = 6.dp)) {
            Text("전체 보기", color = RebornCobaltBlue)
        }
    }
}

// ========================================================================
// KMP Strict Rules 준수형 단독 프리뷰 그룹 (Direct Injection)
// ========================================================================

@Preview
@Composable
fun NormalPostItemPreview() {
    val normalPost = HomePost(
        id = "1",
        authorName = "홍길동",
        authorProfileUrl = null,
        contentImageUrl = null,
        caption = "일반 상태의 게시물 미리보기 텍스트입니다.일반 상태의 게시물 미리보기 텍스트입니다.일반 상태의 게시물 미리보기 텍스트입니다.",
        likes = 12,
        comments = 3,
        postedAt = "2026.02.18",
        isPosthumous = false
    )
    MaterialTheme {
        Surface(color = RebornBackground) {
            PostItem(post = normalPost)
        }
    }
}

@Preview
@Composable
fun PosthumousPostItemPreview() {
    val deadPost = HomePost(
        id = "2",
        authorName = "김첨지",
        authorProfileUrl = null,
        contentImageUrl = null,
        caption = "나의 마지막 기록이 여러분에게 닿기를...",
        likes = 150,
        comments = 45,
        postedAt = "2026.01.03",
        isPosthumous = true
    )
    MaterialTheme {
        Surface(color = RebornBackground) {
            PostItem(post = deadPost)
        }
    }
}