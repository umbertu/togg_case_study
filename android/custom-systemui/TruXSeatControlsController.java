package com.android.systemui.car.hvac;

import com.android.systemui.car.systembar.element.CarSystemBarElementController;
import com.android.systemui.car.systembar.element.CarSystemBarElementStateController;
import com.android.systemui.car.systembar.element.CarSystemBarElementStatusBarDisableController;

import dagger.assisted.Assisted;
import dagger.assisted.AssistedFactory;
import dagger.assisted.AssistedInject;

public class TruXSeatControlsController extends
        CarSystemBarElementController<TruXSeatControlsView> {
    private final HvacController mHvacController;

    @AssistedInject
    public TruXSeatControlsController(@Assisted TruXSeatControlsView view,
            CarSystemBarElementStatusBarDisableController disableController,
            CarSystemBarElementStateController stateController,
            HvacController hvacController) {
        super(view, disableController, stateController);
        mHvacController = hvacController;
    }

    @AssistedFactory
    public interface Factory extends CarSystemBarElementController.Factory<
            TruXSeatControlsView, TruXSeatControlsController> {
    }

    @Override
    protected void onViewAttached() {
        super.onViewAttached();
        mHvacController.registerHvacViews(mView);
    }

    @Override
    protected void onViewDetached() {
        mHvacController.unregisterViews(mView);
        super.onViewDetached();
    }
}