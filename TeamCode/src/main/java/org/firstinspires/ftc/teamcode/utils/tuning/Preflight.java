package org.firstinspires.ftc.teamcode.utils.tuning;

//0 V: measure sensor noise and loop timing, check battery and travel room
public class Preflight implements Stage {
  private TuneContext ctx;
  private double start;
  private double lastTime;
  private final Samples position = new Samples();
  private final Samples velocity = new Samples();
  private final Samples loop = new Samples();

  @Override
  public String name() {
    return "Preflight";
  }

  @Override
  public void start(TuneContext ctx) {
    this.ctx = ctx;
    start = ctx.io.seconds();
    lastTime = start;
  }

  @Override
  public boolean step() {
    double now = ctx.io.seconds();
    if (now > lastTime) loop.add(now, now - lastTime, 0);
    lastTime = now;
    position.add(now, ctx.io.position(), 0);
    velocity.add(now, ctx.io.velocity(), 0);
    if (now - start < TuneConfig.preflightSeconds) return false;

    TuneResult r = ctx.result;
    r.positionNoise = Math.max(TuneMath.std(position.y, 0, position.size), ctx.unitsPerTick);
    r.velocityNoise = TuneMath.std(velocity.y, 0, velocity.size);
    r.loopMean = TuneMath.mean(loop.y, 0, loop.size);
    r.loopJitter = TuneMath.std(loop.y, 0, loop.size);
    r.battery = ctx.io.batteryVolts();
    ctx.log("preflight: posNoise=%.3g velNoise=%.3g loop=%.1fms jitter=%.1fms battery=%.2fV samples=%d",
        r.positionNoise, r.velocityNoise, 1000 * r.loopMean, 1000 * r.loopJitter, r.battery, velocity.size);

    if (r.battery < TuneConfig.minBatteryVolts) {
      throw new TuneAbort(String.format("battery %.2f V < %.2f V; charge it", r.battery, TuneConfig.minBatteryVolts));
    }
    if (Math.abs(TuneMath.mean(velocity.y, 0, velocity.size)) > ctx.motionSpeed()) {
      throw new TuneAbort("mechanism moves at 0 V; wait until it stops");
    }
    if (ctx.kind == TuneKind.POSITION) {
      double here = ctx.io.position();
      double needed = Math.max(TuneConfig.relayRoom, TuneConfig.verifyStep) + TuneConfig.limitMargin;
      if (here - ctx.minPos < needed || ctx.maxPos - here < needed) {
        throw new TuneAbort(String.format("position %.1f needs %.1f room to both limits [%.1f, %.1f]; move it to the middle",
            here, needed, ctx.minPos, ctx.maxPos));
      }
    }
    return true;
  }

  @Override
  public double volts() {
    return 0;
  }
}
