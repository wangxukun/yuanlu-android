package com.wxkzd.yuanlu.feature.sentence

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.wxkzd.yuanlu.domain.model.SavedSentence

/**
 * 句子标签与学习笔记编辑抽屉（复刻小程序 components/sentence-tag-drawer）：
 * 供句子本编辑、精听页收藏后快捷补充、语音评测页收藏后快捷补充三处复用。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SentenceTagDrawer(
    sentence: SavedSentence,
    isSaving: Boolean,
    onSave: (tags: List<String>, note: String?) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        SentenceTagDrawerContent(
            sentence = sentence,
            isSaving = isSaving,
            onSave = onSave,
            onDismiss = onDismiss
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SentenceTagDrawerContent(
    sentence: SavedSentence,
    isSaving: Boolean,
    onSave: (tags: List<String>, note: String?) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedTags by remember(sentence.id, sentence.tags) {
        mutableStateOf(
            if (sentence.tags.isNotEmpty()) sentence.tags
            else listOf(SentenceCore.PRESET_SENTENCE_TAGS.first())
        )
    }
    var note by remember(sentence.id, sentence.note) {
        mutableStateOf(sentence.note.orEmpty())
    }
    var customInput by remember(sentence.id) { mutableStateOf("") }
    var addingCustom by remember(sentence.id) { mutableStateOf(false) }

    val customTags = selectedTags.filter { it !in SentenceCore.PRESET_SENTENCE_TAGS }

    fun toggleTag(tag: String) {
        selectedTags = if (tag in selectedTags) {
            selectedTags - tag
        } else if (selectedTags.size < SentenceCore.MAX_TAGS_PER_SENTENCE) {
            selectedTags + tag
        } else {
            selectedTags
        }
    }

    fun confirmCustomTag() {
        val clean = customInput.trim().take(SentenceCore.MAX_TAG_LENGTH)
        if (clean.isNotEmpty() && clean !in selectedTags && selectedTags.size < SentenceCore.MAX_TAGS_PER_SENTENCE) {
            selectedTags = selectedTags + clean
        }
        customInput = ""
        addingCustom = false
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 580.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "编辑标签与笔记",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Filled.Close, contentDescription = "关闭")
            }
        }

        // 原句与译文预览
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = sentence.enText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
                sentence.zhText?.takeIf { it.isNotBlank() }?.let { zh ->
                    Text(
                        text = zh,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 分类标签（7 预设 + 自定义）
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "分类标签（${selectedTags.size}/${SentenceCore.MAX_TAGS_PER_SENTENCE}）",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SentenceCore.PRESET_SENTENCE_TAGS.forEach { tag ->
                    val selected = tag in selectedTags
                    TagPill(
                        label = tag,
                        selected = selected,
                        removable = false,
                        onClick = { toggleTag(tag) }
                    )
                }
                customTags.forEach { tag ->
                    TagPill(
                        label = tag,
                        selected = true,
                        removable = true,
                        onClick = { toggleTag(tag) }
                    )
                }
                if (!addingCustom && selectedTags.size < SentenceCore.MAX_TAGS_PER_SENTENCE) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        color = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { addingCustom = true }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("自定义标签", style = MaterialTheme.typography.labelMedium)
                        }
                    }
                }
            }
            if (addingCustom) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = customInput,
                        onValueChange = { if (it.length <= SentenceCore.MAX_TAG_LENGTH) customInput = it },
                        placeholder = { Text("输入标签（最多 20 字）") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = ::confirmCustomTag) {
                        Icon(Icons.Filled.Check, contentDescription = "确认添加标签")
                    }
                }
            }
        }

        // 学习笔记
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                text = "学习笔记",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            OutlinedTextField(
                value = note,
                onValueChange = { if (it.length <= SentenceCore.MAX_NOTE_LENGTH) note = it },
                placeholder = { Text("记录地道搭配、语法拆解或仿写例句...") },
                minLines = 3,
                maxLines = 6,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Button(
            onClick = {
                val finalTags = selectedTags.ifEmpty { listOf(SentenceCore.PRESET_SENTENCE_TAGS.first()) }
                val finalNote = note.trim().takeIf { it.isNotEmpty() }
                onSave(finalTags, finalNote)
            },
            enabled = !isSaving,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (isSaving) {
                CircularProgressIndicator(
                    modifier = Modifier.size(16.dp),
                    strokeWidth = 2.dp,
                    color = MaterialTheme.colorScheme.onPrimary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("正在保存...")
            } else {
                Text("保存标签与笔记", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun TagPill(
    label: String,
    selected: Boolean,
    removable: Boolean,
    onClick: () -> Unit
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
    val fg = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(bg)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = fg
        )
        if (removable) {
            Spacer(modifier = Modifier.width(4.dp))
            Icon(Icons.Filled.Close, contentDescription = "移除标签", tint = fg, modifier = Modifier.size(13.dp))
        }
    }
}
