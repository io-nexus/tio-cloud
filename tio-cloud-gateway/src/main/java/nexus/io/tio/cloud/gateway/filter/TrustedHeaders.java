package nexus.io.tio.cloud.gateway.filter;

import nexus.io.tio.cloud.gateway.GatewayExchange;

/** Remove all client-supplied identity values before adding trusted upstream headers. */
public class TrustedHeaders {
  public static void clear(GatewayExchange exchange, String... names) {
    for (String name : names) {
      exchange.removeRequestHeader(name);
    }
  }

  public static void replace(GatewayExchange exchange, String name, Object value) {
    exchange.removeRequestHeader(name);
    if (value != null) {
      exchange.setRequestHeader(name, String.valueOf(value));
    }
  }
}
