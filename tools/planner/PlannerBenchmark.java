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
    long before = System.nanoTime();
    RefinedPath result = PathRefiner.refine(start, end, obstacles);
    double ms = (System.nanoTime() - before) / 1e6;
    if (result.kind == RefinedPath.Kind.FALLBACK || result.kind == RefinedPath.Kind.WEAVER) {
      throw new AssertionError("Expected standalone A* for " + name);
    }
    String encoded = result.encode();
    RefinedPath replay = RefinedPath.decode(encoded);
    if (!encoded.equals(replay.encode())) throw new AssertionError("Cache mismatch: " + name);
    PathSimulator sim = new PathSimulator(SimRobot.create(Constants.foresightConfig));
    double min = Double.POSITIVE_INFINITY;
    boolean outside = false;
    StringBuilder trace = new StringBuilder("TRACE");
    int index = 0;
    SimResult simulation = sim.simulate(start, Collections.singletonList(replay.toPath(start, end, obstacles)));
    for (double[] row : simulation.samples()) {
      if (index++ % 5 == 0) trace.append(String.format(",%.2f,%.2f,%.3f", row[1], row[2], row[3]));
      outside |= WeaverConfig.outsideField(row[1], row[2], row[3]);
      PolygonZone robot = new PolygonZone(new Point(row[1], row[2]), WeaverConfig.PATH_CONFIG.getRobotWidth(),
        WeaverConfig.PATH_CONFIG.getRobotHeight(), row[3]);
      for (Zone z : obstacles) min = Math.min(min, robot.distanceTo(z));
    }
    if (outside || min < WeaverConfig.PATH_CONFIG.getClearance() || !simulation.warnings().isEmpty()
        || simulation.endPositionError() > 1 || Math.abs(simulation.endHeadingError()) > Math.toRadians(2)) {
      throw new AssertionError("Replay failed: " + name + ", outside=" + outside + ", gap=" + min
        + ", warnings=" + simulation.warnings());
    }
    System.out.printf("RESULT,%s,Pose A*,%.1f,%.2f,%.3f,%.1f%n",
      name, WeaverConfig.PATH_CONFIG.getClearance(), simulation.duration(), min, ms);
    System.out.println(trace);
  }
}
