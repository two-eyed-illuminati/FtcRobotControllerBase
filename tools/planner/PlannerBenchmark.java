package org.firstinspires.ftc.teamcode.auto.utils;

import com.pedropathing.math.Pose;
import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.PolygonZone;
import com.skeletonarmy.marrow.zones.Zone;

import org.firstinspires.ftc.teamcode.auto.vis.sim.PathSimulator;
import org.firstinspires.ftc.teamcode.auto.vis.sim.SimRobot;
import org.firstinspires.ftc.teamcode.utils.WeaverConfig;
import org.firstinspires.ftc.teamcode.utils.pedro.Constants;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public final class PlannerBenchmark {
  private static Pose pose(double x, double y, double degrees) {
    return new Pose(x, y, Math.toRadians(degrees));
  }

  public static void main(String[] args) {
    Locale.setDefault(Locale.ROOT);
    if (args.length > 0) WeaverConfig.PATH_CONFIG.clearance(Double.parseDouble(args[0]));
    WeaverConfig.apply();
    if (WeaverConfig.FIELD_OBSTACLES.size() != 6) throw new IllegalStateException("Expected BioBuzz field");
    Pose right = pose(118.56, 94.57, 0);
    Pose bottom = pose(94.57, 23.04, 270);
    run("Blocked lane", right, bottom, true);
    run("Start to right", pose(110, 132, 270), right, false);
    run("Open flank", right, bottom, false);
    run("Reverse lane", bottom, right, true);
    run("Hive crossing", pose(22, 72, 0), pose(119, 72, 0), false);
    run("Diagonal", pose(24, 115, 270), pose(116, 26, 180), false);
    run("Center aisle", pose(71, 116, 270), pose(71, 22, 270), false);
    run("Left detour", pose(22, 98, 180), pose(69, 29, 270), false);
  }

  private static void run(String name, Pose start, Pose end, boolean blocked) {
    List<Zone> obstacles = new ArrayList<>(WeaverConfig.FIELD_OBSTACLES);
    if (blocked) {
      obstacles.add(new PolygonZone(new Point(120, 70), 24, 2));
      obstacles.add(new PolygonZone(new Point(68, 70), 2, 140));
    }
    System.out.println(name + " " + start + " -> " + end);
    for (boolean grid : new boolean[] {false, true}) {
      PathRefiner refiner = new PathRefiner(start, end, obstacles);
      long before = System.nanoTime();
      PathRefiner.Record best = grid ? refiner.optimizeGrid() : refiner.optimizeWeaver();
      double ms = (System.nanoTime() - before) / 1e6;
      String planner = grid ? "Pose A*" : "Weaver";
      report(name, planner, "Raw", refiner.raw, start, end, obstacles, ms, refiner.trials());
      report(name, planner, "Optimized", best, start, end, obstacles, ms, refiner.trials());
      if (refiner.raw != null && refiner.raw.valid() && (!best.valid() || best.score > refiner.raw.score + 1e-8)) {
        throw new AssertionError("Regression on " + name + " for " + planner);
      }
    }
  }

  private static void report(String name, String planner, String stage, PathRefiner.Record result, Pose start,
                             Pose end, List<Zone> obstacles, double ms, int trials) {
    if (result == null) {
      System.out.printf("RESULT,%s,%s,%s,no path,,,,%.1f,%d%n", name, planner, stage, ms, trials);
      return;
    }
    String encoded = result.path.encode();
    RefinedPath replay = RefinedPath.decode(encoded);
    if (!encoded.equals(replay.encode())) throw new AssertionError("Cache mismatch: " + name);
    PathSimulator sim = new PathSimulator(SimRobot.create(Constants.foresightConfig));
    double min = Double.POSITIVE_INFINITY;
    boolean outside = false;
    StringBuilder trace = new StringBuilder("TRACE");
    int index = 0;
    for (double[] row : sim.simulate(start, Collections.singletonList(replay.toPath(start, end, obstacles))).samples()) {
      if (index++ % 5 == 0) trace.append(String.format(",%.2f,%.2f,%.3f", row[1], row[2], row[3]));
      outside |= WeaverConfig.outsideField(row[1], row[2], row[3]);
      PolygonZone robot = new PolygonZone(new Point(row[1], row[2]), WeaverConfig.PATH_CONFIG.getRobotWidth(),
        WeaverConfig.PATH_CONFIG.getRobotHeight(), row[3]);
      for (Zone z : obstacles) min = Math.min(min, robot.distanceTo(z));
    }
    if (result.valid() && (outside || min < WeaverConfig.PATH_CONFIG.getClearance())) {
      throw new AssertionError("Replay failed: " + name);
    }
    String status = outside ? "wall" : min == 0 ? "collision" : !Double.isFinite(result.time) ? "miss"
      : result.valid() ? "pass" : min < WeaverConfig.PATH_CONFIG.getClearance() ? "buffer" : "plan";
    System.out.printf("RESULT,%s,%s,%s,%s,%.2f,%.3f,%.5f,%.1f,%d%n",
      name, planner, stage, status, result.time, min, result.score, ms, trials);
    System.out.println(trace);
  }
}
