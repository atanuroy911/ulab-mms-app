package bd.edu.ulab.mms.data

import bd.edu.ulab.mms.graphql.RefreshMutation
import com.apollographql.apollo.ApolloClient
import com.apollographql.apollo.api.ApolloResponse
import com.apollographql.apollo.api.Mutation
import com.apollographql.apollo.api.Operation
import com.apollographql.apollo.api.Query
import com.apollographql.apollo.exception.ApolloHttpException
import com.apollographql.apollo.exception.ApolloNetworkException
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/** Something the person can read. code and reason are the server's (lib/graphql/context.ts). */
class ApiException(message: String, val code: String? = null, val reason: String? = null) : Exception(message) {
    val offline get() = code == OFFLINE

    companion object {
        const val OFFLINE = "OFFLINE"
        const val SIGNED_OUT = "UNAUTHENTICATED"
    }
}

/** The website's GraphQL API, as the person signed in on this phone. */
class Api(private val session: SessionStore) {
    private var made: Pair<String, ApolloClient>? = null
    private val refreshing = Mutex()

    /** Goes up with every change made here, so a page that shows older data knows to load again. */
    val changes = AtomicInteger()

    @Synchronized
    private fun client(): ApolloClient {
        val server = session.server
        made?.let { (at, client) -> if (at == server) return client else client.close() }
        return ApolloClient.Builder().serverUrl("$server/api/graphql").build().also { made = server to it }
    }

    suspend fun <D : Query.Data> query(query: Query<D>): D = signedIn(query)

    suspend fun <D : Mutation.Data> change(mutation: Mutation<D>): D =
        try {
            signedIn(mutation)
        } finally {
            // Even when it failed: a lost answer may have been a change that worked.
            changes.incrementAndGet()
        }

    /** Without a token: signing in, and what the app may know before that. */
    suspend fun <D : Operation.Data> anonymous(operation: Operation<D>): D = answer(send(operation, null))

    private suspend fun <D : Operation.Data> signedIn(operation: Operation<D>): D {
        val token = session.tokens?.access ?: throw signedOut()
        val first = send(operation, token)
        if (!first.isSignedOut()) return answer(first)
        // The hour is up. One refresh for however many calls found out at once, then the same again.
        refresh(token)
        val second = send(operation, session.tokens?.access ?: throw signedOut())
        if (second.isSignedOut()) session.clear()
        return answer(second)
    }

    /** Not cancellable: once the server has replaced the tokens, the new ones must be kept. */
    private suspend fun refresh(used: String) = withContext(NonCancellable) {
        refreshing.withLock {
            val tokens = session.tokens ?: throw signedOut()
            if (tokens.access != used) return@withLock // Someone else just did.
            val r = send(RefreshMutation(tokens.refresh), null)
            if (r.isSignedOut()) session.clear()
            val new = answer(r).refresh
            session.save(Tokens(new.accessToken, new.refreshToken))
        }
    }

    private suspend fun <D : Operation.Data> send(operation: Operation<D>, token: String?): ApolloResponse<D> {
        @Suppress("UNCHECKED_CAST")
        val call = when (operation) {
            is Query<*> -> client().query(operation as Query<Query.Data>)
            is Mutation<*> -> client().mutation(operation as Mutation<Mutation.Data>)
            else -> error("Not used here")
        }
        if (token != null) call.addHttpHeader("Authorization", "Bearer $token")
        @Suppress("UNCHECKED_CAST")
        return call.execute() as ApolloResponse<D>
    }

    private fun ApolloResponse<*>.isSignedOut() = errors.orEmpty().any { it.extensions?.get("code") == ApiException.SIGNED_OUT }

    private fun <D : Operation.Data> answer(r: ApolloResponse<D>): D {
        r.errors?.firstOrNull()?.let { throw ApiException(it.message, it.extensions?.get("code") as? String, it.extensions?.get("reason") as? String) }
        r.data?.let { return it }
        throw when (val e = r.exception) {
            is ApolloNetworkException -> ApiException("No connection. Check your internet and try again.", ApiException.OFFLINE)
            is ApolloHttpException -> ApiException(if (e.statusCode == 429) "Too many requests - wait a minute." else "The server isn't answering properly (${e.statusCode}). Try again in a moment.")
            else -> ApiException("Something went wrong. Please try again.")
        }
    }

    private fun signedOut() = ApiException("Please sign in again.", ApiException.SIGNED_OUT)
}
