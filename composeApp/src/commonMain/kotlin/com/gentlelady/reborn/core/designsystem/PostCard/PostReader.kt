package com.gentlelady.reborn.core.designsystem.PostCard

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.gentlelady.reborn.core.designsystem.components.RebornImage
import com.gentlelady.reborn.core.theme.RebornDividerGray
import com.gentlelady.reborn.core.theme.RebornTextPrimary
import com.gentlelady.reborn.home.domain.model.HomePost

@Composable
internal fun PostReader(post: HomePost, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color.White) {
            Column(Modifier.safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "닫기") }
                    Text("게시글", style = MaterialTheme.typography.titleMedium)
                }
                HorizontalDivider(color = RebornDividerGray)
                LazyColumn(
                    contentPadding = PaddingValues(top = 16.dp, bottom = 48.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    item { PostHeader(post) }
                    if (post.isPosthumous) item { PosthumousBanner() }
                    val parts = post.paragraphs.ifEmpty { listOf(post.caption) }
                    if (post.contentImageUrl != null) item { PostImageArea(post) }
                    parts.forEachIndexed { index, text ->
                        if (text.isNotBlank()) item {
                            Text(
                                text, Modifier.padding(horizontal = 20.dp),
                                color = RebornTextPrimary, fontSize = 16.sp, lineHeight = 28.sp
                            )
                        }
                        post.imageUrls.getOrNull(index)?.let { url ->
                            item {
                                RebornImage(
                                    url, null, "본문 사진",
                                    Modifier.padding(horizontal = 16.dp).fillMaxWidth()
                                        .heightIn(min = 48.dp).clip(RoundedCornerShape(16.dp)),
                                    contentScale = ContentScale.FillWidth
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
