package org.firstinspires.ftc.teamcode.auto.vis.sim;

import static com.pedropathing.api.Paths.curve;
import static com.pedropathing.api.Paths.line;
import static com.pedropathing.api.Paths.path;

import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;

import org.firstinspires.ftc.teamcode.auto.AutoBuilder;
import org.firstinspires.ftc.teamcode.auto.vis.ExportAutoPath;
import org.firstinspires.ftc.teamcode.utils.pedro.Constants;

import java.io.File;
import java.util.Arrays;
import java.util.List;

/**
 * Prints join and end speeds of the simulation for routines where the expected result is known.
 * With an argument, also exports each routine as a .pp and .sim.json into that directory.
 */
public final class SimCheck {
  private static final double JOIN_WINDOW = 0.3;

  private SimCheck() {}

  public static void main(String[] args) throws Exception {
    SimRobot robot = SimRobot.create(Constants.foresightConfig);
    Pose a = new Pose(0, 0, 0);
    Pose b = new Pose(48, 0, 0);
    Pose c = new Pose(96, 0, 0);
    Pose d = new Pose(96, 48, 0);

    System.out.printf("%-34s %8s %16s %10s %10s %10s%n",
        "scenario", "time s", "join speeds", "min +-0.3s", "end speed", "end err in");
    Pose bend = new Pose(70, 0, 0);
    check(robot, args, "join-straight", "path(a,b) straight, 2 x 48 in", a, path(seg(a, b), seg(b, c)));
    check(robot, args, "join-bend", "path(a,b) with 90 deg bend", a, path(seg(a, b), seg(b, c), seg(c, d)));
    check(robot, args, "join-curve", "path(a,b) curved + line", a, path(
        curve(a, new Pose(40, 30, 0), bend).linear(a, bend), seg(bend, c)));
    check(robot, args, "separate", "two separate paths", a, seg(a, b), seg(b, c));
    check(robot, args, "single-line", "one 96 in line (no join)", a, seg(a, c));
    checkFinalHold(robot, a, c);
  }

  private static void checkFinalHold(SimRobot robot, Pose start, Pose end) {
    PathSimulator simulator = new PathSimulator(robot);
    SimResult result = simulator.simulate(start, Arrays.asList(seg(start, end)));
    List<SimResult.Event> events = result.events();
    SimResult.Event finish = events.get(events.size() - 1);
    double pathEnd = events.get(events.size() - 2).time;
    double timeout = robot.config.timeoutConstraint.get() / 1000;
    double hold = finish.time - pathEnd;
    if (!result.warnings().isEmpty() || !events.get(events.size() - 2).type.equals("pathEnd")
        || !(finish.type.equals("done") || finish.type.equals("timeout"))
        || hold < 0 || hold > timeout + 3 * PathSimulator.CONTROL_DT
        || (finish.type.equals("timeout") && hold < timeout)) {
      throw new AssertionError("Unexpected final hold: " + finish.type + " after " + hold + " s, " + result.warnings());
    }
    double pause = timeout + 0.5;
    SimResult paused = simulator.simulate(start, Arrays.asList(seg(start, end)), Arrays.asList(0.0), pause);
    if (Math.abs(paused.duration() - pathEnd - pause) > PathSimulator.CONTROL_DT) {
      throw new AssertionError("Final hold must overlap the trailing pause, duration=" + paused.duration());
    }
    System.out.printf("Pedro %s after %.2f s of hold (timeout %.3f s)%n", finish.type, hold, timeout);
  }

  private static Path seg(Pose from, Pose to) {
    return line(from, to).linear(from, to);
  }

  private static void check(SimRobot robot, String[] args, String id, String name, Pose start,
                            Path... pathArray) throws Exception {
    List<Path> paths = Arrays.asList(pathArray);
    if (args.length > 0) {
      AutoBuilder auto = new AutoBuilder().startAt(start);
      for (Path path : paths) auto.then(auto.drive(path));
      ExportAutoPath.export(auto, new File(args[0], id + ".pp"));
    }
    SimResult result = new PathSimulator(robot).simulate(start, paths);
    StringBuilder joins = new StringBuilder();
    double minNearJoin = Double.POSITIVE_INFINITY;
    for (SimResult.Event event : result.events()) {
      boolean handoff = event.type.equals("pathStart") && event.time > 0;
      if (!event.type.equals("join") && !handoff) continue;
      if (joins.length() > 0) joins.append(" / ");
      joins.append(String.format("%.2f", event.speed));
      minNearJoin = Math.min(minNearJoin,
          result.minSpeedBetween(event.time - JOIN_WINDOW, event.time + JOIN_WINDOW));
    }
    System.out.printf("%-34s %8.2f %16s %10s %10.2f %10.2f%n", name, result.duration(),
        joins.length() == 0 ? "-" : joins,
        Double.isInfinite(minNearJoin) ? "-" : String.format("%.2f", minNearJoin),
        result.endSpeed(), result.endPositionError());
    for (String warning : result.warnings()) System.out.println("  warning: " + warning);
  }
}
