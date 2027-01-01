package de.danoeh.antennapod.opinionated.ui;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import de.danoeh.antennapod.opinionated.R;
import de.danoeh.antennapod.ui.common.IntentUtils;
import de.danoeh.antennapod.ui.preferences.screen.bugreport.BugReportFragment;

public class OpinionatedBugReportFragment extends BugReportFragment {
    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        TextView userMessageLabel = view.findViewById(R.id.userMessageLabel);
        userMessageLabel.setText(R.string.opinionated_report_bug_message);
        view.findViewById(R.id.openForumButton).setVisibility(View.GONE);
        view.findViewById(R.id.openGithubButton).setOnClickListener(buttonView ->
                IntentUtils.openInBrowser(requireContext(), "https://github.com/johntheprime/AntennaPod/issues"));
    }
}
