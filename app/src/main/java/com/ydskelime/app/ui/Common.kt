package com.ydskelime.app.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ydskelime.app.R
import com.ydskelime.app.domain.Word
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.motion
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    CenterAlignedTopAppBar(
        title = { Text(title, fontWeight = FontWeight.SemiBold) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/** YDS Mind yatay marka logosu — aydınlık ve karanlık temaya göre uygun logoyu en-boy oranını koruyarak gösterir. */
@Composable
fun YdsMindHorizontalLogo(
    height: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val pillBg = colorResource(if (isDark) R.color.logo_pill_dark else R.color.logo_pill_light)
    val logoRes = if (isDark) R.drawable.logo_yds_mind_horizontal_dark else R.drawable.logo_yds_mind_horizontal_light
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(pillBg)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painter = painterResource(logoRes),
            contentDescription = "YDS Mind",
            contentScale = ContentScale.Fit,
            modifier = Modifier.height(height),
        )
    }
}

@Composable
fun ProfileTopBarButton(onClick: () -> Unit) {
    IconButton(onClick = onClick) {
        Icon(Icons.Filled.Person, contentDescription = "Profil")
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RootTabTopBar(
    title: String,
    onOpenProfile: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
) {
    CenterAlignedTopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = { ProfileTopBarButton(onOpenProfile) },
        actions = actions,
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrandTopBar(
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
) {
    CenterAlignedTopAppBar(
        title = { YdsMindHorizontalLogo(height = 34.dp) },
        navigationIcon = navigationIcon,
        actions = actions,
        colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer,
            scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            titleContentColor = MaterialTheme.colorScheme.onSurface,
            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
            actionIconContentColor = MaterialTheme.colorScheme.onSurface,
        ),
    )
}

/** Geniş ekranlarda içeriği ortalar ve maksimum 600dp genişlikte tutar; dar telefonlarda tam genişlik kullanır. */
@Composable
fun ResponsiveBox(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.fillMaxWidth().widthIn(max = 600.dp)) { content() }
    }
}

/** Uygulamanın tek kart biçimi: göz yormayan yumuşak kenarlıklı, düşük gölgeli okuma kartı. */
@Composable
fun AppCard(
    modifier: Modifier = Modifier.fillMaxWidth(),
    color: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    content: @Composable ColumnScope.() -> Unit,
) = Card(
    modifier = modifier,
    shape = MaterialTheme.shapes.medium,
    colors = CardDefaults.cardColors(containerColor = color),
    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
    content = content,
)

/** Değeri yumuşakça değişen, yuvarlak uçlu ilerleme çubuğu. */
@Composable
fun AppProgress(progress: Float, modifier: Modifier = Modifier.fillMaxWidth()) {
    val shown by animateFloatAsState(progress.coerceIn(0f, 1f), motion(), label = "ilerleme")
    LinearProgressIndicator(
        progress = { shown }, modifier = modifier.height(10.dp).clip(CircleShape),
        trackColor = MaterialTheme.colorScheme.surfaceContainerHighest, gapSize = 0.dp, drawStopIndicator = {},
    )
}

private val placeholderActions = listOf(
    ActionColor.REVIEW, ActionColor.NEW_STUDY, ActionColor.EXAM, ActionColor.STUCK,
    ActionColor.GENERAL_REVIEW, ActionColor.GRAMMAR, ActionColor.FIND, ActionColor.ADD_WORD,
)

/** Hatırlatıcı görsel: assets/images dosyası > emoji > tema renkli harf yer tutucu. */
@Composable
fun WordVisual(word: Word, size: Dp = 120.dp) {
    val context = LocalContext.current
    val bitmap = remember(word.imageFile) {
        word.imageFile?.let { path ->
            runCatching {
                if (path.startsWith("/")) BitmapFactory.decodeFile(path) // kullanıcının eklediği görsel
                else context.assets.open(path).use { BitmapFactory.decodeStream(it) }
            }.getOrNull()
        }
    }
    val shape = RoundedCornerShape(24.dp)
    when {
        bitmap != null -> Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = word.word,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape),
        )
        !word.emoji.isNullOrBlank() -> Box(
            Modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) { Text(word.emoji, fontSize = (size.value * 0.5f).sp) }
        else -> {
            val action = placeholderActions[abs(word.word.hashCode()) % placeholderActions.size]
            Box(
                Modifier.size(size).clip(shape).background(action.container),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    word.word.take(1).uppercase(),
                    fontSize = (size.value * 0.5f).sp,
                    color = action.content,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

/** Ana menü karesi: işlev rengi + ikon + metin. */
@Composable
fun ActionTile(color: ActionColor, text: String, icon: Painter, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Card(
        onClick = onClick, modifier = modifier.heightIn(min = 96.dp), shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = color.container, contentColor = color.content),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(28.dp))
            Text(text, style = MaterialTheme.typography.titleMedium)
        }
    }
}

/** İşlevine göre renklendirilmiş menü düğmesi: renk + ikon + metin. */
@Composable
fun ActionButton(
    color: ActionColor,
    text: String,
    icon: Painter,
    onClick: () -> Unit,
    modifier: Modifier = Modifier.fillMaxWidth(),
    enabled: Boolean = true,
    compact: Boolean = false,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(18.dp),
        contentPadding = if (compact) PaddingValues(horizontal = 8.dp, vertical = 8.dp) else ButtonDefaults.ContentPadding,
        colors = ButtonDefaults.buttonColors(containerColor = color.container, contentColor = color.content),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.size(if (compact) 4.dp else 8.dp))
        Text(
            text, textAlign = TextAlign.Center,
            style = if (compact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
        )
    }
}
