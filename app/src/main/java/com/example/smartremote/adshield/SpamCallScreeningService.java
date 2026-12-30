package com.example.smartremote.adshield;

import android.telecom.Call;
import android.telecom.CallScreeningService;

import java.util.Set;

/** Apply the local block list and the optional carrier verification rule. */
public final class SpamCallScreeningService extends CallScreeningService {
    @Override
    public void onScreenCall(Call.Details details) {
        if (android.os.Build.VERSION.SDK_INT >= 29 &&
                details.getCallDirection() != Call.Details.DIRECTION_INCOMING) return;
        String number = details.getHandle() == null ? null : details.getHandle().getSchemeSpecificPart();
        Set<String> blocked = getSharedPreferences(SpamProtection.PREFS, MODE_PRIVATE)
                .getStringSet(SpamProtection.BLOCKED_NUMBERS, java.util.Collections.emptySet());
        boolean shouldBlock = number != null && blocked.contains(SpamProtection.normalize(number));
        if (android.os.Build.VERSION.SDK_INT >= 30 &&
                details.getCallerNumberVerificationStatus() == android.telecom.Connection.VERIFICATION_STATUS_FAILED) {
            shouldBlock |= getSharedPreferences(SpamProtection.PREFS, MODE_PRIVATE)
                    .getBoolean(SpamProtection.BLOCK_FAILED, false);
        }
        CallResponse response = new CallResponse.Builder()
                .setDisallowCall(shouldBlock)
                .setRejectCall(shouldBlock)
                .setSkipCallLog(false)
                .setSkipNotification(false)
                .build();
        respondToCall(details, response);
    }
}
