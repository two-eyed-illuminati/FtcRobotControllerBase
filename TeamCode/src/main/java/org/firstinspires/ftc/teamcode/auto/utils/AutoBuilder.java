package org.firstinspires.ftc.teamcode.auto.utils;

import static com.pedropathing.api.Paths.curve;
import static com.pedropathing.api.Paths.line;
import static com.pedropathing.ivy.groups.Groups.sequential;
import static com.pedropathing.ivy.pedro.PedroCommands.follow;

import com.pedropathing.follower.Follower;
import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;

import org.firstinspires.ftc.teamcode.utils.Robot;

import java.util.ArrayList;
import java.util.List;

public class AutoBuilder {
  public Follower follower;
  public List<Command> commands = new ArrayList<>();
  public PpExporter pp = new PpExporter();
  public Pose currentPose;
  public Pose startPose;
  public List<Path> paths = new ArrayList<>();

  public AutoBuilder() {
    this(null);
  }

  public AutoBuilder(Follower follower) {
    this.follower = follower;
  }

  public AutoBuilder startAt(Pose bluePose) {
    currentPose = Robot.toField(bluePose);
    startPose = currentPose;
    pp.startAt(currentPose);
    if (follower != null) follower.setPose(currentPose);
    return this;
  }

  public AutoBuilder then(Command command) {
    commands.add(command);
    return this;
  }

  public Command build() {
    return sequential(commands.toArray(new Command[0]));
  }

  public String buildPp() {
    return pp.build();
  }

  public Command drive(Path path) {
    Pose end = path.endPose();
    pp.add(path);
    paths.add(path);
    currentPose = end;
    return follower == null ? Command.NOOP : follow(follower, path);
  }

  public enum Shape { LINE, CURVE }

  public static Pose CENTER = new Pose(70.75, 70.75, 0);

  private static double angleDistance(double a, double b) {
    return Math.abs(Math.atan2(Math.sin(a - b), Math.cos(a - b)));
  }

  //EXAMPLE MOVEMENT GoToCenter
  
  //First, a config class; this holds default values that the movement uses and can be overridden by individual auto op modes
  public static class GoToCenter {
    public Pose endPose = CENTER;
  }

  //Then, a general function; no parameters, infers config values from current pose and current state
  public AutoBuilder goToCenter() {
    GoToCenter config = new GoToCenter();
    Pose facing180 = CENTER.withHeading(Math.PI);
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
}
