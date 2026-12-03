package com.chordapp.ui.screens.versions

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.chordapp.catalog.CatalogSongEntity
import com.chordapp.ui.components.AppBackButton
import com.chordapp.ui.components.sourceLabel
import com.chordapp.ui.theme.*
import com.chordapp.viewmodels.SongVersionsViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SongVersionsScreen(
    artistSlug: String,
    titleSlug: String,
    viewModel: SongVersionsViewModel,
    onBackClick: () -> Unit,
    onNavigateToPlayer: (String) -> Unit
) {
    val strings = com.chordapp.localization.LocalAppStrings.current
    val versions by viewModel.versions.collectAsState()
    val filteredVersions by viewModel.filteredVersions.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val sourceFilter by viewModel.sourceFilter.collectAsState()
    val navigateToPlayer by viewModel.navigateToPlayer.collectAsState()

    LaunchedEffect(artistSlug, titleSlug) {
        viewModel.loadVersions(artistSlug, titleSlug)
    }

    LaunchedEffect(navigateToPlayer) {
        navigateToPlayer?.let { sourceUrl ->
            viewModel.clearNavigation()
            onNavigateToPlayer(sourceUrl)
        }
    }

    if (isLoading) {
        Box(modifier = Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = AccentGold)
        }
        return
    }

    if (versions.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().background(Background), contentAlignment = Alignment.Center) {
            Text(strings.noVersionsFound, color = PrimaryText)
        }
        return
    }

    val firstVersion = versions.first()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Background)
    ) {
        TopAppBar(
            title = { },
            navigationIcon = { AppBackButton(onBackClick) },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = Background)
        )

        // Hero Song Header
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            Text(
                text = firstVersion.title,
                color = PrimaryText,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = firstVersion.artist,
                color = MutedText,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium
            )
            Spacer(modifier = Modifier.height(12.dp))

            // Studio Metadata Pills
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .background(MutedGold, RoundedCornerShape(8.dp))
                        .border(1.dp, AccentGold.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = strings.versionsCount(versions.size),
                        color = AccentGold,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold
                    )
                }
                firstVersion.keyBase?.let {
                    Box(
                        modifier = Modifier
                            .background(CardSurface, RoundedCornerShape(8.dp))
                            .border(1.dp, Border, RoundedCornerShape(8.dp))
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = strings.keyLabel(it),
                            color = PrimaryText,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .background(CardSurface, RoundedCornerShape(8.dp))
                        .border(1.dp, Border, RoundedCornerShape(8.dp))
                        .padding(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Text(
                        text = strings.chordsCount(firstVersion.chordCount),
                        color = MutedText,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        // Studio Filter Pills
        val filterOptions = listOf(
            "All Sources" to strings.allSources,
            "UG" to "UG",
            "GT" to "GT",
            "CT" to "CT",
            "CI" to "CI"
        )
        val counts = filterOptions.associate { (id, _) ->
            val count = if (id == "All Sources") versions.size
            else versions.count { sourceLabel(it.source) == id }
            id to count
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            filterOptions.forEach { (id, label) ->
                val count = counts[id] ?: 0
                val isSelected = sourceFilter == id
                val pillShape = RoundedCornerShape(20.dp)

                Box(
                    modifier = Modifier
                        .clip(pillShape)
                        .background(if (isSelected) MutedGold else CardSurface, pillShape)
                        .border(1.dp, if (isSelected) AccentGold else Border, pillShape)
                        .clickable { viewModel.setSourceFilter(id) }
                        .padding(horizontal = 14.dp, vertical = 7.dp)
                ) {
                    Text(
                        text = "$label ($count)",
                        color = if (isSelected) AccentGold else (if (count > 0) PrimaryText else MutedText),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))

        // List of versions
        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            itemsIndexed(filteredVersions) { index, version ->
                VersionCard(
                    version = version,
                    rankInSong = index + 1,
                    onClick = { onNavigateToPlayer(version.sourceUrl) }
                )
            }
        }
    }
}

@Composable
fun VersionCard(
    version: CatalogSongEntity,
    rankInSong: Int,
    onClick: () -> Unit
) {
    val strings = com.chordapp.localization.LocalAppStrings.current
    val cardShape = RoundedCornerShape(14.dp)

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable { onClick() },
        colors = CardDefaults.cardColors(containerColor = CardSurface),
        shape = cardShape,
        border = BorderStroke(1.dp, Border)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val normSource = sourceLabel(version.source)
                        val sourceBg = when (normSource) {
                            "UG" -> UgBg
                            "GT" -> GtBg
                            "CT" -> CtBg
                            "CI" -> CiBg
                            else -> CardSurface
                        }
                        val sourceTc = when (normSource) {
                            "UG" -> UgText
                            "GT" -> GtText
                            "CT" -> CtText
                            "CI" -> CiText
                            else -> PrimaryText
                        }
                        Box(
                            modifier = Modifier
                                .background(sourceBg, RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp)
                        ) {
                            Text(
                                text = normSource,
                                color = sourceTc,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.ExtraBold
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))
                        val titleText = version.versionName?.takeIf { it.isNotBlank() } ?: "Ver. $rankInSong"
                        Text(
                            text = titleText,
                            color = PrimaryText,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (version.votes != null && version.votes > 0) {
                        Row(
                            modifier = Modifier
                                .background(MutedGold, RoundedCornerShape(8.dp))
                                .padding(horizontal = 7.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "★ ${version.rating ?: 0f}",
                                color = AccentGold,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "(${version.votes})",
                                color = MutedText,
                                fontSize = 10.sp
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Metadata chips row
                val meta = mutableListOf<String>()
                version.difficulty?.let { meta.add(it) }
                version.keyBase?.let { meta.add(strings.keyLabel(it)) }
                meta.add(strings.chordsCount(version.chordCount))
                meta.add(strings.linesCount(version.lineCount))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    meta.forEach { text ->
                        Box(
                            modifier = Modifier
                                .background(Border.copy(alpha = 0.25f), RoundedCornerShape(6.dp))
                                .padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = text,
                                color = MutedText,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(10.dp))

            Box(
                modifier = Modifier
                    .size(28.dp)
                    .background(Border.copy(alpha = 0.25f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "›",
                    color = AccentGold,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}
