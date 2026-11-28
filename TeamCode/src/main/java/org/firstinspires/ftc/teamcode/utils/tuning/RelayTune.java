package org.firstinspires.ftc.teamcode.utils.tuning;

import org.firstinspires.ftc.teamcode.utils.Controller;

//Relay (bang-bang) oscillation -> Pu and G -> gains -> verify step. On a failed verify, back off and verify again.
public class RelayTune implements Stage {
  private enum Phase { SPIN_UP, RELAY, PRE_STEP, VERIFY }

  private TuneContext ctx;
  private boolean position;
  private Phase phase;
  private double phaseStart;
  private double center;
  private double bias;
  private double relayVolts;
  private double hysteresis;
  private double relayOut;
  private TuneMath.Relay relay;
  private Controller controller;
  private double target;
  private int verifies;
  private double volts;
  private final Samples samples = new Samples();

  @Override
  public String name() {
    return "RelayTune";
  }

  @Override
  public void start(TuneContext ctx) {
    this.ctx = ctx;
    TuneResult r = ctx.result;
    position = ctx.kind == TuneKind.POSITION;
    center = position ? ctx.io.position() : r.topSpeed;
    bias = position ? 0 : r.kS + r.kV * center;
    relayVolts = position ? TuneConfig.relayVoltsPosition : TuneConfig.relayVoltsVelocity;
    hysteresis = Math.max(2 * (position ? r.positionNoise : r.velocityNoise), ctx.unitsPerTick);
    relayOut = relayVolts;
    r.r = position ? TuneConfig.rPosition : TuneConfig.rVelocity;
    r.phaseMarginDeg = position ? TuneConfig.phaseMarginDeg : 0;
    ctx.log("relay: center=%.4g bias=%.3fV d=%.2fV hysteresis=%.3g", center, bias, relayVolts, hysteresis);
    begin(position ? Phase.RELAY : Phase.SPIN_UP);
  }

  private void begin(Phase next) {
    phase = next;
    phaseStart = ctx.io.seconds();
    samples.clear();
    ctx.status.put("phase", next.name());
  }

  @Override
  public boolean step() {
    double elapsed = ctx.io.seconds() - phaseStart;
    switch (phase) {
      case SPIN_UP:
        return spinUp(elapsed);
      case RELAY:
        return relay(elapsed);
      case PRE_STEP:
        return preStep(elapsed);
      default:
        return verify(elapsed);
    }
  }

  private boolean spinUp(double elapsed) {
    volts = bias;
    double speed = ctx.io.velocity();
    if (Math.abs(speed - center) < 0.05 * center && elapsed > 3 * ctx.result.tau) begin(Phase.RELAY);
    else if (elapsed > Math.max(TuneConfig.spinUpTimeoutSeconds, 5 * ctx.result.tau)) {
      throw new TuneAbort(String.format("spin-up reached %.4g, not %.4g, in %.1fs", speed, center, elapsed));
    }
    return false;
  }

  private boolean relay(double elapsed) {
    double y = ctx.measured(), error = center - y;
    if (error > hysteresis) relayOut = relayVolts;
    else if (error < -hysteresis) relayOut = -relayVolts;
    samples.add(elapsed, y, relayOut);
    volts = bias + relayOut;

    double swingLimit = position ? TuneConfig.relayRoom : 0.5 * center;
    if (Math.abs(error) > swingLimit) {
      throw new TuneAbort(String.format("relay swing %.3g > %.3g; lower relayVolts", Math.abs(error), swingLimit));
    }
    double duration = position ? TuneConfig.relaySecondsPosition : TuneConfig.relaySecondsVelocity;
    if (elapsed < duration) return false;

    relay = TuneMath.relay(samples);
    TuneResult r = ctx.result;
    r.pu = relay.pu;
    r.ku = relay.ku();
    r.gRe = relay.gRe;
    r.gIm = relay.gIm;
    r.relayAmplitude = relay.amplitude;
    r.relayCycles = relay.cycles;
    ctx.log("relay: Pu=%.3fs Ku=%.4g phase=%.0fdeg amplitude=%.3g cycles=%d samples=%d",
        relay.pu, r.ku, relay.phaseDeg(), relay.amplitude, relay.cycles, samples.size);
    if (relay.cycles < TuneConfig.minCycles) {
      throw new TuneAbort(String.format("only %d relay cycles; raise relaySeconds", relay.cycles));
    }
    computeGains();
    startVerify();
    return false;
  }

  private void computeGains() {
    TuneResult r = ctx.result;
    if (position) {
      double[] gains = TuneMath.phaseMarginGains(relay, r.r, r.phaseMarginDeg);
      r.kP = gains[0];
      r.kD = gains[1];
    } else {
      r.kP = r.r / Math.hypot(relay.gRe, relay.gIm);
      r.kD = 0;
    }
    controller = new Controller(r.kS, position ? 0 : r.kV, r.kP, r.kD);
    ctx.log("gains: r=%.3f pm=%.0fdeg -> kP=%.4g kD=%.4g (kD/kP=%.0fms)", r.r, r.phaseMarginDeg, r.kP, r.kD,
        r.kP == 0 ? 0 : 1000 * r.kD / r.kP);
  }

  private void startVerify() {
    if (position) {
      target = verifies % 2 == 0 ? center + TuneConfig.verifyStep : center;
      begin(Phase.VERIFY);
    } else {
      target = center;
      begin(Phase.PRE_STEP);
    }
  }

  private boolean preStep(double elapsed) {
    volts = controller.velocityVolts(ctx.io.velocity(), TuneConfig.velocityPreStepFraction * target);
    if (elapsed >= TuneConfig.velocityPreStepSeconds) begin(Phase.VERIFY);
    return false;
  }

  private boolean verify(double elapsed) {
    double y = ctx.measured();
    volts = position ? controller.positionVolts(y, ctx.io.velocity(), target) : controller.velocityVolts(y, target);
    samples.add(elapsed, y, volts);
    if (elapsed < TuneConfig.verifySeconds) return false;

    double band = position ? TuneConfig.verifyBand : TuneConfig.velocityBandFraction * target;
    double limit = position ? TuneConfig.overshootLimit : TuneConfig.velocityOvershootFraction * target;
    TuneMath.Score score = TuneMath.score(samples, target, band, ctx.maxVolts);
    boolean pass = score.finalInBand && score.overshoot <= limit && score.saturation <= TuneConfig.saturationLimit;
    TuneResult r = ctx.result;
    r.verifyOvershoot = score.overshoot;
    r.verifySettle = score.settle;
    ctx.log("verify %d: target=%.4g overshoot=%.3g (limit %.3g) settle=%.2fs finalInBand=%b saturation=%.0f%% -> %s",
        verifies + 1, target, score.overshoot, limit, score.settle, score.finalInBand, 100 * score.saturation, pass ? "PASS" : "FAIL");
    verifies++;
    if (pass) {
      r.verified = true;
      r.holdTarget = target;
      return true;
    }
    if (r.backoffs >= TuneConfig.maxBackoffs) {
      throw new TuneAbort(String.format("verify failed after %d back-offs; see log for overshoot/settle", r.backoffs));
    }
    r.backoffs++;
    if (position) {
      r.phaseMarginDeg += TuneConfig.backoffPhaseDeg;
      r.r *= TuneConfig.backoffR;
    } else {
      r.r *= TuneConfig.backoffRVelocity;
    }
    ctx.log("back-off %d: reuse relay data with r=%.3f pm=%.0fdeg", r.backoffs, r.r, r.phaseMarginDeg);
    computeGains();
    startVerify();
    return false;
  }

  @Override
  public double volts() {
    return volts;
  }
}
