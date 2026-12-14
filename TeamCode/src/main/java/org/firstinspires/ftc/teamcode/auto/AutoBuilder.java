package org.firstinspires.ftc.teamcode.auto;

import static com.pedropathing.api.Paths.curve;
import static com.pedropathing.api.Paths.line;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;

import com.pedropathing.follower.Follower;
import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.skeletonarmy.marrow.zones.Zone;

import org.firstinspires.ftc.teamcode.auto.utils.OptimizedPaths;
import org.firstinspires.ftc.teamcode.auto.vis.AutoPlan;
import org.firstinspires.ftc.teamcode.utils.Robot;

import java.util.ArrayList;
import java.util.List;

public class AutoBuilder {
  //EXAMPLE MOVEMENT GoToCenter
  
  //First, a config class; this holds default values that the movement uses and can be overridden by individual auto op modes
  public static class GoToCenter {
    public Pose endPose = CENTER;
  }

  //Then, a general function; no parameters, infers config values from current pose and current state
  public AutoBuilder goToCenter() {
    GoToCenter config = new GoToCenter();
    Pose facing180 = CENTER.withHeading(Math.PI);
    //using .toField is !!VERY IMPORTANT!! It makes sure that it works on both blue and red alliance.
    if (angleDistance(currentPose.heading(), Robot.toField(facing180).heading()) 
        < angleDistance(currentPose.heading(), Robot.toField(CENTER).heading())) {
      config.endPose = facing180;
    }
    return goToCenter(config);
  }

  //Finally, a specific function; takes in the config and actually adds the command
  public AutoBuilder goToCenter(GoToCenter config) {
    Pose end = Robot.toField(config.endPose);
    return then(drive(line(currentPose, end).linear(currentPose, end)));
  }

  //Boilerplate below
  public Follower follower;
  public List<Command> commands = new ArrayList<>();
  public AutoPlan plan = new AutoPlan();
  public Pose currentPose;
  public Pose startPose;
  public final List<Zone> nextCommandBlocks = new ArrayList<>();

  public AutoBuilder() {
    this(null);
  }

  public AutoBuilder(Follower follower) {
    this.follower = follower;
  }

  public AutoBuilder startAt(Pose bluePose) {
    currentPose = Robot.toField(bluePose);
    startPose = currentPose;
    plan.startAt(currentPose);
    if (follower != null) follower.setPose(currentPose);
    return this;
  }

  public AutoBuilder then(Command command) {
    commands.add(command);
    return advance(plan.add(command));
  }

  // Optimize the shortest-time path to the pose
  public AutoBuilder optimizedPath(Pose bluePose) {
    return optimizedPath(bluePose, new ArrayList<>());
  }

  public AutoBuilder optimizedPath(Pose bluePose, List<Zone> extraBlueObstacles) {
    List<Zone> extraObstacles = new ArrayList<>();
    for (Zone obstacle : nextCommandBlocks) extraObstacles.add(Robot.toField(obstacle));
    nextCommandBlocks.clear();
    for (Zone obstacle : extraBlueObstacles) extraObstacles.add(Robot.toField(obstacle));
    Pose end = Robot.toField(bluePose);
    return then(drive(OptimizedPaths.get(currentPose, end, extraObstacles,
      follower == null ? plan.pp::warnFallback : null)));
  }

  public AutoBuilder then(Command command, double simSeconds) {
    commands.add(command);
    return advance(plan.add(command, simSeconds));
  }

  private AutoBuilder advance(Pose end) {
    if (end != null) currentPose = end;
    return this;
  }

  public Command build() {
    return sequential(commands.toArray(new Command[0]));
  }

  public String buildPp() {
    return plan.buildPp();
  }

  public Command drive(Path path) {
    return plan.register(follower == null ? Command.build() : follow(follower, path), path);
  }

  public enum Shape { LINE, CURVE }

  public static Pose CENTER = new Pose(70.75, 70.75, 0);

  private static double angleDistance(double a, double b) {
    return Math.abs(Math.atan2(Math.sin(a - b), Math.cos(a - b)));
  }
}
