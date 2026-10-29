package app.pulse.core.data.repository

import app.pulse.core.model.MenuChange
import app.pulse.core.model.MenuPage
import app.pulse.core.watch.settings.WatchMenuLink
import app.pulse.core.watch.sync.WatchConnection
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
internal class BleWatchMenuRepository @Inject constructor(
    private val connection: WatchConnection,
    private val selection: WatchSelectionStore,
) : WatchMenuRepository {

    private val lock = Mutex()
    private var link: WatchMenuLink? = null

    override suspend fun open(): Result<Unit> = lock.withLock {
        runCatching {
            link?.close()
            link = null
            val watch = checkNotNull(selection.current()) { "No watch selected" }
            link = connection.openMenu(watch.address)
        }
    }

    override suspend fun page(compositionId: Int?): Result<MenuPage> = lock.withLock {
        runCatching {
            val open = checkNotNull(link) { "Not connected to the watch" }
            if (compositionId == null) open.page() else open.page(compositionId)
        }
    }

    override suspend fun change(compositionId: Int, rowId: Int, change: MenuChange): Result<Boolean> = lock.withLock {
        runCatching { checkNotNull(link) { "Not connected to the watch" }.change(compositionId, rowId, change) }
    }

    override suspend fun findWatch(start: Boolean): Result<Boolean> = lock.withLock {
        runCatching { checkNotNull(link) { "Not connected to the watch" }.findWatch(start) }
    }

    override suspend fun ecgStatus(): Result<Int?> = lock.withLock {
        runCatching { checkNotNull(link) { "Not connected to the watch" }.ecgStatus() }
    }

    override suspend fun enableEcg(): Result<Int?> = lock.withLock {
        runCatching { checkNotNull(link) { "Not connected to the watch" }.enableEcg() }
    }

    override fun close() {
        link?.close()
        link = null
    }
}
