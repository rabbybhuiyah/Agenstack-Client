package com.webry.agentstack.Activities;

import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.ViewFlipper;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.webry.agentstack.R;

public class InstructionActivity extends AppCompatActivity {

    private int currentPage = 1;
    private View dot1, dot2, dot3;
    LinearLayout backButton, nextButton;
    TextView back_button_text, next_button_text;
    private ViewFlipper viewFlipper;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_instruction);

        // Handle window insets (edge-to-edge display)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main), (v, insets) -> {
            Insets systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars());
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom);
            return insets;
        });

        // Initialize views
        back_button_text = findViewById(R.id.back_button_text);
        next_button_text = findViewById(R.id.next_button_text);
        backButton = findViewById(R.id.back_button);
        nextButton = findViewById(R.id.next_button);
        dot1 = findViewById(R.id.dot1);
        dot2 = findViewById(R.id.dot2);
        dot3 = findViewById(R.id.dot3);
        viewFlipper = findViewById(R.id.viewFlipper);

        // Set up button click listeners
        setupButtonListeners();

        // Initialize UI state
        updateUI();
    }

    private void setupButtonListeners() {
        // Next button click handler
        nextButton.setOnClickListener(view -> {
            if (currentPage < 3) {
                navigateToPage(currentPage + 1);
            } else {
                completeOnboarding();
            }
        });

        // Back button click handler
        backButton.setOnClickListener(v -> {
            if (currentPage > 1) {
                navigateToPage(currentPage - 1);
            }
        });
    }

    private void navigateToPage(int newPage) {
        // Set appropriate animations based on direction
        if (newPage > currentPage) {
            // Forward navigation
            viewFlipper.setInAnimation(this, R.anim.slide_in_right_to_left);
            viewFlipper.setOutAnimation(this, R.anim.slide_out_right_to_left);
        } else {
            // Backward navigation
            viewFlipper.setInAnimation(this, R.anim.slide_in_left_to_right);
            viewFlipper.setOutAnimation(this, R.anim.slide_out_left_to_right);
        }

        // Show the next/previous page
        if (newPage > currentPage) {
            viewFlipper.showNext();
        } else {
            viewFlipper.showPrevious();
        }

        currentPage = newPage;
        updateUI();
    }

    private void updateUI() {
        // Update dot indicators
        updateDots();

        // Update button visibility and text
        backButton.setVisibility(currentPage > 1 ? View.VISIBLE : View.INVISIBLE);

        if (currentPage < 3) {
            next_button_text.setText(R.string.next);
        } else {
            next_button_text.setText(R.string.get_finish);
        }
    }

    private void updateDots() {
        dot1.setBackgroundResource(currentPage == 1 ? R.drawable.dot_active : R.drawable.dot_inactive);
        dot2.setBackgroundResource(currentPage == 2 ? R.drawable.dot_active : R.drawable.dot_inactive);
        dot3.setBackgroundResource(currentPage == 3 ? R.drawable.dot_active : R.drawable.dot_inactive);
    }

    private void completeOnboarding() {
        // Mark onboarding as completed
        SharedPreferences sharedPreferences = getSharedPreferences("AppPrefs", MODE_PRIVATE);
        SharedPreferences.Editor editor = sharedPreferences.edit();
        editor.putBoolean("instruction_check", true);
        editor.apply();

        // Start next activity and finish this one
        Intent intent = new Intent(InstructionActivity.this, ConnectDeviceActivity.class);
        startActivity(intent);
        finish();
    }
}