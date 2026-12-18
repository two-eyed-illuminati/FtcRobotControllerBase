package org.firstinspires.ftc.teamcode.utils.tuning;

import org.firstinspires.ftc.teamcode.utils.helpers.Controller;

//Hold the relay center with the tuned gains so you can push on the mechanism. Never finishes.
public class Hold implements Stage {
  private TuneContext ctx;
  private Controller controller;
  private double volts;
  private double peakError;

  @Override
  public String name() {
    return "Hold";
  }

  @Override
  public void start(TuneContext ctx) {
    this.ctx = ctx;
    TuneResult r = ctx.result;
    controller = new Controller(r.kS, ctx.kind == TuneKind.POSITION ? 0 : r.kV, r.kP, r.kD);
    ctx.log("hold: target=%.4g; push the mechanism to test disturbance rejection", r.holdTarget);
  }

  @Override
  public boolean step() {
    double target = ctx.result.holdTarget, y = ctx.measured();
    volts = ctx.kind == TuneKind.POSITION
        ? controller.positionVolts(y, ctx.io.velocity(), target)
        : controller.velocityVolts(y, target);
    double error = target - y;
    peakError = Math.max(peakError, Math.abs(error));
    ctx.status.put("error", String.format("%.3g", error));
    ctx.status.put("peak error", String.format("%.3g", peakError));
    return false;
  }

  @Override
  public double volts() {
    return volts;
  }
}
