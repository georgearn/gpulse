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
import java.time.format.FormatStyle

@Composable
fun HomeRoute(
    onOpenTopic: (HealthTopic) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val viewModel: HomeViewModel = hiltViewModel()
    val state by viewModel.state.collectAsStateWithLifecycle()
    HomeContent(state, viewModel::onRefresh, onOpenTopic, onOpenWorkout, onOpenConnection, modifier)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun HomeContent(
    state: HomeUiState,
    onRefresh: () -> Unit,
    onOpenTopic: (HealthTopic) -> Unit,
    onOpenWorkout: (Long) -> Unit,
    onOpenConnection: () -> Unit,
    modifier: Modifier = Modifier,
) {
    PullToRefreshBox(isRefreshing = state.refreshing, onRefresh = onRefresh, modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item { HomeHeader(state, onRefresh) }
            state.keyBanner?.let { banner -> item { KeyBannerCard(banner, onOpenConnection) } }
            if (state.problem != null) item { ProblemNote(state.problem) }
            item { ActivityHero(state, onClick = { onOpenTopic(HealthTopic.Activity) }) }
            val tiles = tilesOf(state)
            if (tiles.isNotEmpty()) {
                items(tiles.chunked(2)) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                        row.forEach { tile -> HomeTileCard(tile, onClick = { onOpenTopic(tile.topic) }, modifier = Modifier.weight(1f).fillMaxHeight()) }
                        if (row.size == 1) Box(Modifier.weight(1f))
                    }
                }
            }
            state.week?.let { week -> item { WeekCard(week) } }
            if (state.recent.isNotEmpty()) {
                item { RecentWorkouts(state.recent, onOpenWorkout) }
            }
        }
    }
}

@Composable
private fun HomeHeader(state: HomeUiState, onRefresh: () -> Unit) {
    val date = LocalDate.now().format(DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(appLocale()))
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        ScreenHeader(
            title = date,
            actions = {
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
