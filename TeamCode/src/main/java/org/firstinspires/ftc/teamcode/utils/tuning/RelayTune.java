package org.firstinspires.ftc.teamcode.utils.tuning;

//Relay (bang-bang) oscillation -> Pu and G -> gains. Hold then runs at the relay center.
public class RelayTune implements Stage {
  private enum Phase { SPIN_UP, RELAY }

  private TuneContext ctx;
  private boolean position;
  private Phase phase;
  private double phaseStart;
  private double center;
  private double bias;
  private double relayVolts;
  private double hysteresis;
  private double relayOut;
  private int switches;
  private TuneMath.Relay relay;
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
    hysteresis = Math.max(hysteresis, position ? TuneConfig.relayHysteresisRoomFraction * ctx.relayRoom() : TuneConfig.relayHysteresisVelocityFraction * center);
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
    switches = 0;
    ctx.status.put("phase", next.name());
  }

  @Override
  public boolean step() {
    double elapsed = ctx.io.seconds() - phaseStart;
    return phase == Phase.SPIN_UP ? spinUp(elapsed) : relay(elapsed);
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
    double previousOut = relayOut;
    if (error > hysteresis) relayOut = relayVolts;
    else if (error < -hysteresis) relayOut = -relayVolts;
    if (relayOut != previousOut) switches++;
    samples.add(elapsed, y, relayOut);
    volts = bias + relayOut;

    double swingLimit = position ? ctx.relayRoom() : 0.5 * center;
    if (Math.abs(error) > swingLimit) {
      throw new TuneAbort(String.format("relay swing %.3g > %.3g; lower relayVolts", Math.abs(error), swingLimit));
    }
    //2 warm-up switches are skipped, then 2 switches per cycle plus the closing one
    int needed = 2 + 2 * TuneConfig.relayCycles + 1;
    ctx.status.put("cycles", Math.max(0, (switches - 3) / 2) + "/" + TuneConfig.relayCycles);
    if (switches < needed) {
      if (elapsed > TuneConfig.maxRelaySeconds) {
        throw new TuneAbort(String.format("only %d of %d relay switches in %.0fs; raise TuneConfig.maxRelaySeconds or lower the hysteresis",
            switches, needed, TuneConfig.maxRelaySeconds));
      }
      return false;
    }

    relay = TuneMath.relay(samples);
    TuneResult r = ctx.result;
    r.pu = relay.pu;
    r.ku = relay.ku();
    r.gRe = relay.gRe;
    r.gIm = relay.gIm;
    r.relayAmplitude = relay.amplitude;
    r.relayCycles = relay.cycles;
    ctx.log("relay: Pu=%.3fs Ku=%.4g phase=%.0fdeg amplitude=%.3g cycles=%d samples=%d duration=%.2fs",
        relay.pu, r.ku, relay.phaseDeg(), relay.amplitude, relay.cycles, samples.size, elapsed);
    computeGains();
    if (position) identifyPlant();
    r.holdTarget = center;
    return true;
  }

  //The motor is stopped first because the fit takes longer than a normal loop
  private void identifyPlant() {
    volts = 0;
    ctx.io.setVolts(0);
    TuneResult r = ctx.result;
    TuneMath.Plant plant = TuneMath.plantFit(samples, r.kS, relay, TuneConfig.plantFitSeconds);
    r.kV = plant.kV;
    r.kA = plant.kA;
    r.tau = plant.kA / plant.kV;
    r.td = plant.td;
    double fitError = plant.rmse / relay.amplitude;
    ctx.log("plant: kS=%.4g kV=%.4g kA=%.4g tau=%.3gs Td=%.3gs rmse=%.3g (%.1f%% of amplitude)",
        r.kS, r.kV, r.kA, r.tau, r.td, plant.rmse, 100 * fitError);
    if (fitError > TuneConfig.plantFitWarnError) {
      ctx.log("WARNING plant fit is poor; do not trust kV, kA, Td. Check for tight spots, wire drag or backlash");
    }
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
    ctx.log("gains: r=%.3f pm=%.0fdeg -> kP=%.4g kD=%.4g (kD/kP=%.0fms)", r.r, r.phaseMarginDeg, r.kP, r.kD,
        r.kP == 0 ? 0 : 1000 * r.kD / r.kP);
  }

  @Override
  public double volts() {
    return volts;
  }
}
