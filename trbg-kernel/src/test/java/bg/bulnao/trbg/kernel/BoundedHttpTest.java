package bg.bulnao.trbg.kernel;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

class BoundedHttpTest {

    /** HttpClient отваря Unix сокет в java.io.tmpdir, което на някои Windows машини е отказано. */
    @BeforeAll
    static void socketsInBuildFolder() {
        System.setProperty("jdk.net.unixdomain.tmpdir", Path.of("target").toAbsolutePath().toString());
    }

    @Test
    void a_server_that_goes_silent_after_the_headers_does_not_hold_the_caller() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            CompletableFuture<Integer> clientClosed = respond(server, "HTTP/1.1 200 OK\r\nContent-Length: 100\r\n\r\nabc");
            assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertThatThrownBy(() -> send(server))
                    .isInstanceOf(HttpTimeoutException.class));
            assertThat(clientClosed.get(5, java.util.concurrent.TimeUnit.SECONDS)).isEqualTo(-1); // и връзката е затворена
        }
    }

    @Test
    void a_complete_response_is_returned() throws Exception {
        try (ServerSocket server = new ServerSocket(0, 1, InetAddress.getLoopbackAddress())) {
            respond(server, "HTTP/1.1 200 OK\r\nContent-Length: 3\r\n\r\nabc");
            assertThat(send(server).body()).isEqualTo("abc");
        }
    }

    private static HttpResponse<String> send(ServerSocket server) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + server.getLocalPort() + "/"))
                .timeout(Duration.ofSeconds(1)).build();
        return BoundedHttp.send(HttpClient.newHttpClient(), request, HttpResponse.BodyHandlers.ofString(),
                Duration.ofSeconds(2));
    }

    /** Праща отговора и чака клиента да затвори връзката (-1). */
    private static CompletableFuture<Integer> respond(ServerSocket server, String response) {
        return CompletableFuture.supplyAsync(() -> {
            try (Socket socket = server.accept()) {
                var in = new java.io.BufferedReader(new java.io.InputStreamReader(socket.getInputStream()));
                while (!in.readLine().isEmpty()) {
                    // хедърите на заявката
                }
                socket.getOutputStream().write(response.getBytes(StandardCharsets.US_ASCII));
                socket.getOutputStream().flush();
                return in.read();
            } catch (java.net.SocketException reset) {
                return -1;
            } catch (java.io.IOException e) {
                throw new java.io.UncheckedIOException(e);
            }
        });
    }
}
