package org.darknix.music.source

import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import org.darknix.music.domaine.Outcome
import kotlin.time.Duration

/**
 * La réponse de [primary] si elle a quelque chose dans les [patience], sinon celle de [fallback]. Les deux
 * partent en même temps : une source principale vide ou en panne ne coûte aucun délai, une source muette
 * au plus [patience]. Ses réponses tardives ne servent que si le repli échoue.
 */
internal suspend fun <T> preferred(
    patience: Duration,
    primary: suspend () -> Outcome<T>,
    fallback: suspend () -> Outcome<T>,
    isEmpty: (T) -> Boolean,
): Outcome<T> =
    coroutineScope {
        fun Outcome<T>?.isUseful() = this is Outcome.Success && !isEmpty(value)
        val first = async { guarded { primary() } }
        val second = async { guarded { fallback() } }
        val early = withTimeoutOrNull(patience) { first.await() }
        val answer =
            if (early != null && early.isUseful()) {
                early
            } else {
                val other = second.await()
                val late = if (other is Outcome.Failure) first.await() else null
                if (late != null && late.isUseful()) late else other
            }
        first.cancel()
        second.cancel()
        answer
    }
