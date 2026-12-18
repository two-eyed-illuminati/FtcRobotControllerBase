package org.firstinspires.ftc.teamcode.auto.utils;

import com.pedropathing.math.Pose;

import org.firstinspires.ftc.teamcode.utils.WeaverConfig;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Build-time holonomic search. Grid coordinates are inches, headings are 15-degree bins. */
final class PoseAStar {
  private static final int SIDE = (int) WeaverConfig.FIELD_SIZE + 1;
  private static final int BINS = 24;
  private static final double STEP = 2 * Math.PI / BINS;
  private static final double TURN_COST = 10; // Equivalent inches of travel per radian
  private static final double WIDTH = WeaverConfig.PATH_CONFIG.getRobotWidth();
  private static final double HEIGHT = WeaverConfig.PATH_CONFIG.getRobotHeight();
  private static final double RADIUS = Math.hypot(WIDTH, HEIGHT) / 2;
  private final ObstacleBounds[] obstacles;
  private final double clearance = WeaverConfig.PATH_CONFIG.getClearance();
  private final double[] margins = new double[SIDE * SIDE * (WIDTH == HEIGHT ? BINS / 4 : BINS / 2)];
  private final Node[] reached = new Node[SIDE * SIDE * BINS];
  private final PriorityQueue<Node> queue = new PriorityQueue<>(Comparator.comparingDouble(n -> n.priority));
  private final Pose end;

  private static final class Node {
    final Pose pose;
    final int bin;
    final Node parent;
    final double cost;
    final double priority;
    final double gap;

    Node(Pose pose, int bin, Node parent, double cost, double priority, double gap) {
      this.pose = pose;
      this.bin = bin;
      this.parent = parent;
      this.cost = cost;
      this.priority = priority;
      this.gap = gap;
    }
  }

  PoseAStar(Pose end, ObstacleBounds[] obstacles) {
    this.end = end;
    this.obstacles = obstacles;
    Arrays.fill(margins, Double.NaN);
  }

  private double margin(Pose p) {
    return margin(p, Double.POSITIVE_INFINITY);
  }

  private double margin(Pose p, double limit) {
    double cos = Math.abs(Math.cos(p.heading())), sin = Math.abs(Math.sin(p.heading()));
    double gap = Math.min(Math.min(p.x(), WeaverConfig.FIELD_SIZE - p.x()) - (WIDTH * cos + HEIGHT * sin) / 2,
      Math.min(p.y(), WeaverConfig.FIELD_SIZE - p.y()) - (HEIGHT * cos + WIDTH * sin) / 2);
    if (gap < 0 || obstacles.length == 0) return gap;
    double buffer = Math.max(1e-8, clearance);
    return Math.min(gap, ObstacleBounds.distance(obstacles, p.x(), p.y(), p.heading(), WIDTH, HEIGHT,
      Math.min(limit, gap) + buffer, buffer) - buffer);
  }

  private static double distance(Pose a, Pose b) {
    return Math.hypot(b.x() - a.x(), b.y() - a.y());
  }

  private static double turn(Pose a, Pose b) {
    return RefinedPath.wrapAngle(b.heading() - a.heading());
  }

  private static Pose interpolate(Pose a, Pose b, double t) {
    return new Pose(a.x() + t * (b.x() - a.x()), a.y() + t * (b.y() - a.y()), a.heading() + t * turn(a, b));
  }

  private boolean connects(Pose a, Pose b, double pad) {
    int steps = (int) Math.ceil((distance(a, b) + RADIUS * Math.abs(turn(a, b))) / 0.25);
    for (int i = 1; i < steps;) {
      double spare = margin(interpolate(a, b, (double) i / steps), 4) - pad;
      if (spare < 0) return false;
      // Each sample moves every footprint point by at most a quarter inch.
      i += Math.max(1, (int) (spare / 0.25));
    }
    return true;
  }

  private static int index(int x, int y, int bin) {
    return (bin * SIDE + y) * SIDE + x;
  }

  private void visit(Node from, int x, int y, int bin) {
    if (x < 0 || y < 0 || x >= SIDE || y >= SIDE) return;
    bin = Math.floorMod(bin, BINS);
    int id = index(x, y, bin);
    Pose pose = new Pose(x, y, bin * STEP);
    double travel = distance(from.pose, pose);
    double rotation = Math.abs(turn(from.pose, pose));
    double cost = from.cost + travel + TURN_COST * rotation;
    if (reached[id] != null && reached[id].cost <= cost) return;
    // The rectangle repeats every half turn, or every quarter turn for a square.
    int cell = id % margins.length;
    if (Double.isNaN(margins[cell])) margins[cell] = margin(pose, 4);
    double gap = margins[cell];
    if (gap < 0) return;
    double penalty = Math.max(0, 4 - gap);
    cost += penalty * (travel + rotation);
    if (reached[id] != null && reached[id].cost <= cost) return;
    // Each endpoint covers the part of the edge within its clearance margin.
    if (gap + from.gap <= travel + RADIUS * rotation + 1e-9 && !connects(from.pose, pose, 0)) return;
    double estimate = distance(pose, end) + TURN_COST * Math.abs(turn(pose, end));
    reached[id] = new Node(pose, bin, from, cost, cost + estimate, gap);
    queue.add(reached[id]);
  }

  List<Pose> search(Pose start) {
    double startGap = margin(start);
    if (startGap < 0 || margin(end) < 0) return new ArrayList<>();
    if (connects(start, end, 0)) return Arrays.asList(start, end);
    int heading = (int) Math.round(start.heading() / STEP);
    Node root = new Node(start, heading, null, 0, 0, startGap);
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        visit(root, (int) Math.round(start.x()) + dx, (int) Math.round(start.y()) + dy, heading);
      }
    }
    while (!queue.isEmpty()) {
      Node n = queue.remove();
      int x = (int) n.pose.x(), y = (int) n.pose.y();
      if (reached[index(x, y, n.bin)] != n) continue;
      if (distance(n.pose, end) <= 2 && connects(n.pose, end, 0)) {
        List<Pose> route = new ArrayList<>();
        route.add(end);
        for (Node at = n; at != null; at = at.parent) route.add(at.pose);
        Collections.reverse(route);
        return route;
      }
      for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
          if (dx != 0 || dy != 0) visit(n, x + dx, y + dy, n.bin);
        }
      }
      visit(n, x, y, n.bin - 1);
      visit(n, x, y, n.bin + 1);
    }
    return new ArrayList<>();
  }

  private double cornerMargin(Pose a, Pose point, Pose b) {
    double incoming = Math.min(0.45, 4 / distance(a, point));
    double outgoing = Math.min(0.45, 4 / distance(point, b));
    return Math.min(margin(point), Math.min(margin(interpolate(point, a, incoming)),
      margin(interpolate(point, b, outgoing))));
  }

  // Reserve room for the follower to cut a corner. Stop at a local maximum in narrow lanes.
  private Pose widen(Pose a, Pose point, Pose b) {
    for (int step = 0; step < 3; step++) {
      double best = cornerMargin(a, point, b);
      if (best >= 3) break;
      Pose next = point;
      for (int dx = -1; dx <= 1; dx++) {
        for (int dy = -1; dy <= 1; dy++) {
          Pose candidate = new Pose(point.x() + dx, point.y() + dy, point.heading());
          double gap = cornerMargin(a, candidate, b);
          if (gap > best + 1e-6) {
            next = candidate;
            best = gap;
          }
        }
      }
      if (next == point) break;
      point = next;
    }
    return point;
  }

  /** Shorten visible runs, then round each bend with a quadratic Bezier. */
  RefinedPath fit(List<Pose> route, double pad, double radius) {
    List<Pose> points = new ArrayList<>();
    int last = route.size() - 1;
    for (int i = 0; i < last;) {
      Pose a = route.get(i);
      if (points.isEmpty() || distance(points.get(points.size() - 1), a) > 0.01) points.add(a);
      int j = last;
      while (j > i + 1 && !connects(a, route.get(j), Math.min(pad, Math.min(margin(a), margin(route.get(j)))))) j--;
      i = j;
    }
    while (points.size() > 1 && distance(points.get(points.size() - 1), end) < 0.01) points.remove(points.size() - 1);
    points.add(end);
    for (int i = 1; i + 1 < points.size(); i++) {
      Pose a = points.get(i - 1), b = points.get(i + 1);
      Pose candidate = widen(a, points.get(i), b);
      if (distance(a, candidate) > 0.5 && distance(b, candidate) > 0.5
          && connects(a, candidate, 0) && connects(candidate, b, 0)) points.set(i, candidate);
    }
    List<double[]> legs = new ArrayList<>();
    List<Double> headings = new ArrayList<>();
    Pose previous = points.get(0);
    headings.add(previous.heading());
    for (int i = 1; i < points.size(); i++) {
      Pose corner = points.get(i);
      Pose entry = corner, exit = corner;
      if (i + 1 < points.size()) {
        Pose before = points.get(i - 1), after = points.get(i + 1);
        entry = interpolate(corner, before, Math.min(0.45, radius / distance(corner, before)));
        exit = interpolate(corner, after, Math.min(0.45, radius / distance(corner, after)));
      }
      legs.add(new double[] {previous.x(), previous.y(), entry.x(), entry.y()});
      headings.add(entry.heading());
      if (entry != exit) {
        legs.add(new double[] {entry.x(), entry.y(), corner.x(), corner.y(), exit.x(), exit.y()});
        headings.add(exit.heading());
      }
      previous = exit;
    }
    return new RefinedPath(RefinedPath.Kind.POSES, false, false, 0, 0, 0, 1,
      headings.stream().mapToDouble(Double::doubleValue).toArray(), legs.toArray(new double[0][]));
  }
}
