package com.webry.agentstack.Activities;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Handler;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.webry.agentstack.Gateway.GatewayStore;
import com.webry.agentstack.R;

public class SplashActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        // Create a SharedPreferences object
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);

        boolean isInstructionChecked = sharedPreferences.getBoolean("instruction_check", false);
        boolean isDeviceConnected = sharedPreferences.getBoolean("device_connected", false);
        String baseUrl = sharedPreferences.getString("base_url", "");
        String fatchApiKey = sharedPreferences.getString("fatch_api_key", "");

        // Handler to delay the transition after 3 seconds
        new Handler().postDelayed(new Runnable() {
            @Override
            public void run() {
                if (GatewayStore.of(SplashActivity.this).connected()) {
                    startActivity(new Intent(SplashActivity.this, GatewayActivity.class));
                    finish();
                } else if (!isInstructionChecked) {
                    // Go to InstructionActivity if instruction not completed
                    Intent instructionIntent = new Intent(SplashActivity.this, InstructionActivity.class);
                    startActivity(instructionIntent);
                    finish();
                } else {
                    // Instruction completed, now check device connection
                    if (isDeviceConnected) {
                        // Go to MainActivity if device is connected
                        Intent mainIntent = new Intent(SplashActivity.this, DashboardActivity.class);
                        startActivity(mainIntent);
                        finish();
                    } else {
                        // Go to ConnectDeviceActivity if device not connected
                        Intent connectIntent = new Intent(SplashActivity.this, ConnectDeviceActivity.class);
                        startActivity(connectIntent);
                        finish();
                    }
                }
            }
        }, 3000); // 3 seconds delay
    }
}
