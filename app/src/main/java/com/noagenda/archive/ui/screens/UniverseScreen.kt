package com.noagenda.archive.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.VolunteerActivism
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.noagenda.archive.data.UniverseCatalog
import com.noagenda.archive.data.model.McpRecommendation
import com.noagenda.archive.data.model.PodcastValueInfo
import com.noagenda.archive.data.model.UniverseCategory
import com.noagenda.archive.data.model.UniverseResource
import com.noagenda.archive.ui.MainViewModel
import com.noagenda.archive.ui.components.BrowserHelper
import com.noagenda.archive.ui.theme.NaCrimson
import com.noagenda.archive.ui.theme.NaGold
import com.noagenda.archive.ui.theme.NaMint

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UniverseScreen(
    viewModel: MainViewModel,
    contentBottomPadding: Dp
) {
    val context = LocalContext.current
    val channelMetadata by viewModel.channelMetadata.collectAsStateWithLifecycle()
    val universeState by viewModel.universeState.collectAsStateWithLifecycle()

    LaunchedEffect(Unit) {
        viewModel.loadUniverseMcpDataIfNeeded()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = {
                Column {
                    Text(
                        "NO AGENDA UNIVERSE",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Black)
                    )
                    Text(
                        "Value 4 Value • Podcasting 2.0 • Adam Curry MCP • Community",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            actions = {
                IconButton(onClick = { viewModel.loadUniverseMcpDataIfNeeded(force = true) }) {
                    if (universeState.isLoadingMcp) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Refresh Adam Curry MCP")
                    }
                }
            },
            colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                top = 6.dp,
                bottom = contentBottomPadding + 16.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Value 4 Value & Podcasting 2.0 Funding Hero
            item {
                Value4ValueUniverseCard(
                    valueInfo = channelMetadata?.channelValue,
                    fundingUrl = channelMetadata?.fundingUrl ?: "https://www.noagendadonations.com/",
                    onDonate = { BrowserHelper.openUrl(context, it) },
                    onCopyAddress = { label, addr -> BrowserHelper.openLightningOrCopy(context, label, addr) }
                )
            }

            // Live from Adam Curry's MCP Server (askmyclanker.com/adam)
            if (universeState.adamRecommends.isNotEmpty() || universeState.isLoadingMcp) {
                item {
                    Column {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "ADAM CURRY RECOMMENDS (LIVE MCP)",
                                style = MaterialTheme.typography.labelMedium,
                                color = NaMint
                            )
                            Text(
                                text = "askmyclanker.com/adam",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        if (universeState.isLoadingMcp && universeState.adamRecommends.isEmpty()) {
                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        } else {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                items(universeState.adamRecommends.take(15)) { rec ->
                                    AdamRecommendCard(
                                        rec = rec,
                                        onClick = {
                                            val url = rec.link?.takeIf { it.startsWith("http") }
                                                ?: "https://podcastindex.org/podcast/${rec.feedId}"
                                            BrowserHelper.openUrl(context, url)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Live Adam Listening Feed from MCP
            if (universeState.adamListening.isNotEmpty()) {
                item {
                    Text(
                        text = "RECENTLY PLAYED BY ADAM (LIVE MCP)",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
                items(universeState.adamListening.take(5)) { entry ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                entry.link?.takeIf { it.startsWith("http") }?.let { BrowserHelper.openUrl(context, it) }
                            },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.showTitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(entry.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (!entry.dateIso.isNullOrBlank()) {
                                    Text(entry.dateIso, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (!entry.link.isNullOrBlank()) {
                                Icon(Icons.AutoMirrored.Filled.OpenInNew, null, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }

            // Categorized No Agenda Universe Directory
            val grouped = UniverseCatalog.resources.groupBy { it.category }
            UniverseCategory.entries.forEach { category ->
                val list = grouped[category].orEmpty()
                if (list.isNotEmpty()) {
                    item(key = "cat_${category.name}") {
                        Text(
                            text = category.label.uppercase(),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    items(list, key = { it.url }) { res ->
                        UniverseResourceRow(
                            resource = res,
                            onClick = { BrowserHelper.openUrl(context, res.url) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Value4ValueUniverseCard(
    valueInfo: PodcastValueInfo?,
    fundingUrl: String,
    onDonate: (String) -> Unit,
    onCopyAddress: (String, String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.VolunteerActivism, contentDescription = null, tint = NaCrimson)
                Spacer(Modifier.width(8.dp))
                Text("Value 4 Value • Producer Supported", style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.height(6.dp))
            Text(
                "No ads, no sponsors, no corporate masters. Supported directly by producers through Value 4 Value and Podcasting 2.0 Lightning splits.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = { onDonate(fundingUrl) },
                colors = ButtonDefaults.buttonColors(containerColor = NaCrimson),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Support the Show at noagendadonations.com")
            }

            if (valueInfo != null && valueInfo.recipients.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Bolt, contentDescription = null, tint = NaGold, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "Live RSS Lightning Value Splits (${valueInfo.method})",
                        style = MaterialTheme.typography.labelMedium,
                        color = NaGold
                    )
                }
                Spacer(Modifier.height(6.dp))
                valueInfo.recipients.take(5).forEach { r ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onCopyAddress(r.name, r.address) }
                            .padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = r.name,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "${r.split}%",
                            style = MaterialTheme.typography.labelMedium,
                            color = NaGold
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Default.ContentCopy,
                            contentDescription = "Copy Lightning address",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AdamRecommendCard(rec: McpRecommendation, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .width(176.dp)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            if (!rec.imageUrl.isNullOrBlank()) {
                AsyncImage(
                    model = rec.imageUrl,
                    contentDescription = rec.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(92.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.height(8.dp))
            }
            Text(rec.title, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (!rec.author.isNullOrBlank()) {
                Text(
                    rec.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (rec.reasons.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Surface(color = NaGold.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = rec.reasons.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = NaGold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun UniverseResourceRow(resource: UniverseResource, onClick: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(resource.title, style = MaterialTheme.typography.titleSmall)
                    if (!resource.badge.isNullOrBlank()) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = resource.badge,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    resource.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Open link",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}
