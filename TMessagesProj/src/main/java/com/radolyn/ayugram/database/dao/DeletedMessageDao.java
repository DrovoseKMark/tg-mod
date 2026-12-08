package com.radolyn.ayugram.database.dao;

import androidx.room.Dao;
import androidx.room.Insert;
import androidx.room.Query;
import androidx.room.Transaction;

import com.radolyn.ayugram.database.entities.DeletedMessage;
import com.radolyn.ayugram.database.entities.DeletedMessageFull;
import com.radolyn.ayugram.database.entities.DeletedMessageReaction;

import java.util.List;

@Dao
public interface DeletedMessageDao {
    @Transaction
    @Query("SELECT * FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId LIMIT 1")
    DeletedMessageFull getMessage(long userId, long dialogId, int messageId);

    @Transaction
    @Query("SELECT * FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND topicId = :topicId AND messageId >= :startId AND messageId <= :endId ORDER BY messageId DESC LIMIT :limit")
    List<DeletedMessageFull> getMessages(long userId, long dialogId, long topicId, int startId, int endId, int limit);

    @Transaction
    @Query("SELECT * FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId >= :startId AND messageId <= :endId ORDER BY messageId DESC LIMIT :limit")
    List<DeletedMessageFull> getMessagesAllTopics(long userId, long dialogId, int startId, int endId, int limit);

    @Transaction
    @Query("SELECT * FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND groupedId = :groupedId")
    List<DeletedMessageFull> getMessagesGrouped(long userId, long dialogId, long groupedId);

    @Transaction
    @Query("SELECT * FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId ORDER BY messageId DESC LIMIT 1")
    DeletedMessageFull getLastMessage(long userId, long dialogId);

    @Query("SELECT EXISTS(SELECT 1 FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId)")
    boolean hasMessagesForDialog(long userId, long dialogId);

    @Query("SELECT EXISTS(SELECT 1 FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND topicId = :topicId AND messageId = :messageId)")
    boolean exists(long userId, long dialogId, long topicId, int messageId);

    @Query("SELECT EXISTS(SELECT 1 FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId)")
    boolean existsAnyTopic(long userId, long dialogId, int messageId);

    @Insert
    long insert(DeletedMessage msg);

    @Insert
    void insertReaction(DeletedMessageReaction reaction);

    @Query("DELETE FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId AND messageId = :messageId")
    void delete(long userId, long dialogId, int messageId);

    @Query("DELETE FROM deletedmessage WHERE userId = :userId AND messageId = :messageId")
    void deleteByMessageId(long userId, int messageId);

    @Query("DELETE FROM deletedmessage WHERE userId = :userId AND dialogId = :dialogId")
    void deleteForDialog(long userId, long dialogId);

    @Query("DELETE FROM deletedmessage")
    void deleteAll();
}
