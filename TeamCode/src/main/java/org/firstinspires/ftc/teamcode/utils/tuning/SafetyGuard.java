package org.firstinspires.ftc.teamcode.utils.tuning;

//Checks run every loop before a stage steps. Any failure throws TuneAbort; the runner then sets 0 V.
public class SafetyGuard {
  private final TuneContext ctx;
  private double lastTime;
  private double stallSince = Double.NaN;

  public SafetyGuard(TuneContext ctx) {
    this.ctx = ctx;
    lastTime = ctx.io.seconds();
  }

  public void check(double lastVolts) {
    double now = ctx.io.seconds();
    if (now - lastTime > TuneConfig.loopStallSeconds) {
      throw new TuneAbort(String.format("loop stalled for %.0fms", 1000 * (now - lastTime)));
    }
    lastTime = now;
    double battery = ctx.io.batteryVolts();
    if (battery < TuneConfig.abortBatteryVolts) {
      throw new TuneAbort(String.format("battery sagged to %.2f V", battery));
    }
    if (ctx.kind == TuneKind.POSITION) {
      double pos = ctx.io.position();
      if (pos < ctx.minPos + ctx.limitMargin() || pos > ctx.maxPos - ctx.limitMargin()) {
        throw new TuneAbort(String.format("position %.2f within %.1f of limits [%.1f, %.1f]",
            pos, ctx.limitMargin(), ctx.minPos, ctx.maxPos));
      }
    }
    boolean pushing = Math.abs(lastVolts) >= 0.8 * ctx.maxVolts && Math.abs(ctx.io.velocity()) < ctx.motionSpeed();
    if (!pushing) stallSince = Double.NaN;
    else if (Double.isNaN(stallSince)) stallSince = now;
    else if (now - stallSince > TuneConfig.stallSeconds) {
      throw new TuneAbort(String.format("stalled: %.1f V with no motion for %.1fs", lastVolts, now - stallSince));
    }
  }

  public double limit(double volts) {
    double lower = ctx.kind == TuneKind.VELOCITY ? 0 : -ctx.maxVolts;
    return Math.max(lower, Math.min(ctx.maxVolts, volts));
  }
}
