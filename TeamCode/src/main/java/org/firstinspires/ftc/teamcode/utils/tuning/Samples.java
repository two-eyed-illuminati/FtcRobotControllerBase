package org.firstinspires.ftc.teamcode.utils.tuning;

import java.util.Arrays;

//Growable (t, y, u) log: time, measurement and commanded volts
public class Samples {
  public double[] t = new double[256];
  public double[] y = new double[256];
  public double[] u = new double[256];
  public int size = 0;

  public void add(double time, double measured, double volts) {
    if (size == t.length) {
      t = Arrays.copyOf(t, size * 2);
      y = Arrays.copyOf(y, size * 2);
      u = Arrays.copyOf(u, size * 2);
    }
    t[size] = time;
    y[size] = measured;
    u[size] = volts;
    size++;
  }

  public void clear() {
    size = 0;
  }

  public double lastT() {
    return size == 0 ? 0 : t[size - 1];
  }
}
