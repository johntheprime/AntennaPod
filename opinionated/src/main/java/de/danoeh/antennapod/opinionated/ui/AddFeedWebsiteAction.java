package de.danoeh.antennapod.opinionated.ui;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import de.danoeh.antennapod.net.common.UrlChecker;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.ui.appstartintent.OnlineFeedviewActivityStarter;
import de.danoeh.antennapod.ui.common.databinding.EditTextDialogBinding;

final class AddFeedWebsiteAction {
    private AddFeedWebsiteAction() {
    }

    static void attach(Fragment fragment, View anchor) {
        ViewGroup parent = (ViewGroup) anchor.getParent();
        View button = LayoutInflater.from(fragment.requireContext())
                .inflate(R.layout.opinionated_add_feed_website_url, parent, false);
        button.setOnClickListener(buttonView -> showDialog(fragment));
        parent.addView(button, parent.indexOfChild(anchor));
    }

    private static void showDialog(Fragment fragment) {
        Context context = fragment.requireContext();
        MaterialAlertDialogBuilder builder = new MaterialAlertDialogBuilder(context);
        builder.setTitle(R.string.opinionated_add_podcast_by_website_url);
        final EditTextDialogBinding dialogBinding = EditTextDialogBinding.inflate(fragment.getLayoutInflater());
        dialogBinding.textInput.setHint(R.string.opinionated_website_address);
        dialogBinding.textInput.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_VARIATION_URI);
        dialogBinding.textInput.addTextChangedListener(new TextWatcher() {
            @Override
            public void afterTextChanged(Editable editable) {
                if (!TextUtils.isEmpty(dialogBinding.textInputLayout.getError())
                        && UrlChecker.isValidUrl(editable.toString())) {
                    dialogBinding.textInputLayout.setError(null);
                }
            }

            @Override
            public void beforeTextChanged(CharSequence charSequence, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence charSequence, int start, int before, int count) {
            }
        });

        ClipboardManager clipboard = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
        final ClipData clipData = clipboard.getPrimaryClip();
        if (clipData != null && clipData.getItemCount() > 0 && clipData.getItemAt(0).getText() != null) {
            final String clipboardContent = clipData.getItemAt(0).getText().toString();
            if (clipboardContent.trim().startsWith("http")) {
                dialogBinding.textInput.setText(clipboardContent.trim());
            }
        }
        builder.setView(dialogBinding.getRoot());
        builder.setPositiveButton(R.string.confirm_label, null);
        builder.setNegativeButton(R.string.cancel_label, null);
        AlertDialog alertDialog = builder.create();
        alertDialog.show();

        alertDialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(buttonView -> {
            Editable inputText = dialogBinding.textInput.getText();
            if (!UrlChecker.isValidUrl(inputText.toString())) {
                dialogBinding.textInputLayout.setError(context.getText(R.string.rss_address_invalid));
                return;
            }
            context.startActivity(new OnlineFeedviewActivityStarter(context, inputText.toString())
                    .withManualUrl().getIntent());
            alertDialog.dismiss();
        });
    }
}
