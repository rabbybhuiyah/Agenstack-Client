package com.webry.agentstack.Activities;

import android.Manifest;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.PowerManager;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.webry.agentstack.R;

public class SettingActivity extends AppCompatActivity {

    private static final int REQUEST_CODE_OVERLAY_PERMISSION = 1001;
    private static final int SMS_PHONE_PERMISSION_REQUEST_CODE = 1002;
    private static final String TAG = "SettingActivity";

    TextView btnGrantPhoneSmsPermissionText;
    private LinearLayout btnGrantPhoneSmsPermission, btnClearData, backButton;
    View BackArrow, permissionView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_setting);
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });
        // Initialize buttons

        backButton = findViewById(R.id.backButton);
        permissionView = findViewById(R.id.permissionView);
        BackArrow = findViewById(R.id.BackArrow);
        btnGrantPhoneSmsPermission = findViewById(R.id.btnGrantPhoneSmsPermission);
        btnClearData = findViewById(R.id.btnClearData);
        btnGrantPhoneSmsPermissionText = findViewById(R.id.btnGrantPhoneSmsPermissionText);

        backButton.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(SettingActivity.this, DashboardActivity.class);
                startActivity(intent);
            }
        });
        // Set click listeners
        btnGrantPhoneSmsPermission.setOnClickListener(v -> requestPhoneSmsPermissions());
        btnClearData.setOnClickListener(v -> showClearDataConfirmationDialog());

        BackArrow.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                Intent intent = new Intent(SettingActivity.this, DashboardActivity.class);
                startActivity(intent);
            }
        });

        // Update all button states
        updateButtonStates();
    }

    private void showClearDataConfirmationDialog() {
        // Create a dialog instance
        Dialog ClearDataDialog = new Dialog(this);
        // Set the content view to your custom layout
        ClearDataDialog.setContentView(R.layout.clear_data_dialog);
        // Set the dialog to be non-cancelable (background touch won't dismiss the dialog)
        ClearDataDialog.setCancelable(false);
        // Make the background transparent
        ClearDataDialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        // Set dialog size to full screen
        ClearDataDialog.getWindow().setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        // Set button listeners
        LinearLayout noButton = ClearDataDialog.findViewById(R.id.noBTN);
        LinearLayout yesButton = ClearDataDialog.findViewById(R.id.yesBTN);

        noButton.setOnClickListener(v -> ClearDataDialog.dismiss());
        yesButton.setOnClickListener(v -> {
            clearAppData();
        });
        // Show the dialog
        ClearDataDialog.show();
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Update buttons when returning from permission screens
        updateButtonStates();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == SMS_PHONE_PERMISSION_REQUEST_CODE) {
            updatePhoneSmsPermissionButton();
        }
    }

    private void updateButtonStates() {
        updatePhoneSmsPermissionButton();
    }


    private void updatePhoneSmsPermissionButton() {
        if (hasPhoneSmsPermissions()) {
            btnGrantPhoneSmsPermission.setBackgroundResource(R.drawable.btn_success);
            btnGrantPhoneSmsPermission.setClickable(false);
            btnGrantPhoneSmsPermissionText.setText("Permissions Already Granted");
            permissionView.setBackgroundResource(R.drawable.green_check);
        } else {
            btnGrantPhoneSmsPermissionText.setText("Grant Phone & SMS Permissions");
        }
    }


    private boolean hasPhoneSmsPermissions() {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
                (Build.VERSION.SDK_INT < Build.VERSION_CODES.O ||
                        ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_NUMBERS) == PackageManager.PERMISSION_GRANTED) &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED;
    }


    private void requestPhoneSmsPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.SEND_SMS,
                            Manifest.permission.READ_SMS,
                            Manifest.permission.READ_PHONE_STATE,
                            Manifest.permission.READ_PHONE_NUMBERS
                    },
                    SMS_PHONE_PERMISSION_REQUEST_CODE);
        } else {
            ActivityCompat.requestPermissions(this,
                    new String[]{
                            Manifest.permission.SEND_SMS,
                            Manifest.permission.READ_SMS,
                            Manifest.permission.READ_PHONE_STATE
                    },
                    SMS_PHONE_PERMISSION_REQUEST_CODE);
        }
    }

    private void clearAppData() {
        try {
            // Clear battery optimization whitelist
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
                if (pm != null && pm.isIgnoringBatteryOptimizations(getPackageName())) {
                    Intent intent = new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS);
                    intent.setData(Uri.parse("package:" + getPackageName()));
                    startActivity(intent);
                }
            }

            // Clear overlay permission
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && Settings.canDrawOverlays(this)) {
                Intent intent = new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            }

            // Clear app data
            Runtime.getRuntime().exec("pm clear " + getPackageName());

            Toast.makeText(this, "App data cleared. Please restart the app.", Toast.LENGTH_LONG).show();
            finishAffinity(); // Close all Activities
        } catch (Exception e) {
            Log.e(TAG, "Error clearing app data", e);
            Toast.makeText(this, "Error clearing data: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }


    @Override
    public void onBackPressed() {
        super.onBackPressed();
        Intent intent = new Intent(SettingActivity.this, DashboardActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_NEW_TASK);
        startActivity(intent);
        finish();
    }

}