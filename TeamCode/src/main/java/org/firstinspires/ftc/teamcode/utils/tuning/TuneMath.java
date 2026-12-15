package org.firstinspires.ftc.teamcode.utils.tuning;

import java.util.ArrayList;
import java.util.List;

public final class TuneMath {
  private TuneMath() {
  }

  public static double mean(double[] xs, int from, int to) {
    double sum = 0;
    for (int i = from; i < to; i++) sum += xs[i];
    return sum / Math.max(1, to - from);
  }

  public static double std(double[] xs, int from, int to) {
    double m = mean(xs, from, to), sum = 0;
    for (int i = from; i < to; i++) sum += (xs[i] - m) * (xs[i] - m);
    return Math.sqrt(sum / Math.max(1, to - from - 1));
  }

  //y = intercept + slope * x
  public static class Line {
    public double intercept;
    public double slope;
    public double r2;
  }

  public static Line lineFit(double[] xs, double[] ys, int n) {
    double mx = mean(xs, 0, n), my = mean(ys, 0, n), sxy = 0, sxx = 0, syy = 0;
    for (int i = 0; i < n; i++) {
      sxy += (xs[i] - mx) * (ys[i] - my);
      sxx += (xs[i] - mx) * (xs[i] - mx);
      syy += (ys[i] - my) * (ys[i] - my);
    }
    Line line = new Line();
    line.slope = sxy / sxx;
    line.intercept = my - line.slope * mx;
    line.r2 = syy == 0 ? 1 : sxy * sxy / (sxx * syy);
    return line;
  }

  //First-order step response y = K(1 - e^-(t-delay)/tau), with t measured from the step
  public static class StepFit {
    public double tau;
    public double delay;
    public double steady;
  }

  public static StepFit stepFit(Samples s) {
    int n = s.size;
    double k = mean(s.y, (int) (0.85 * n), n);
    double[] ts = new double[n], logs = new double[n];
    int used = 0;
    for (int i = 0; i < n; i++) {
      if (s.y[i] < 0.1 * k || s.y[i] > 0.8 * k) continue;
      ts[used] = s.t[i];
      logs[used] = Math.log(k - s.y[i]);
      used++;
    }
    if (used < 3) throw new TuneAbort(String.format("step fit had only %d samples between 10%% and 80%% of steady", used));
    Line line = lineFit(ts, logs, used);
    StepFit fit = new StepFit();
    fit.steady = k;
    fit.tau = -1 / line.slope;
    fit.delay = Math.max(0.002, fit.tau * (line.intercept - Math.log(k)));
    if (!(fit.tau > 0)) throw new TuneAbort(String.format("step fit gave tau=%.3g", fit.tau));
    return fit;
  }

  //True when the mean over [0.8T, T] matches the mean over [0.6T, 0.8T] within noise or 0.5%
  public static boolean plateaued(Samples s, double sigma) {
    double end = s.lastT();
    double olderSum = 0, newerSum = 0;
    int older = 0, newer = 0;
    for (int i = 0; i < s.size; i++) {
      if (s.t[i] >= 0.6 * end && s.t[i] < 0.8 * end) {
        olderSum += s.y[i];
        older++;
      } else if (s.t[i] >= 0.8 * end) {
        newerSum += s.y[i];
        newer++;
      }
    }
    if (older < 8 || newer < 8) return false;
    double olderMean = olderSum / older, newerMean = newerSum / newer;
    if (newerMean < 10 * sigma) return false;
    double noiseLimit = 4 * sigma * Math.sqrt(1.0 / older + 1.0 / newer);
    return Math.abs(newerMean - olderMean) < Math.max(0.005 * newerMean, noiseLimit);
  }

  //Relay result: first-harmonic plant response G(jw) = Y1 / U1 at the oscillation frequency
  public static class Relay {
    public double pu;
    public double w;
    public double gRe;
    public double gIm;
    public double amplitude;
    public int cycles;

    public double ku() {
      return 1 / Math.hypot(gRe, gIm);
    }

    public double phaseDeg() {
      return Math.toDegrees(Math.atan2(gIm, gRe));
    }
  }

  public static Relay relay(Samples s) {
    List<Double> switches = new ArrayList<>();
    for (int i = 1; i < s.size; i++) if (s.u[i] != s.u[i - 1]) switches.add(s.t[i]);
    if (switches.size() > 2) switches = switches.subList(2, switches.size());
    if (switches.size() < 3) throw new TuneAbort(String.format("relay switched only %d times after warm-up", switches.size()));

    double periodSum = 0;
    int periods = 0;
    for (int i = 0; i + 2 < switches.size(); i += 2) {
      periodSum += switches.get(i + 2) - switches.get(i);
      periods++;
    }
    Relay r = new Relay();
    r.pu = periodSum / periods;
    r.w = 2 * Math.PI / r.pu;
    double from = switches.get(0);
    r.cycles = (int) Math.floor((switches.get(switches.size() - 1) - from) / r.pu);
    double to = from + r.cycles * r.pu;

    double ySum = 0, uSum = 0;
    int n = 0;
    for (int i = 0; i < s.size; i++) {
      if (s.t[i] < from || s.t[i] >= to) continue;
      ySum += s.y[i];
      uSum += s.u[i];
      n++;
    }
    double yMean = ySum / Math.max(1, n), uMean = uSum / Math.max(1, n);
    double yRe = 0, yIm = 0, uRe = 0, uIm = 0;
    for (int i = 0; i < s.size; i++) {
      if (s.t[i] < from || s.t[i] >= to) continue;
      double c = Math.cos(r.w * s.t[i]), sn = Math.sin(r.w * s.t[i]);
      yRe += (s.y[i] - yMean) * c;
      yIm -= (s.y[i] - yMean) * sn;
      uRe += (s.u[i] - uMean) * c;
      uIm -= (s.u[i] - uMean) * sn;
    }
    double den = uRe * uRe + uIm * uIm;
    r.gRe = (yRe * uRe + yIm * uIm) / den;
    r.gIm = (yIm * uRe - yRe * uIm) / den;
    r.amplitude = 2 * Math.hypot(yRe, yIm) / Math.max(1, n);
    return r;
  }

  public static class Plant {
    public double kV;
    public double kA;
    public double td;
    public double rmse;
  }

  //Fits V(t - Td) = kS sign(v) + kV v + kA a by replaying the commanded volts, starting at rest
  public static Plant plantFit(Samples s, double kS, Relay relay, double seconds) {
    int n = 0;
    while (n < s.size && s.t[n] - s.t[0] <= seconds) n++;
    double[] best = null;
    double bestError = Double.POSITIVE_INFINITY;
    for (double tau : new double[]{0.05, 0.15}) {
      double kV = 1 / (relay.w * Math.hypot(relay.gRe, relay.gIm) * Math.hypot(1, relay.w * tau));
      double[][] points = new double[4][];
      double[] errors = new double[4];
      points[0] = new double[]{kV, kV * tau, 0.02};
      for (int i = 0; i < 3; i++) {
        points[i + 1] = points[0].clone();
        points[i + 1][i] *= 1.5;
      }
      for (int i = 0; i < 4; i++) errors[i] = replayError(s, n, kS, points[i]);
      int low = nelderMead(s, n, kS, points, errors);
      if (errors[low] < bestError) {
        bestError = errors[low];
        best = points[low];
      }
    }
    if (best == null) throw new TuneAbort("plant fit found no valid kV, kA, Td");
    Plant plant = new Plant();
    plant.kV = best[0];
    plant.kA = best[1];
    plant.td = best[2];
    plant.rmse = Math.sqrt(bestError);
    return plant;
  }

  //Returns the index of the best point
  private static int nelderMead(Samples s, int n, double kS, double[][] points, double[] errors) {
    int low = 0;
    for (int iteration = 0; iteration < 120; iteration++) {
      int high = 0;
      low = 0;
      for (int i = 1; i < 4; i++) {
        if (errors[i] < errors[low]) low = i;
        if (errors[i] > errors[high]) high = i;
      }
      if (errors[high] - errors[low] < 1e-6 * errors[low]) break;
      double[] centre = new double[3];
      for (int i = 0; i < 4; i++) for (int k = 0; k < 3; k++) if (i != high) centre[k] += points[i][k] / 3;
      double[] trial = along(centre, points[high], 1);
      double error = replayError(s, n, kS, trial);
      if (error < errors[low]) {
        double[] further = along(centre, points[high], 2);
        double furtherError = replayError(s, n, kS, further);
        if (furtherError < error) {
          trial = further;
          error = furtherError;
        }
      } else if (error >= errors[high]) {
        trial = along(centre, points[high], -0.5);
        error = replayError(s, n, kS, trial);
      }
      if (error < errors[high]) {
        points[high] = trial;
        errors[high] = error;
        continue;
      }
      for (int i = 0; i < 4; i++) {
        if (i == low) continue;
        points[i] = along(points[low], points[i], -0.5);
        errors[i] = replayError(s, n, kS, points[i]);
      }
    }
    for (int i = 0; i < 4; i++) if (errors[i] < errors[low]) low = i;
    return low;
  }

  private static double[] along(double[] centre, double[] from, double scale) {
    double[] out = new double[centre.length];
    for (int k = 0; k < out.length; k++) out[k] = centre[k] + scale * (centre[k] - from[k]);
    return out;
  }

  private static double replayError(Samples s, int n, double kS, double[] p) {
    double kV = p[0], kA = p[1], td = p[2];
    if (!(kV > 0 && kA > 0 && td >= 0 && td <= 0.15)) return Double.POSITIVE_INFINITY;
    double x = s.y[0], v = 0, t = s.t[0], sum = 0;
    int command = -1;
    for (int i = 1; i < n; i++) {
      while (t < s.t[i] - 1e-9) {
        double h = Math.min(0.002, s.t[i] - t);
        while (command + 1 < n && s.t[command + 1] <= t - td) command++;
        double volts = command < 0 ? 0 : s.u[command];
        if (v != 0 || Math.abs(volts) > kS) {
          double steady = (volts - kS * Math.signum(v != 0 ? v : volts)) / kV;
          double next = steady + (v - steady) * Math.exp(-h * kV / kA);
          if (next * v < 0) next = 0;
          x += h * (v + next) / 2;
          v = next;
        }
        t += h;
      }
      sum += (x - s.y[i]) * (x - s.y[i]);
    }
    return sum / Math.max(1, n - 1);
  }

  //Place the loop gain L = r * e^{j(-180 + pm)} at w: C = L / G, kP = Re C, kD = Im C / w
  public static double[] phaseMarginGains(Relay relay, double r, double phaseMarginDeg) {
    double angle = -Math.PI + Math.toRadians(phaseMarginDeg);
    double lRe = r * Math.cos(angle), lIm = r * Math.sin(angle);
    double a = relay.gRe, b = relay.gIm, den = a * a + b * b;
    return new double[]{(lRe * a + lIm * b) / den, (lIm * a - lRe * b) / den / relay.w};
  }
}
