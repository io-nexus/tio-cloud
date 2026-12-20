package nexus.io.tio.cloud.rpc;

import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/** One registry per application. A local binding always replaces a remote fallback. */
public class RpcRegistry {
  private final ConcurrentHashMap<Class<?>, Object> services = new ConcurrentHashMap<>();

  public <T> void register(Class<T> type, T implementation) {
    services.put(type, type.cast(implementation));
  }

  public <T> void remoteIfMissing(Class<T> type, Supplier<T> factory) {
    services.computeIfAbsent(type, key -> type.cast(factory.get()));
  }

  public <T> T get(Class<T> type) {
    T value = type.cast(services.get(type));
    if (value == null) {
      throw new IllegalStateException(type.getSimpleName() + " is not available");
    }
    return value;
  }
}
