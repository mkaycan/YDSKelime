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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ydskelime.app.domain.Word
import com.ydskelime.app.ui.theme.ActionColor
import com.ydskelime.app.ui.theme.motion
import kotlin.math.abs

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    CenterAlignedTopAppBar(
        title = { Text(title) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
            }
        },
        actions = actions,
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

private val placeholderColors = listOf(
    Color(0xFF1E88E5), Color(0xFF43A047), Color(0xFFF4511E), Color(0xFF8E24AA),
    Color(0xFF00897B), Color(0xFFFFB300), Color(0xFF6D4C41), Color(0xFF3949AB),
)

/** Hatırlatıcı görsel: assets/images dosyası > emoji > renkli harf yer tutucu. */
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
        else -> Box(
            Modifier.size(size).clip(shape)
                .background(placeholderColors[abs(word.word.hashCode()) % placeholderColors.size]),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                word.word.take(1).uppercase(),
                fontSize = (size.value * 0.5f).sp,
                color = Color.White,
                fontWeight = FontWeight.Bold,
            )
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
