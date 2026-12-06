package org.firstinspires.ftc.teamcode.utils.tuning;

//Staircase of constant voltages from top to bottom. The first step gives tau and delay,
//the steady speed of each level gives the line V = kS + kV * v.
public class Identify implements Stage {
  private TuneContext ctx;
  private double[] levelVolts;
  private double[] steady;
  private int level;
  private double levelStart;
  private double hold;
  private final Samples samples = new Samples();

  @Override
  public String name() {
    return "Identify";
  }

  @Override
  public void start(TuneContext ctx) {
    this.ctx = ctx;
    int n = TuneConfig.levels;
    double top = ctx.topFraction * ctx.maxVolts;
    double bottom = Math.max(TuneConfig.bottomFactor * ctx.result.v0, 0.1 * top);
    levelVolts = new double[n];
    for (int k = 0; k < n; k++) levelVolts[k] = top - (top - bottom) * k / (n - 1);
    steady = new double[n];
    levelStart = ctx.io.seconds();
    ctx.log("identify: %d levels %.2fV -> %.2fV", n, top, bottom);
  }

  @Override
  public boolean step() {
    double now = ctx.io.seconds(), elapsed = now - levelStart;
    samples.add(elapsed, ctx.io.velocity(), levelVolts[level]);
    ctx.status.put("level", (level + 1) + "/" + levelVolts.length);

    if (level == 0) {
      if (elapsed > TuneConfig.maxHoldSeconds) {
        throw new TuneAbort(String.format("speed did not settle within %.1fs at %.2fV; raise TuneConfig.maxHoldSeconds", TuneConfig.maxHoldSeconds, levelVolts[0]));
      }
      if (samples.size % 10 != 0 || !TuneMath.plateaued(samples, Math.max(ctx.result.velocityNoise, 1e-9))) return false;
      TuneMath.StepFit fit = TuneMath.stepFit(samples);
      ctx.result.tau = fit.tau;
      ctx.result.td = fit.delay + ctx.result.loopMean / 2;
      hold = Math.min(TuneConfig.maxHoldSeconds, TuneConfig.holdTaus * Math.max(0.02, fit.tau));
      ctx.log("identify: plateau after %.2fs, tau=%.3gs delay=%.3gs, later levels hold %.2fs", elapsed, fit.tau, fit.delay, hold);
      return nextLevel(now);
    }
    return elapsed >= hold && nextLevel(now);
  }

  private boolean nextLevel(double now) {
    steady[level] = TuneMath.mean(samples.y, (int) (0.9 * samples.size), samples.size);
    ctx.log("identify: level %d %.2fV -> %.4g", level + 1, levelVolts[level], steady[level]);
    samples.clear();
    levelStart = now;
    level++;
    if (level < levelVolts.length) return false;
    fit();
    return true;
  }

  private void fit() {
    TuneMath.Line line = TuneMath.lineFit(steady, levelVolts, steady.length);
    TuneResult r = ctx.result;
    r.kS = line.intercept;
    r.kV = line.slope;
    r.fitR2 = line.r2;
    r.kA = r.tau * r.kV;
    r.topSpeed = steady[0];
    ctx.log("identify: kS=%.4g kV=%.4g kA=%.4g R2=%.4f topSpeed=%.4g", r.kS, r.kV, r.kA, r.fitR2, r.topSpeed);
    if (r.fitR2 < TuneConfig.minFitR2) throw new TuneAbort(String.format("V vs speed is not a line (R2=%.3f); check for rubbing or slip", r.fitR2));
    if (!(r.kV > 0)) throw new TuneAbort(String.format("kV=%.3g is not positive; check motor direction", r.kV));
    if (r.kS < 0) throw new TuneAbort(String.format("kS=%.3g is negative; check the levels", r.kS));
  }

  @Override
  public double volts() {
    return level < levelVolts.length ? levelVolts[level] : 0;
  }
}
