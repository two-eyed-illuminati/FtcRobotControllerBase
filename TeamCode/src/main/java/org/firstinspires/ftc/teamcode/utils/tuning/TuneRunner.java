package org.firstinspires.ftc.teamcode.utils.tuning;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

//Runs the stage pipeline for one mechanism. Call step() once per loop.
public class TuneRunner {
  private final TuneContext ctx;
  private final List<Stage> stages;
  private SafetyGuard guard;
  private int index = -1;
  private double volts;
  private String abortReason;

  public TuneRunner(TuneContext ctx) {
    this.ctx = ctx;
    stages = pipeline(ctx.kind);
  }

  public static List<Stage> pipeline(TuneKind kind) {
    List<Stage> list = new ArrayList<>();
    list.add(new Preflight());
    list.add(new Breakaway());
    if (kind == TuneKind.VELOCITY) list.add(new Identify());
    list.add(new RelayTune());
    list.add(new Hold());
    return list;
  }

  public void step() {
    if (abortReason != null) return;
    try {
      if (index < 0) begin();
      guard.check(volts);
      boolean finished = current().step();
      volts = guard.limit(current().volts());
      ctx.io.setVolts(volts);
      if (finished) advance();
    } catch (TuneAbort abort) {
      stop(abort.getMessage());
    } catch (RuntimeException unexpected) {
      stop("unexpected " + unexpected);
    }
  }

  private void begin() {
    StringBuilder names = new StringBuilder();
    for (Stage stage : stages) names.append(names.length() == 0 ? "" : " > ").append(stage.name());
    ctx.log("start: kind=%s maxVolts=%.1f topFraction=%.2f limits=[%.1f, %.1f] unitsPerTick=%.4g pipeline=%s",
        ctx.kind, ctx.maxVolts, ctx.topFraction, ctx.minPos, ctx.maxPos, ctx.unitsPerTick, names);
    guard = new SafetyGuard(ctx);
    index = 0;
    current().start(ctx);
  }

  private void advance() {
    index++;
    ctx.status.clear();
    if (current() instanceof Hold) {
      ctx.log("result: %s", ctx.result.summary());
      ctx.log("paste into Robot.java: %s", ctx.result.snippet());
    }
    current().start(ctx);
    //A stage may finish with a long computation (at 0 V), which is not a loop stall
    guard = new SafetyGuard(ctx);
  }

  public void stop(String reason) {
    volts = 0;
    ctx.io.setVolts(0);
    if (abortReason != null) return;
    abortReason = reason;
    ctx.log("ABORT in %s: %s", index < 0 ? "setup" : current().name(), reason);
  }

  private Stage current() {
    return stages.get(index);
  }

  public boolean holding() {
    return index >= 0 && abortReason == null && current() instanceof Hold;
  }

  public String abortReason() {
    return abortReason;
  }

  public TuneResult result() {
    return ctx.result;
  }

  public void report(Map<String, Object> out) {
    out.put("stage", abortReason != null ? "ABORTED" : index < 0 ? "starting" : (index + 1) + "/" + stages.size() + " " + current().name());
    if (abortReason != null) out.put("reason", abortReason);
    out.put("volts", String.format("%.2f", volts));
    if (index >= 0 && abortReason == null) out.putAll(ctx.status);
    if (holding()) out.put("controller", ctx.result.snippet());
  }
}
