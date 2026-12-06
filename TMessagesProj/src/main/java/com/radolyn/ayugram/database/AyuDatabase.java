package com.radolyn.ayugram.database;

import androidx.room.Database;
import androidx.room.RoomDatabase;

import com.radolyn.ayugram.database.dao.DeletedMessageDao;
import com.radolyn.ayugram.database.dao.EditedMessageDao;
import com.radolyn.ayugram.database.entities.DeletedMessage;
import com.radolyn.ayugram.database.entities.DeletedMessageReaction;
import com.radolyn.ayugram.database.entities.EditedMessage;

@Database(
        entities = {DeletedMessage.class, DeletedMessageReaction.class, EditedMessage.class},
        version = 1,
        exportSchema = false
)
public abstract class AyuDatabase extends RoomDatabase {
    public abstract DeletedMessageDao deletedMessageDao();

    public abstract EditedMessageDao editedMessageDao();
}
