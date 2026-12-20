package nexus.io.tio.cloud.gateway.route;

import java.util.ArrayList;
import java.util.List;

import nexus.io.tio.cloud.CloudContext;

/** Discoverable routes with at least one instance, in gateway order. */
public class OnlineRoutes {
  public static List<Route> find(RouteLocator locator) {
    List<Route> result = new ArrayList<>();
    for (Route route : locator.getRoutes()) {
      if (route.isLoadBalanced() && route.getServiceId() != null
          && !CloudContext.getInstances(route.getServiceId()).isEmpty()) {
        result.add(route);
      }
    }
    return result;
  }

  /** Last segment of the first Path prefix, or the route id when no Path is defined. */
  public static String prefix(Route route) {
    for (String predicate : route.getDefinition().getPredicates()) {
      if (predicate.startsWith("Path=")) {
        String path = predicate.substring("Path=".length()).split(",", 2)[0].trim().replace("/**", "");
        return path.substring(path.lastIndexOf('/') + 1);
      }
    }
    return route.getId();
  }
}
