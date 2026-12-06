package com.radolyn.ayugram.database.entities;

import androidx.room.Entity;
import androidx.room.ForeignKey;
import androidx.room.Index;
import androidx.room.PrimaryKey;

@Entity(
        indices = {@Index("deletedMessageId")},
        foreignKeys = @ForeignKey(
                entity = DeletedMessage.class,
                parentColumns = "fakeId",
                childColumns = "deletedMessageId",
                onDelete = ForeignKey.CASCADE
        )
)
public class DeletedMessageReaction {
    @PrimaryKey(autoGenerate = true)
    public long fakeId;
    public long deletedMessageId;
    public String emoticon;
    public long documentId;
    public boolean isCustom;
    public int count;
    public boolean selfSelected;
}
