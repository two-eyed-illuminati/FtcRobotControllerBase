package org.firstinspires.ftc.teamcode.utils.helpers;

//Feedforward + feedback in volts. Gains come from the "Tune <mechanism>" OpModes.
public class Controller {
  public double kS;
  public double kV;
  public double kP;
  public double kD;
  public double kA;

  public Controller(double kS, double kV, double kP, double kD) {
    this(kS, kV, kP, kD, 0);
  }

  public Controller(double kS, double kV, double kP, double kD, double kA) {
    this.kS = kS;
    this.kV = kV;
    this.kP = kP;
    this.kD = kD;
    this.kA = kA;
  }

  public double velocityVolts(double measured, double target) {
    return velocityVolts(measured, target, 0);
  }

  public double velocityVolts(double measured, double target, double targetAccel) {
    return kS * Math.signum(target) + kV * target + kA * targetAccel + kP * (target - measured);
  }

  //Derivative on the measurement, so a target change gives no kick
  public double positionVolts(double measured, double measuredRate, double target) {
    return positionVolts(measured, measuredRate, target, 0);
  }

  public double positionVolts(double measured, double measuredRate, double target, double targetRate) {
    double error = target - measured;
    return kS * Clamp.clamp(error, -1, 1) + kV * targetRate + kP * error - kD * (measuredRate - targetRate);
  }

  public static double toPower(double volts, double batteryVolts) {
    return Clamp.clamp(volts / batteryVolts, -1, 1);
  }
}
