package org.firstinspires.ftc.teamcode.utils.tuning;

//What the tuner reads and drives. Hardware and the simulator both implement it.
public interface TuneIO {
  double seconds();

  double position();

  double velocity();

  double batteryVolts();

  void setVolts(double volts);
}
