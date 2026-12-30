package dk.nordfalk.esperanto.test

import kotlin.coroutines.ContinuationInterceptor
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable

/**
 * Testa planisto por korutinoj, kiu kalkulas nur la task-transdonojn kaŭzitajn de `yield()`.
 * Ordinaraj task-transdonoj de la kanalo kaj de korutino ne estas kalkulataj.
 */
@OptIn(InternalCoroutinesApi::class)
internal class CedojKalkulilo(
    private val delegito: CoroutineDispatcher,
) : CoroutineDispatcher() {
    var cedoj: Int = 0
        private set

    override fun isDispatchNeeded(context: CoroutineContext): Boolean = true

    override fun dispatch(context: CoroutineContext, block: Runnable) {
        delegito.dispatch(context, block)
    }

    override fun dispatchYield(context: CoroutineContext, block: Runnable) {
        cedoj++
        delegito.dispatch(context, block)
    }
}

internal fun CoroutineScope.kalkuliloDeCedoj(): CedojKalkulilo {
    val delegito = coroutineContext[ContinuationInterceptor] as? CoroutineDispatcher
        ?: error("La testo bezonas task-planiston por kalkuli cedojn")
    return CedojKalkulilo(delegito)
}
