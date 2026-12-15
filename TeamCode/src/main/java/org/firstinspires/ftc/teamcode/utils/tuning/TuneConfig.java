package org.firstinspires.ftc.teamcode.utils.tuning;

import com.acmerobotics.dashboard.config.Config;

//Tuner defaults shared by every mechanism. Position settings are fractions of the mechanism's travel.
@Config
public class TuneConfig {
  //Preflight and safety
  public static double preflightSeconds = 0.6;
  public static double minBatteryVolts = 11.5;
  public static double abortBatteryVolts = 9;
  public static double loopStallSeconds = 0.25;
  public static double maxVolts = 12;
  public static double topFraction = 0.5;
  public static double limitMarginRoomFraction = 0.2;
  public static double stallSeconds = 1;

  //Motion detection
  public static double motionTicks = 3;
  public static double motionTicksPerSecond = 20;

  //Breakaway
  public static double breakawayRatePosition = 0.1;
  public static double breakawayRateVelocity = 0.1;
  public static double restSeconds = 0.3;
  public static double restTimeoutSeconds = 10;

  //Identify (staircase)
  public static int levels = 6;
  public static double holdTaus = 5;
  public static double maxHoldSeconds = 60;
  public static double bottomFactor = 1.5;
  public static double minFitR2 = 0.98;

  //Relay
  public static double relayVoltsPosition = 4;
  public static double relayVoltsVelocity = 3;
  public static double relayHysteresisRoomFraction = 0.2;
  public static double relayHysteresisVelocityFraction = 0.02;
  public static int relayCycles = 5;
  public static double maxRelaySeconds = 60;
  public static double spinUpTimeoutSeconds = 4;
  public static double relayRoomFraction = 0.03;

  //Position plant fit (kV, kA, Td) on the relay samples
  public static double plantFitSeconds = 6;
  public static double plantFitWarnError = 0.05;

  //Gain rules (see the plan page, "Relay tune")
  public static double rPosition = 0.9;
  public static double phaseMarginDeg = 60;
  public static double rVelocity = 0.6;
}
