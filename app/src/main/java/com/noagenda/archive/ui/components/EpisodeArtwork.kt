package com.noagenda.archive.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.noagenda.archive.ui.theme.NaCrimson
import com.noagenda.archive.ui.theme.NaSteelBlue

@Composable
fun EpisodeArtwork(
    artworkUrl: String?,
    episodeCode: String,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 12.dp,
    largeBadge: Boolean = false
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(cornerRadius))
            .background(
                Brush.linearGradient(
                    colors = listOf(Color(0xFF1A2A38), Color(0xFF0E1821))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        if (!artworkUrl.isNullOrBlank()) {
            SubcomposeAsyncImage(
                model = artworkUrl,
                contentDescription = "Episode $episodeCode album art",
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
                loading = {
                    FallbackArtworkTile(episodeCode = episodeCode, largeBadge = largeBadge)
                },
                error = {
                    FallbackArtworkTile(episodeCode = episodeCode, largeBadge = largeBadge)
                }
            )
        } else {
            FallbackArtworkTile(episodeCode = episodeCode, largeBadge = largeBadge)
        }
    }
}

@Composable
private fun FallbackArtworkTile(episodeCode: String, largeBadge: Boolean) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.linearGradient(
                    colors = listOf(
                        NaSteelBlue.copy(alpha = 0.55f),
                        Color(0xFF141D26),
                        NaCrimson.copy(alpha = 0.35f)
                    )
                )
            )
            .padding(6.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = "NO AGENDA",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontSize = if (largeBadge) 14.sp else 8.sp,
                    letterSpacing = if (largeBadge) 2.sp else 0.8.sp,
                    fontWeight = FontWeight.ExtraBold
                ),
                color = Color.White.copy(alpha = 0.82f),
                maxLines = 1
            )
            Text(
                text = "#$episodeCode",
                style = MaterialTheme.typography.titleMedium.copy(
                    fontSize = if (largeBadge) 36.sp else 14.sp,
                    fontWeight = FontWeight.Black
                ),
                color = Color.White,
                maxLines = 1
            )
        }
    }
}
