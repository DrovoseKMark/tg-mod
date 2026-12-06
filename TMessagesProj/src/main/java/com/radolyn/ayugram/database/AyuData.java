package com.radolyn.ayugram.database;

import androidx.room.Room;

import com.radolyn.ayugram.AyuConstants;
import com.radolyn.ayugram.database.dao.DeletedMessageDao;
import com.radolyn.ayugram.database.dao.EditedMessageDao;

import org.telegram.messenger.ApplicationLoader;

public class AyuData {
    private static volatile AyuDatabase database;

    static {
        init();
    }

    private static void init() {
        if (database != null) {
            return;
        }
        synchronized (AyuData.class) {
            if (database == null) {
                database = Room.databaseBuilder(
                                ApplicationLoader.applicationContext,
                                AyuDatabase.class,
                                AyuConstants.AYU_DATABASE
                        )
                        .allowMainThreadQueries()
                        .fallbackToDestructiveMigration(true)
                        .build();
            }
        }
    }

    public static DeletedMessageDao getDeletedMessageDao() {
        init();
        return database.deletedMessageDao();
    }

    public static EditedMessageDao getEditedMessageDao() {
        init();
        return database.editedMessageDao();
    }

    public static void clean() {
        init();
        database.clearAllTables();
    }
}
