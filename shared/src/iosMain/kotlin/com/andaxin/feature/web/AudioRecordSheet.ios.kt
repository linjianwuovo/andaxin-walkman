package com.andaxin.feature.web

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.andaxin.core.design.Gap
import com.andaxin.core.design.Type
import com.andaxin.data.capture.ExtraServices.ScpsUpload
import com.andaxin.feature.brief.BriefEnv
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.usePinned
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVEncoderBitRateKey
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.setActive
import platform.CoreAudioTypes.kAudioFormatMPEG4AAC
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.NSTemporaryDirectory
import platform.Foundation.NSURL
import platform.Foundation.NSUUID
import platform.Foundation.dataWithContentsOfFile
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue
import platform.posix.memcpy

private const val MAX_RECORD_SECONDS = 120

@OptIn(ExperimentalForeignApi::class)
private fun NSData.toBytes(): ByteArray {
    val size = length.toInt()
    val out = ByteArray(size)
    out.usePinned { pinned -> memcpy(pinned.addressOf(0), bytes, length) }
    return out
}

@OptIn(ExperimentalForeignApi::class, ExperimentalMaterial3Api::class)
@Composable
internal fun AudioRecordSheet(onClose: () -> Unit, onUploaded: (ScpsUpload) -> Unit) {
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var recorder by remember { mutableStateOf<AVAudioRecorder?>(null) }
    var path by remember { mutableStateOf("") }

    fun stopRecording() {
        val rec = recorder ?: return
        rec.stop()
        recording = false
        val file = path
        val data = if (file.isBlank()) null else NSData.dataWithContentsOfFile(file)
        if (data == null) {
            error = "这段录音没读出来，重录一次"
            return
        }
        val bytes = data.toBytes()
        scope.launch {
            busy = true
            val result = BriefEnv.graph.extra.uploadScpsFileResult(bytes, "record.m4a")
            busy = false
            result.onSuccess {
                if (file.isNotBlank()) NSFileManager.defaultManager.removeItemAtPath(file, error = null)
                onUploaded(it)
                onClose()
            }.onFailure {
                error = it.message ?: "录音上传失败"
            }
        }
    }

    fun startRecording() {
        val session = AVAudioSession.sharedInstance()
        session.setCategory(AVAudioSessionCategoryPlayAndRecord, error = null)
        session.setActive(true, error = null)
        session.requestRecordPermission { granted ->
            dispatch_async(dispatch_get_main_queue()) {
                if (!granted) {
                    error = "没拿到麦克风权限，去系统设置里开一下"
                    return@dispatch_async
                }
                val file = NSTemporaryDirectory() + "andaxin-record-" + NSUUID().UUIDString + ".m4a"
                val settings: Map<Any?, Any?> = mapOf(
                    AVFormatIDKey to kAudioFormatMPEG4AAC,
                    AVSampleRateKey to 16000.0,
                    AVNumberOfChannelsKey to 1,
                    AVEncoderBitRateKey to 32000,
                )
                val rec = AVAudioRecorder(uRL = NSURL.fileURLWithPath(file), settings = settings, error = null)
                if (rec == null) {
                    error = "这台设备开不了录音"
                    return@dispatch_async
                }
                path = file
                recorder = rec
                rec.prepareToRecord()
                rec.record()
                seconds = 0
                error = null
                recording = true
            }
        }
    }

    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        while (recording && seconds < MAX_RECORD_SECONDS) {
            delay(1000)
            seconds += 1
        }
        if (recording) stopRecording()
    }

    ModalBottomSheet(onDismissRequest = { if (!busy) onClose() }, sheetState = sheetState) {
        Column(Modifier.fillMaxWidth().padding(horizontal = Gap.lg, vertical = Gap.md), verticalArrangement = Arrangement.spacedBy(Gap.sm)) {
            Text("录一段语音", fontSize = Type.title)
            Text(
                if (recording) "正在录音 " + seconds + " 秒（最长 " + MAX_RECORD_SECONDS + " 秒）" else "录完会直接上传到这条 H5 的表单里。",
                fontSize = Type.meta,
            )
            if (error != null) Text(error!!, fontSize = Type.meta)
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.sm)) {
                if (recording) {
                    Button(onClick = { stopRecording() }, enabled = !busy) { Text("停止并上传") }
                } else {
                    Button(onClick = { startRecording() }, enabled = !busy) { Text("开始录音") }
                }
                TextButton(onClick = { if (!busy) onClose() }) { Text("取消") }
            }
            Spacer(Modifier.height(Gap.sm))
        }
    }
}
