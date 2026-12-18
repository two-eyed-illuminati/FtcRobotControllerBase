package org.firstinspires.ftc.teamcode.utils.helpers;

import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.Zone;

import org.firstinspires.ftc.teamcode.utils.WeaverConfig;

import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

/** Grid A* from the robot to the zone point that is the shortest drive away. */
public final class ZoneGoal {
  private static final double CELL = 2;
  private static final int SIDE = (int) (WeaverConfig.FIELD_SIZE / CELL) + 1;
  private static final double WIDTH = WeaverConfig.PATH_CONFIG.getRobotWidth();
  private static final double HEIGHT = WeaverConfig.PATH_CONFIG.getRobotHeight();
  private static final double CLEARANCE = WeaverConfig.PATH_CONFIG.getClearance();
  private static final double DRIVE_RADIUS = Math.max(WIDTH, HEIGHT) / 2 + CLEARANCE;
  private static final double STOP_RADIUS = Math.hypot(WIDTH, HEIGHT) / 2 + CLEARANCE;

  private static final class Node {
    final Point point;
    final double cost;
    final double priority;

    Node(Point point, double cost, double priority) {
      this.point = point;
      this.cost = cost;
      this.priority = priority;
    }
  }

  private ZoneGoal() {}

  /** Returns a point at least {@code depth} inside {@code zone} where the robot fits at any heading, or null. */
  public static Point find(Point start, Zone zone, double depth) {
    long startNanos = System.nanoTime();
    List<Zone> obstacles = WeaverConfig.FIELD_OBSTACLES;
    Node[] best = new Node[SIDE * SIDE];
    PriorityQueue<Node> open = new PriorityQueue<>(Comparator.comparingDouble(n -> n.priority));
    int expanded = 0;
    Node goal = null;

    expand(new Node(start, 0, 0), true, zone, obstacles, best, open);
    while (!open.isEmpty()) {
      Node node = open.remove();
      if (best[index(node.point)] != node) continue;
      expanded++;
      if (isGoal(node.point, zone, depth, obstacles)) {
        goal = node;
        break;
      }
      expand(node, false, zone, obstacles, best, open);
    }

    double millis = (System.nanoTime() - startNanos) / 1e6;
    System.out.printf("ZoneGoal: start=%s depth=%.1f cell=%.1f driveRadius=%.2f stopRadius=%.2f -> %s, drive=%.1f in, expanded=%d, %.2f ms%n",
      start, depth, CELL, DRIVE_RADIUS, STOP_RADIUS, goal == null ? "no point" : goal.point,
      goal == null ? Double.NaN : goal.cost, expanded, millis);
    return goal == null ? null : goal.point;
  }

  private static void expand(Node node, boolean includeOwnCell, Zone zone, List<Zone> obstacles, Node[] best, PriorityQueue<Node> open) {
    int x = (int) Math.round(node.point.getX() / CELL);
    int y = (int) Math.round(node.point.getY() / CELL);
    for (int dx = -1; dx <= 1; dx++) {
      for (int dy = -1; dy <= 1; dy++) {
        int nx = x + dx, ny = y + dy;
        if (nx < 0 || ny < 0 || nx >= SIDE || ny >= SIDE || (dx == 0 && dy == 0 && !includeOwnCell)) continue;
        Point point = new Point(nx * CELL, ny * CELL);
        if (!isClear(point, DRIVE_RADIUS, obstacles)) continue;
        double cost = node.cost + node.point.distanceTo(point);
        Node old = best[ny * SIDE + nx];
        if (old != null && old.cost <= cost) continue;
        double remaining = zone.contains(point) ? 0 : zone.distanceTo(point);
        best[ny * SIDE + nx] = new Node(point, cost, cost + remaining);
        open.add(best[ny * SIDE + nx]);
      }
    }
  }

  private static boolean isGoal(Point p, Zone zone, double depth, List<Zone> obstacles) {
    return zone.contains(p) && zone.distanceToBoundary(p) >= depth && isClear(p, STOP_RADIUS, obstacles);
  }

  private static boolean isClear(Point p, double radius, List<Zone> obstacles) {
    if (p.getX() < radius || p.getY() < radius
      || p.getX() > WeaverConfig.FIELD_SIZE - radius || p.getY() > WeaverConfig.FIELD_SIZE - radius) return false;
    for (Zone obstacle : obstacles) {
      if (obstacle.distanceTo(p) < radius) return false;
    }
    return true;
  }

  private static int index(Point p) {
    return (int) Math.round(p.getY() / CELL) * SIDE + (int) Math.round(p.getX() / CELL);
  }
}
