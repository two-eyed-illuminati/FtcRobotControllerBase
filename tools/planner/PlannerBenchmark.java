package org.firstinspires.ftc.teamcode.auto.utils;

import com.pedropathing.math.Pose;
import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.PolygonZone;
import com.skeletonarmy.marrow.zones.Zone;

import org.firstinspires.ftc.teamcode.auto.vis.sim.PathSimulator;
import org.firstinspires.ftc.teamcode.auto.vis.sim.SimRobot;
import org.firstinspires.ftc.teamcode.auto.vis.sim.SimResult;
import org.firstinspires.ftc.teamcode.utils.WeaverConfig;
import org.firstinspires.ftc.teamcode.utils.pedro.Constants;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Future;

public final class PlannerBenchmark {
  private static boolean fast;
  private static final List<Callable<RefinedPath>> jobs = new ArrayList<>();
  private static final List<Check> checks = new ArrayList<>();

  private interface Check {
    void verify(RefinedPath result);
  }

  private static Pose pose(double x, double y, double degrees) {
    return new Pose(x, y, Math.toRadians(degrees));
  }

  public static void main(String[] args) throws Exception {
    Locale.setDefault(Locale.ROOT);
    if (args.length > 0) WeaverConfig.PATH_CONFIG.clearance(Double.parseDouble(args[0]));
    fast = Arrays.asList(args).contains("fast");
    WeaverConfig.apply();
    if (WeaverConfig.FIELD_OBSTACLES.size() != 6) throw new IllegalStateException("Expected BioBuzz field");
    Pose right = pose(118.56, 94.57, 0);
    Pose bottom = pose(94.57, 23.04, 270);
    if (args.length > 1 && args[1].equals("flower")) {
      run("Hive flower", pose(100, 132, 270), bottom, true);
      benchmark();
      return;
    }
    run("Blocked lane", right, bottom, true);
    run("Start to right", pose(110, 132, 270), right, false);
    run("Open flank", right, bottom, false);
    run("Reverse lane", bottom, right, true);
    run("Hive crossing", pose(22, 72, 0), pose(119, 72, 0), false);
    run("Diagonal", pose(24, 115, 270), pose(116, 26, 180), false);
    run("Center aisle", pose(71, 116, 270), pose(71, 22, 270), false);
    run("Left detour", pose(22, 98, 180), pose(69, 29, 270), false);
    run("North sweep", pose(27, 114, 45), pose(111, 117, 315), false);
    run("West to center", pose(19, 77, 90), pose(70, 80, 0), false);
    run("South diagonal", pose(25, 27, 30), pose(112, 109, 240), false);
    run("Right to center", pose(121, 65, 0), pose(72, 45, 270), false);
    run("East shelf", pose(120, 34, 180), pose(87, 116, 90), true);
    run("Cross under", pose(117, 26, 0), pose(24, 23, 180), false);
    benchmark();
  }

  private static void benchmark() throws Exception {
    int workers = OptimizeAutoPaths.workers();
    long before = System.nanoTime();
    List<Future<RefinedPath>> results = OptimizeAutoPaths.runBatch(jobs, workers);
    System.out.printf("BATCH,%d,%d,%.1f%n", workers, jobs.size(), (System.nanoTime() - before) / 1e6);
    for (int i = 0; i < checks.size(); i++) checks.get(i).verify(results.get(i).get());
  }

  private static void run(String name, Pose start, Pose end, boolean blocked) {
    List<Zone> obstacles = new ArrayList<>(WeaverConfig.FIELD_OBSTACLES);
    if (blocked) {
      obstacles.add(name.equals("Hive flower")
        ? new PolygonZone(new Point(80, 70), 12, 2)
        : new PolygonZone(new Point(120, 70), 24, 2));
      obstacles.add(new PolygonZone(new Point(68, 70), 2, 140));
    }
    double[] elapsed = new double[1];
    jobs.add(() -> {
      long before = System.nanoTime();
      RefinedPath result = fast ? PathRefiner.refineFast(start, end, obstacles) : PathRefiner.refine(start, end, obstacles);
      elapsed[0] = (System.nanoTime() - before) / 1e6;
      return result;
    });
    checks.add(result -> verify(name, start, end, obstacles, result, elapsed[0]));
  }

  private static void verify(String name, Pose start, Pose end, List<Zone> obstacles, RefinedPath result, double ms) {
    System.out.println(name + " " + start + " -> " + end);
    if (result.kind == RefinedPath.Kind.FALLBACK || result.kind == RefinedPath.Kind.WEAVER) {
      throw new AssertionError("Expected standalone A* for " + name);
    }
    String encoded = result.encode();
    RefinedPath replay = RefinedPath.decode(encoded);
    if (!encoded.equals(replay.encode())) throw new AssertionError("Cache mismatch: " + name);
    PathSimulator sim = new PathSimulator(SimRobot.create(Constants.foresightConfig));
    SimResult playback = sim.simulate(start, Collections.singletonList(replay.toPath(start, end, obstacles)));
    if (!playback.warnings().isEmpty() || playback.endPositionError() > 1
        || playback.endHeadingError() > Math.toRadians(2)) {
      throw new AssertionError("Pedro finish failed: " + name + ", error=" + playback.endPositionError()
        + ", heading=" + Math.toDegrees(playback.endHeadingError()) + ", warnings=" + playback.warnings());
    }
    double min = Double.POSITIVE_INFINITY;
    boolean outside = false;
    StringBuilder trace = new StringBuilder("TRACE");
    int index = 0;
    SimResult simulation = sim.simulateThroughSettling(start, replay.toPath(start, end, obstacles));
    double arrival = 0;
    for (double[] row : simulation.samples()) {
      if (Math.hypot(row[1] - end.x(), row[2] - end.y()) > 1
          || Math.abs(RefinedPath.wrapAngle(row[3] - end.heading())) > Math.toRadians(2)) {
        arrival = row[0] + PathSimulator.CONTROL_DT;
      }
      if (index++ % 5 == 0) trace.append(String.format(",%.2f,%.2f,%.3f", row[1], row[2], row[3]));
      outside |= WeaverConfig.outsideField(row[1], row[2], row[3]);
      PolygonZone robot = new PolygonZone(new Point(row[1], row[2]), WeaverConfig.PATH_CONFIG.getRobotWidth(),
        WeaverConfig.PATH_CONFIG.getRobotHeight(), row[3]);
      for (Zone z : obstacles) min = Math.min(min, robot.distanceTo(z));
    }
    SimResult.Event completion = simulation.events().get(simulation.events().size() - 2);
    if ((!completion.type.equals("done") && !completion.type.equals("timeout"))
        || completion.time != playback.duration() || arrival > completion.time + 1e-8) {
      throw new AssertionError("Finish mismatch: " + name + ", arrival=" + arrival
        + ", planner=" + completion.time + ", playback=" + playback.duration());
    }
    if (outside || min < WeaverConfig.PATH_CONFIG.getClearance() || !simulation.warnings().isEmpty()
        || simulation.endPositionError() > 1 || Math.abs(simulation.endHeadingError()) > Math.toRadians(2)) {
      throw new AssertionError("Replay failed: " + name + ", outside=" + outside + ", gap=" + min
        + ", warnings=" + simulation.warnings());
    }
    System.out.printf("RESULT,%s,Pose A*,%.1f,%.2f,%.3f,%.1f%n",
      name, WeaverConfig.PATH_CONFIG.getClearance(), playback.duration(), min, ms);
    System.out.printf("ARRIVAL,%.2f%n", arrival);
    System.out.println(trace);
  }
}
