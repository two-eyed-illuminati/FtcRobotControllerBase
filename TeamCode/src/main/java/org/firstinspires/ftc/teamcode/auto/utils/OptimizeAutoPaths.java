package org.firstinspires.ftc.teamcode.auto.utils;

import com.pedropathing.follower.Follower;
import com.pedropathing.math.Pose;
import com.skeletonarmy.marrow.zones.CircleZone;
import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.PolygonZone;
import com.skeletonarmy.marrow.zones.Zone;

import org.firstinspires.ftc.teamcode.utils.Robot;
import org.firstinspires.ftc.teamcode.utils.WeaverConfig;

import java.io.File;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

// Runs on the computer before every APK build: ./gradlew :TeamCode:optimizeAutoPaths
// Arguments: <compiled classes dir> <output .properties> [model version file]
public final class OptimizeAutoPaths {
  private static final String AUTO_PACKAGE = "org.firstinspires.ftc.teamcode.auto";

  private OptimizeAutoPaths() {}

  static List<Future<RefinedPath>> runBatch(List<Callable<RefinedPath>> jobs, int workers) throws InterruptedException {
    System.out.printf("Optimizing %d routes with %d workers%n", jobs.size(), workers);
    ExecutorService pool = Executors.newFixedThreadPool(workers);
    try {
      return pool.invokeAll(jobs);
    } finally {
      pool.shutdown();
    }
  }

  static int workers() {
    return Math.max(1, Integer.getInteger("planner.workers", Math.min(4, Runtime.getRuntime().availableProcessors())));
  }

  private static String key(Pose start, Pose end, List<Zone> obstacles) {
    StringBuilder key = new StringBuilder();
    for (Pose pose : new Pose[] {start, end}) {
      key.append(pose.x()).append(',').append(pose.y()).append(',').append(pose.heading()).append('|');
    }
    key.append(WeaverConfig.PATH_CONFIG.getRobotWidth()).append('|')
      .append(WeaverConfig.PATH_CONFIG.getRobotHeight()).append('|').append(WeaverConfig.PATH_CONFIG.getClearance());
    for (Zone zone : obstacles) {
      key.append('|');
      if (zone instanceof CircleZone) {
        key.append(zone.getPosition().getX()).append(',').append(zone.getPosition().getY())
          .append('r').append(((CircleZone) zone).getRadius());
      } else if (zone instanceof PolygonZone) {
        for (Point point : ((PolygonZone) zone).getCorners()) {
          key.append(point.getX()).append(',').append(point.getY()).append(';');
        }
      } else {
        throw new IllegalArgumentException("Unsupported obstacle " + zone.getClass());
      }
    }
    return key.toString();
  }

  public static void beginPreview(Map<String, String> routes) {
    OptimizedPaths.beginBuild((start, end, obstacles) -> {
      String id = key(start, end, obstacles);
      String encoded = routes.get(id);
      if (encoded != null) {
        System.out.println("Reused route " + start + " -> " + end);
        return RefinedPath.decode(encoded);
      }
      RefinedPath route = PathRefiner.refine(start, end, obstacles);
      routes.put(id, route.encode());
      return route;
    });
  }

  public static void main(String[] args) throws Exception {
    long started = System.nanoTime();
    File classes = new File(args[0]);
    File output = new File(args[1]);
    File version = args.length > 2 ? new File(args[2]) : null;
    File cache = version == null ? null : new File(version.getParentFile(), "routes.properties");
    String model = version == null ? "" : new String(Files.readAllBytes(version.toPath()));
    Properties previous = new Properties();
    if (cache != null && cache.isFile()) {
      try (InputStream in = Files.newInputStream(cache.toPath())) {
        previous.load(in);
      }
      if (!model.equals(previous.getProperty("model"))) previous.clear();
    }
    System.out.printf("Optimizing auto paths in %s around %d obstacles, %d workers%n",
      AUTO_PACKAGE, WeaverConfig.FIELD_OBSTACLES.size(), workers());
    Map<String, Callable<RefinedPath>> missing = new LinkedHashMap<>();
    Properties current = new Properties();
    OptimizedPaths.beginBuild((start, end, obstacles) -> {
      String id = key(start, end, obstacles);
      String encoded = previous.getProperty(id);
      if (encoded != null) {
        current.setProperty(id, encoded);
        return RefinedPath.decode(encoded);
      }
      missing.put(id, () -> {
        if (!id.equals(key(start, end, obstacles))) {
          throw new IllegalStateException("Planner configuration or obstacles changed during discovery for " + id);
        }
        return PathRefiner.refine(start, end, obstacles);
      });
      return RefinedPath.line();
    });
    routines(classes);
    int reused = current.size();
    if (!missing.isEmpty()) {
      List<Future<RefinedPath>> results = runBatch(new ArrayList<>(missing.values()), workers());
      int index = 0;
      for (String id : missing.keySet()) current.setProperty(id, results.get(index++).get().encode());
      // Rebuild with real paths so rounded endpoints and fallback callbacks drive subsequent requests.
      OptimizedPaths.beginBuild((start, end, obstacles) -> {
        String id = key(start, end, obstacles);
        String encoded = current.getProperty(id);
        if (encoded != null) return RefinedPath.decode(encoded);
        System.out.println("Additional route after replay: " + start + " -> " + end);
        RefinedPath route = PathRefiner.refine(start, end, obstacles);
        current.setProperty(id, route.encode());
        return route;
      });
      routines(classes);
    }
    OptimizedPaths.save(output);
    int planned = current.size() - reused;
    if (cache != null) {
      current.setProperty("model", model);
      File temporary = File.createTempFile("routes", ".tmp", cache.getParentFile());
      try (OutputStream out = Files.newOutputStream(temporary.toPath())) {
        current.store(out, "Local route cache");
      }
      Files.move(temporary.toPath(), cache.toPath(), StandardCopyOption.REPLACE_EXISTING);
    }
    System.out.printf("Reused %d routes, planned %d in %.1f ms%n", reused, planned, (System.nanoTime() - started) / 1e6);
  }

  private static void routines(File classes) throws Exception {
    File autoDir = new File(classes, AUTO_PACKAGE.replace('.', '/'));
    for (File file : autoDir.listFiles((dir, name) -> name.endsWith(".class") && !name.contains("$"))) {
      Class<?> auto = Class.forName(AUTO_PACKAGE + "." + file.getName().replace(".class", ""));
      Method createRoutine;
      try {
        createRoutine = auto.getMethod("createRoutine", Follower.class);
      } catch (NoSuchMethodException e) {
        continue;
      }
      for (Robot.Alliance alliance : Robot.Alliance.values()) {
        System.out.println(auto.getSimpleName() + " " + alliance + ":");
        Robot.alliance = alliance;
        createRoutine.invoke(null, (Object) null);
      }
    }
  }
}
