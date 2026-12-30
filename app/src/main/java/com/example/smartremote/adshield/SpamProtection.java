package com.example.smartremote.adshield;

import android.app.Activity;
import android.app.role.RoleManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.text.InputType;
import android.widget.EditText;

import androidx.appcompat.app.AlertDialog;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import java.util.HashSet;
import java.util.Set;

public final class SpamProtection {
    static final String PREFS = "spam_protection";
    static final String BLOCKED_NUMBERS = "blocked_numbers";
    static final String BLOCK_FAILED = "block_failed_verification";

    private SpamProtection() {}

    static String normalize(String input) {
        if (input == null) return "";
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < input.length(); i++) {
            char c = input.charAt(i);
            if (Character.isDigit(c)) out.append(Character.digit(c, 10));
            else if (c == '+' && out.length() == 0) out.append(c);
        }
        return out.toString();
    }

    public static void show(Activity activity) {
        if (Build.VERSION.SDK_INT < 29) {
            new MaterialAlertDialogBuilder(activity)
                    .setTitle("Spam call protection unavailable")
                    .setMessage("Android call screening requires Android 10 or later.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        RoleManager roles = activity.getSystemService(RoleManager.class);
        if (roles == null || !roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)) {
            new MaterialAlertDialogBuilder(activity).setTitle("Call protection unavailable")
                    .setMessage("This device does not offer call screening.")
                    .setPositiveButton("OK", null).show();
            return;
        }
        boolean enabled = roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
        SharedPreferences prefs = activity.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        Set<String> current = prefs.getStringSet(BLOCKED_NUMBERS, java.util.Collections.emptySet());
        LinearLayout controls = new LinearLayout(activity);
        controls.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (activity.getResources().getDisplayMetrics().density * 20);
        controls.setPadding(pad, 0, pad, 0);
        if (Build.VERSION.SDK_INT >= 30) {
            CheckBox failed = new CheckBox(activity);
            failed.setText("Also block calls that fail carrier number verification");
            failed.setChecked(prefs.getBoolean(BLOCK_FAILED, false));
            failed.setOnCheckedChangeListener((button, checked) ->
                    prefs.edit().putBoolean(BLOCK_FAILED, checked).apply());
            controls.addView(failed);
        }
        EditText field = new EditText(activity);
        field.setHint("Phone number to block");
        field.setInputType(InputType.TYPE_CLASS_PHONE);
        controls.addView(field);
        android.widget.Button manage = new android.widget.Button(activity);
        manage.setText("Blocked numbers (" + current.size() + ")");
        manage.setEnabled(!current.isEmpty());
        controls.addView(manage);
        AlertDialog dialog = new MaterialAlertDialogBuilder(activity)
                .setTitle("Spam call protection")
                .setMessage(enabled ? "Screening incoming calls. Use the number format shown by your carrier."
                        : "Enable Android call screening to use these rules.")
                .setView(controls)
                .setNeutralButton(enabled ? null : "Enable", (d, which) ->
                        activity.startActivityForResult(roles.createRequestRoleIntent(RoleManager.ROLE_CALL_SCREENING), 4307))
                .setNegativeButton("Close", null)
                .setPositiveButton("Add number", null)
                .create();
        manage.setOnClickListener(v -> {
            String[] numbers = current.toArray(new String[0]);
            java.util.Arrays.sort(numbers);
            new MaterialAlertDialogBuilder(activity).setTitle("Select a number to unblock")
                    .setItems(numbers, (d, index) -> {
                        Set<String> updated = new HashSet<>(current);
                        updated.remove(numbers[index]);
                        prefs.edit().putStringSet(BLOCKED_NUMBERS, updated).apply();
                        dialog.dismiss();
                        show(activity);
                    }).setNegativeButton("Cancel", null).show();
        });
        dialog.setOnShowListener(unused -> dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String number = normalize(field.getText().toString());
            if (!number.matches("[+]?[0-9]{3,15}")) {
                field.setError("Enter a phone number");
                return;
            }
            Set<String> updated = new HashSet<>(current);
            updated.add(number);
            prefs.edit().putStringSet(BLOCKED_NUMBERS, updated).apply();
            dialog.dismiss();
            show(activity);
        }));
        dialog.show();
    }
}
