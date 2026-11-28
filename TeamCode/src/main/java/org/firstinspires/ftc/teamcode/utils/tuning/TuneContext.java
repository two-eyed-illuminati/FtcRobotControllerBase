package org.firstinspires.ftc.teamcode.utils.tuning;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Consumer;

public class TuneContext {
  public final TuneIO io;
  public final TuneKind kind;
  public final String name;
  public final double maxVolts;
  public final double topFraction;
  public final double minPos;
  public final double maxPos;
  public final double unitsPerTick;
  public final TuneResult result = new TuneResult();
  public final Map<String, String> status = new LinkedHashMap<>();
  private final Consumer<String> logSink;

  public TuneContext(TuneIO io, TuneKind kind, String name, double maxVolts, double topFraction,
                     double minPos, double maxPos, double unitsPerTick, Consumer<String> logSink) {
    this.io = io;
    this.kind = kind;
    this.name = name;
    this.maxVolts = maxVolts;
    this.topFraction = topFraction;
    this.minPos = minPos;
    this.maxPos = maxPos;
    this.unitsPerTick = unitsPerTick;
    this.logSink = logSink;
  }

  public void log(String format, Object... args) {
    logSink.accept("[autotune] " + name + " " + String.format(Locale.US, format, args));
  }

  public double measured() {
    return kind == TuneKind.POSITION ? io.position() : io.velocity();
  }

  public double motionSpeed() {
    return Math.max(4 * result.velocityNoise, TuneConfig.motionTicksPerSecond * unitsPerTick);
  }
}
