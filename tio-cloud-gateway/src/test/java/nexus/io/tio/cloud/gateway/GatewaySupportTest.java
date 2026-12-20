package nexus.io.tio.cloud.gateway;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import java.util.List;

import org.junit.Test;

import nexus.io.tio.cloud.CloudContext;
import nexus.io.tio.cloud.discovery.DiscoveryClient;
import nexus.io.tio.cloud.discovery.SimpleDiscoveryClient;
import nexus.io.tio.cloud.gateway.filter.TrustedHeaders;
import nexus.io.tio.cloud.gateway.route.OnlineRoutes;
import nexus.io.tio.cloud.gateway.route.Route;
import nexus.io.tio.cloud.gateway.route.RouteDefinition;
import nexus.io.tio.cloud.gateway.route.RouteLocator;
import nexus.io.tio.http.common.HttpRequest;
import nexus.io.tio.http.common.HttpResponse;
import nexus.io.tio.http.common.RequestLine;

public class GatewaySupportTest {
  @Test
  public void removeUntrustedValues() {
    HttpRequest request = new HttpRequest();
    request.setRequestLine(new RequestLine());
    GatewayExchange exchange = new GatewayExchange(request, new HttpResponse(request), false);
    exchange.setRequestHeader("Principal", "forged");
    exchange.setRequestHeader("Proof", "forged");
    TrustedHeaders.clear(exchange, "PRINCIPAL");
    TrustedHeaders.replace(exchange, "proof", 123);
    assertNull(exchange.getRequestHeader("principal"));
    assertEquals("123", exchange.getRequestHeader("proof"));
    TrustedHeaders.replace(exchange, "proof", null);
    assertNull(exchange.getRequestHeader("proof"));
  }

  @Test
  public void onlyDiscoverableOnlineRoutes() {
    DiscoveryClient previous = CloudContext.getDiscoveryClient();
    try {
      CloudContext.setDiscoveryClient(new SimpleDiscoveryClient().add("live", "http://127.0.0.1:9000"));
      RouteLocator routes = new RouteLocator().add(new RouteDefinition("fixed", "http://localhost"))
          .add(new RouteDefinition("absent", "lb://offline"))
          .add(new RouteDefinition("first", "lb://live").predicate("Path=/api/items/**,/items/**"))
          .add(new RouteDefinition("socket", "lb:ws://live"));
      List<Route> online = OnlineRoutes.find(routes);
      assertEquals(2, online.size());
      assertEquals("items", OnlineRoutes.prefix(online.get(0)));
      assertEquals("socket", OnlineRoutes.prefix(online.get(1)));
    } finally {
      CloudContext.setDiscoveryClient(previous);
    }
  }
}
