package org.firstinspires.ftc.teamcode.auto.vis.sim;

import com.pedropathing.algorithm.Foresight;
import com.pedropathing.drivetrain.DrivePowers;
import com.pedropathing.drivetrain.Drivetrain;
import com.pedropathing.follower.Follower;
import com.pedropathing.localization.MotionState;
import com.pedropathing.math.Pose;
import com.pedropathing.paths.Path;
import com.pedropathing.paths.PathSegment;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Runs the real Follower and Foresight against simulated physics.
 * Paths run in order, like Ivy's follow(): the next path starts as soon as
 * follower.atParametricEnd() is true, while the robot is still moving.
 */
public final class PathSimulator {
  public static final double CONTROL_DT = 0.01;
  private static final double MAX_PATH_SECONDS = 20;
  private static final double MAX_SETTLE_SECONDS = 3;
  private static final double SETTLED_SPEED = 0.25;
  private static final double SETTLED_TURN_RATE = 0.05;

  private final SimRobot robot;

  public PathSimulator(SimRobot robot) {
    this.robot = robot;
  }

  public SimResult simulate(Pose start, List<Path> paths) {
    return simulate(start, paths, Collections.nCopies(paths.size(), 0.0), 0);
  }

  /** pauses.get(i) seconds pass, with the follower holding, before path i starts; trailingPause passes after the last path. */
  public SimResult simulate(Pose start, List<Path> paths, List<Double> pauses, double trailingPause) {
    return simulate(start, paths, pauses, trailingPause, false);
  }

  /** Include motion after Pedro finishes so the planner can check overshoot and clearance. */
  public SimResult simulateThroughSettling(Pose start, Path path) {
    return simulate(start, Collections.singletonList(path), Collections.singletonList(0.0), 0, true);
  }

  private SimResult simulate(Pose start, List<Path> paths, List<Double> pauses, double trailingPause,
                             boolean throughSettling) {
    SimResult result = new SimResult(CONTROL_DT, robot.assumptions);

    SimPhysics physics = new SimPhysics(robot.forward, robot.strafe, robot.turn);
    SimDrivetrain drivetrain = new SimDrivetrain();
    SimForesight foresight = new SimForesight(robot);
    Follower follower = new Follower(new SimLocalizer(physics), drivetrain, foresight);
    follower.setPose(start);

    int firstSegment = 0;
    List<Integer> firstSegments = new ArrayList<>();
    for (int group = 0; group < paths.size(); group++) {
      firstSegments.add(firstSegment);
      List<PathSegment> segments = paths.get(group).getSegments();
      for (int i = 0; i < segments.size(); i++) {
        result.addSegment(group, i, segments.get(i).curve.length());
      }
      result.addGroup(group, firstSegment, segments.size());
      firstSegment += segments.size();
    }

    State state = new State(result, physics, drivetrain, follower, foresight);
    for (int group = 0; group < paths.size(); group++) {
      state.pass(pauses.get(group));
      follower.follow(paths.get(group));
      state.beginGroup(group, firstSegments.get(group), paths.get(group).getSegments().size());
      double groupStart = state.time();
      while (!follower.atParametricEnd()) {
        if (state.time() - groupStart > MAX_PATH_SECONDS) {
          result.warn("Path " + group + " did not finish within " + MAX_PATH_SECONDS
              + " s of simulated time; the simulation stopped there.");
          return result.finish(state.time(), physics, paths, start);
        }
        state.tick();
      }
      result.event("pathEnd", state.time(), group, state.lastSegment(), physics.worldSpeed());
    }

    if (paths.isEmpty()) {
      state.pass(trailingPause);
      return result.finish(state.time(), physics, paths, start);
    }
    double settleStart = state.time();
    while (follower.isBusy() && state.time() - settleStart < MAX_SETTLE_SECONDS) state.tick();
    if (follower.isBusy()) {
      result.warn("Pedro was still busy after " + MAX_SETTLE_SECONDS + " s of final hold.");
      return result.finish(state.time(), physics, paths, start);
    }
    result.event(foresight.timedOut ? "timeout" : "done", state.time(), paths.size() - 1,
        state.lastSegment(), physics.worldSpeed());
    if (!throughSettling) {
      state.pass(trailingPause - (state.time() - settleStart));
      return result.finish(state.time(), physics, paths, start);
    }
    while (!state.settled() && state.time() - settleStart < MAX_SETTLE_SECONDS) state.tick();
    if (!state.settled()) {
      result.warn("The robot was still moving " + MAX_SETTLE_SECONDS
          + " s after the last path ended.");
    }
    result.event("stop", state.time(), paths.size() - 1, state.lastSegment(), physics.worldSpeed());
    return result.finish(state.time(), physics, paths, start);
  }

  // Pedro starts its wall-clock timeout on the first hold update. Use the simulation clock instead.
  private static final class SimForesight extends Foresight {
    private int holdTicks;
    private boolean timedOut;

    SimForesight(SimRobot robot) {
      super(robot.config);
    }

    @Override public void reset() {
      super.reset();
      holdTicks = 0;
      timedOut = false;
    }

    @Override public DrivePowers calculateHold(Drivetrain drivetrain, Pose target, MotionState motion,
                                               boolean scale, double dt) {
      DrivePowers powers = super.calculateHold(drivetrain, target, motion, scale, dt);
      holdTicks++;
      return powers;
    }

    @Override public boolean timeoutCondition() {
      timedOut = holdTicks * (CONTROL_DT * 1000) > config.timeoutConstraint.get();
      return timedOut;
    }
  }

  private static final class State {
    private final SimResult result;
    private final SimPhysics physics;
    private final SimDrivetrain drivetrain;
    private final Follower follower;
    private final Foresight foresight;
    private int ticks;
    private int group;
    private int firstSegment;
    private int segmentCount;
    private int lastSegment = -1;

    State(SimResult result, SimPhysics physics, SimDrivetrain drivetrain,
          Follower follower, Foresight foresight) {
      this.result = result;
      this.physics = physics;
      this.drivetrain = drivetrain;
      this.follower = follower;
      this.foresight = foresight;
    }

    double time() {
      return ticks * CONTROL_DT;
    }

    int lastSegment() {
      return lastSegment;
    }

    void beginGroup(int group, int firstSegment, int segmentCount) {
      this.group = group;
      this.firstSegment = firstSegment;
      this.segmentCount = segmentCount;
    }

    void pass(double seconds) {
      for (long i = Math.round(seconds / CONTROL_DT); i > 0; i--) tick();
    }

    boolean settled() {
      return physics.worldSpeed() < SETTLED_SPEED && Math.abs(physics.omega()) < SETTLED_TURN_RATE;
    }

    void tick() {
      follower.update(CONTROL_DT);
      boolean following = follower.following();
      int segment = following
          ? firstSegment + Math.max(0, Math.min(segmentCount - 1, follower.pathIndex()))
          : Math.max(lastSegment, firstSegment);
      if (segment != lastSegment) {
        boolean sameGroup = lastSegment >= 0 && result.groupOfSegment(segment) == result.groupOfSegment(lastSegment);
        result.event(sameGroup ? "join" : "pathStart", time(), group, segment, physics.worldSpeed());
      }
      lastSegment = segment;

      DrivePowers applied = drivetrain.applied();
      double closestT = following ? follower.parametricCompletion() : 1.0;
      result.sample(time(), physics.pose(), physics.worldSpeed(), physics.omega(),
          foresight.targetVelocity(), closestT, foresight.isBraking(), segment, group,
          follower.holding(), applied);

      physics.advance(applied, CONTROL_DT);
      ticks++;
    }
  }
}
