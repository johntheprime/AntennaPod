package de.danoeh.antennapod.opinionated.ui;

import android.app.Dialog;
import android.content.Context;
import android.os.Bundle;
import android.text.format.DateFormat;
import android.util.TypedValue;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.DialogFragment;
import androidx.fragment.app.FragmentManager;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.slider.Slider;
import com.google.android.material.timepicker.MaterialTimePicker;
import com.google.android.material.timepicker.TimeFormat;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayPreferences;
import de.danoeh.antennapod.opinionated.autoplay.AutoPlayVolumeRule;
import java.util.ArrayList;
import java.util.List;

public class AutoPlayVolumeScheduleDialogFragment extends DialogFragment {
    public static final String TAG = "AutoPlayVolumeScheduleDialog";
    public static final String RESULT_KEY = "autoPlayVolumeScheduleChanged";
    private static final int DEFAULT_START_MINUTES = 22 * 60;
    private static final int DEFAULT_END_MINUTES = 7 * 60;
    private static final int DEFAULT_VOLUME = 50;
    private LinearLayout rulesContainer;

    public static void show(FragmentManager fragmentManager) {
        if (fragmentManager.findFragmentByTag(TAG) == null) {
            new AutoPlayVolumeScheduleDialogFragment().show(fragmentManager, TAG);
        }
    }

    @NonNull
    @Override
    public Dialog onCreateDialog(@Nullable Bundle savedInstanceState) {
        Context context = requireContext();
        rulesContainer = new LinearLayout(context);
        rulesContainer.setOrientation(LinearLayout.VERTICAL);
        rulesContainer.setPadding(dp(24), dp(8), dp(24), dp(8));
        ScrollView scrollView = new ScrollView(context);
        scrollView.addView(rulesContainer);
        return new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.opinionated_pref_auto_play_volume_schedule_title)
                .setView(scrollView)
                .setPositiveButton(R.string.opinionated_auto_play_schedule_add, null)
                .setNegativeButton(R.string.opinionated_auto_play_schedule_close, null)
                .create();
    }

    @Override
    public void onStart() {
        super.onStart();
        AlertDialog dialog = (AlertDialog) requireDialog();
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)
                .setOnClickListener(v -> showCreateStartPicker());
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)
                .setOnClickListener(v -> dismiss());
        refreshRules();
    }

    private void refreshRules() {
        if (rulesContainer == null) {
            return;
        }
        rulesContainer.removeAllViews();
        Context context = requireContext();
        List<AutoPlayVolumeRule> rules = AutoPlayPreferences.getVolumeRules(context);
        if (rules.isEmpty()) {
            rulesContainer.addView(createMessageView(R.string.opinionated_pref_auto_play_volume_schedule_empty));
            return;
        }
        for (int index = 0; index < rules.size(); index++) {
            AutoPlayVolumeRule rule = rules.get(index);
            TextView row = new TextView(context);
            row.setText(OpinionatedPlaybackPreferences.describeRule(context, rule));
            row.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
            row.setPadding(dp(8), dp(12), dp(8), dp(12));
            TypedValue selectable = new TypedValue();
            if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, selectable, true)) {
                row.setBackgroundResource(selectable.resourceId);
            }
            int ruleIndex = index;
            row.setOnClickListener(v -> showRuleActions(ruleIndex));
            rulesContainer.addView(row);
        }
        rulesContainer.addView(createMessageView(R.string.opinionated_auto_play_schedule_overlap_hint));
    }

    private TextView createMessageView(int stringRes) {
        TextView textView = new TextView(requireContext());
        textView.setText(stringRes);
        textView.setPadding(dp(8), dp(12), dp(8), dp(12));
        return textView;
    }

    private void showRuleActions(int index) {
        AutoPlayVolumeRule rule = getRule(index);
        if (rule == null) {
            return;
        }
        Context context = requireContext();
        String[] actions = {
                context.getString(R.string.opinionated_auto_play_schedule_edit_start),
                context.getString(R.string.opinionated_auto_play_schedule_edit_end),
                context.getString(R.string.opinionated_auto_play_schedule_edit_volume),
                context.getString(R.string.opinionated_auto_play_schedule_delete)
        };
        new MaterialAlertDialogBuilder(context)
                .setTitle(OpinionatedPlaybackPreferences.describeRule(context, rule))
                .setItems(actions, (dialog, which) -> {
                    if (which == 0) {
                        showTimePicker(index, true);
                    } else if (which == 1) {
                        showTimePicker(index, false);
                    } else if (which == 2) {
                        showVolumeDialog(index);
                    } else {
                        deleteRule(index);
                    }
                })
                .setNegativeButton(R.string.opinionated_auto_play_schedule_close, null)
                .show();
    }

    private void showTimePicker(int index, boolean start) {
        AutoPlayVolumeRule rule = getRule(index);
        if (rule == null) {
            return;
        }
        int initialMinutes = start ? rule.getStartMinutes() : rule.getEndMinutes();
        int titleRes = start
                ? R.string.opinionated_auto_play_schedule_start_time
                : R.string.opinionated_auto_play_schedule_end_time;
        showTimePicker(initialMinutes, titleRes, minutes -> updateRule(index,
                start ? minutes : rule.getStartMinutes(),
                start ? rule.getEndMinutes() : minutes,
                rule.getVolumePercent()));
    }

    private void showTimePicker(int initialMinutes, int titleRes, TimePickCallback callback) {
        MaterialTimePicker picker = new MaterialTimePicker.Builder()
                .setTimeFormat(DateFormat.is24HourFormat(requireContext())
                        ? TimeFormat.CLOCK_24H : TimeFormat.CLOCK_12H)
                .setHour(initialMinutes / 60)
                .setMinute(initialMinutes % 60)
                .setInputMode(MaterialTimePicker.INPUT_MODE_CLOCK)
                .setTitleText(titleRes)
                .build();
        picker.addOnPositiveButtonClickListener(v ->
                callback.onTimePicked(picker.getHour() * 60 + picker.getMinute()));
        picker.show(getParentFragmentManager(), TAG + "_time");
    }

    private void showCreateStartPicker() {
        showTimePicker(DEFAULT_START_MINUTES, R.string.opinionated_auto_play_schedule_start_time,
                startMinutes -> showCreateEndPicker(startMinutes));
    }

    private void showCreateEndPicker(int startMinutes) {
        showTimePicker(DEFAULT_END_MINUTES, R.string.opinionated_auto_play_schedule_end_time,
                endMinutes -> showCreateVolumeDialog(startMinutes, endMinutes));
    }

    private void showCreateVolumeDialog(int startMinutes, int endMinutes) {
        showVolumeDialog(false, DEFAULT_VOLUME, volume -> addRule(
                new AutoPlayVolumeRule(startMinutes, endMinutes, volume)));
    }

    private void showVolumeDialog(int index) {
        AutoPlayVolumeRule rule = getRule(index);
        if (rule == null) {
            return;
        }
        showVolumeDialog(rule.isSuppressPlayback(), rule.getVolumePercent(), volume ->
                updateRule(index, rule.getStartMinutes(), rule.getEndMinutes(), volume));
    }

    private void showVolumeDialog(boolean suppress, int currentVolume, VolumeCallback callback) {
        Context context = requireContext();
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(16), dp(24), dp(8));
        int initialVolume = suppress ? DEFAULT_VOLUME : currentVolume;
        TextView volumeLabel = new TextView(context);
        volumeLabel.setText(context.getString(R.string.opinionated_pref_auto_play_volume_percent, initialVolume));
        container.addView(volumeLabel);
        Slider slider = new Slider(context);
        slider.setValueFrom(0f);
        slider.setValueTo(100f);
        slider.setStepSize(1f);
        slider.setValue(initialVolume);
        slider.setEnabled(!suppress);
        slider.addOnChangeListener((sliderView, value, fromUser) -> volumeLabel.setText(
                context.getString(R.string.opinionated_pref_auto_play_volume_percent, Math.round(value))));
        container.addView(slider);
        MaterialSwitch suppressSwitch = new MaterialSwitch(context);
        suppressSwitch.setText(R.string.opinionated_pref_auto_play_volume_suppress);
        suppressSwitch.setChecked(suppress);
        suppressSwitch.setOnCheckedChangeListener((buttonView, isChecked) -> slider.setEnabled(!isChecked));
        container.addView(suppressSwitch);
        new MaterialAlertDialogBuilder(context)
                .setTitle(R.string.opinionated_auto_play_schedule_volume)
                .setView(container)
                .setPositiveButton(android.R.string.ok, (dialog, which) -> {
                    int volume = suppressSwitch.isChecked()
                            ? AutoPlayVolumeRule.SUPPRESS
                            : Math.round(slider.getValue());
                    callback.onVolumePicked(volume);
                })
                .setNegativeButton(android.R.string.cancel, null)
                .show();
    }

    @Nullable
    private AutoPlayVolumeRule getRule(int index) {
        List<AutoPlayVolumeRule> rules = AutoPlayPreferences.getVolumeRules(requireContext());
        if (index < 0 || index >= rules.size()) {
            return null;
        }
        return rules.get(index);
    }

    private void addRule(AutoPlayVolumeRule rule) {
        List<AutoPlayVolumeRule> rules = new ArrayList<>(AutoPlayPreferences.getVolumeRules(requireContext()));
        rules.add(rule);
        saveRules(rules);
    }

    private void updateRule(int index, int startMinutes, int endMinutes, int volumePercent) {
        List<AutoPlayVolumeRule> rules = new ArrayList<>(AutoPlayPreferences.getVolumeRules(requireContext()));
        if (index < 0 || index >= rules.size()) {
            return;
        }
        rules.set(index, new AutoPlayVolumeRule(startMinutes, endMinutes, volumePercent));
        saveRules(rules);
    }

    private void deleteRule(int index) {
        List<AutoPlayVolumeRule> rules = new ArrayList<>(AutoPlayPreferences.getVolumeRules(requireContext()));
        if (index < 0 || index >= rules.size()) {
            return;
        }
        rules.remove(index);
        saveRules(rules);
    }

    private void saveRules(List<AutoPlayVolumeRule> rules) {
        AutoPlayPreferences.saveVolumeRules(requireContext(), rules);
        refreshRules();
        getParentFragmentManager().setFragmentResult(RESULT_KEY, new Bundle());
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private interface TimePickCallback {
        void onTimePicked(int minutes);
    }

    private interface VolumeCallback {
        void onVolumePicked(int volumePercent);
    }
}
