package app.strata.feature.storieswrapped

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AppLocale
import app.strata.core.network.StoryFeedItemDto
import coil3.compose.AsyncImage

@Composable
fun StoriesStripRow(
    stories: List<StoryFeedItemDto>,
    wrappedEligibility: WrappedEligibility,
    locale: AppLocale,
    onOpenWrapped: () -> Unit,
    onOpenStory: (StoryFeedItemDto) -> Unit,
    modifier: Modifier = Modifier
) {
    if (!wrappedEligibility.visible && stories.isEmpty()) return
    val colors = StrataTheme.colors
    val activeRing =
        Brush.sweepGradient(
            listOf(colors.storyRingStart, colors.storyRingMid, colors.storyRingEnd, colors.storyRingStart)
        )

    LazyRow(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (wrappedEligibility.visible) {
            item(key = "wrapped_avatar") {
                StoryAvatarItem(
                    label = stringResource(R.string.sw_wrapped_avatar, wrappedEligibility.targetYear),
                    badge =
                    if (wrappedEligibility.isAdminPreview) {
                        stringResource(R.string.sw_preview_badge)
                    } else {
                        wrappedEligibility.targetYear.toString()
                    },
                    isUnviewed = true,
                    ringBrush = activeRing,
                    onClick = onOpenWrapped
                ) {
                    Box(
                        modifier =
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.linearGradient(
                                    listOf(colors.storyRingStart, colors.storyRingMid, colors.storyRingEnd)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.EmojiEvents,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        items(stories, key = { it.id }) { story ->
            val title = if (locale == AppLocale.RU) story.titleRu else story.titleEn
            val badge =
                when {
                    story.isAdminPreview -> stringResource(R.string.sw_preview_badge)
                    locale == AppLocale.RU -> story.badgeRu
                    else -> story.badgeEn
                }
            StoryAvatarItem(
                label = title.ifBlank { story.slug },
                badge = badge,
                isUnviewed = !story.isViewed,
                ringBrush = activeRing,
                onClick = { onOpenStory(story) }
            ) {
                if (!story.coverImageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = story.coverImageUrl,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Box(
                        modifier =
                        Modifier
                            .fillMaxSize()
                            .background(colors.bgElevated),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = colors.accentBrand,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StoryAvatarItem(
    label: String,
    badge: String?,
    isUnviewed: Boolean,
    ringBrush: Brush,
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    val colors = StrataTheme.colors
    Column(
        modifier = Modifier.width(72.dp).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(modifier = Modifier.size(68.dp), contentAlignment = Alignment.Center) {
            Box(
                modifier =
                if (isUnviewed) {
                    Modifier.size(66.dp).border(2.5.dp, ringBrush, CircleShape).padding(3.5.dp)
                } else {
                    Modifier.size(66.dp).border(1.5.dp, colors.borderStrong, CircleShape).padding(3.5.dp)
                }
                    .clip(CircleShape)
            ) {
                content()
            }
            if (!badge.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = colors.accentBrand,
                    modifier = Modifier.align(Alignment.BottomCenter)
                ) {
                    Text(
                        text = badge.take(8),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = if (isUnviewed) colors.textPrimary else colors.textMuted,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center
        )
    }
}
