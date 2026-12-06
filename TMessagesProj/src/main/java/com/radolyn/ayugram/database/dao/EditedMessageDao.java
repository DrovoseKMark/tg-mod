package com.radolyn.ayugram.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;

import com.radolyn.ayugram.database.entities.EditedMessage;

import java.util.List;

@Dao
public interface EditedMessageDao {
    @Query("SELECT * FROM editedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId ORDER BY entityCreateDate DESC")
    List<EditedMessage> getAllRevisions(long userId, long dialogId, int messageId);

    @Query("SELECT * FROM editedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId ORDER BY entityCreateDate DESC LIMIT 1")
    EditedMessage getLastRevision(long userId, long dialogId, int messageId);

    @Query("SELECT EXISTS(SELECT 1 FROM editedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId)")
    boolean hasAnyRevisions(long userId, long dialogId, int messageId);

    @Query("SELECT COUNT(*) FROM editedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId")
    int getRevisionsCount(long userId, long dialogId, int messageId);

    @Insert
    void insert(EditedMessage msg);

    @Query("UPDATE editedmessage SET mediaPath = :mediaPath WHERE fakeId = :fakeId")
    void updateMediaPath(long fakeId, String mediaPath);

    @Query("DELETE FROM editedmessage")
    void deleteAll();
}
