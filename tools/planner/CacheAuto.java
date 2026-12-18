package org.firstinspires.ftc.teamcode.auto;

import com.pedropathing.math.Pose;
import com.pedropathing.follower.Follower;
import org.firstinspires.ftc.teamcode.auto.utils.OptimizedPaths;
import org.firstinspires.ftc.teamcode.utils.Robot;

public final class CacheAuto {
  public static void createRoutine(Follower follower) {
    double x = Robot.alliance == Robot.Alliance.BLUE ? 44 : Double.parseDouble(System.getProperty("red"));
    OptimizedPaths.get(new Pose(35, 115, 0), new Pose(x, 115, 0));
  }
}
