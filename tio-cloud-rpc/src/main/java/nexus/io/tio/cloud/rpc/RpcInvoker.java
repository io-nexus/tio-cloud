package nexus.io.tio.cloud.rpc;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.Type;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.alibaba.fastjson2.util.BeanUtils;

/** Only the supplied interface is exported. Never load class names from the request. */
public class RpcInvoker {
  private final Class<?> type;
  private final Object target;
  private final Map<String, Map<List<String>, Method>> methods = new HashMap<>();

  public RpcInvoker(Class<?> type, Object target) {
    if (!type.isInterface() || !type.isInstance(target)) {
      throw new IllegalArgumentException("Expected implementation of interface " + type.getName());
    }
    this.type = type;
    this.target = target;
    for (Method method : type.getMethods()) {
      if (Modifier.isStatic(method.getModifiers()) || method.isSynthetic() || isObjectMethod(method)) {
        continue;
      }
      Map<List<String>, Method> overloads = methods.computeIfAbsent(method.getName(), key -> new HashMap<>());
      List<String> signature = parameterTypes(method);
      Method previous = overloads.get(signature);
      if (previous == null || previous.getReturnType().isAssignableFrom(method.getReturnType())) {
        overloads.put(signature, method);
      }
    }
  }

  static List<String> parameterTypes(Method method) {
    return Arrays.stream(method.getParameterTypes()).map(Class::getName).collect(Collectors.toList());
  }

  private static boolean isObjectMethod(Method method) {
    try {
      Object.class.getMethod(method.getName(), method.getParameterTypes());
      return true;
    } catch (NoSuchMethodException e) {
      return false;
    }
  }

  public Object invoke(String body) throws Throwable {
    JSONObject request = JSON.parseObject(body);
    if (request == null) {
      throw new IllegalArgumentException("Missing RPC request");
    }
    JSONArray args = request.getJSONArray("args");
    int count = args == null ? 0 : args.size();
    Method method = find(request.getString("method"), count, request.getJSONArray("parameterTypes"));
    Type[] types = method.getGenericParameterTypes();
    Object[] values = new Object[count];
    for (int i = 0; i < count; i++) {
      Object arg = args.get(i);
      values[i] = arg == null ? null : JSON.parseObject(JSON.toJSONString(arg), BeanUtils.resolve(type, type, types[i]));
    }
    try {
      return method.invoke(target, values);
    } catch (InvocationTargetException e) {
      throw e.getCause();
    }
  }

  // Legacy requests omit parameterTypes. Accept them only when name and arity are unique.
  private Method find(String name, int count, JSONArray signature) {
    Method found = null;
    Map<List<String>, Method> overloads = methods.get(name);
    if (overloads != null && signature != null && signature.size() == count) {
      found = overloads.get(signature);
    } else if (overloads != null && signature == null) {
      for (Method method : overloads.values()) {
        if (method.getParameterCount() == count) {
          if (found != null) {
            throw new IllegalArgumentException("Ambiguous RPC method " + name + "; supply parameterTypes");
          }
          found = method;
        }
      }
    }
    if (found == null) {
      throw new IllegalArgumentException("Unknown RPC method " + type.getName() + "." + name);
    }
    return found;
  }
}
