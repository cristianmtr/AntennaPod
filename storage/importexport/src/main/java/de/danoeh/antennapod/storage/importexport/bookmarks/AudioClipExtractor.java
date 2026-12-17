package de.danoeh.antennapod.storage.importexport.bookmarks;

import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.media.MediaMuxer;
import androidx.annotation.Nullable;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.ByteBuffer;

public final class AudioClipExtractor {
    static final String MIME_MP3 = "audio/mpeg";
    static final String MIME_AAC = "audio/mp4a-latm";
    static final String MIME_OPUS = "audio/opus";
    static final String MIME_VORBIS = "audio/vorbis";
    private static final int MIN_BUFFER_SIZE = 256 * 1024;

    private AudioClipExtractor() {
    }

    @Nullable
    static String getExtension(@Nullable String mimeType) {
        if (mimeType == null) {
            return null;
        }
        switch (mimeType) {
            case MIME_MP3:
                return "mp3";
            case MIME_AAC:
                return "m4a";
            case MIME_OPUS:
            case MIME_VORBIS:
                return "webm";
            default:
                return null;
        }
    }

    public static File extract(String inputPath, File outputDir, String baseName,
                               long startMs, long endMs) throws IOException {
        MediaExtractor extractor = new MediaExtractor();
        File output = null;
        try {
            extractor.setDataSource(inputPath);
            int track = findAudioTrack(extractor);
            if (track < 0) {
                throw new IOException("No audio track in " + inputPath);
            }
            MediaFormat format = extractor.getTrackFormat(track);
            String mimeType = format.getString(MediaFormat.KEY_MIME);
            String extension = getExtension(mimeType);
            if (extension == null) {
                throw new IOException("Unsupported audio format: " + mimeType);
            }
            extractor.selectTrack(track);
            extractor.seekTo(startMs * 1000, MediaExtractor.SEEK_TO_PREVIOUS_SYNC);

            int bufferSize = MIN_BUFFER_SIZE;
            if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                bufferSize = Math.max(bufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE));
            }
            ByteBuffer buffer = ByteBuffer.allocateDirect(bufferSize);
            output = new File(outputDir, baseName + "." + extension);
            int samples;
            if (MIME_MP3.equals(mimeType)) {
                samples = copyRawFrames(extractor, buffer, output, endMs * 1000);
            } else {
                int outputFormat = MIME_AAC.equals(mimeType)
                        ? MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4
                        : MediaMuxer.OutputFormat.MUXER_OUTPUT_WEBM;
                samples = mux(extractor, format, buffer, output, outputFormat, endMs * 1000);
            }
            if (samples == 0) {
                throw new IOException("No audio between " + startMs + " and " + endMs + " ms");
            }
            return output;
        } catch (IOException | RuntimeException e) {
            if (output != null && output.exists()) {
                output.delete();
            }
            throw e instanceof IOException ? (IOException) e : new IOException(e);
        } finally {
            extractor.release();
        }
    }

    private static int findAudioTrack(MediaExtractor extractor) {
        for (int i = 0; i < extractor.getTrackCount(); i++) {
            String mimeType = extractor.getTrackFormat(i).getString(MediaFormat.KEY_MIME);
            if (mimeType != null && mimeType.startsWith("audio/")) {
                return i;
            }
        }
        return -1;
    }

    private static int copyRawFrames(MediaExtractor extractor, ByteBuffer buffer,
                                     File output, long endUs) throws IOException {
        byte[] bytes = new byte[buffer.capacity()];
        int samples = 0;
        try (OutputStream out = new FileOutputStream(output)) {
            while (true) {
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                if (size < 0 || extractor.getSampleTime() > endUs) {
                    break;
                }
                buffer.position(0);
                buffer.get(bytes, 0, size);
                out.write(bytes, 0, size);
                samples++;
                extractor.advance();
            }
        }
        return samples;
    }

    private static int mux(MediaExtractor extractor, MediaFormat format, ByteBuffer buffer,
                           File output, int outputFormat, long endUs) throws IOException {
        MediaMuxer muxer = new MediaMuxer(output.getAbsolutePath(), outputFormat);
        int samples = 0;
        try {
            int muxerTrack = muxer.addTrack(format);
            muxer.start();
            MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
            long firstSampleTime = -1;
            while (true) {
                buffer.clear();
                int size = extractor.readSampleData(buffer, 0);
                long sampleTime = extractor.getSampleTime();
                if (size < 0 || sampleTime > endUs) {
                    break;
                }
                if (firstSampleTime < 0) {
                    firstSampleTime = sampleTime;
                }
                int flags = (extractor.getSampleFlags() & MediaExtractor.SAMPLE_FLAG_SYNC) != 0
                        ? MediaCodec.BUFFER_FLAG_KEY_FRAME : 0;
                info.set(0, size, sampleTime - firstSampleTime, flags);
                muxer.writeSampleData(muxerTrack, buffer, info);
                samples++;
                extractor.advance();
            }
            if (samples > 0) {
                muxer.stop();
            }
        } finally {
            muxer.release();
        }
        return samples;
    }
}
