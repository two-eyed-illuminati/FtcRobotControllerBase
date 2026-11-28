package org.firstinspires.ftc.teamcode.utils;

//Feedforward + feedback in volts. Gains come from the "Tune <mechanism>" OpModes.
public class Controller {
  public double kS;
  public double kV;
  public double kP;
  public double kD;

  public Controller(double kS, double kV, double kP, double kD) {
    this.kS = kS;
    this.kV = kV;
    this.kP = kP;
    this.kD = kD;
  }

  public double velocityVolts(double measured, double target) {
    return kS * Math.signum(target) + kV * target + kP * (target - measured);
  }

  //Derivative on the measurement, so a target change gives no kick
  public double positionVolts(double measured, double measuredRate, double target) {
    double error = target - measured;
    return kS * Clamp.clamp(error, -1, 1) + kP * error - kD * measuredRate;
  }

  public static double toPower(double volts, double batteryVolts) {
    return Clamp.clamp(volts / batteryVolts, -1, 1);
  }
}
