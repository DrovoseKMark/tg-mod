package com.radolyn.ayugram.ui;

import android.content.Context;
import android.text.TextUtils;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.radolyn.ayugram.database.entities.EditedMessage;
import com.radolyn.ayugram.messages.AyuMessagesController;
import com.radolyn.ayugram.proprietary.AyuMessageUtils;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.R;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;

import java.util.ArrayList;
import java.util.List;

public class AyuMessageHistory extends BaseFragment {
    private final long dialogId;
    private final int messageId;
    private final MessageObject currentMessage;
    private final ArrayList<RevisionItem> revisions = new ArrayList<>();

    private static class RevisionItem {
        final MessageObject messageObject;
        final int timestamp;

        RevisionItem(MessageObject messageObject, int timestamp) {
            this.messageObject = messageObject;
            this.timestamp = timestamp;
        }
    }

    public AyuMessageHistory(long dialogId, MessageObject currentMessage) {
        this.dialogId = dialogId;
        this.currentMessage = currentMessage;
        this.messageId = currentMessage != null ? currentMessage.getId() : 0;
    }

    @Override
    public boolean onFragmentCreate() {
        loadRevisions();
        return super.onFragmentCreate();
    }

    private void loadRevisions() {
        revisions.clear();
        if (currentMessage != null && currentMessage.messageOwner != null) {
            TLRPC.TL_message latestCopy = new TLRPC.TL_message();
            latestCopy.id = currentMessage.getId();
            latestCopy.dialog_id = dialogId;
            latestCopy.date = currentMessage.messageOwner.date;
            latestCopy.edit_date = currentMessage.messageOwner.edit_date;
            latestCopy.flags = currentMessage.messageOwner.flags;
            latestCopy.out = currentMessage.isOut();
            latestCopy.peer_id = currentMessage.messageOwner.peer_id;
            latestCopy.from_id = currentMessage.messageOwner.from_id;
            latestCopy.message = currentMessage.messageOwner.message;
            latestCopy.entities = currentMessage.messageOwner.entities;
            latestCopy.media = currentMessage.messageOwner.media;
            latestCopy.attachPath = currentMessage.messageOwner.attachPath;
            int ts = currentMessage.messageOwner.edit_date > 0
                    ? currentMessage.messageOwner.edit_date
                    : currentMessage.messageOwner.date;
            revisions.add(new RevisionItem(
                    new MessageObject(currentAccount, latestCopy, getMessagesController().getUsers(), getMessagesController().getChats(), true, true),
                    ts
            ));
        }

        List<EditedMessage> list = AyuMessagesController.getInstance().getRevisions(currentAccount, dialogId, messageId);
        if (list != null) {
            for (EditedMessage em : list) {
                TLRPC.TL_message tlMsg = AyuMessageUtils.map(em, currentAccount);
                if (tlMsg != null) {
                    MessageObject obj = new MessageObject(
                            currentAccount, tlMsg, getMessagesController().getUsers(), getMessagesController().getChats(), true, true
                    );
                    int ts = em.editDate > 0 ? em.editDate : em.date;
                    revisions.add(new RevisionItem(obj, ts));
                }
            }
        }
    }

    @Override
    public View createView(Context context) {
        actionBar.setBackButtonImage(R.drawable.ic_ab_back);
        actionBar.setAllowOverlayTitle(true);
        actionBar.setTitle(LocaleController.getString(R.string.EditsHistoryTitle));
        actionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                }
            }
        });

        FrameLayout frameLayout = new FrameLayout(context);
        frameLayout.setBackgroundColor(Theme.getColor(Theme.key_windowBackgroundGray));

        RecyclerListView listView = new RecyclerListView(context);
        listView.setLayoutManager(new LinearLayoutManager(context, LinearLayoutManager.VERTICAL, false));
        listView.setAdapter(new RecyclerListView.SelectionAdapter() {
            @Override
            public boolean isEnabled(RecyclerView.ViewHolder holder) {
                return true;
            }

            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
                AyuMessageCell cell = new AyuMessageCell(context, currentAccount, getResourceProvider());
                cell.setBackgroundColor(Theme.getColor(Theme.key_chat_wallpaper));
                return new RecyclerListView.Holder(cell);
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder holder, int position) {
                RevisionItem item = revisions.get(position);
                ((AyuMessageCell) holder.itemView).setRevision(item.messageObject, item.timestamp);
            }

            @Override
            public int getItemCount() {
                return revisions.size();
            }
        });
        listView.setOnItemClickListener((view, position) -> {
            if (position < 0 || position >= revisions.size()) {
                return;
            }
            MessageObject obj = revisions.get(position).messageObject;
            if (obj != null && obj.messageOwner != null && !TextUtils.isEmpty(obj.messageOwner.message)) {
                AndroidUtilities.addToClipboard(obj.messageOwner.message);
                BulletinFactory.of(this).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
            }
        });
        frameLayout.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        fragmentView = frameLayout;
        return fragmentView;
    }
}
