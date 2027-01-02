package de.danoeh.antennapod.opinionated.ui;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.util.Log;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.opinionated.R;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

public final class WhatsNew {
    private static final String TAG = "OpinionatedWhatsNew";
    private static final String ASSET_NAME = "opinionated-release-notes.json";
    private static final String PREF_NAME = "opinionated_whats_new";
    private static final String PREF_LAST_SEEN_VERSION = "last_seen_version";

    private WhatsNew() {
    }

    public static String getCurrentVersion(Context context) {
        try {
            String versionName = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return versionName == null ? "" : toSemver(versionName);
        } catch (PackageManager.NameNotFoundException e) {
            return "";
        }
    }

    static String toSemver(String versionName) {
        int separator = versionName.indexOf('+');
        return separator >= 0 ? versionName.substring(0, separator) : versionName;
    }

    public static List<String> getReleaseNotes(Context context, String version) {
        if (version == null || version.isEmpty()) {
            return Collections.emptyList();
        }
        try (InputStream input = context.getAssets().open(ASSET_NAME);
                BufferedReader reader = new BufferedReader(
                        new InputStreamReader(input, StandardCharsets.UTF_8))) {
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) {
                json.append(line).append('\n');
            }
            JSONObject notesByVersion = new JSONObject(json.toString());
            JSONArray notes = notesByVersion.optJSONArray(version);
            if (notes == null) {
                return Collections.emptyList();
            }
            List<String> result = new ArrayList<>();
            for (int index = 0; index < notes.length(); index++) {
                String note = notes.optString(index, "").trim();
                if (!note.isEmpty()) {
                    result.add(note);
                }
            }
            return result;
        } catch (IOException | JSONException e) {
            Log.e(TAG, "Could not read release notes", e);
            return Collections.emptyList();
        }
    }

    public static boolean shouldShow(Context context) {
        String version = getCurrentVersion(context);
        return !version.isEmpty()
                && !getReleaseNotes(context, version).isEmpty()
                && !version.equals(getPreferences(context).getString(PREF_LAST_SEEN_VERSION, null));
    }

    public static void markShown(Context context) {
        String version = getCurrentVersion(context);
        if (!version.isEmpty()) {
            getPreferences(context).edit().putString(PREF_LAST_SEEN_VERSION, version).apply();
        }
    }

    public static void showIfNeeded(Context context) {
        if (!(context instanceof Activity) || !shouldShow(context)) {
            return;
        }
        Activity activity = (Activity) context;
        if (activity.isFinishing()) {
            return;
        }
        String version = getCurrentVersion(context);
        List<String> notes = getReleaseNotes(context, version);
        markShown(context);
        showNotesDialog(activity, version, notes);
    }

    public static void showCurrentReleaseNotes(Context context) {
        String version = getCurrentVersion(context);
        List<String> notes = getReleaseNotes(context, version);
        if (notes.isEmpty()) {
            new MaterialAlertDialogBuilder(context)
                    .setTitle(R.string.opinionated_whats_new_pref_title)
                    .setMessage(R.string.opinionated_whats_new_unavailable)
                    .setPositiveButton(R.string.opinionated_whats_new_close, null)
                    .show();
            return;
        }
        showNotesDialog(context, version, notes);
    }

    private static void showNotesDialog(Context context, String version, List<String> notes) {
        StringBuilder message = new StringBuilder();
        for (String note : notes) {
            if (message.length() > 0) {
                message.append("\n\n");
            }
            message.append("• ").append(note);
        }
        new MaterialAlertDialogBuilder(context)
                .setTitle(context.getString(R.string.opinionated_whats_new_title, version))
                .setMessage(message.toString())
                .setPositiveButton(R.string.opinionated_whats_new_close, null)
                .show();
    }

    private static SharedPreferences getPreferences(Context context) {
        return context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE);
    }
}
