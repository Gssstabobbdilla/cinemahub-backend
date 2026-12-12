package com.cinemahub.cinemahub.lambda.shared;

import redis.clients.jedis.DefaultJedisClientConfig;
import redis.clients.jedis.HostAndPort;
import redis.clients.jedis.JedisPooled;

/** Best-effort Redis cache for the public movie catalog. PostgreSQL remains the source of truth. */
public final class MovieCatalogCache {
  private static final int TTL_SECONDS = 30;
  private static volatile JedisPooled client;

  private MovieCatalogCache() {}

  public static String get(String status) {
    try {
      JedisPooled redis = client();
      return redis == null ? null : redis.get(key(status));
    } catch (RuntimeException e) {
      System.err.println("No se pudo leer el caché de cartelera: " + e.getClass().getSimpleName());
      return null;
    }
  }

  public static void put(String status, String json) {
    try {
      JedisPooled redis = client();
      if (redis != null) redis.setex(key(status), TTL_SECONDS, json);
    } catch (RuntimeException e) {
      System.err.println("No se pudo guardar el caché de cartelera: " + e.getClass().getSimpleName());
    }
  }

  public static void invalidate() {
    try {
      JedisPooled redis = client();
      if (redis != null) redis.del(key(null), key("ACTIVE"), key("INACTIVE"),
          key("COMING_SOON"), key("ARCHIVED"));
    } catch (RuntimeException e) {
      System.err.println("No se pudo invalidar el caché de cartelera: " + e.getClass().getSimpleName());
    }
  }

  private static JedisPooled client() {
    String host = System.getenv("REDIS_HOST");
    if (host == null || host.isBlank()) return null;
    JedisPooled current = client;
    if (current == null) synchronized (MovieCatalogCache.class) {
      current = client;
      if (current == null) {
        int port = Integer.parseInt(System.getenv().getOrDefault("REDIS_PORT", "6379"));
        var config = DefaultJedisClientConfig.builder()
            .ssl(true)
            .connectionTimeoutMillis(300)
            .socketTimeoutMillis(300)
            .build();
        current = new JedisPooled(new HostAndPort(host, port), config);
        client = current;
      }
    }
    return current;
  }

  private static String key(String status) {
    return "cinemahub:catalog:v1:" + (status == null || status.isBlank() ? "ALL" : status);
  }
}
