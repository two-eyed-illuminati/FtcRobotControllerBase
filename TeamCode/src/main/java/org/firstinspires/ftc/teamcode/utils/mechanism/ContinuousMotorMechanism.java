package org.firstinspires.ftc.teamcode.utils.mechanism;

import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;

import org.firstinspires.ftc.teamcode.utils.helpers.Clamp;
import org.firstinspires.ftc.teamcode.utils.helpers.Controller;
import org.firstinspires.ftc.teamcode.utils.helpers.RobotBase;

//For a Continuous Motor Mechanism, set/getPos = set/getVel
public class ContinuousMotorMechanism extends Mechanism implements VoltageDriven {
    public final DcMotorEx motor;
    public final double posPerEncoderTick;

    /**
     * @param motor  the motor to be controlled (the constructor sets the run mode; apply other settings e.g. direction, zero power behavior, etc.)
     * @param posPerEncoderTick the position units per encoder tick (e.g. degrees per encoder tick)
     * @param maxVel the maximum velocity in degrees per second
     * @param controller the controller to be used (NOTE: If using a custom controller, the setPos method must be called every loop)
     */
    public ContinuousMotorMechanism(DcMotorEx motor,
                                    double posPerEncoderTick,
                                    double maxVel,
                                    Controller controller
    ) {
        super(-maxVel, maxVel, maxVel, controller);
        this.motor = motor;
        this.posPerEncoderTick = posPerEncoderTick;
        motor.setMode(controller == null
                ? DcMotor.RunMode.RUN_USING_ENCODER
                : DcMotor.RunMode.RUN_WITHOUT_ENCODER);
    }

    public ContinuousMotorMechanism(DcMotorEx motor, double posPerEncoderTick, double maxVel){
        this(motor, posPerEncoderTick, maxVel, null);
    }

    public void setVel(double vel) {
        track(vel, 0);
    }

    //Follows a moving target; without a custom controller the accel is ignored
    public void track(double vel, double accel) {
        targetVel = Clamp.clamp(vel, minPos, maxPos);
        targetPos = targetVel;
        if(!usingCustomController) {
            motor.setMode(DcMotor.RunMode.RUN_USING_ENCODER);
            motor.setVelocity(targetVel / posPerEncoderTick);
        }
        else{
            setVolts(controller.velocityVolts(getVel(), targetVel, targetVel == vel ? accel : 0));
        }
    }

    @Override
    public void stopSoftwareControl(){
        if(usingCustomController) motor.setPower(0);
    }

    public void setVolts(double volts) {
        motor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        motor.setPower(Controller.toPower(volts, RobotBase.batteryVolts()));
    }

    @Override
    public double unitsPerTick() {
        return Math.abs(posPerEncoderTick);
    }
    @Override
    public void setPos(double pos, double maxVel) {
        setVel(pos);
    }

    @Override
    public double getVel() {
        return motor.getVelocity() * posPerEncoderTick;
    }
    @Override
    public double getPos() {
        return getVel();
    }
}
