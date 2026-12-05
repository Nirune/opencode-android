package ai.opencode.server.terminal

import ai.opencode.core.dependencies.DependencyKey
import ai.opencode.core.dependencies.dependency
import ai.opencode.server.OpenCodeServer
import ai.opencode.server.OpenCodeTransport
import ai.opencode.server.ServerLinkClient
import ai.opencode.server.live.DataPayload
import ai.opencode.server.live.encodedBody
import ai.opencode.server.live.locationQuery
import ai.opencode.server.live.perform
import ai.opencode.server.live.request
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import kotlinx.serialization.Serializable
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import okio.ByteString
import java.util.concurrent.TimeUnit

/** A shell the server runs in a pseudo-terminal (V2 `Pty.Info`). */
@Serializable
data class OpenCodeTerminal(val id: String, val title: String = "", val status: String = "running") {
    val isRunning: Boolean get() = status == "running"
}

sealed interface TerminalEvent {
    /** The socket is up; [send] types into the shell. */
    class Opened(val send: (String) -> Boolean) : TerminalEvent
    /** [isReplay] marks output the server kept from before this connection. */
    data class Output(val text: String, val isReplay: Boolean = false) : TerminalEvent
    /** [code] is the close code, null when the connection broke. */
    data class Closed(val code: Int?) : TerminalEvent {
        val shellEnded: Boolean get() = code == NORMAL || code == GONE

        companion object {
            const val NORMAL = 1000
            const val GONE = 4404
        }
    }
}

@Serializable
private data class CreateTerminalBody(val title: String)

@Serializable
private data class ResizeTerminalBody(val size: Size) {
    @Serializable
    data class Size(val rows: Int, val cols: Int)
}

/** The server's `/api/pty` routes and their WebSocket. */
class TerminalClient(
    val list: suspend (server: OpenCodeServer, directory: String) -> List<OpenCodeTerminal>,
    val create: suspend (server: OpenCodeServer, directory: String, title: String) -> OpenCodeTerminal,
    val resize: suspend (server: OpenCodeServer, directory: String, id: String, cols: Int, rows: Int) -> Unit,
    val remove: suspend (server: OpenCodeServer, directory: String, id: String) -> Unit,
    /** Replays the output the server kept, then follows it. */
    val connect: (server: OpenCodeServer, directory: String, id: String) -> Flow<TerminalEvent>,
) {
    companion object Key : DependencyKey<TerminalClient> {
        override val liveValue: TerminalClient by lazy {
            val client = dependency(OpenCodeTransport).eventStream.newBuilder()
                .pingInterval(25, TimeUnit.SECONDS)
                .build()
            TerminalClient(
                list = { server, directory ->
                    request<DataPayload<List<OpenCodeTerminal>>>("/api/pty", query = locationQuery(directory), server = server).data
                },
                create = { server, directory, title ->
                    request<DataPayload<OpenCodeTerminal>>(
                        "/api/pty",
                        query = locationQuery(directory),
                        method = "POST",
                        body = encodedBody(CreateTerminalBody(title)),
                        server = server,
                    ).data
                },
                resize = { server, directory, id, cols, rows ->
                    perform(
                        "/api/pty/$id",
                        query = locationQuery(directory),
                        method = "PUT",
                        body = encodedBody(ResizeTerminalBody(ResizeTerminalBody.Size(rows, cols))),
                        server = server,
                    )
                },
                remove = { server, directory, id ->
                    perform("/api/pty/$id", query = locationQuery(directory), method = "DELETE", server = server)
                },
                connect = { server, directory, id ->
                    val link = dependency(ServerLinkClient)
                    flow {
                        val url = link.route(server).endpoint("/api/pty/$id/connect", locationQuery(directory))
                        if (url == null) {
                            emit(TerminalEvent.Closed(null))
                        } else {
                            emitAll(socket(client, link.route(server).authorize(Request.Builder().url(url)).build()))
                        }
                    }
                },
            )
        }

        override val testValue: TerminalClient
            get() = TerminalClient(
                list = { _, _ -> emptyList() },
                create = { _, _, title -> OpenCodeTerminal("pty_test", title) },
                resize = { _, _, _, _, _ -> },
                remove = { _, _, _ -> },
                connect = { _, _, _ -> emptyFlow() },
            )

        private fun socket(client: OkHttpClient, request: Request): Flow<TerminalEvent> = callbackFlow {
            var isReplay = true
            val socket = client.newWebSocket(
                request,
                object : WebSocketListener() {
                    override fun onOpen(webSocket: WebSocket, response: Response) {
                        trySend(TerminalEvent.Opened { webSocket.send(it) })
                    }

                    override fun onMessage(webSocket: WebSocket, text: String) {
                        trySend(TerminalEvent.Output(text, isReplay))
                    }

                    override fun onMessage(webSocket: WebSocket, bytes: ByteString) {
                        // A leading zero byte marks the server's replay cursor, which ends the replay.
                        if (bytes.size > 0 && bytes[0] == 0.toByte()) isReplay = false
                        else if (bytes.size > 0) trySend(TerminalEvent.Output(bytes.utf8(), isReplay))
                    }

                    override fun onClosing(webSocket: WebSocket, code: Int, reason: String) {
                        webSocket.close(TerminalEvent.Closed.NORMAL, null)
                        trySend(TerminalEvent.Closed(code))
                        close()
                    }

                    override fun onFailure(webSocket: WebSocket, t: Throwable, response: Response?) {
                        trySend(TerminalEvent.Closed(null))
                        close()
                    }
                },
            )
            awaitClose { socket.cancel() }
        }.buffer(Channel.UNLIMITED)
    }
}
