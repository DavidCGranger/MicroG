/*
 * SPDX-License-Identifier: Apache-2.0
 */

package org.microg.gms.gcm;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.security.SecureRandom;

/**
 * GCM registrations in the 2014 form: a c2dm REGISTER that carries only the sender (YouTube 5.5
 * and 5.18, other apps of that time). Google's register endpoint no longer answers them (the app
 * gets SERVICE_NOT_AVAILABLE); it answers the InstanceID form current apps send, with a scope,
 * subtype, client library version and instance id. Such requests get those here before they go
 * out (as X- parameters, like every string extra). The answer stays the plain registration id
 * old apps expect: no kid is added, which would make the reply carry a request id prefix.
 */
public final class LegacyRegistration {
    /** microG's own store of the instance ids made here, one per app package. */
    private static final String PREFERENCES = "gcm_legacy_instance_ids";
    /** The InstanceID client library version current apps report. */
    private static final String CLIENT_VERSION = "iid-9877000";
    /** URL-safe Base64, as InstanceID writes its ids (android.util.Base64 needs Android 2.2). */
    private static final char[] BASE64_URL =
            "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_".toCharArray();

    private LegacyRegistration() {
    }

    /**
     * Adds the InstanceID details to a REGISTER intent from packageName when it has the old form:
     * a sender, but no scope and no kid (an InstanceID request has both). Others stay as they are.
     */
    public static void complete(Context context, String packageName, Intent register) {
        if (register == null || packageName == null) return;
        String sender = register.getStringExtra(GcmConstants.EXTRA_SENDER);
        if (sender == null || sender.length() == 0) return;
        if (register.hasExtra("scope") || register.hasExtra(GcmConstants.EXTRA_KID)) return;
        register.putExtra("scope", "GCM");
        register.putExtra("subtype", sender);
        register.putExtra("cliv", CLIENT_VERSION);
        register.putExtra("appid", instanceId(context, packageName));
    }

    /**
     * A stable instance id for the app, as InstanceID derives one: 11 URL-safe Base64 characters,
     * the first 4 bits 0111 (InstanceID takes them from a key hash). Made once, then kept.
     */
    private static synchronized String instanceId(Context context, String packageName) {
        SharedPreferences preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
        String id = preferences.getString(packageName, null);
        if (id != null) return id;
        byte[] bytes = new byte[9];
        new SecureRandom().nextBytes(bytes);
        bytes[0] = (byte) (0x70 | (bytes[0] & 0x0f));
        // 9 bytes are 12 Base64 characters without padding; the id is the first 11.
        StringBuilder out = new StringBuilder(12);
        for (int i = 0; i < bytes.length; i += 3) {
            int n = ((bytes[i] & 0xff) << 16) | ((bytes[i + 1] & 0xff) << 8) | (bytes[i + 2] & 0xff);
            out.append(BASE64_URL[(n >> 18) & 63]).append(BASE64_URL[(n >> 12) & 63])
                    .append(BASE64_URL[(n >> 6) & 63]).append(BASE64_URL[n & 63]);
        }
        id = out.substring(0, 11);
        preferences.edit().putString(packageName, id).commit();
        return id;
    }
}
