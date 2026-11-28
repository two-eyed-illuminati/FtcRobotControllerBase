package org.firstinspires.ftc.teamcode.utils.mechanism;

//A mechanism the auto-tuner can drive with raw volts
public interface VoltageDriven {
  void setVolts(double volts);

  //Mechanism units per encoder tick; sets the tuner's smallest detectable motion
  double unitsPerTick();
}
