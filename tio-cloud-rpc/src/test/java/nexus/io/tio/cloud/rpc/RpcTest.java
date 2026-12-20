package nexus.io.tio.cloud.rpc;

import static org.junit.Assert.*;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import com.alibaba.fastjson2.JSON;

import nexus.io.tio.cloud.client.ServiceClient;
import nexus.io.tio.cloud.client.ServiceRequest;
import nexus.io.tio.cloud.client.ServiceResponse;
import nexus.io.tio.http.common.HttpRequest;
import nexus.io.tio.http.common.HttpResponse;
import nexus.io.tio.http.common.RequestLine;

public class RpcTest {
  public interface Parent<T> {
    Map<String, List<T>> echo(List<T> values);
  }

  public interface Api extends Parent<Long> {
    String pick(Long value);
    String pick(String value);
    String empty();
    void ping();
    int number();
    char character();
    boolean flag();
    static void hidden() {}
  }

  private final Api local = new Api() {
    public String pick(Long value) { return "number"; }
    public String pick(String value) { return "text"; }
    public String empty() { return null; }
    public void ping() {}
    public int number() { return 1; }
    public char character() { return 'a'; }
    public boolean flag() { return true; }
    public Map<String, List<Long>> echo(List<Long> values) {
      assertEquals(Long.valueOf(5), values.get(0));
      return Collections.singletonMap("key", values);
    }
  };
  private final RpcInvoker invoker = new RpcInvoker(Api.class, local);
  private int calls;
  private String override;

  private Api proxy() {
    ServiceClient client = new ServiceClient(null, 1) {
      @Override
      public ServiceResponse call(String serviceId, ServiceRequest request) {
        calls++;
        assertEquals("sample", serviceId);
        assertEquals("/rpc", request.getPath());
        assertEquals("POST", request.getMethod());
        assertEquals("test", request.getHeaders().get("auth"));
        String text = override;
        if (text == null) {
          try {
            Object data = invoker.invoke(new String(request.getBody(), StandardCharsets.UTF_8));
            text = "{\"success\":true,\"data\":" + JSON.toJSONString(data) + "}";
          } catch (Throwable e) {
            throw new AssertionError(e);
          }
        }
        return new ServiceResponse(200, Collections.emptyMap(), text.getBytes(StandardCharsets.UTF_8), null);
      }
    };
    return new RpcClient(client, request -> request.header("auth", "test"),
        (code, msg) -> new IllegalStateException(code + ":" + msg)).create(Api.class, "sample", "/rpc");
  }

  @Test
  public void roundTrip() {
    Api remote = proxy();
    assertEquals(remote, remote);
    assertFalse(remote.equals(proxy()));
    assertEquals(System.identityHashCode(remote), remote.hashCode());
    assertTrue(remote.toString().contains("sample/rpc"));
    assertEquals(0, calls);
    assertEquals("text", remote.pick((String) null));
    assertEquals("number", remote.pick(5L));
    assertEquals(Long.valueOf(5), remote.echo(Collections.singletonList(5L)).get("key").get(0));
    assertNull(remote.empty());
    remote.ping();
  }

  @Test
  public void emptyDataAndErrors() {
    Api remote = proxy();
    override = "{\"success\":true}";
    assertEquals(0, remote.number());
    assertEquals('\0', remote.character());
    assertFalse(remote.flag());
    override = "{\"success\":false,\"code\":42,\"msg\":\"failed\"}";
    assertEquals("42:failed", assertThrows(IllegalStateException.class, remote::ping).getMessage());
    override = "";
    assertEquals("null:HTTP 200", assertThrows(IllegalStateException.class, remote::ping).getMessage());
  }

  @Test
  public void explicitExportsAndLegacyRequests() throws Throwable {
    assertEquals(1, invoker.invoke("{\"method\":\"number\",\"args\":[]}"));
    assertThrows(IllegalArgumentException.class, () -> invoker.invoke("{\"method\":\"pick\",\"args\":[null]}"));
    assertThrows(IllegalArgumentException.class, () -> invoker.invoke("{\"method\":\"hidden\"}"));
    assertThrows(IllegalArgumentException.class, () -> invoker.invoke("{\"method\":\"toString\"}"));
    assertThrows(IllegalArgumentException.class, () -> invoker.invoke(
        "{\"method\":\"pick\",\"args\":[1],\"parameterTypes\":[\"java.lang.Object\"]}"));
    HttpRequest request = new HttpRequest();
    request.setRequestLine(new RequestLine());
    HttpResponse denied = new HttpResponse(request);
    RpcHandler handler = new RpcHandler(invoker, req -> false, () -> denied, result -> null);
    assertSame(denied, handler.handle(request));
  }

  @Test
  public void localAlwaysWins() {
    RpcRegistry registry = new RpcRegistry();
    assertThrows(IllegalStateException.class, () -> registry.get(Api.class));
    Api remote = proxy();
    registry.remoteIfMissing(Api.class, () -> remote);
    assertSame(remote, registry.get(Api.class));
    registry.register(Api.class, local);
    registry.remoteIfMissing(Api.class, () -> { throw new AssertionError(); });
    assertSame(local, registry.get(Api.class));
  }
}
