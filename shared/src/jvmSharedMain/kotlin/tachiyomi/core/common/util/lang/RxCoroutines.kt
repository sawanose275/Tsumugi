package tachiyomi.core.common.util.lang

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import rx.Observable
import eu.kanade.tachiyomi.util.awaitSingle as rxAwaitSingle

suspend fun <T> Observable<T>.awaitSingle(): T = rxAwaitSingle()

suspend fun <T> withIOContext(block: suspend CoroutineScope.() -> T): T =
    withContext(Dispatchers.IO, block)
