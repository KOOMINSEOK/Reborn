package com.gentlelady.reborn.feature.feedwrite

import com.gentlelady.reborn.core.designsystem.components.rememberImeSafeText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.TextRange
import com.gentlelady.reborn.core.theme.RebornDividerGray
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.gentlelady.reborn.core.platform.AudioRecorderController
import com.gentlelady.reborn.core.platform.rememberAudioRecorder
import com.gentlelady.reborn.core.platform.rememberCameraImagePicker
import com.gentlelady.reborn.core.platform.rememberFileImagePicker
import com.gentlelady.reborn.core.platform.rememberGalleryImagePicker
import com.gentlelady.reborn.core.theme.RebornCobaltBlue
import com.gentlelady.reborn.core.theme.RebornDangerRed
import com.gentlelady.reborn.core.theme.RebornLightBlueBg
import com.gentlelady.reborn.core.theme.RebornSlateGray
import com.gentlelady.reborn.feedwrite.presentation.FeedWriteIntent
import com.gentlelady.reborn.feedwrite.presentation.FeedWriteState
import com.gentlelady.reborn.feedwrite.presentation.MAX_POST_IMAGES
import kotlinx.coroutines.delay
import org.jetbrains.compose.ui.tooling.preview.Preview

/**
 * 생전/사후 게시글 작성 화면. 제목만 다르고 본문 UI는 동일하다.
 * 본문·사진은 [FeedWriteState] 가 들고 있고, 이 화면은 그리기와 인텐트 전달만 한다.
 * ponytail: 음성 녹음은 아직 서버 업로드 대상이 아니라 화면 로컬 상태로만 둔다.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PostWriteScreen(
    title: String,
    state: FeedWriteState,
    onIntent: (FeedWriteIntent) -> Unit,
    onClose: () -> Unit,
    onNext: () -> Unit,
    modifier: Modifier = Modifier
) {
    var active by remember { mutableStateOf(0) }
    var cursor by remember { mutableStateOf(state.paragraphs.first().length) }
    var pendingFocus by remember { mutableStateOf<Int?>(null) }
    val images = state.images
    var hasRecording by remember { mutableStateOf(false) }
    var recordedSeconds by remember { mutableStateOf(0) }
    var showAttachSheet by remember { mutableStateOf(false) }
    var showRecordSheet by remember { mutableStateOf(false) }

    val audioRecorder = rememberAudioRecorder()
    val addImage: (ByteArray) -> Unit = { jpeg ->
        if (images.size < MAX_POST_IMAGES) {
            pendingFocus = active + 1
            onIntent(FeedWriteIntent.AddImage(jpeg, active, cursor))
        }
    }
    val launchGalleryPicker = rememberGalleryImagePicker(onImagePicked = addImage)
    val launchCameraPicker = rememberCameraImagePicker(onImagePicked = addImage)
    val launchFilePicker = rememberFileImagePicker(onImagePicked = addImage)

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = Color.White,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) {
                        Icon(imageVector = Icons.Filled.Close, contentDescription = "닫기")
                    }
                },
                title = {
                    Text(text = title, fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                },
                actions = {
                    if (state.isSubmitting) {
                        CircularProgressIndicator(
                            color = RebornCobaltBlue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.padding(end = 16.dp).size(20.dp)
                        )
                    } else {
                        TextButton(onClick = onNext) {
                            Text(text = "다음", color = RebornCobaltBlue, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                windowInsets = WindowInsets(0.dp)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding).imePadding()
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(16.dp))

            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                state.paragraphs.forEachIndexed { index, text ->
                    key(images.size, index) {
                        val requester = remember { FocusRequester() }
                        val (field, change) = rememberImeSafeText(text, {
                            onIntent(FeedWriteIntent.ChangeCaption(it, index))
                        })
                        Box(Modifier.fillMaxWidth()) {
                            if (field.text.isEmpty()) {
                                Text(
                                    when {
                                        images.isEmpty() -> "어떤 메시지를 남기고 싶나요?\n당신의 의미 있는 이야기를 남겨보세요."
                                        index == images.size -> "이어서 글을 써보세요."
                                        else -> "글 입력"
                                    },
                                    color = RebornSlateGray, fontSize = 16.sp, lineHeight = 26.sp
                                )
                            }
                            BasicTextField(
                                value = field,
                                onValueChange = {
                                    change(it)
                                    active = index
                                    cursor = it.selection.min
                                },
                                readOnly = state.isSubmitting,
                                textStyle = TextStyle(fontSize = 16.sp, color = Color.Black, lineHeight = 26.sp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = if (images.isEmpty()) 180.dp else 40.dp)
                                    .focusRequester(requester).onFocusChanged {
                                        if (it.isFocused) {
                                            active = index
                                            cursor = field.selection.min
                                        }
                                    }
                            )
                        }
                        LaunchedEffect(Unit) {
                            if (pendingFocus == index) {
                                requester.requestFocus()
                                change(field.copy(selection = TextRange.Zero))
                                active = index
                                cursor = 0
                                pendingFocus = null
                            }
                        }
                    }
                    images.getOrNull(index)?.let { image ->
                        Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))) {
                            AsyncImage(
                                model = image, contentDescription = "본문 사진",
                                contentScale = ContentScale.FillWidth,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            )
                            IconButton(
                                onClick = {
                                    active = index
                                    cursor = text.length
                                    onIntent(FeedWriteIntent.RemoveImage(index))
                                },
                                enabled = !state.isSubmitting,
                                modifier = Modifier.align(Alignment.TopEnd).padding(8.dp)
                                    .size(36.dp).background(Color.Black.copy(alpha = 0.5f), CircleShape)
                            ) {
                                Icon(Icons.Filled.Close, "사진 삭제", tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(48.dp))
            }

            state.submitError?.let { message ->
                Text(text = message, fontSize = 13.sp, color = RebornDangerRed)
            }

            if (hasRecording) {
                Spacer(modifier = Modifier.height(12.dp))
                RecordedAudioChip(
                    seconds = recordedSeconds,
                    isPlaying = audioRecorder.isPlaying,
                    onTogglePlay = {
                        if (audioRecorder.isPlaying) audioRecorder.stopPlayback() else audioRecorder.play()
                    },
                    onRemove = {
                        audioRecorder.discard()
                        hasRecording = false
                    }
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            HorizontalDivider(color = RebornDividerGray)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = { showAttachSheet = true },
                    enabled = images.size < MAX_POST_IMAGES && !state.isSubmitting,
                    colors = ButtonDefaults.textButtonColors(contentColor = RebornCobaltBlue)
                ) {
                    Icon(Icons.Filled.Image, null)
                    Spacer(Modifier.width(6.dp))
                    Text("사진 삽입  " + images.size + "/$MAX_POST_IMAGES")
                }
                Spacer(Modifier.weight(1f))
                IconButton(onClick = { showRecordSheet = true }) {
                    Icon(imageVector = Icons.Filled.Mic, contentDescription = "음성 녹음", tint = Color.Black)
                }
            }
        }
    }

    if (showAttachSheet) {
        AttachSourceSheet(
            onDismiss = { showAttachSheet = false },
            onPickFromGallery = {
                showAttachSheet = false
                launchGalleryPicker()
            },
            onPickFromCamera = {
                showAttachSheet = false
                launchCameraPicker()
            },
            onPickFile = {
                showAttachSheet = false
                launchFilePicker()
            }
        )
    }

    if (showRecordSheet) {
        VoiceRecordSheet(
            recorder = audioRecorder,
            onDismiss = {
                audioRecorder.discard()
                showRecordSheet = false
            },
            onFinish = { seconds ->
                audioRecorder.stopRecording()
                recordedSeconds = seconds
                hasRecording = true
                showRecordSheet = false
            }
        )
    }
}

@Composable
private fun RecordedAudioChip(
    seconds: Int,
    isPlaying: Boolean,
    onTogglePlay: () -> Unit,
    onRemove: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(RebornLightBlueBg)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onTogglePlay,
            modifier = Modifier.size(32.dp).clip(CircleShape).background(RebornCobaltBlue)
        ) {
            Icon(
                imageVector = if (isPlaying) Icons.Filled.Stop else Icons.Filled.PlayArrow,
                contentDescription = if (isPlaying) "정지" else "재생",
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Text(text = "음성 메시지", fontSize = 13.sp, color = Color.Black, modifier = Modifier.weight(1f))
        Text(text = formatDuration(seconds), fontSize = 13.sp, color = RebornSlateGray)
        Spacer(modifier = Modifier.width(8.dp))
        IconButton(onClick = onRemove, modifier = Modifier.size(20.dp)) {
            Icon(imageVector = Icons.Filled.Close, contentDescription = "음성 삭제", tint = RebornSlateGray)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachSourceSheet(
    onDismiss: () -> Unit,
    onPickFromCamera: () -> Unit,
    onPickFromGallery: () -> Unit,
    onPickFile: () -> Unit
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(modifier = Modifier.padding(bottom = 24.dp)) {
            AttachSourceRow(icon = Icons.Filled.CameraAlt, label = "카메라", onClick = onPickFromCamera)
            AttachSourceRow(icon = Icons.Filled.PhotoLibrary, label = "사진 보관함", onClick = onPickFromGallery)
            AttachSourceRow(icon = Icons.Filled.Description, label = "파일 선택", onClick = onPickFile)
            HorizontalDivider(thickness = 8.dp, color = RebornDividerGray)
            AttachSourceRow(label = "취소", onClick = onDismiss, isCancel = true)
        }
    }
}

@Composable
private fun AttachSourceRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    label: String,
    onClick: () -> Unit,
    isCancel: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (isCancel) Arrangement.Center else Arrangement.Start
    ) {
        if (icon != null) {
            Icon(imageVector = icon, contentDescription = null, tint = Color.Black, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = label,
            fontSize = 15.sp,
            color = if (isCancel) RebornCobaltBlue else Color.Black
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VoiceRecordSheet(
    recorder: AudioRecorderController,
    onDismiss: () -> Unit,
    onFinish: (seconds: Int) -> Unit
) {
    var elapsedSeconds by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) {
        recorder.startRecording()
    }

    LaunchedEffect(recorder.isRecording) {
        while (recorder.isRecording) {
            delay(1000)
            elapsedSeconds += 1
        }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = "음성 녹음", fontSize = 16.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(modifier = Modifier.height(16.dp))
            Text(text = formatDuration(elapsedSeconds), fontSize = 28.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
            Spacer(modifier = Modifier.height(24.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onDismiss) {
                    Text(text = "취소", color = RebornSlateGray)
                }
                IconButton(
                    onClick = {
                        if (recorder.isRecording) recorder.stopRecording() else recorder.startRecording()
                    },
                    modifier = Modifier
                        .size(64.dp)
                        .clip(CircleShape)
                        .background(RebornDangerRed)
                ) {
                    Icon(
                        imageVector = if (recorder.isRecording) Icons.Filled.Stop else Icons.Filled.Mic,
                        contentDescription = if (recorder.isRecording) "정지" else "녹음",
                        tint = Color.White
                    )
                }
                TextButton(onClick = { onFinish(elapsedSeconds) }, enabled = elapsedSeconds > 0) {
                    Text(text = "완료", color = RebornCobaltBlue, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold)
                }
            }
        }
    }
}

private fun formatDuration(totalSeconds: Int): String {
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "${minutes.toString().padStart(2, '0')}:${seconds.toString().padStart(2, '0')}"
}

@Preview
@Composable
private fun PostWriteScreenPreview() {
    MaterialTheme {
        Surface {
            PostWriteScreen(
                title = "생전 게시글 작성",
                state = FeedWriteState(),
                onIntent = {},
                onClose = {},
                onNext = {}
            )
        }
    }
}
