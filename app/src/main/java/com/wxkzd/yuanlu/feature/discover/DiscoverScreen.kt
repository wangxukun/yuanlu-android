package com.wxkzd.yuanlu.feature.discover

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.wxkzd.yuanlu.domain.model.ChannelSummary
import com.wxkzd.yuanlu.domain.model.Podcast
import com.wxkzd.yuanlu.domain.model.Tag
import com.wxkzd.yuanlu.ui.components.CoverImage
import com.wxkzd.yuanlu.ui.components.EmptyBox
import com.wxkzd.yuanlu.ui.components.ErrorBox
import com.wxkzd.yuanlu.ui.components.EyebrowText
import com.wxkzd.yuanlu.ui.components.PodcastCard
import com.wxkzd.yuanlu.ui.components.SectionHeader
import com.wxkzd.yuanlu.ui.components.ShimmerBox
import com.wxkzd.yuanlu.ui.components.formatPlays
import com.wxkzd.yuanlu.ui.components.isLoadableCoverUrl

/** 热门榜排名徽章配色，对齐 Web 端 01 金 / 02 银 / 03 铜 / 其余墨；金色压深保证白底封面上的辨识度 */
private val RankBadgeColors = listOf(
    0xFFDAA520L, // gold(goldenrod)
    0xFFB8BCC2L, // silver
    0xFFCD7F32L  // bronze
)
private const val RankBadgeIron = 0xFF44403CL
private const val RankBadgeFallback = 0xFF666666

/** 徽章描边：任何封面颜色下都能保持边缘清晰 */
private val RankBadgeBorder = Color(0x33000000)

/** 集数缩写（万位以上省略 .0，对齐小程序 channel-card formatEpisodeCount） */
internal fun formatChannelEpisodeCount(count: Int): String {
    if (count >= 10_000) {
        val wan = "%.1f".format(count / 10_000.0).removeSuffix(".0")
        return "${wan}万"
    }
    return "$count"
}

/** 兜底字标缩写（前两词首字母大写，对齐小程序 channel-card initialsOf） */
internal fun channelInitials(name: String): String {
    val words = name.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (words.isEmpty()) return ""
    return words.take(2).joinToString("") { it.first().uppercase() }
}

@Composable
fun DiscoverScreen(
    viewModel: DiscoverViewModel,
    onOpenPodcast: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onViewAllChannels: () -> Unit,
    onOpenSearch: (String) -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val inSearchMode = state.searchResults != null || state.isSearching

    if (inSearchMode) {
        BackHandler { viewModel.onQueryChange("") }
    }

    PullToRefreshBox(
        isRefreshing = state.isRefreshing,
        onRefresh = viewModel::refresh,
        modifier = Modifier.fillMaxSize()
    ) {
        when {
            state.isLoading -> DiscoverSkeleton()
            state.error != null -> ErrorBox(message = state.error!!, onRetry = viewModel::load)
            inSearchMode -> InlineSearchContent(
                state = state,
                onQueryChange = viewModel::onQueryChange,
                onClear = { viewModel.onQueryChange("") },
                onOpenFullSearch = {
                    val q = state.query.trim()
                    if (q.isNotEmpty()) onOpenSearch(q)
                },
                onOpenPodcast = onOpenPodcast
            )
            else -> BrowseContent(
                state = state,
                onQueryChange = viewModel::onQueryChange,
                onSubmitSearch = {
                    val q = state.query.trim()
                    if (q.isNotEmpty()) onOpenSearch(q)
                },
                onSelectTag = viewModel::selectTag,
                onOpenPodcast = onOpenPodcast,
                onOpenChannel = onOpenChannel,
                onViewAllChannels = onViewAllChannels
            )
        }
    }
}

// ---------- 内联搜索态 ----------

@Composable
private fun InlineSearchContent(
    state: DiscoverUiState,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onOpenFullSearch: () -> Unit,
    onOpenPodcast: (String) -> Unit
) {
    val results = state.searchResults.orEmpty()
    val trimmedQuery = state.query.trim()

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item(key = "inline_search_bar") {
            DiscoverSearchBar(
                query = state.query,
                placeholder = "搜索播客...",
                onQueryChange = onQueryChange,
                onClear = onClear,
                onSubmit = onOpenFullSearch,
                modifier = Modifier.padding(horizontal = 16.dp)
            )
        }

        when {
            state.isSearching -> {
                item(key = "inline_searching") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            }
            results.isEmpty() -> {
                item(key = "inline_empty") {
                    EmptyBox("没有找到相关播客")
                }
                if (trimmedQuery.isNotEmpty()) {
                    item(key = "inline_empty_full_link") {
                        FullSearchLinkCard(
                            query = trimmedQuery,
                            onClick = onOpenFullSearch,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
            else -> {
                results.chunked(2).forEachIndexed { rowIndex, rowItems ->
                    item(key = "inline_row_$rowIndex") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            rowItems.forEach { podcast ->
                                Box(modifier = Modifier.weight(1f)) {
                                    SearchPodcastCard(
                                        podcast = podcast,
                                        onClick = { onOpenPodcast(podcast.podcastid) }
                                    )
                                }
                            }
                            if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (trimmedQuery.isNotEmpty()) {
                    item(key = "inline_full_search_link") {
                        FullSearchLinkCard(
                            query = trimmedQuery,
                            onClick = onOpenFullSearch,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun FullSearchLinkCard(
    query: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "搜索 “$query” 的全部结果",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

// ---------- 浏览态 ----------

@Composable
private fun BrowseContent(
    state: DiscoverUiState,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: () -> Unit,
    onSelectTag: (Tag?) -> Unit,
    onOpenPodcast: (String) -> Unit,
    onOpenChannel: (String) -> Unit,
    onViewAllChannels: () -> Unit
) {
    val filtered = state.selectedTag
        ?.let { tag -> state.podcasts.filter { p -> p.tags.any { it.id == tag.id } } }
        ?: state.podcasts

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // ---- 顶部搜索栏（防抖内联检索 + 回车/全部结果进独立搜索页） ----
        item(key = "discover_search_bar") {
            DiscoverSearchBar(
                query = state.query,
                placeholder = "搜索播客...",
                onQueryChange = onQueryChange,
                onClear = { onQueryChange("") },
                onSubmit = onSubmitSearch,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
            )
        }

        // ---- 热门节目 ----
        if (state.trending.isNotEmpty()) {
            item(key = "trending_header") {
                SectionHeader("热门榜", modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp))
            }
            state.trending.take(6).chunked(2).forEachIndexed { rowIndex, rowItems ->
                item(key = "trending_row_$rowIndex") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { podcast ->
                            Box(modifier = Modifier.weight(1f)) {
                                RankedPodcastCard(
                                    podcast = podcast,
                                    rank = state.trending.indexOf(podcast),
                                    onClick = { onOpenPodcast(podcast.podcastid) }
                                )
                            }
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- 为您推荐（编辑精选） ----
        if (state.editorPicks.isNotEmpty()) {
            item(key = "picks_header") {
                SectionHeader("为您推荐", modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp))
            }
            state.editorPicks.take(6).chunked(2).forEachIndexed { rowIndex, rowItems ->
                item(key = "picks_row_$rowIndex") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { podcast ->
                            Box(modifier = Modifier.weight(1f)) {
                                PodcastCard(
                                    podcast = podcast,
                                    onClick = { onOpenPodcast(podcast.podcastid) },
                                    pill = podcast.tags.firstOrNull()?.name
                                )
                            }
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- 新节目 ----
        if (state.newPodcasts.isNotEmpty()) {
            item(key = "new_header") {
                SectionHeader("新节目", modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp))
            }
            state.newPodcasts.take(6).chunked(2).forEachIndexed { rowIndex, rowItems ->
                item(key = "new_row_$rowIndex") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { podcast ->
                            Box(modifier = Modifier.weight(1f)) {
                                PodcastCard(
                                    podcast = podcast,
                                    onClick = { onOpenPodcast(podcast.podcastid) },
                                    badge = "新"
                                )
                            }
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- 推荐频道（服务端 /api/channels 同源排序、封面与集数） ----
        if (state.channels.isNotEmpty()) {
            item(key = "channels_header") {
                SectionHeader(
                    title = "推荐频道",
                    actionLabel = "查看更多",
                    onAction = onViewAllChannels,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp)
                )
            }
            state.channels.take(6).chunked(2).forEachIndexed { rowIndex, rowItems ->
                item(key = "channels_row_$rowIndex") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { channel ->
                            Box(modifier = Modifier.weight(1f)) {
                                ChannelCard(
                                    channel = channel,
                                    onClick = { onOpenChannel(channel.name) }
                                )
                            }
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }

        // ---- 分类标签（由实际播客 tags 派生） ----
        if (state.tags.isNotEmpty()) {
            item(key = "tags_row") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = state.selectedTag == null,
                        onClick = { onSelectTag(null) },
                        label = { Text("全部") }
                    )
                    state.tags.forEach { tag ->
                        FilterChip(
                            selected = state.selectedTag?.id == tag.id,
                            onClick = { onSelectTag(if (state.selectedTag?.id == tag.id) null else tag) },
                            label = { Text(tag.name) }
                        )
                    }
                }
            }
        }

        // ---- 全部播客网格 ----
        item(key = "grid_header") {
            SectionHeader(
                if (state.selectedTag != null) state.selectedTag.name else "全部播客",
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 0.dp)
            )
        }
        if (filtered.isEmpty()) {
            item(key = "empty") {
                EmptyBox(
                    if (state.podcasts.isEmpty()) "暂无播客"
                    else "该分类暂无播客"
                )
            }
        } else {
            filtered.chunked(2).forEachIndexed { rowIndex, rowItems ->
                item(key = "row_$rowIndex") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        rowItems.forEach { podcast ->
                            Box(modifier = Modifier.weight(1f)) {
                                PodcastCard(
                                    podcast = podcast,
                                    onClick = { onOpenPodcast(podcast.podcastid) },
                                    showPlays = true
                                )
                            }
                        }
                        if (rowItems.size == 1) Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

// ---------- 共享发现/搜索组件 ----------

@Composable
internal fun DiscoverSearchBar(
    query: String,
    placeholder: String,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onSubmit: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        shape = RoundedCornerShape(50),
        modifier = modifier
            .fillMaxWidth()
            .height(46.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(start = 14.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Filled.Search,
                contentDescription = "搜索",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier.weight(1f),
                contentAlignment = Alignment.CenterStart
            ) {
                if (query.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(
                        color = MaterialTheme.colorScheme.onSurface
                    ),
                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (query.isNotEmpty()) {
                IconButton(
                    onClick = onClear,
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Clear,
                        contentDescription = "清空搜索",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }
    }
}

/** 搜索结果播客卡片（发现内联结果与独立搜索页共用，对齐小程序 result-card） */
@Composable
internal fun SearchPodcastCard(
    podcast: Podcast,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        CoverImage(
            url = podcast.coverUrl,
            contentDescription = podcast.title,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            cornerRadius = 16.dp
        )
        Spacer(modifier = Modifier.height(6.dp))
        EyebrowText(podcast.platform ?: "播客")
        Text(
            text = podcast.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        podcast.description?.takeIf { it.isNotBlank() }?.let { desc ->
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            podcast.tags.take(2).forEach { tag ->
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = tag.name,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
            if (podcast.episodeCount > 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Filled.Headphones,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = "${podcast.episodeCount} 集",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

// ---------- 私有组件 ----------

/** 热门榜卡片：封面左上角圆形排名徽章 + 平台眉标 + 标题 + 收听量 */
@Composable
private fun RankedPodcastCard(
    podcast: Podcast,
    rank: Int,
    onClick: () -> Unit
) {
    val badgeColor = when {
        rank < RankBadgeColors.size -> RankBadgeColors[rank]
        rank < 4 -> RankBadgeIron
        else -> RankBadgeFallback
    }
    val badgeTextColor = if (rank == 0 || rank == 1) {
        Color(0xFF151310) // 金/银底用深色文字
    } else {
        Color.White
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onClick() }
    ) {
        Box {
            CoverImage(
                url = podcast.coverUrl,
                contentDescription = podcast.title,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
            )
            Text(
                text = "%02d".format(rank + 1),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeTextColor,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(8.dp)
                    .background(color = Color(badgeColor), shape = CircleShape)
                    .border(width = 1.dp, color = RankBadgeBorder, shape = CircleShape)
                    .size(26.dp)
                    .wrapContentSize(Alignment.Center)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        podcast.platform?.let { EyebrowText(it) }
        Text(
            text = podcast.title,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        formatPlays(podcast.totalPlays)?.let { plays ->
            Text(
                text = plays,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/**
 * 频道入口卡（对齐小程序 components/common/channel-card 与 Web ChannelCard）：
 * 上半 16:9 品牌横幅或代表封面（无封面时品牌色字标兜底）；
 * 下半左对齐「频道 CHANNEL」眉标 + 频道名 + 集数（档数 >= 3 时附「· M 档节目」）。
 */
@Composable
fun ChannelCard(
    channel: ChannelSummary,
    onClick: () -> Unit
) {
    val hasCover = !channel.coverUrl.isNullOrBlank() &&
        channel.coverUrl != "default_cover_url" &&
        isLoadableCoverUrl(channel.coverUrl)

    Surface(
        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 16:9 横幅封面或品牌色字标兜底
            if (hasCover) {
                CoverImage(
                    url = channel.coverUrl,
                    contentDescription = channel.name,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f),
                    cornerRadius = 0.dp
                )
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 9f)
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = channelInitials(channel.name),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = "频道 CHANNEL",
                    style = MaterialTheme.typography.labelSmall,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = channel.name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Podcasts,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    val metaText = buildString {
                        append("${formatChannelEpisodeCount(channel.episodeCount)} 集")
                        if (channel.podcastCount >= 3) {
                            append(" · ${channel.podcastCount} 档节目")
                        }
                    }
                    Text(
                        text = metaText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/** 发现页骨架屏：三行卡片占位 + 扫光 */
@Composable
private fun DiscoverSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(modifier = Modifier.height(12.dp))
        ShimmerBox(modifier = Modifier.fillMaxWidth().height(46.dp), cornerRadius = 23.dp)
        repeat(3) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(2) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ShimmerBox(
                            modifier = Modifier
                                .fillMaxWidth()
                                .aspectRatio(1f),
                            cornerRadius = 16.dp
                        )
                        ShimmerBox(modifier = Modifier.fillMaxWidth(0.6f).height(14.dp))
                        ShimmerBox(modifier = Modifier.fillMaxWidth(0.4f).height(12.dp))
                    }
                }
            }
        }
    }
}
