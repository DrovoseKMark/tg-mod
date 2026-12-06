package com.radolyn.ayugram.ui;

import android.content.Context;
import android.util.TypedValue;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.ChatMessageCell;
import org.telegram.ui.Components.LayoutHelper;

public class AyuMessageCell extends LinearLayout {
    private final TextView dateView;
    private final ChatMessageCell messageCell;

    public AyuMessageCell(Context context, int currentAccount, Theme.ResourcesProvider resourcesProvider) {
        super(context);
        setOrientation(VERTICAL);

        dateView = new TextView(context);
        dateView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        dateView.setTypeface(AndroidUtilities.bold());
        dateView.setGravity(Gravity.START);
        dateView.setPadding(
                AndroidUtilities.dp(16),
                AndroidUtilities.dp(8),
                AndroidUtilities.dp(16),
                AndroidUtilities.dp(4)
        );
        dateView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider));
        addView(dateView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        messageCell = new ChatMessageCell(context, currentAccount, false, null, resourcesProvider);
        messageCell.setFullyDraw(true);
        addView(messageCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    public void setRevision(MessageObject messageObject, int timestamp) {
        if (timestamp > 0) {
            dateView.setText(LocaleController.formatDateTime(timestamp, false));
        } else {
            dateView.setText("");
        }
        messageCell.setMessageObject(messageObject, null, false, false, false);
    }
}
