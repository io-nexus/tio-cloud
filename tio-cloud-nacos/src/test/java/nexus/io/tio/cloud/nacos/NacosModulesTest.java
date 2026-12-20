package nexus.io.tio.cloud.nacos;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;

import org.junit.Test;

import nexus.io.tio.boot.module.GenericModule;
import nexus.io.tio.cloud.CloudContext;
import nexus.io.tio.cloud.loadbalancer.LoadBalancer;
import nexus.io.tio.http.server.router.HttpRequestRouter;
import nexus.io.tio.utils.environment.EnvUtils;

public class NacosModulesTest {
  private GenericModule module(String name) {
    return new GenericModule() {
      public String serviceName() { return name; }
      public int defaultPort() { return 0; }
      public void config(HttpRequestRouter router) {}
    };
  }

  @Test
  public void modulesSupplyOnlyMissingDefaults() {
    String main = NacosProperties.DISCOVERY_SERVICE;
    String extra = NacosProperties.DISCOVERY_EXTRA_SERVICES;
    LoadBalancer balancer = CloudContext.getLoadBalancer();
    String config = System.setProperty(NacosProperties.CONFIG_ENABLED, "false");
    String discovery = System.setProperty(NacosProperties.DISCOVERY_ENABLED, "false");
    try {
      TioBootNacos.startModules(module(" first "), module(""), module("first"), module("second"));
      assertEquals(Arrays.asList("first", "second"), NacosProperties.serviceNames());
      EnvUtils.setDefault(main, null);
      EnvUtils.setDefault(extra, "manual");
      TioBootNacos.startModules(module("a"), module("b"));
      assertEquals(Arrays.asList("a", "manual"), NacosProperties.serviceNames());
      EnvUtils.setDefault(main, "configured");
      TioBootNacos.startModules(module("c"));
      assertEquals(Arrays.asList("configured", "manual"), NacosProperties.serviceNames());
    } finally {
      EnvUtils.setDefault(main, null);
      EnvUtils.setDefault(extra, null);
      restore(NacosProperties.CONFIG_ENABLED, config);
      restore(NacosProperties.DISCOVERY_ENABLED, discovery);
      TioBootNacos.shutdown();
      CloudContext.setLoadBalancer(balancer);
    }
  }

  private void restore(String key, String value) {
    if (value == null) {
      System.clearProperty(key);
    } else {
      System.setProperty(key, value);
    }
  }
}
