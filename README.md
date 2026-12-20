# tio-cloud

为 tio-boot 应用提供微服务能力：

- **tio-cloud-commons**：服务实例、发现与注册接口、负载均衡（轮询、加权随机、按实例元数据灰度）、远程配置合并与变更通知、按服务名调用的 `ServiceClient`（失败自动换实例、请求头透传）。
- **tio-cloud-rpc**：通过 Java 接口显式声明可调用的方法，支持本地实现和基于 `ServiceClient` 的远程代理。
- **tio-cloud-nacos**：单服务或多模块注册、从 Nacos 发现服务、加载 Nacos 配置并热更新。
- **tio-cloud-gateway**：API 网关，路由（Path、Method、Header、Query、Host、RemoteAddr）、过滤器（StripPrefix、PrefixPath、RewritePath、SetPath、请求头与响应头）、全局过滤器（CORS、Trace Id、自定义鉴权），HTTP、SSE 流式响应和 WebSocket 都按服务名负载均衡转发，路由可放在 Nacos 中热更新。

## 构建

库模块使用 JDK 8 构建：

```shell
export JAVA_HOME=/usr/java/jdk1.8.0_411
mvn clean install -DskipTests -Dgpg.skip
```

`examples` 目录是三个可运行的示例（JDK 21）：

- `demo-provider`：注册为 `demo-provider`，提供 `/demo/hello`、SSE `/demo/stream` 和 WebSocket `/demo/ws`，问候语来自 Nacos 配置 `demo-provider.yml`。
- `demo-consumer`：通过 `ServiceClient` 按服务名调用 `demo-provider`。
- `demo-gateway`：网关，`/api/provider/**` 转发到 `demo-provider`，`/api/consumer/**` 转发到 `demo-consumer`。

```shell
cd examples
mvn clean package -DskipTests -Dgpg.skip
java -jar demo-provider/target/demo-provider-1.0.0.jar
java -jar demo-provider/target/demo-provider-1.0.0.jar --server.port=18083 --nacos.discovery.metadata.version=v2
java -jar demo-consumer/target/demo-consumer-1.0.0.jar
java -jar demo-gateway/target/demo-gateway-1.0.0.jar

curl "localhost:18080/api/provider/demo/hello?name=tio"
curl "localhost:18080/api/consumer/consumer/hello?name=tio"
curl -H "gray_version: v2" "localhost:18080/api/consumer/consumer/hello?name=gray"
curl -N localhost:18080/api/provider/demo/stream
```

## 最小用法

```java
public class App {
  public static void main(String[] args) {
    TioApplication.run(App.class, () -> {
      TioBootNacos.start();
      // TioBootGateway.start(); // 网关应用再加这一行
    }, args);
  }
}
```

`nacos.config.data-ids` 中的配置在启动时自动加载，早于 `server.port` 等服务配置的读取，所以 Nacos 中的配置同样可以设置端口。

```properties
app.name=user-service
server.port=8081
server.shutdown.hook=true
nacos.server-addr=127.0.0.1:8848
nacos.namespace=dev
nacos.username=nacos
nacos.password=nacos
nacos.config.data-ids=common.yml,user-service.yml
```

同一进程需要注册多个服务时，用 `TioBootNacos.startModules(modules)` 传入 `GenericModule`，或者用 `startServices(names)` 传入服务名列表，替代上面的单服务 `start()`。退出时由 `TioBootNacos.shutdown()` 清理注册。

## 不用注解的 RPC

引入 `nexus.io:tio-cloud-rpc:1.0.0`。为每个应用建立一个 `RpcRegistry`，在启动时绑定服务，业务代码只依赖接口。下面的 `client` 是已配置的 `RpcClient`，`local` 是本地可选实现。

```java
import nexus.io.tio.cloud.rpc.RpcClient;
import nexus.io.tio.cloud.rpc.RpcRegistry;

class Products {
  interface Catalog { String name(long id); }

  static Catalog bind(RpcRegistry registry, RpcClient client, Catalog local) {
    if (local != null) registry.register(Catalog.class, local);
    registry.remoteIfMissing(Catalog.class,
        () -> client.create(Catalog.class, "catalog-service", "/internal/catalog"));
    return registry.get(Catalog.class);
  }
}
```

`remoteIfMissing` 只在没有绑定时创建代理；后续 `register` 会替换注册表中的远程绑定。服务端用 `new RpcInvoker(Catalog.class, implementation)` 显式导出接口，通过 `RpcHandler` 先鉴权再调用。调用方配置 `RpcClient` 的请求定制和异常映射；不要把内部端点直接对外开放。

请求包含 `method`、`args` 和 `parameterTypes`。旧请求未带参数类型时，只有方法名和参数个数能唯一确定目标才允许调用。可对照[本地绑定、重载与拒绝请求测试](tio-cloud-rpc/src/test/java/nexus/io/tio/cloud/rpc/RpcTest.java)。

## 网关与可信请求头

入口过滤器应先用 `TrustedHeaders.clear(exchange, names)` 清除外部传入的内部身份头，认证通过后再用 `TrustedHeaders.replace(exchange, name, value)` 写入可信值。`OnlineRoutes.find(locator)` 只返回能从服务发现获取实例的负载均衡路由，不是对所有后端的主动健康检查。

完整说明见 [tio-boot 文档的 cloud 章节](https://tio-boot.com/zh/77_tio-cloud/)。
