package org.firstinspires.ftc.teamcode.utils.tuning;

//One step of the tuning pipeline. Stages share data only through TuneContext.result.
public interface Stage {
  String name();

  void start(TuneContext ctx);

  //Called once per loop; returns true when the stage is finished. Throws TuneAbort to stop.
  boolean step();

  double volts();
}
