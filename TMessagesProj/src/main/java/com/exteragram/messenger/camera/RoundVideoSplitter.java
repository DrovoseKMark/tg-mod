package com.exteragram.messenger.camera;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMetadataRetriever;
import android.media.MediaMuxer;

import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.FileLog;
import org.telegram.messenger.SharedConfig;

import java.io.File;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Splits round video MP4 files longer than Telegram's 60s server video_note limit
 * into consecutive ~58s round video chunks without re-encoding.
 */
public final class RoundVideoSplitter {
    public static final long MAX_SINGLE_ROUND_DURATION_MS = 58_000L;

    public static class Segment {
        public final File file;
        public final long durationMs;

        public Segment(File file, long durationMs) {
            this.file = file;
            this.durationMs = durationMs;
        }
    }

    private RoundVideoSplitter() {
    }

    public static List<Segment> splitIfNeeded(File sourceFile, long maxChunkMs) {
        List<Segment> result = new ArrayList<>();
        if (sourceFile == null || !sourceFile.exists() || sourceFile.length() == 0) {
            return result;
        }
        long totalDurationMs = readDurationMs(sourceFile);
        if (totalDurationMs <= maxChunkMs + 500L) {
            result.add(new Segment(sourceFile, Math.max(1000L, totalDurationMs)));
            return result;
        }

        try {
            long startMs = 0L;
            int partIndex = 0;
            while (startMs < totalDurationMs - 400L) {
                long endMs = Math.min(totalDurationMs, startMs + maxChunkMs);
                File outFile = new File(
                        FileLoader.getDirectory(FileLoader.MEDIA_DIR_CACHE),
                        "round_part_" + SharedConfig.getLastLocalId() + "_" + partIndex + ".mp4"
                );
                long actualEndUs = remuxRange(sourceFile, outFile, startMs * 1000L, endMs * 1000L);
                if (!outFile.exists() || outFile.length() < 1024L || actualEndUs <= startMs * 1000L) {
                    break;
                }
                long segDur = readDurationMs(outFile);
                if (segDur <= 0) {
                    segDur = Math.max(1000L, (actualEndUs / 1000L) - startMs);
                }
                result.add(new Segment(outFile, segDur));
                long nextStartMs = actualEndUs / 1000L;
                if (nextStartMs <= startMs + 500L) {
                    nextStartMs = endMs;
                }
                startMs = nextStartMs;
                partIndex++;
            }
        } catch (Throwable e) {
            FileLog.e("RoundVideoSplitter failed, falling back to single file", e);
        }

        if (result.isEmpty()) {
            result.add(new Segment(sourceFile, Math.max(1000L, totalDurationMs)));
        }
        return result;
    }

    private static long remuxRange(File src, File dst, long startUs, long endUs) throws Exception {
        MediaExtractor extractor = new MediaExtractor();
        MediaMuxer muxer = null;
        long maxWrittenUs = startUs;
        try {
            extractor.setDataSource(src.getAbsolutePath());
            int trackCount = extractor.getTrackCount();
            int videoTrack = -1;
            int audioTrack = -1;
            int muxVideoTrack = -1;
            int muxAudioTrack = -1;

            muxer = new MediaMuxer(dst.getAbsolutePath(), MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
            for (int i = 0; i < trackCount; i++) {
                MediaFormat format = extractor.getTrackFormat(i);
                String mime = format.getString(MediaFormat.KEY_MIME);
                if (mime == null) continue;
                if (mime.startsWith("video/") && videoTrack == -1) {
                    videoTrack = i;
                    muxVideoTrack = muxer.addTrack(format);
                } else if (mime.startsWith("audio/") && audioTrack == -1) {
                    audioTrack = i;
                    muxAudioTrack = muxer.addTrack(format);
                }
            }
            if (videoTrack == -1) {
                return startUs;
            }
            muxer.start();

            long actualStartUs = startUs;
            ByteBuffer buffer = ByteBuffer.allocateDirect(1024 * 1024);
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();

            extractor.selectTrack(videoTrack);
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            boolean firstVideo = true;
            while (true) {
                int sampleSize = extractor.readSampleData(buffer, 0);
                if (sampleSize < 0) break;
                long sampleTimeUs = extractor.getSampleTime();
                if (sampleTimeUs > endUs) {
                    break;
                }
                if (firstVideo) {
                    actualStartUs = sampleTimeUs;
                    firstVideo = false;
                }
                info.offset = 0;
                info.size = sampleSize;
                info.presentationTimeUs = Math.max(0L, sampleTimeUs - actualStartUs);
                info.flags = extractor.getSampleFlags();
                muxer.writeSampleData(muxVideoTrack, buffer, info);
                if (sampleTimeUs > maxWrittenUs) {
                    maxWrittenUs = sampleTimeUs;
                }
                extractor.advance();
            }
            extractor.unselectTrack(videoTrack);

            if (audioTrack != -1 && muxAudioTrack != -1) {
                extractor.selectTrack(audioTrack);
                extractor.seekTo(actualStartUs, MediaExtractor.SEEK_TO_CLOSEST_SYNC);
                while (true) {
                    int sampleSize = extractor.readSampleData(buffer, 0);
                    if (sampleSize < 0) break;
                    long sampleTimeUs = extractor.getSampleTime();
                    if (sampleTimeUs > maxWrittenUs + 20_000L) {
                        break;
                    }
                    if (sampleTimeUs >= actualStartUs) {
                        info.offset = 0;
                        info.size = sampleSize;
                        info.presentationTimeUs = sampleTimeUs - actualStartUs;
                        info.flags = extractor.getSampleFlags();
                        muxer.writeSampleData(muxAudioTrack, buffer, info);
                    }
                    extractor.advance();
                }
                extractor.unselectTrack(audioTrack);
            }
            muxer.stop();
        } finally {
            try {
                extractor.release();
            } catch (Throwable ignored) {
            }
            if (muxer != null) {
                try {
                    muxer.release();
                } catch (Throwable ignored) {
                }
            }
        }
        return maxWrittenUs;
    }

    public static long readDurationMs(File file) {
        MediaMetadataRetriever retriever = new MediaMetadataRetriever();
        try {
            retriever.setDataSource(file.getAbsolutePath());
            String dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION);
            if (dur != null) {
                return Long.parseLong(dur);
            }
        } catch (Throwable ignored) {
        } finally {
            try {
                retriever.release();
            } catch (Throwable ignored) {
            }
        }
        return 0L;
    }
}
