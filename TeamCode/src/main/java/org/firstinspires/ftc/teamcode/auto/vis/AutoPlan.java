package org.firstinspires.ftc.teamcode.auto.vis;

import com.pedropathing.ivy.Command;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;

import java.util.ArrayList;
import java.util.List;

/** What the viewer and the simulator need from an auto: its paths and the waits between them, in the order the robot runs them. */
public final class AutoPlan {
  public static final double ASSUMED_COMMAND_SECONDS = 0.5;

  public final PpExporter pp = new PpExporter();
  public final List<Path> paths = new ArrayList<>();
  /** Seconds the robot waits before each path in {@link #paths}. */
  public final List<Double> pauses = new ArrayList<>();
  /** Seconds the robot waits after the last path. */
  public double pendingPause;

  private final CommandPaths commandPaths = new CommandPaths();
  private final CommandDurations durations = new CommandDurations();
  private int commandCount;

  public void startAt(Pose pose) {
    pp.startAt(pose);
  }

  public Command register(Command command, Path path) {
    commandPaths.register(command, path);
    return command;
  }

  /** Like {@link #add(Command, double)}, with the wait read from the command. */
  public Pose add(Command command) {
    return add(command, null);
  }

  /** Records a command in the order the robot runs it. Returns the end pose of its last path, or null when it holds no path. */
  public Pose add(Command command, double waitSeconds) {
    return add(command, (Double) waitSeconds);
  }

  private Pose add(Command command, Double waitOverride) {
    commandCount++;
    List<Path> inside = commandPaths.pathsIn(command);
    if (inside.isEmpty()) {
      double waitSeconds = waitOverride != null ? waitOverride : durations.secondsOf(command);
      System.out.printf("AutoPlan: command %d holds no path, simulated as a %.2f s wait (%s)%n",
          commandCount, waitSeconds, waitOverride != null ? "given" : "read from the command");
      pp.addWait(waitSeconds);
      pendingPause += waitSeconds;
      return null;
    }
    System.out.printf("AutoPlan: command %d holds %d path(s)%n", commandCount, inside.size());
    for (Path path : inside) {
      pp.add(path);
      paths.add(path);
      pauses.add(pendingPause);
      pendingPause = 0;
    }
    return inside.get(inside.size() - 1).endPose();
  }

  public String buildPp() {
    return pp.build();
  }
}
