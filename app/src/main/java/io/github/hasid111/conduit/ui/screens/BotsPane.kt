package io.github.hasid111.conduit.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.hasid111.conduit.data.local.BotProfileEntity
import io.github.hasid111.conduit.ui.components.BotSquircleAvatar
import io.github.hasid111.conduit.ui.theme.ConduitRadii
import io.github.hasid111.conduit.ui.theme.LocalConduitPalette

@Composable
fun BotsPane(
    bots: List<BotProfileEntity>,
    onSelectBot: (BotProfileEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val palette = LocalConduitPalette.current

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(palette.listSurface)
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(
            text = "Bots",
            style = MaterialTheme.typography.headlineMedium,
            color = palette.textPrimary,
        )
        Text(
            text = "Your Hermes profiles & group rooms",
            style = MaterialTheme.typography.bodySmall,
            color = palette.textTertiary,
        )

        Spacer(Modifier.height(14.dp))

        if (bots.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text(
                    text = "No bots loaded from Hermes yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textTertiary,
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(bots, key = { it.name }) { bot ->
                    val shape = RoundedCornerShape(ConduitRadii.Card)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(shape)
                            .background(palette.cardSurface)
                            .border(1.dp, palette.line, shape)
                            .clickable { onSelectBot(bot) }
                            .padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        BotSquircleAvatar(
                            name = bot.displayName,
                            size = 54.dp,
                            isHighlighted = bot.isDefault,
                        )
                        Text(
                            text = bot.displayName,
                            style = MaterialTheme.typography.titleSmall,
                            color = palette.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        bot.model?.takeIf { it.isNotBlank() }?.let { model ->
                            Text(
                                text = model,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textTertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
