package com.ungurenko.elkarunner;

import android.view.InputDevice;
import android.view.MotionEvent;

/** Android maps both DualShock and DualSense to standard joystick and gamepad events. */
final class PadInput {
    private int menuDirection;

    static boolean supports(int sources) {
        return (sources & InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD
                || (sources & InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK;
    }

    static float deadZone(MotionEvent event) {
        InputDevice device = event.getDevice();
        InputDevice.MotionRange range = device == null ? null :
                device.getMotionRange(MotionEvent.AXIS_X, event.getSource());
        return range == null ? .16f : Math.min(.45f, Math.max(.16f, range.getFlat()));
    }

    static float steering(float x, float hat, float flat) {
        if (Math.abs(hat) > .5f) return Math.signum(hat);
        float amount = Math.abs(x) - flat;
        if (amount <= 0) return 0;
        return Math.copySign(Math.min(1, amount / (1 - flat)), x);
    }

    // One navigation step per deliberate tilt, even with noisy sticks.
    int navigate(float y) {
        if (Math.abs(y) < .32f) menuDirection = 0;
        if (Math.abs(y) < .62f) return 0;
        int direction = y > 0 ? 1 : -1;
        if (direction == menuDirection) return 0;
        menuDirection = direction;
        return direction;
    }

    void reset() { menuDirection = 0; }
}
