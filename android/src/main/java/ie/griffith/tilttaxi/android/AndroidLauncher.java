package ie.griffith.tilttaxi.android;

import android.os.Bundle;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;
import ie.griffith.tilttaxi.TaxiGame;

/** Launches the Android application. */
public class AndroidLauncher extends AndroidApplication {
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AndroidApplicationConfiguration configuration = new AndroidApplicationConfiguration();
        configuration.useImmersiveMode = true; // Recommended, but not required.

        SettingsStore settings = new SettingsStore(this);
        boolean busyTraffic = getSharedPreferences("difficulty", MODE_PRIVATE)
            .getInt("traffic", 0) == 1;

        configuration.useAccelerometer = settings.getUseTilt();

//        initialize(new TaxiGame(), configuration);
        initialize(new TaxiGame(
            busyTraffic,
            settings.getUseTilt(),
            settings.getSensitivityLevel(),
            settings.getFlipPedals()
        ), configuration);
    }
}
