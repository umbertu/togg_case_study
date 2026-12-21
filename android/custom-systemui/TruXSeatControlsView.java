package com.android.systemui.car.hvac;

import android.content.Context;
import android.util.AttributeSet;
import android.widget.LinearLayout;

import com.android.systemui.car.systembar.element.CarSystemBarElement;
import com.android.systemui.car.systembar.element.CarSystemBarElementFlags;

public class TruXSeatControlsView extends LinearLayout implements CarSystemBarElement {
    private final int mDisableFlags;
    private final int mDisable2Flags;
    private final boolean mDisableForLockTask;

    public TruXSeatControlsView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mDisableFlags = CarSystemBarElementFlags
                .getStatusBarManagerDisableFlagsFromAttributes(context, attrs);
        mDisable2Flags = CarSystemBarElementFlags
                .getStatusBarManagerDisable2FlagsFromAttributes(context, attrs);
        mDisableForLockTask = CarSystemBarElementFlags
                .getDisableForLockTaskModeLockedFromAttributes(context, attrs);
    }

    @Override
    public Class<?> getElementControllerClass() {
        return TruXSeatControlsController.class;
    }

    @Override
    public int getSystemBarDisableFlags() {
        return mDisableFlags;
    }

    @Override
    public int getSystemBarDisable2Flags() {
        return mDisable2Flags;
    }

    @Override
    public boolean disableForLockTaskModeLocked() {
        return mDisableForLockTask;
    }
}