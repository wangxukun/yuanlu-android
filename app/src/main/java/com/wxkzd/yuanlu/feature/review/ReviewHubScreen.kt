package com.wxkzd.yuanlu.feature.review

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.FormatQuote
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SecondaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.wxkzd.yuanlu.feature.pronunciation.PronunciationNotebookBody
import com.wxkzd.yuanlu.feature.pronunciation.PronunciationNotebookViewModel
import com.wxkzd.yuanlu.feature.sentence.SentenceNotebookScreen
import com.wxkzd.yuanlu.feature.sentence.SentenceNotebookViewModel
import com.wxkzd.yuanlu.feature.vocabulary.VocabularyScreen
import com.wxkzd.yuanlu.feature.vocabulary.VocabularyViewModel

private data class ReviewSubTab(val label: String, val icon: ImageVector)

private val REVIEW_SUB_TABS = listOf(
    ReviewSubTab("生词本", Icons.AutoMirrored.Filled.MenuBook),
    ReviewSubTab("句子本", Icons.Filled.FormatQuote),
    ReviewSubTab("发音弱项本", Icons.Filled.Mic)
)

/**
 * 复习主 Tab 根视图（复刻小程序 pages/review/index）：
 * 顶部三 Tab 切换生词本 / 句子本 / 发音弱项本，复用现有生词本与发音弱项本组件。
 */
@Composable
fun ReviewHubScreen(
    vocabularyViewModel: VocabularyViewModel,
    sentenceViewModel: SentenceNotebookViewModel = hiltViewModel(),
    pronunciationViewModel: PronunciationNotebookViewModel = hiltViewModel(),
    onOpenSentenceDeck: () -> Unit,
    onOpenSentenceShadowing: (sentenceId: Int, subtitleId: Int?) -> Unit,
    onOpenEpisode: (String) -> Unit,
    onOpenPractice: () -> Unit,
    onOpenLeaderboard: () -> Unit,
    onOpenSpeechEval: (episodeid: String, subtitleId: Int?) -> Unit,
    onGoDiscover: () -> Unit,
    onOpenSubscription: () -> Unit = {}
) {
    var activeSubTab by rememberSaveable { mutableIntStateOf(0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(activeSubTab) {
        when (activeSubTab) {
            1 -> sentenceViewModel.refresh()
            2 -> pronunciationViewModel.onReenter()
        }
    }

    // 从影子跟读 / 刷句复习 / 弱项闯关返回时自动刷新对应列表（达标弱项移出、配额同步）
    DisposableEffect(lifecycleOwner, activeSubTab) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                when (activeSubTab) {
                    1 -> sentenceViewModel.refresh()
                    2 -> pronunciationViewModel.onReenter()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        SecondaryTabRow(
            selectedTabIndex = activeSubTab,
            modifier = Modifier.fillMaxWidth()
        ) {
            REVIEW_SUB_TABS.forEachIndexed { index, tab ->
                val selected = activeSubTab == index
                Tab(
                    selected = selected,
                    onClick = { activeSubTab = index },
                    text = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = tab.label,
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1
                            )
                        }
                    },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (activeSubTab) {
            0 -> VocabularyScreen(
                viewModel = vocabularyViewModel,
                onOpenSubscription = onOpenSubscription
            )
            1 -> SentenceNotebookScreen(
                viewModel = sentenceViewModel,
                onStartDeck = onOpenSentenceDeck,
                onOpenEpisode = onOpenEpisode,
                onOpenShadowing = onOpenSentenceShadowing,
                onGoDiscover = onGoDiscover,
                onOpenSubscription = onOpenSubscription
            )
            2 -> PronunciationNotebookBody(
                viewModel = pronunciationViewModel,
                onOpenPractice = onOpenPractice,
                onOpenLeaderboard = onOpenLeaderboard,
                onOpenSpeechEval = onOpenSpeechEval,
                onOpenSubscription = onOpenSubscription
            )
        }
    }
}
