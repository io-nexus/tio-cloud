package nexus.io.tio.cloud.rpc;

import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

import nexus.io.tio.http.common.HttpRequest;
import nexus.io.tio.http.common.HttpResponse;

/** Mount handle on a POST route explicitly. Check authorization before reading the body. */
public class RpcHandler {
  private final RpcInvoker invoker;
  private final Predicate<HttpRequest> authorized;
  private final Supplier<HttpResponse> forbidden;
  private final Function<Object, HttpResponse> success;

  public RpcHandler(RpcInvoker invoker, Predicate<HttpRequest> authorized, Supplier<HttpResponse> forbidden,
      Function<Object, HttpResponse> success) {
    this.invoker = invoker;
    this.authorized = authorized;
    this.forbidden = forbidden;
    this.success = success;
  }

  public HttpResponse handle(HttpRequest request) throws Exception {
    if (!authorized.test(request)) {
      return forbidden.get();
    }
    try {
      return success.apply(invoker.invoke(request.getBodyString()));
    } catch (Exception e) {
      throw e;
    } catch (Throwable e) {
      throw new IllegalStateException(e);
    }
  }
}
