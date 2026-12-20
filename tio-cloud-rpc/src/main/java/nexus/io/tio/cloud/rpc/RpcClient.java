package nexus.io.tio.cloud.rpc;

import java.lang.reflect.Array;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.util.function.BiFunction;
import java.util.function.Consumer;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.JSONWriter;
import com.alibaba.fastjson2.util.BeanUtils;

import nexus.io.tio.cloud.client.ServiceClient;
import nexus.io.tio.cloud.client.ServiceRequest;
import nexus.io.tio.cloud.client.ServiceResponse;

/** JSON RPC with application-provided authentication and error mapping. */
public class RpcClient {
  private final ServiceClient client;
  private final Consumer<ServiceRequest> customize;
  private final BiFunction<Integer, String, RuntimeException> error;

  public RpcClient(ServiceClient client, Consumer<ServiceRequest> customize,
      BiFunction<Integer, String, RuntimeException> error) {
    this.client = client;
    this.customize = customize;
    this.error = error;
  }

  public <T> T create(Class<T> type, String serviceId, String path) {
    return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[] { type }, (proxy, method, args) -> {
      if (method.getDeclaringClass() == Object.class) {
        switch (method.getName()) {
        case "equals":
          return proxy == args[0];
        case "hashCode":
          return System.identityHashCode(proxy);
        default:
          return type.getName() + " -> " + serviceId + path;
        }
      }
      JSONObject body = new JSONObject();
      body.put("method", method.getName());
      body.put("args", args == null ? new Object[0] : args);
      body.put("parameterTypes", RpcInvoker.parameterTypes(method));
      ServiceRequest request = ServiceRequest.post(path).json(JSON.toJSONString(body, JSONWriter.Feature.WriteNulls));
      customize.accept(request);
      return decode(client.call(serviceId, request), type, method);
    }));
  }

  private Object decode(ServiceResponse response, Class<?> type, Method method) {
    JSONObject result;
    try {
      result = JSON.parseObject(response.getBodyString());
    } catch (JSONException e) {
      throw error.apply(null, "HTTP " + response.getStatus());
    }
    if (result == null) {
      throw error.apply(null, "HTTP " + response.getStatus());
    }
    if (!result.getBooleanValue("success")) {
      throw error.apply(result.getInteger("code"), result.getString("msg"));
    }
    Class<?> raw = method.getReturnType();
    if (raw == void.class) {
      return null;
    }
    Object data = result.get("data");
    if (data == null) {
      return raw.isPrimitive() ? Array.get(Array.newInstance(raw, 1), 0) : null;
    }
    return JSON.parseObject(JSON.toJSONString(data), BeanUtils.resolve(type, type, method.getGenericReturnType()));
  }
}
