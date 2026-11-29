package ie.griffith.tilttaxi.android;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;

import com.badlogic.gdx.backends.android.AndroidApplication;
import com.badlogic.gdx.backends.android.AndroidApplicationConfiguration;

import ie.griffith.tilttaxi.TaxiGame;

public class AndroidLauncher extends AndroidApplication{
    public static final String RESULT_SCORE = "result_score";
    public static final String RESULT_PICKED_UP = "result_picked_up";
    public static final String RESULT_DROPPED_OFF = "result_dropped_off";
    public static final String RESULT_SATISFACTION = "result_satisfaction";

    @Override
    protected void onCreate(Bundle savedInstanceState){
        super.onCreate(savedInstanceState);

        SettingsStore settings = new SettingsStore(this);
        SharedPreferences difficulty = getSharedPreferences("difficulty", MODE_PRIVATE);

        boolean busyTraffic = difficulty.getInt("traffic", 0) == 1;
        boolean nightCity = difficulty.getInt("map", 0) == 1;

        AndroidApplicationConfiguration configuration = new AndroidApplicationConfiguration();
        configuration.useImmersiveMode = true;
        configuration.useAccelerometer = settings.getUseTilt();

        initialize(new TaxiGame(
            busyTraffic,
            settings.getUseTilt(),
            settings.getSensitivityLevel(),
            settings.getFlipPedals(),
            nightCity,
            this::finishRun
        ), configuration);
    }

    private void finishRun(int score, int pickedUp, int droppedOff, int satisfaction){
        runOnUiThread(() ->{
            if(isFinishing()){
                return;
            }

            Intent result = new Intent();
            result.putExtra(RESULT_SCORE, score);
            result.putExtra(RESULT_PICKED_UP, pickedUp);
            result.putExtra(RESULT_DROPPED_OFF, droppedOff);
            result.putExtra(RESULT_SATISFACTION, satisfaction);
            setResult(RESULT_OK, result);
            finish();
        });
    }
}
