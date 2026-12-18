package org.firstinspires.ftc.teamcode.auto.utils;

import com.skeletonarmy.marrow.zones.CircleZone;
import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.PolygonZone;
import com.skeletonarmy.marrow.zones.Zone;

import java.util.List;

/** Immutable obstacle geometry for one route search. */
final class ObstacleBounds {
  private final Zone zone;
  private final double x, y, halfWidth, halfHeight;

  private ObstacleBounds(Zone zone) {
    this.zone = zone;
    if (zone instanceof CircleZone) {
      x = zone.getPosition().getX();
      y = zone.getPosition().getY();
      halfWidth = halfHeight = ((CircleZone) zone).getRadius();
      return;
    }
    if (!(zone instanceof PolygonZone)) {
      x = y = 0;
      halfWidth = halfHeight = Double.POSITIVE_INFINITY;
      return;
    }
    Point[] corners = ((PolygonZone) zone).getCorners();
    double left = Double.POSITIVE_INFINITY, bottom = Double.POSITIVE_INFINITY;
    double right = Double.NEGATIVE_INFINITY, top = Double.NEGATIVE_INFINITY;
    for (Point point : corners) {
      left = Math.min(left, point.getX());
      right = Math.max(right, point.getX());
      bottom = Math.min(bottom, point.getY());
      top = Math.max(top, point.getY());
    }
    x = (left + right) / 2;
    y = (bottom + top) / 2;
    halfWidth = (right - left) / 2;
    halfHeight = (top - bottom) / 2;
  }

  static ObstacleBounds[] prepare(List<Zone> obstacles) {
    ObstacleBounds[] bounds = new ObstacleBounds[obstacles.size()];
    for (int i = 0; i < bounds.length; i++) bounds[i] = new ObstacleBounds(obstacles.get(i));
    return bounds;
  }

  static double distance(ObstacleBounds[] obstacles, double x, double y, double heading,
                         double width, double height, double limit, double stopBelow) {
    double c = Math.cos(heading), s = Math.sin(heading);
    double w = width / 2, h = height / 2;
    double extentX = w * Math.abs(c) + h * Math.abs(s);
    double extentY = w * Math.abs(s) + h * Math.abs(c);
    PolygonZone robot = null;
    for (ObstacleBounds box : obstacles) {
      double dx = box.x - x, dy = box.y - y;
      double gapX = Math.abs(dx) - box.halfWidth - extentX;
      double gapY = Math.abs(dy) - box.halfHeight - extentY;
      if (Math.max(gapX, gapY) > limit + 1e-9) continue;
      double gapU = Math.abs(dx * c + dy * s) - box.halfWidth * Math.abs(c) - box.halfHeight * Math.abs(s) - w;
      double gapV = Math.abs(dy * c - dx * s) - box.halfWidth * Math.abs(s) - box.halfHeight * Math.abs(c) - h;
      if (Math.max(gapU, gapV) > limit + 1e-9) continue;
      if (robot == null) robot = new PolygonZone(new Point(x, y), width, height, heading);
      limit = Math.min(limit, robot.distanceTo(box.zone));
      if (limit < stopBelow) break;
    }
    return limit;
  }
}
