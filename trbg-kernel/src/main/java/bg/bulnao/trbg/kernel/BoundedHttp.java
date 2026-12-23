package bg.bulnao.trbg.kernel;

import java.io.IOException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * {@link HttpClient#send} с твърд лимит за ЦЯЛАТА размяна. {@link HttpRequest#timeout()} спира да важи с
 * получаването на хедърите: сървър, който замлъкне по средата на тялото, държи нишката безкрайно.
 */
public final class BoundedHttp {

    private BoundedHttp() {
    }

    /** @throws HttpTimeoutException ако целият отговор не е получен до {@code limit} */
    public static <T> HttpResponse<T> send(HttpClient client, HttpRequest request,
                                           HttpResponse.BodyHandler<T> bodyHandler, Duration limit)
            throws IOException, InterruptedException {
        CompletableFuture<HttpResponse<T>> exchange = client.sendAsync(request, bodyHandler);
        try {
            return exchange.get(limit.toMillis(), TimeUnit.MILLISECONDS);
        } catch (TimeoutException e) {
            throw new HttpTimeoutException("отговорът не е получен до " + limit.toMillis() + " ms");
        } catch (ExecutionException e) {
            if (e.getCause() instanceof IOException io) {
                throw io;
            }
            throw new IOException(e.getCause());
        } finally {
            exchange.cancel(true); // без ефект, ако е приключила; иначе затваря връзката
        }
    }
}
