package susiska.dubstage.demucs;

import ai.onnxruntime.*;
import java.io.*;
import java.nio.*;
import java.util.*;

/** Input and output are the app's canonical 44.1 kHz stereo PCM16 WAV. */
final class Demixer {
    private static final int WINDOW = 343980;
    private static final int CONTEXT = 22050;
    private static final int STRIDE = WINDOW - 2 * CONTEXT;

    static void process(File model, File job) throws Exception {
        try (RandomAccessFile source = new RandomAccessFile(new File(job, "input"), "r");
             OutputStream vocals = new BufferedOutputStream(new FileOutputStream(new File(job, "vocals")));
             OutputStream music = new BufferedOutputStream(new FileOutputStream(new File(job, "instrumental")));
             OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            byte[] header = new byte[44]; source.readFully(header);
            ByteBuffer h = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            int bytes = h.getInt(40);
            if (h.getShort(20) != 1 || h.getShort(22) != 2 || h.getInt(24) != 44100 || h.getShort(34) != 16 || bytes <= 0 || bytes % 4 != 0 || source.length() != 44L + bytes) throw new IOException("Expected stereo PCM16 WAV at 44100 Hz");
            vocals.write(header); music.write(header);
            options.setIntraOpNumThreads(Math.min(4, Runtime.getRuntime().availableProcessors()));
            options.setInterOpNumThreads(1);
            OrtEnvironment env = OrtEnvironment.getEnvironment();
            try (OrtSession session = env.createSession(model.getPath(), options)) {
                int frames = bytes / 4;
                FloatBuffer input = ByteBuffer.allocateDirect(WINDOW * 8).order(ByteOrder.nativeOrder()).asFloatBuffer();
                byte[] pcm = new byte[WINDOW * 4];
                byte[] outVocals = new byte[STRIDE * 4], outMusic = new byte[STRIDE * 4];
                for (int start = 0; start < frames; start += STRIDE) {
                    int first = Math.max(0, start - CONTEXT);
                    int pad = Math.max(0, CONTEXT - start);
                    int count = Math.min(frames - first, WINDOW - pad);
                    source.seek(44L + first * 4L); source.readFully(pcm, 0, count * 4);
                    for (int channel = 0; channel < 2; channel++) {
                        for (int i = 0; i < WINDOW; i++) {
                            float sample = 0;
                            if (i >= pad && i < pad + count) {
                                int k = (i - pad) * 4 + channel * 2;
                                sample = (short)((pcm[k] & 255) | pcm[k + 1] << 8) / 32768f;
                            }
                            input.put(channel * WINDOW + i, sample);
                        }
                    }
                    try (OnnxTensor tensor = OnnxTensor.createTensor(env, input, new long[]{1, 2, WINDOW});
                         OrtSession.Result result = session.run(Collections.singletonMap("mix", tensor))) {
                        FloatBuffer stems = ((OnnxTensor)result.get(0)).getFloatBuffer();
                        int keep = Math.min(STRIDE, frames - start);
                        for (int i = 0; i < keep; i++) for (int channel = 0; channel < 2; channel++) {
                            int pos = channel * WINDOW + CONTEXT + i;
                            float vocal = stems.get(6 * WINDOW + pos);
                            float backing = stems.get(pos) + stems.get(2 * WINDOW + pos) + stems.get(4 * WINDOW + pos);
                            put(outVocals, i * 4 + channel * 2, vocal);
                            put(outMusic, i * 4 + channel * 2, backing);
                        }
                        vocals.write(outVocals, 0, keep * 4); music.write(outMusic, 0, keep * 4);
                    }
                }
            }
        }
    }
    private static void put(byte[] data, int offset, float value) {
        int sample = Math.max(-32768, Math.min(32767, Math.round(value * 32768)));
        data[offset] = (byte)sample; data[offset + 1] = (byte)(sample >> 8);
    }
}
