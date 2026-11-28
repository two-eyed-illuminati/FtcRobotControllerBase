package org.firstinspires.ftc.teamcode.utils.tuning;

//Ramp the voltage up from 0 until the mechanism moves; that voltage is V0 (≈ kS). Then rest.
public class Breakaway implements Stage {
  private TuneContext ctx;
  private double start;
  private double startPos;
  private double volts;
  private boolean resting;
  private double restStart;
  private double stillSince;

  @Override
  public String name() {
    return "Breakaway";
  }

  @Override
  public void start(TuneContext ctx) {
    this.ctx = ctx;
    start = ctx.io.seconds();
    startPos = ctx.io.position();
  }

  @Override
  public boolean step() {
    double now = ctx.io.seconds();
    return resting ? rest(now) : ramp(now);
  }

  private boolean ramp(double now) {
    double rate = ctx.kind == TuneKind.POSITION ? TuneConfig.breakawayRatePosition : TuneConfig.breakawayRateVelocity;
    boolean moved = Math.abs(ctx.io.velocity()) > ctx.motionSpeed()
        || (ctx.kind == TuneKind.POSITION && Math.abs(ctx.io.position() - startPos) > TuneConfig.motionTicks * ctx.unitsPerTick);
    if (moved) {
      ctx.result.v0 = volts;
      if (ctx.kind == TuneKind.POSITION) ctx.result.kS = volts;
      ctx.log("breakaway: V0=%.3fV after %.2fs", volts, now - start);
      resting = true;
      restStart = now;
      stillSince = now;
      volts = 0;
      return false;
    }
    volts = rate * (now - start);
    ctx.status.put("volts", String.format("%.2f", volts));
    if (volts > 0.5 * ctx.maxVolts) {
      throw new TuneAbort(String.format("no motion up to %.1f V; check wiring, direction and unitsPerTick", volts));
    }
    return false;
  }

  private boolean rest(double now) {
    if (Math.abs(ctx.io.velocity()) > ctx.motionSpeed()) stillSince = now;
    if (now - stillSince >= TuneConfig.restSeconds) return true;
    if (now - restStart > TuneConfig.restTimeoutSeconds) throw new TuneAbort("mechanism did not stop within rest timeout");
    return false;
  }

  @Override
  public double volts() {
    return volts;
  }
}
