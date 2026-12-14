package org.firstinspires.ftc.teamcode.utils;

import com.skeletonarmy.marrow.weaver.PathConfig;
import com.skeletonarmy.marrow.weaver.Weaver;
import com.skeletonarmy.marrow.zones.Point;
import com.skeletonarmy.marrow.zones.PolygonZone;
import com.skeletonarmy.marrow.zones.Zone;

import java.util.Collections;
import java.util.List;

/** Shared dimensions in inches. Fixed obstacles use absolute field coordinates for both alliances. */
public final class WeaverConfig {
  public static final double FIELD_SIZE = 141.5;
  public static final PathConfig PATH_CONFIG = new PathConfig();
  public static final List<Zone> FIELD_OBSTACLES = Collections.emptyList();

  private WeaverConfig() {}

  public static boolean outsideField(double x, double y, double heading) {
    double width = PATH_CONFIG.getRobotWidth();
    double height = PATH_CONFIG.getRobotHeight();
    double cos = Math.abs(Math.cos(heading));
    double sin = Math.abs(Math.sin(heading));
    double halfX = (width * cos + height * sin) / 2;
    double halfY = (width * sin + height * cos) / 2;
    return x < halfX || x > FIELD_SIZE - halfX
        || y < halfY || y > FIELD_SIZE - halfY;
  }

  public static boolean clearOfObstacles(double x, double y, double heading, List<Zone> obstacles, double clearance) {
    if (obstacles.isEmpty()) return true;
    PolygonZone robot = new PolygonZone(new Point(x, y), PATH_CONFIG.getRobotWidth(), PATH_CONFIG.getRobotHeight(), heading);
    for (Zone obstacle : obstacles) {
      double distance = robot.distanceTo(obstacle);
      if (clearance == 0 ? distance == 0 : distance < clearance) return false;
    }
    return true;
  }

  public static void apply() {
    Weaver.setConfig(PATH_CONFIG);
    System.out.println("WeaverConfig: " + PATH_CONFIG + ", field size=" + FIELD_SIZE
      + ", field obstacles=" + FIELD_OBSTACLES.size());
  }
}
