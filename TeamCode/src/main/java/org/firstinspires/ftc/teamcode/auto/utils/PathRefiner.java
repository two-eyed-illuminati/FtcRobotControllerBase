package org.firstinspires.ftc.teamcode.auto.utils;

import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.pedropathing.paths.PathSegment;
import com.skeletonarmy.marrow.zones.Zone;

import org.firstinspires.ftc.teamcode.auto.vis.sim.PathSimulator;
import org.firstinspires.ftc.teamcode.auto.vis.sim.SimRobot;
import org.firstinspires.ftc.teamcode.auto.vis.sim.SimResult;
import org.firstinspires.ftc.teamcode.utils.WeaverConfig;
import org.firstinspires.ftc.teamcode.utils.pedro.Constants;

import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Build-time refinement of a single pose A* route.
 * Use stable arrival to guide the local heading search, then rank all valid paths
 * by Pedro completion time. Both the planned curve and simulated motion must clear obstacles.
 */
public final class PathRefiner {
  private static final int GEOMETRY_TRIALS = 100;
  private static final int FAST_GEOMETRY_TRIALS = 30;
  private static final int TRIAL_LIMIT = 200;
  private static final double[] COARSE_STEP_SCALES = {1, 0.5};
  private static final double FINE_STEP_SCALE = 0.25;
  private static final double SHIFT_LIMIT = 6;
  private static final double ROTATION_COST = 0.01;
  private static final double GOAL_RADIUS = 1;
  private static final double HEADING_TOLERANCE = Math.toRadians(2);
  private final double clearance = WeaverConfig.PATH_CONFIG.getClearance();
  private static final double PLAN_SPACING = 0.2;

  private static final class Settings {
    int curve;
    boolean followTangent;
    boolean reverse;
    double turn;
    double turnStart;
    double turnEnd;
    double freeze = 1;
    double[] offsets = new double[4];
    double[] shifts;

    Settings copy() {
      Settings copy = new Settings();
      copy.curve = curve;
      copy.followTangent = followTangent;
      copy.reverse = reverse;
      copy.turn = turn;
      copy.turnStart = turnStart;
      copy.turnEnd = turnEnd;
      copy.freeze = freeze;
      copy.offsets = offsets.clone();
      copy.shifts = shifts.clone();
      return copy;
    }

    String key() {
      boolean turning = followTangent || turn != 0;
      return String.format(Locale.ROOT, "%d %b %b %.6f %.6f %.6f %.6f %s %s", curve, followTangent, reverse,
        turn, turning ? turnStart : 0, turning ? turnEnd : 0, freeze, Arrays.toString(offsets), Arrays.toString(shifts));
    }
  }

  private static final class Record {
    final RefinedPath path;
    final double score;
    final double time;
    final boolean keepsBuffer;

    boolean valid() {
      return keepsBuffer && Double.isFinite(time);
    }

    Record(RefinedPath path, double score, double time, boolean keepsBuffer) {
      this.path = path;
      this.score = score;
      this.time = time;
      this.keepsBuffer = keepsBuffer;
    }
  }

  private final Pose start;
  private final Pose end;
  private final List<Zone> obstacles;
  private final ObstacleBounds[] bounds;
  private final double width = WeaverConfig.PATH_CONFIG.getRobotWidth();
  private final double height = WeaverConfig.PATH_CONFIG.getRobotHeight();
  private final double radius = Math.hypot(width, height) / 2;
  private double checkedX, checkedY, checkedHeading, spare;
  private final PathSimulator simulator = new PathSimulator(SimRobot.create(Constants.foresightConfig));
  private final Set<String> visited = new HashSet<>();
  private double[][][] curves;
  private Record best;
  private Settings center;
  private double centerScore = Double.POSITIVE_INFINITY;
  private String bestChange = "Grid headings";
  private int tried;

  private PathRefiner(Pose start, Pose end, List<Zone> obstacles) {
    this.start = start;
    this.end = end;
    this.obstacles = obstacles;
    bounds = ObstacleBounds.prepare(obstacles);
  }

  public static RefinedPath refine(Pose start, Pose end, List<Zone> obstacles) {
    return refine(start, end, obstacles, GEOMETRY_TRIALS);
  }

  public static RefinedPath refineFast(Pose start, Pose end, List<Zone> obstacles) {
    return refine(start, end, obstacles, FAST_GEOMETRY_TRIALS);
  }

  private static RefinedPath refine(Pose start, Pose end, List<Zone> obstacles, int geometryTrials) {
    if (Math.hypot(end.x() - start.x(), end.y() - start.y()) <= GOAL_RADIUS) {
      System.out.println("  " + start + " -> " + end + ": already at the goal, driving a line");
      return RefinedPath.line();
    }
    System.out.printf(Locale.ROOT, "  %s -> %s: Pose A*, clearance %.2f, up to %d heading/fit + %d geometry trials%n",
      start, end, WeaverConfig.PATH_CONFIG.getClearance(), TRIAL_LIMIT, geometryTrials);
    PathRefiner planner = new PathRefiner(start, end, obstacles);
    try {
      planner.searchGrid(geometryTrials);
    } catch (IllegalArgumentException error) {
      System.out.println("  Pose A* rejected the geometry: " + error.getMessage());
    }
    if (planner.best != null && planner.best.valid()) return planner.best.path;
    System.out.println("  WARNING: no valid A* path, falling back to default Weaver");
    return RefinedPath.fallback();
  }

  private void searchGrid(int geometryTrials) {
    PoseAStar planner = new PoseAStar(end, bounds);
    List<Pose> route = planner.search(start);
    if (route.isEmpty()) {
      System.out.println("  Pose A*: no buffered grid route");
      return;
    }
    RefinedPath seed = planner.fit(route, 1.5, 6);
    Record raw = measure(seed);
    best = raw;
    RefinedPath alternate = planner.fit(route, 2, 3);
    curves = new double[][][] {seed.legs, alternate.legs};
    search();
    if (tried < TRIAL_LIMIT) exploreFits(planner, route);
    tryCubicBends();
    int before = tried;
    if (best.valid() && best.path.kind == RefinedPath.Kind.REFINED) {
      new CurveSearch(best.path.legs, geometryTrials).search();
    }
    System.out.printf(Locale.ROOT, "  Geometry: %d trials, %d segments%n", tried - before, best.path.legs.length);
    System.out.printf(Locale.ROOT, "  Pose A*: %.2f s -> %.2f s (%s, %d trials, valid=%b)%n",
      raw.time, best.time, bestChange, tried, best.valid());
  }

  private void exploreFits(PoseAStar planner, List<Pose> route) {
    double[][] wide = planner.fit(route, 1, 18).legs;
    double[][] tight = planner.fit(route, 0, 10).legs;
    curves = new double[][][] {curves[0], curves[1], wide, tight};
    double turn = wrapAngle(end.heading() - start.heading());
    Settings original = center;
    for (int i = 0; i < curves.length; i++) {
      if (i > 1 && Arrays.deepEquals(curves[i], curves[0])) continue;
      Settings trial = new Settings();
      trial.curve = i;
      trial.shifts = flat(i);
      trial.turn = turn;
      for (double[] range : new double[][] {{0, 0}, {0, 0.3}, {0.25, 0.75}, {0.45, 0.9}, {0.65, 1}, {0.8, 0.95}}) {
        trial.turnStart = range[0];
        trial.turnEnd = range[1];
        test(trial.copy(), "Timing fit " + i);
        if (turn == 0) break;
      }
      if (original != null) {
        Settings transfer = original.copy();
        transfer.curve = i;
        transfer.shifts = flat(i);
        test(transfer, "Transfer fit " + i);
      }
      for (boolean reverse : new boolean[] {false, true}) {
        Settings tangent = new Settings();
        tangent.curve = i;
        tangent.shifts = flat(i);
        tangent.followTangent = true;
        tangent.reverse = reverse;
        tangent.turnEnd = 0.25;
        tangent.freeze = 0.8;
        test(tangent, "Tangent fit " + i);
      }
    }
    if (center != null && !center.followTangent && turn != 0) {
      Settings base = center.copy();
      for (double start : new double[] {0, 0.15, 0.3, 0.45, 0.55, 0.65, 0.75}) {
        for (double duration : new double[] {0.15, 0.3, 0.5}) {
          Settings trial = base.copy();
          trial.turn = turn;
          trial.turnStart = start;
          trial.turnEnd = Math.min(1, start + duration);
          test(trial, "Turn window");
        }
      }
    }
    if (center != null && center != original) {
      stepAround(0.5);
      stepAround(0.25);
    }
  }

  private void tryCubicBends() {
    if (center == null || tried >= TRIAL_LIMIT) return;
    Settings original = center.copy();
    double[][] source = shiftedGeometry(curves[original.curve], original.shifts);
    if (source.length == 1) return;
    int index = curves.length;
    curves = Arrays.copyOf(curves, index + 4);
    for (double handle : new double[] {0.35, 0.5, 0.8, 0.95}) {
      double[][] legs = source.clone();
      for (int i = 0; i < source.length; i++) {
        double[] q = source[i];
        if (q.length != 6) continue;
        legs[i] = new double[] {q[0], q[1],
          q[0] + handle * (q[2] - q[0]), q[1] + handle * (q[3] - q[1]),
          q[4] + handle * (q[2] - q[4]), q[5] + handle * (q[3] - q[5]), q[4], q[5]};
      }
      curves[index] = legs;
      Settings candidate = original.copy();
      candidate.curve = index++;
      candidate.shifts = flat(candidate.curve);
      test(candidate, "Cubic bend " + handle);
    }
  }

  private void search() {
    Settings tangent = new Settings();
    tangent.followTangent = true;
    tangent.shifts = flat(0);
    Settings fixed = tangent.copy();
    fixed.followTangent = false;
    double seedTurn = wrapAngle(end.heading() - start.heading());
    if (Math.abs(seedTurn) <= 0.05) seedTurn = 0;

    test(tangent, "Default heading");
    Settings hold = fixed.copy();
    hold.turnEnd = 1;
    test(hold, "Hold, then turn at goal");
    for (boolean reverse : new boolean[] {false, true}) {
      for (double turnEnd : new double[] {0.15, 0.35}) {
        Settings trial = tangent.copy();
        trial.reverse = reverse;
        trial.turnEnd = turnEnd;
        test(trial, "Turn to tangent while driving");
      }
    }
    for (double turnEnd : new double[] {0, 0.15, 0.5}) {
      Settings trial = fixed.copy();
      trial.turn = seedTurn;
      trial.turnEnd = turnEnd;
      test(trial, turnEnd > 0 ? "Turn while driving" : "Turn, then drive");
    }
    Settings late = fixed.copy();
    late.turn = seedTurn;
    late.turnStart = 0.5;
    late.turnEnd = 1;
    test(late, "Drive, then turn");
    Settings finish = late.copy();
    finish.turnStart = 0.85;
    test(finish, "Turn near the endpoint");

    Settings free = fixed.copy();
    free.curve = 1;
    free.shifts = flat(1);
    for (double[] window : new double[][] {{0, 0}, {0, 0.15}, {0, 0.5}, {0, 1}, {0.5, 1}}) {
      Settings trial = free.copy();
      trial.turn = seedTurn;
      trial.turnStart = window[0];
      trial.turnEnd = window[1];
      test(trial, String.format(Locale.ROOT, "Alternate fit, turn %.0f-%.0f%%", 100 * window[0], 100 * window[1]));
    }
    for (boolean reverse : new boolean[] {false, true}) {
      Settings trial = free.copy();
      trial.followTangent = true;
      trial.reverse = reverse;
      trial.freeze = 0.7;
      test(trial, "Alternate fit, tangent then turn");
    }
    if (center == null) center = hold.copy();

    for (double scale : COARSE_STEP_SCALES) stepAround(scale);
    double before;
    do {
      before = centerScore;
      stepAround(FINE_STEP_SCALE);
    } while (centerScore < before - 1e-8 && tried < TRIAL_LIMIT);
  }

  private void stepAround(double scale) {
    for (int sign : new int[] {-1, 1}) {
      Settings freeze = center.copy();
      freeze.freeze = clamp(center.freeze + sign * 0.15 * scale, 0.3, 1);
      test(freeze, "Freeze heading earlier/later");
      Settings turnStart = center.copy();
      turnStart.turnStart = clamp(center.turnStart + sign * 0.1 * scale, 0, center.turnEnd);
      test(turnStart, "Adjust turn start");
      Settings turnEnd = center.copy();
      turnEnd.turnEnd = clamp(center.turnEnd + sign * 0.15 * scale, center.turnStart, 1);
      test(turnEnd, "Adjust turn finish");
    }
    for (int i = 1; center.followTangent && i < center.offsets.length; i++) {
      for (int sign : new int[] {-1, 1}) {
        Settings trial = center.copy();
        trial.offsets[i] = clamp(trial.offsets[i] + sign * 0.35 * scale, -Math.PI, Math.PI);
        test(trial, "Heading point " + i);
      }
    }
    for (int i = 0; i < center.shifts.length && tried < TRIAL_LIMIT; i++) {
      for (int sign : new int[] {-1, 1}) {
        Settings trial = center.copy();
        trial.shifts[i] = clamp(trial.shifts[i] + sign * 3 * scale, -SHIFT_LIMIT, SHIFT_LIMIT);
        test(trial, curves[center.curve].length == 1 ? "Bend curve" : "Shift join " + (i + 1));
      }
    }
  }

  private void test(Settings settings, String change) {
    if (tried >= TRIAL_LIMIT || !visited.add(settings.key())) return;
    tried++;
    Record record;
    try {
      record = measure(new RefinedPath(RefinedPath.Kind.REFINED, settings.reverse, settings.followTangent,
        settings.turn, settings.turnStart, settings.turnEnd, settings.freeze, settings.offsets.clone(),
        shiftedGeometry(curves[settings.curve], settings.shifts)));
    } catch (IllegalArgumentException error) {
      System.out.println("  Skipping " + change + ": " + error.getMessage());
      return;
    }
    if (record.keepsBuffer && record.score < centerScore - 1e-8) {
      center = settings;
      centerScore = record.score;
    }
    consider(record, change);
  }

  private void consider(Record record, String change) {
    if (record.valid() && (!best.valid() || record.time < best.time
        || (record.time == best.time && record.score < best.score - 1e-8))) {
      best = record;
      bestChange = change;
    }
  }

  private Record measure(RefinedPath refined) {
    return measure(refined.encode());
  }

  private Record measure(String encoded) {
    // Check the rounded geometry the hub receives, including tight clearances.
    RefinedPath refined = RefinedPath.decode(encoded);
    Path path = refined.toPath(start, end, obstacles);
    SimResult simulation = simulator.simulateThroughSettling(start, path);
    List<double[]> trace = simulation.samples();

    int lastOutside = -1;
    for (int i = 0; i < trace.size(); i++) {
      if (!arrived(trace.get(i))) lastOutside = i;
    }
    double time = simulation.warnings().isEmpty() && lastOutside < trace.size() - 1
      ? trace.get(lastOutside + 1)[0] : Double.POSITIVE_INFINITY;

    double finish = Double.POSITIVE_INFINITY;
    for (SimResult.Event event : simulation.events()) {
      if (event.type.equals("done") || event.type.equals("timeout")) finish = event.time;
    }
    // A hold timeout can occur far from the target. Require stable arrival by completion.
    if (time > finish || simulation.endPositionError() > GOAL_RADIUS
        || simulation.endHeadingError() > HEADING_TOLERANCE) finish = Double.POSITIVE_INFINITY;
    double rotation = 0;
    for (int i = 1; i < trace.size() && trace.get(i - 1)[0] < time; i++) {
      rotation += Math.abs(wrapAngle(trace.get(i)[3] - trace.get(i - 1)[3]));
    }
    double score = time + ROTATION_COST * rotation;
    // Skip expensive footprint checks only when neither search can use this trial.
    if (!Double.isFinite(score) || (best != null && best.valid() && finish > best.time && score >= centerScore)) {
      return new Record(refined, score, finish, false);
    }
    boolean keepsBuffer = !trace.isEmpty();
    for (int i = 0; keepsBuffer && i < trace.size(); i++) {
      keepsBuffer = clear(trace.get(i)[1], trace.get(i)[2], trace.get(i)[3], clearance);
    }
    for (int s = 0; keepsBuffer && s < path.getSegments().size(); s++) {
      PathSegment segment = path.getSegments().get(s);
      int steps = Math.max(32, (int) Math.ceil(segment.curve.length() / PLAN_SPACING));
      for (int i = 0; keepsBuffer && i <= steps; i++) {
        Pose point = segment.get((double) i / steps);
        keepsBuffer = clear(point.x(), point.y(), point.heading(), clearance);
      }
    }

    return new Record(refined, score, finish, keepsBuffer);
  }

  private final class CurveSearch {
    private final double[][] source;
    private final int limit;

    CurveSearch(double[][] source, int budget) {
      this.source = source;
      limit = tried + budget;
    }

    void search() {
      tryStraightMiddle();
      for (int i = 0; i + 1 < source.length && tried < limit; i++) {
        double[] a = source[i], b = source[i + 1];
        int last = b.length - 2;
        double[][] merged = new double[source.length - 1][];
        System.arraycopy(source, 0, merged, 0, i);
        System.arraycopy(source, i + 2, merged, i + 1, source.length - i - 2);
        merged[i] = new double[] {a[0], a[1], a[2], a[3], b[last - 2], b[last - 1], b[last], b[last + 1]};
        tryShape(merged, "Merge bends");
        merged[i] = new double[] {a[0], a[1], b[last], b[last + 1]};
        tryShape(merged, "Remove bend");
      }
      for (double step : new double[] {5, 2, 0.75}) {
        for (int i = 0; i < best.path.legs.length && tried < limit; i++) {
          for (int side : new int[] {0, 1}) {
            for (int sign : new int[] {-1, 1}) {
              moveJoin(i, side, sign * step);
              bend(i, side, sign * step, false);
              bend(i, side, sign * step, true);
            }
          }
        }
      }
    }

    // Replace both approaches to a long, nearly axis-aligned straight with tangent cubics.
    private void tryStraightMiddle() {
      for (int i = 1; i + 1 < source.length && tried < limit; i++) {
        double[] line = source[i];
        if (line.length != 4) continue;
        boolean vertical = Math.abs(line[3] - line[1]) > Math.abs(line[2] - line[0]);
        int u = vertical ? 1 : 0, v = 1 - u;
        double length = line[u + 2] - line[u];
        if (Math.abs(length) < 18 || Math.abs(line[v + 2] - line[v]) > 0.15 * Math.abs(length)) continue;
        double[] from = {start.x(), start.y()}, to = {end.x(), end.y()};
        for (double shift : new double[] {0, -1.5, 1.5, -3, 3}) {
          double cross = (line[v] + line[v + 2]) / 2 + shift;
          for (double entry : new double[] {0.75, 1}) {
            for (double exit : new double[] {0.65, 1}) {
              double[] a = from.clone(), b = to.clone();
              a[u] += entry * (line[u] - from[u]);
              b[u] += exit * (line[u + 2] - to[u]);
              a[v] = b[v] = cross;
              if ((b[u] - a[u]) * length <= 0) continue;
              tryShape(new double[][] {approach(from, a, u, false),
                {a[0], a[1], b[0], b[1]}, approach(to, b, u, true)}, "Straight middle");
            }
          }
        }
      }
    }

    private double[] approach(double[] end, double[] join, int axis, boolean reverse) {
      double[] handle = end.clone(), tangent = join.clone();
      handle[axis] += (join[axis] - end[axis]) * 0.3;
      handle[1 - axis] += (join[1 - axis] - end[1 - axis]) * 0.65;
      tangent[axis] += (end[axis] - join[axis]) * 0.25;
      return reverse
        ? new double[] {join[0], join[1], tangent[0], tangent[1], handle[0], handle[1], end[0], end[1]}
        : new double[] {end[0], end[1], handle[0], handle[1], tangent[0], tangent[1], join[0], join[1]};
    }

    private void moveJoin(int i, int side, double step) {
      double[][] legs = best.path.legs.clone();
      int neighbor = i + (side == 0 ? -1 : 1);
      if (legs[i].length != 4 || neighbor < 0 || neighbor >= legs.length) return;
      double[] line = legs[i] = legs[i].clone();
      double[] curve = legs[neighbor] = legs[neighbor].clone();
      double length = Math.hypot(line[2] - line[0], line[3] - line[1]);
      if (length < Math.abs(step) + 1) return;
      for (int axis = 0; axis < 2; axis++) {
        double shift = step * (line[2 + axis] - line[axis]) / length;
        line[2 * side + axis] += shift;
        int join = (side == 0 ? curve.length - 2 : 0) + axis;
        curve[join] += shift;
        if (curve.length > 4) curve[join + (side == 0 ? -2 : 2)] += shift;
      }
      tryShape(legs, "Slide join");
    }

    private void bend(int i, int side, double step, boolean sideways) {
      double[][] legs = best.path.legs.clone();
      if (legs[i].length == 4) return;
      double[] curve = legs[i] = legs[i].clone();
      int end = side == 0 ? 0 : curve.length - 2;
      int handle = end + (side == 0 ? 2 : -2);
      double x = curve[handle] - curve[end], y = curve[handle + 1] - curve[end + 1];
      double length = Math.hypot(x, y);
      if (length < 0.1 || (!sideways && length + step < 0.5)) return;
      curve[handle] += step * (sideways ? -y : x) / length;
      curve[handle + 1] += step * (sideways ? x : y) / length;
      tryShape(legs, sideways ? "Bend handle" : "Scale tangent");
    }

    private void tryShape(double[][] legs, String change) {
      if (tried >= limit) return;
      RefinedPath base = best.path;
      RefinedPath trial = new RefinedPath(base.kind, base.reverse, base.followTangent, base.turn,
        base.turnStart, base.turnEnd, base.freeze, base.offsets, legs);
      String encoded = trial.encode();
      if (!visited.add(encoded)) return;
      tried++;
      try {
        consider(measure(encoded), change);
      } catch (IllegalArgumentException error) {
        System.out.println("  Skipping " + change + ": " + error.getMessage());
      }
    }
  }

  private boolean arrived(double[] sample) {
    return Math.hypot(sample[1] - end.x(), sample[2] - end.y()) <= GOAL_RADIUS
      && Math.abs(wrapAngle(sample[3] - end.heading())) <= HEADING_TOLERANCE;
  }

  /** True when the robot footprint is inside the field and more than {@code clearance} from every obstacle. */
  private boolean clear(double x, double y, double heading, double clearance) {
    if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(heading)) return false;
    if (WeaverConfig.outsideField(x, y, heading)) return false;
    if (bounds.length == 0) return true;
    // Translation plus corner travel bounds the displacement of the whole footprint.
    double travel = Math.abs(x - checkedX) + Math.abs(y - checkedY) + radius * Math.abs(heading - checkedHeading);
    if (travel < spare) return true;
    double distance = ObstacleBounds.distance(bounds, x, y, heading, width, height, clearance + 4, clearance);
    checkedX = x;
    checkedY = y;
    checkedHeading = heading;
    spare = distance - clearance - 1e-9;
    return clearance == 0 ? distance > 0 : distance >= clearance;
  }

  private double[] flat(int curve) {
    return new double[Math.max(1, curves[curve].length - 1)];
  }

  /** Moves the joins between legs (or bends a single leg) sideways by {@code shifts} inches. */
  private static double[][] shiftedGeometry(double[][] controls, double[] shifts) {
    double[][] legs = new double[controls.length][];
    for (int i = 0; i < controls.length; i++) legs[i] = controls[i].clone();
    boolean shifted = false;
    for (double shift : shifts) shifted |= shift != 0;
    if (!shifted) return legs;

    if (legs.length == 1) {
      double[] leg = legs[0];
      double x = leg[0], y = leg[1], dx = leg[leg.length - 2] - x, dy = leg[leg.length - 1] - y;
      double length = Math.hypot(dx, dy);
      if (leg.length == 4) {
        leg = new double[] {x, y, x + dx / 3, y + dy / 3, x + 2 * dx / 3, y + 2 * dy / 3, x + dx, y + dy};
        legs[0] = leg;
      }
      for (int p : new int[] {2, 4}) {
        leg[p] += -dy * shifts[0] / length;
        leg[p + 1] += dx * shifts[0] / length;
      }
      return legs;
    }
    for (int i = 0; i < shifts.length; i++) {
      if (shifts[i] == 0) continue;
      double[] prior = legs[i], next = legs[i + 1], edge = controls[i];
      int join = edge.length - 2;
      double angle = Math.atan2(edge[join + 1] - edge[join - 1], edge[join] - edge[join - 2]);
      double moveX = -Math.sin(angle) * shifts[i], moveY = Math.cos(angle) * shifts[i];
      prior[join] += moveX;
      prior[join + 1] += moveY;
      next[0] += moveX;
      next[1] += moveY;
      if (prior.length > 4) {
        prior[join - 2] += moveX;
        prior[join - 1] += moveY;
      }
      if (next.length > 4) {
        next[2] += moveX;
        next[3] += moveY;
      }
    }
    return legs;
  }

  private static double wrapAngle(double angle) {
    return RefinedPath.wrapAngle(angle);
  }

  private static double clamp(double value, double min, double max) {
    return Math.max(min, Math.min(max, value));
  }
}
