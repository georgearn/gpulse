package app.pulse.feature.home

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.pulse.core.data.repository.RefreshProblem
import app.pulse.core.designsystem.component.PulseCard
import app.pulse.core.designsystem.component.ScreenHeader
import app.pulse.core.designsystem.format.appLocale
import app.pulse.core.model.HealthTopic
import java.time.LocalDate
import java.time.format.DateTimeFormatter

@Composable
fun HomeRoute(
    onOpenTopic: (HealthTopic) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenConnection: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state, viewModel::onRefresh, onOpenTopic, onOpenWorkout, onOpenConnection, onEdit, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onOpenTopic: (HealthTopic) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenConnection: () -> Unit,
    onEdit: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { HomeHeader(state, onRefresh, onEdit) }
            state.keyBanner?.let { banner -> item { KeyBannerCard(banner, onOpenConnection) } }
            if (state.problem != null) item { ProblemNote(state.problem) }
            // The blocks come in the user's order; tiles that sit next to each other share a row of two.
            val tiles = tilesOf(state).associateBy { it.topic.feature }
            state.blocks.groupedForRows().forEach { group ->
                when (group.first()) {
                    BLOCK_HERO -> item(key = BLOCK_HERO) { HeroCard(state, onOpenActivity = { onOpenTopic(HealthTopic.Activity) }) }
                    BLOCK_WEEK -> state.week?.let { week -> item(key = BLOCK_WEEK) { WeekCard(week) } }
                    BLOCK_RECENT -> if (state.recent.isNotEmpty()) item(key = BLOCK_RECENT) { RecentWorkouts(state.recent, onOpenWorkout) }
                    else -> item(key = group.joinToString()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                            group.forEach { key ->
                                val tile = featureOfBlock(key)?.let { tiles[it] }
                                if (tile != null) HomeTileCard(tile, onClick = { onOpenTopic(tile.topic) }, modifier = Modifier.weight(1f).fillMaxHeight()) else Box(Modifier.weight(1f))
                            }
                            if (group.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeHeader(state: HomeUiState, onRefresh: () -> Unit, onEdit: () -> Unit) {
    val date = LocalDate.now().format(DateTimeFormatter.ofPattern("EEE d MMM", appLocale()))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ScreenHeader(
            title = date,
            actions = {
                IconButton(onClick = onEdit) {
                    Icon(Icons.Outlined.Tune, contentDescription = stringResource(R.string.home_edit))
                }
                IconButton(onClick = onRefresh, enabled = !state.refreshing) {
                    Icon(Icons.Outlined.Refresh, contentDescription = stringResource(app.pulse.core.designsystem.R.string.action_refresh))
                }
            },
        )
        val updated = state.lastUpdatedMillis?.let {
            stringResource(R.string.home_updated, DateUtils.getRelativeTimeSpanString(it, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS))
        } ?: stringResource(if (state.refreshing) R.string.home_refreshing else R.string.home_never_updated)
        Text(updated, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun KeyBannerCard(banner: KeyBanner, onOpen: () -> Unit) {
    val (title, body) = when {
        banner is KeyBanner.Rejected -> stringResource(R.string.home_key_rejected_title) to stringResource(R.string.home_key_rejected_body)
        banner is KeyBanner.Expiring && banner.daysLeft <= 0 -> stringResource(R.string.home_key_today_title) to stringResource(R.string.home_key_rejected_body)
        banner is KeyBanner.Expiring -> stringResource(R.string.home_key_expiring_title) to stringResource(R.string.home_key_expiring_body, banner.daysLeft)
        else -> "" to ""
    }
    PulseCard(
        modifier = Modifier.fillMaxWidth(),
        containerColor = MaterialTheme.colorScheme.errorContainer,
        contentColor = MaterialTheme.colorScheme.onErrorContainer,
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(body, style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = onOpen) { Text(stringResource(R.string.home_key_action)) }
            }
        }
    }
}

@Composable
private fun ProblemNote(problem: RefreshProblem) {
    Text(
        stringResource(if (problem == RefreshProblem.Network) R.string.home_problem_network else R.string.home_problem_other),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Splits the block list into rows: consecutive tiles pair up two by two, every other block stands alone. */
private fun List<String>.groupedForRows(): List<List<String>> {
    val rows = ArrayList<List<String>>()
    val pending = ArrayList<String>()
    fun flush() {
        pending.chunked(2).forEach { rows += it }
        pending.clear()
    }
    forEach { key ->
        if (featureOfBlock(key) != null) {
            pending += key
        } else {
            flush()
            rows += listOf(key)
        }
    }
    flush()
    return rows
}
