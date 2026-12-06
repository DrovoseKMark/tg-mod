package com.radolyn.ayugram.utils;

import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;

public class AyuFileLocation {
    public String path;

    public AyuFileLocation(String path) {
        this.path = path;
    }

    public static AyuFileLocation fromFile(TLObject file) {
        if (file == null) {
            return null;
        }
        return new AyuFileLocation(FileLoader.getInstance(0).getPathToAttach(file, true).getAbsolutePath());
    }

    public static ImageLocation getImageLocation(String path) {
        TLRPC.TL_document doc = new TLRPC.TL_document();
        doc.localThumbPath = path;
        return ImageLocation.getForDocument(doc);
    }
}
