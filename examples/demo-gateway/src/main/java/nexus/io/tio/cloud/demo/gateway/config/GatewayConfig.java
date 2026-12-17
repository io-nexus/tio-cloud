package nexus.io.tio.cloud.demo.gateway.config;

import nexus.io.context.BootConfiguration;
import nexus.io.tio.cloud.demo.gateway.filter.BlockListFilter;
import nexus.io.tio.cloud.gateway.TioBootGateway;
import nexus.io.tio.cloud.nacos.TioBootNacos;

public class GatewayConfig implements BootConfiguration {

  @Override
  public void config() throws Exception {
    TioBootNacos.start();
    TioBootGateway.start();
    TioBootGateway.addGlobalFilter(new BlockListFilter());
  }
}
