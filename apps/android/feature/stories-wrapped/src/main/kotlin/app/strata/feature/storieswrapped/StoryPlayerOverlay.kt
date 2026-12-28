package app.strata.feature.storieswrapped

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.strata.core.designsystem.StrataTheme
import app.strata.core.model.AppLocale
import app.strata.core.network.StoryFeedItemDto
import app.strata.design.tokens.StrataAccentKey
import app.strata.design.tokens.StrataTokens
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay

@Composable
fun StoryPlayerOverlay(
    story: StoryFeedItemDto,
    locale: AppLocale,
    onClose: () -> Unit,
    onInternalRoute: (String) -> Unit
) {
    BackHandler(onBack = onClose)
    val context = LocalContext.current
    val slides = story.slides
    if (slides.isEmpty()) {
        LaunchedEffect(Unit) { onClose() }
        return
    }

    var currentIndex by remember(story.id) { mutableIntStateOf(0) }
    var progress by remember(story.id, currentIndex) { mutableFloatStateOf(0f) }
    var isPaused by remember { mutableStateOf(false) }

    LaunchedEffect(story.id, currentIndex, isPaused) {
        while (!isPaused && progress < 1f) {
            delay(50L)
            progress = (progress + 0.0085f).coerceAtMost(1f)
            if (progress >= 1f) {
                if (currentIndex < slides.lastIndex) {
                    currentIndex += 1
                    progress = 0f
                } else {
                    onClose()
                }
            }
        }
    }

    val slide = slides[currentIndex.coerceIn(0, slides.lastIndex)]
    val isRu = locale == AppLocale.RU
    val title = if (isRu) slide.titleRu else slide.titleEn
    val body = if (isRu) slide.bodyRu else slide.bodyEn
    val ctaLabel = if (isRu) slide.ctaLabelRu else slide.ctaLabelEn
    val ctaHref = slide.ctaHref

    val accentColor = resolveSlideAccent(slide.accentToken)

    Box(
        modifier =
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.94f))
            .statusBarsPadding()
            .navigationBarsPadding()
            .pointerInput(Unit) {
                var dragSum = 0f
                detectVerticalDragGestures(
                    onDragEnd = {
                        if (dragSum > 140f) onClose()
                        dragSum = 0f
                    },
                    onVerticalDrag = { _, dragAmount ->
                        if (dragAmount > 0f) dragSum += dragAmount
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier =
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(28.dp))
                .background(
                    Brush.linearGradient(
                        listOf(
                            Color(StrataTokens.dark.bgCanvas),
                            accentColor.copy(alpha = 0.45f),
                            Color(StrataTokens.dark.bgSurface)
                        )
                    )
                )
        ) {
            if (!slide.mediaUrl.isNullOrBlank()) {
                AsyncImage(
                    model = slide.mediaUrl,
                    contentDescription = title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier =
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color.Black.copy(alpha = 0.45f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.85f)
                                )
                            )
                        )
                )
            }

            // Left 25% / Right 75% tap navigation overlay
            Row(modifier = Modifier.fillMaxSize()) {
                Box(
                    modifier =
                    Modifier
                        .fillMaxHeight()
                        .weight(0.25f)
                        .clickable {
                            if (currentIndex > 0) {
                                currentIndex -= 1
                                progress = 0f
                            }
                        }
                )
                Box(
                    modifier =
                    Modifier
                        .fillMaxHeight()
                        .weight(0.75f)
                        .clickable {
                            if (currentIndex < slides.lastIndex) {
                                currentIndex += 1
                                progress = 0f
                            } else {
                                onClose()
                            }
                        }
                )
            }

            // Progress bars + header
            Column(
                modifier = Modifier.fillMaxWidth().padding(14.dp).align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    slides.forEachIndexed { idx, _ ->
                        val segProgress =
                            when {
                                idx < currentIndex -> 1f
                                idx == currentIndex -> progress
                                else -> 0f
                            }
                        Box(
                            modifier =
                            Modifier
                                .weight(1f)
                                .height(3.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(Color.White.copy(alpha = 0.3f))
                        ) {
                            Box(
                                modifier =
                                Modifier
                                    .fillMaxWidth(segProgress)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(99.dp))
                                    .background(Color.White)
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (isRu) story.titleRu else story.titleEn,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.sw_close),
                            tint = Color.White
                        )
                    }
                }
            }

            // Bottom slide copy + optional CTA
            Column(
                modifier = Modifier.fillMaxWidth().padding(22.dp).align(Alignment.BottomStart),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                if (body.isNotBlank()) {
                    Text(
                        text = body,
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
                if (!ctaLabel.isNullOrBlank() && !ctaHref.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Button(
                        onClick = {
                            if (ctaHref.startsWith("https://")) {
                                runCatching {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ctaHref)))
                                }
                            } else {
                                onClose()
                                onInternalRoute(ctaHref)
                            }
                        },
                        shape = RoundedCornerShape(14.dp),
                        colors =
                        ButtonDefaults.buttonColors(
                            containerColor = StrataTheme.colors.accentBrand,
                            contentColor = Color.White
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(ctaLabel, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

private fun resolveSlideAccent(token: String?): Color {
    val dark = StrataTokens.dark
    return when (token?.lowercase()) {
        "ocean" -> Color(StrataTokens.accent(StrataAccentKey.OCEAN, true).accentBrand)
        "amethyst" -> Color(StrataTokens.accent(StrataAccentKey.AMETHYST, true).accentBrand)
        "sunset" -> Color(StrataTokens.accent(StrataAccentKey.SUNSET, true).accentBrand)
        "graphite" -> Color(StrataTokens.accent(StrataAccentKey.GRAPHITE, true).accentBrand)
        "income" -> Color(dark.moneyIncome)
        "expense" -> Color(dark.moneyExpense)
        "goal" -> Color(dark.goalEnvelope)
        else -> Color(StrataTokens.accent(StrataAccentKey.EMERALD, true).accentBrand)
    }
}
