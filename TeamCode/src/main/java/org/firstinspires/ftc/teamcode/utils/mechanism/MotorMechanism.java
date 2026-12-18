package org.firstinspires.ftc.teamcode.utils.mechanism;

import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;

import org.firstinspires.ftc.teamcode.utils.helpers.Clamp;
import org.firstinspires.ftc.teamcode.utils.helpers.Controller;
import org.firstinspires.ftc.teamcode.utils.helpers.RobotBase;

public class MotorMechanism extends Mechanism implements VoltageDriven{
    public final DcMotorEx motor;
    public final double minEncoderPos;
    public final double maxEncoderPos;
    public double toEncoderPos(double angle){
        return ((maxEncoderPos - minEncoderPos)/(maxPos - minPos))*(angle - minPos)+minEncoderPos;
    }
    public double toUnits(double encoderPos){
        return ((maxPos - minPos)/(maxEncoderPos - minEncoderPos))*(encoderPos - minEncoderPos)+minPos;
    }

    /**
     * @param motor the motor to be controlled (the constructor sets the run mode; apply other settings e.g. direction, zero power behavior, etc.)
     * @param minPos the minimum position in whatever units
     * @param maxPos the maximum position in units
     * @param minEncoderPos the minimum position in encoder pulses
     * @param maxEncoderPos the maximum position in encoder pulses
     * @param maxVel the maximum velocity in degrees per second
     * @param controller the controller to be used (NOTE: If using a custom controller, the setPos method must be called every loop)
     */
    public MotorMechanism(DcMotorEx motor,
                          double minPos, double maxPos,
                          double minEncoderPos, double maxEncoderPos,
                          double maxVel,
                          Controller controller
    ){
        super(minPos, maxPos, maxVel, controller);
        this.motor = motor;
        this.minEncoderPos = minEncoderPos;
        this.maxEncoderPos = maxEncoderPos;
        if(controller == null) {
            motor.setTargetPosition(motor.getCurrentPosition());
            motor.setMode(DcMotor.RunMode.RUN_TO_POSITION);
        }
        else{
            motor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        }
    }

    public MotorMechanism(DcMotorEx motor, double minPos, double maxPos, double minEncoderPos, double maxEncoderPos, double maxVel){
        this(motor, minPos, maxPos, minEncoderPos, maxEncoderPos, maxVel, null);
    }

    @Override
    public void setPos(double pos, double maxVel){
        targetPos = Clamp.clamp(pos, minPos, maxPos);
        targetVel = maxVel;
        if(!usingCustomController) {
            motor.setTargetPosition((int) Clamp.clamp(toEncoderPos(pos), minEncoderPos, maxEncoderPos));
            motor.setMode(DcMotor.RunMode.RUN_TO_POSITION);
            motor.setVelocity(Math.abs(((maxEncoderPos - minEncoderPos)/(maxPos - minPos))*maxVel));
        }
        else{
            setVolts(controller.positionVolts(getPos(), getVel(), targetPos));
        }
    }

    //Follows a moving target; without a custom controller the rate is ignored
    public void track(double pos, double rate){
        if(!usingCustomController) {
            setPos(pos);
            return;
        }
        targetPos = Clamp.clamp(pos, minPos, maxPos);
        setVolts(controller.positionVolts(getPos(), getVel(), targetPos, targetPos == pos ? rate : 0));
    }

    @Override
    public void setVolts(double volts){
        motor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        motor.setPower(Controller.toPower(volts, RobotBase.batteryVolts()));
    }

    @Override
    public double unitsPerTick(){
        return Math.abs((maxPos - minPos)/(maxEncoderPos - minEncoderPos));
    }

    @Override
    public void stopSoftwareControl(){
        if(usingCustomController) motor.setPower(0);
    }

    @Override
    public double getPos(){
        return toUnits(motor.getCurrentPosition());
    }

    @Override
    public double getVel(){
        return motor.getVelocity()*((maxPos - minPos)/(maxEncoderPos - minEncoderPos));
    }
}
