package __PACKAGE__;

import android.content.Context;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioTrack;
import android.media.MediaCodec;
import android.media.MediaExtractor;
import android.media.MediaFormat;
import android.net.Uri;
import android.os.Build;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;

/**
 * 4.2 · La parte del motor que habla con el móvil: el decodificador de Android (MediaCodec) y la salida de sonido
 * (AudioTrack). Es el mismo código de la 4.1 (antes vivía dentro de NovaAudioPlugin.java), sin cambios.
 */
final class NovaAudioIO {
    private NovaAudioIO() { }

    // ---------------------------------------------------------------- decodificar con el propio móvil
    static final class AndroidDecoder implements NovaAudioEngine.Decoder {
        private final MediaExtractor ex = new MediaExtractor();
        private MediaCodec codec;
        private final MediaCodec.BufferInfo info = new MediaCodec.BufferInfo();
        private int sr, ch, enc = AudioFormat.ENCODING_PCM_16BIT, viene = enc;   // (viene: cómo están los números de lo que no va comprimido)
        private long dur;
        private boolean inDone, outDone;
        // lo decodificado que espera (muestras intercaladas)
        private float[] pend = new float[0];
        private int pendPos, pendLen;
        private long skipUntil = -1;
        /* El codificador añade silencio al principio y al final (retardo y relleno; MP3 y AAC). Se quita, para que las canciones de un
           disco vayan pegadas de verdad. 9.0 · Android también lo quita si el formato se lo dice, y así se quitaba DOS veces (unos 25 ms
           de música de menos en cada unión): ahora se le dice que no hay y se quita solo aquí, igual al empezar que al mover la barra. */
        private int skipStart = 0, holdBack = 0;
        private long delayUs = 0;

        AndroidDecoder(Context ctx, String src) throws Exception {
            // el hilo que decodifica, con prioridad de sonido: que Android no lo frene en segundo plano
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO); } catch (Throwable ignored) { }
            try {
                if (src.startsWith("content://")) ex.setDataSource(ctx, Uri.parse(src), null);
                else if (src.startsWith("file://")) ex.setDataSource(Uri.parse(src).getPath());
                else ex.setDataSource(src);
                int track = -1;
                MediaFormat f = null;
                for (int i = 0; i < ex.getTrackCount(); i++) {
                    MediaFormat tf = ex.getTrackFormat(i);
                    String mime = tf.getString(MediaFormat.KEY_MIME);
                    if (mime != null && mime.startsWith("audio/")) { track = i; f = tf; break; }
                }
                if (track < 0) throw new Exception("el archivo no tiene sonido");
                ex.selectTrack(track);
                String mime = f.getString(MediaFormat.KEY_MIME);
                sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                dur = f.containsKey(MediaFormat.KEY_DURATION) ? f.getLong(MediaFormat.KEY_DURATION) : 0;
                try { if (f.containsKey("encoder-delay")) skipStart = Math.max(0, Math.min(sr, f.getInteger("encoder-delay"))); } catch (Throwable ignored) { }
                try { if (f.containsKey("encoder-padding")) holdBack = Math.max(0, Math.min(sr, f.getInteger("encoder-padding"))); } catch (Throwable ignored) { }
                delayUs = skipStart * 1_000_000L / Math.max(1, sr);
                sinRelleno(f);
                codec = MediaCodec.createDecoderByType(mime);
                boolean configured = false;
                if (!NovaAudioEngine.pideDecimales(mime)) { if (f.containsKey("pcm-encoding")) enc = viene = f.getInteger("pcm-encoding"); }
                else if (Build.VERSION.SDK_INT >= 24) {
                    try {
                        MediaFormat ff = ex.getTrackFormat(track);
                        sinRelleno(ff);
                        ff.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_FLOAT);
                        codec.configure(ff, null, null, 0);
                        configured = true;
                    } catch (Throwable t) {
                        codec.release();
                        codec = MediaCodec.createDecoderByType(mime);
                    }
                }
                if (!configured) codec.configure(f, null, null, 0);
                codec.start();
                /* lee hasta el primer sonido: así se sabe la frecuencia y los canales reales (algunos AAC los cambian) */
                for (int i = 0; i < 400 && pendLen == 0 && !outDone; i++) step();
            } catch (Exception e) {
                close();
                throw e;
            }
        }

        private static void sinRelleno(MediaFormat f) {
            if (f.containsKey("encoder-delay")) f.setInteger("encoder-delay", 0);
            if (f.containsKey("encoder-padding")) f.setInteger("encoder-padding", 0);
        }

        public int sampleRate() { return sr; }
        public int channels() { return ch; }
        public long durationUs() { return dur; }

        public int read(float[] dst, int maxFrames) throws Exception {
            for (int tries = 0; tries < 50; tries++) {
                int c = Math.max(1, ch);
                // el relleno del final no se da nunca: se guarda hasta saber que no queda más
                int usable = pendLen / c - holdBack;
                if (usable > 0) {
                    int frames = Math.min(maxFrames, usable);
                    int n = frames * c;
                    System.arraycopy(pend, pendPos, dst, 0, n);
                    pendPos += n;
                    pendLen -= n;
                    return frames;
                }
                if (outDone) return -1;
                step();
            }
            return 0;
        }

        /** Un paso del decodificador: le da datos y recoge sonido. */
        private void step() throws Exception {
            if (!inDone) {
                int ii = codec.dequeueInputBuffer(4000);
                if (ii >= 0) {
                    ByteBuffer b = codec.getInputBuffer(ii);
                    int n = b == null ? -1 : ex.readSampleData(b, 0);
                    if (n < 0) {
                        codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM);
                        inDone = true;
                    } else {
                        codec.queueInputBuffer(ii, 0, n, ex.getSampleTime(), 0);
                        ex.advance();
                    }
                }
            }
            int oi = codec.dequeueOutputBuffer(info, 4000);
            if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                MediaFormat of = codec.getOutputFormat();
                if (of.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sr = of.getInteger(MediaFormat.KEY_SAMPLE_RATE);
                if (of.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) ch = of.getInteger(MediaFormat.KEY_CHANNEL_COUNT);
                enc = Build.VERSION.SDK_INT >= 24 && of.containsKey(MediaFormat.KEY_PCM_ENCODING) ? of.getInteger(MediaFormat.KEY_PCM_ENCODING) : viene;
                return;
            }
            if (oi < 0) return;
            ByteBuffer ob = codec.getOutputBuffer(oi);
            if (ob != null && info.size > 0) {
                ob.position(info.offset);
                ob.limit(info.offset + info.size);
                ob.order(ByteOrder.LITTLE_ENDIAN);
                int c = Math.max(1, ch);
                // lo que aún esperaba se pone al principio y lo nuevo detrás
                if (pendPos > 0 && pendLen > 0) System.arraycopy(pend, pendPos, pend, 0, pendLen);
                pendPos = 0;
                ensure(pendLen + ob.remaining() / NovaAudioEngine.bytesDe(enc));
                int samples = NovaAudioEngine.aDecimales(ob, enc, pend, pendLen);
                samples -= samples % c;
                int newFrom = pendLen;
                pendLen += samples;
                int newFrames = samples / c, drop = 0;
                /* después de saltar: se tira lo que queda antes del punto exacto */
                if (skipUntil >= 0) {
                    long pts = info.presentationTimeUs;
                    if (pts < skipUntil) drop = (int) Math.min(newFrames, (skipUntil - pts) * sr / 1_000_000L);
                    if (newFrames - drop > 0) skipUntil = -1;
                } else if (skipStart > 0) {
                    drop = Math.min(newFrames, skipStart);
                    skipStart -= drop;
                }
                if (drop > 0) {
                    System.arraycopy(pend, newFrom + drop * c, pend, newFrom, (newFrames - drop) * c);
                    pendLen -= drop * c;
                }
            }
            codec.releaseOutputBuffer(oi, false);
            if ((info.flags & MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) outDone = true;
        }

        private void ensure(int n) { if (pend.length < n) pend = java.util.Arrays.copyOf(pend, Math.max(n, pend.length * 2)); }

        public void seekUs(long us) {
            us += delayUs;
            // (un poco antes: a los primeros trozos de MP3 y AAC les falta lo de los anteriores, y suenan rotos; esos se tiran)
            ex.seekTo(Math.max(0, us - 100_000), MediaExtractor.SEEK_TO_PREVIOUS_SYNC);
            codec.flush();
            inDone = false;
            outDone = false;
            pendLen = 0;
            pendPos = 0;
            skipUntil = us;
            skipStart = 0;
        }

        public void close() {
            try { if (codec != null) { codec.stop(); codec.release(); } } catch (Throwable ignored) { }
            codec = null;
            try { ex.release(); } catch (Throwable ignored) { }
        }
    }

    // ---------------------------------------------------------------- la salida de sonido
    static final class AndroidOutput implements NovaAudioEngine.Output {
        private final AudioTrack track;
        private final int sr;
        /* 4.0b3 · cuánto tarda en oírse lo que se escribe: se pregunta a Android cada 0,2 s qué trama está sonando de
           verdad (incluye el retraso del Bluetooth en los móviles que lo dicen) */
        private long written, lastQ;
        private volatile long lat;
        /* 6.2 · «Velocidad»: Android la cambia al sacar el sonido, sin cambiar el tono (lo que suena sigue contándose en
           segundos de la canción, así que la barra, la letra y las mezclas siguen bien) */
        static volatile float speed = 1f;
        private float applied = 1f;
        /* (diagnóstico y pruebas) la velocidad que dice Android que lleva de verdad, y si no la ha querido, por qué */
        static volatile float real = 1f;
        static volatile String speedErr = "";
        /* 9.0 · (pruebas) lo que sale por el altavoz, apuntado para poder medirlo: mientras haya cinta y hasta que se llene */
        static volatile short[] cinta;
        static volatile int cintaN, cintaSr;
        private final android.media.AudioTimestamp ts = new android.media.AudioTimestamp();
        /* 9.0 beta 3 · la salida que está abierta, para preguntarle por dónde suena de verdad */
        private static volatile AudioTrack abierta;
        /** El aparato por el que sale el sonido ahora mismo; null si no está sonando (o Android no lo dice). */
        static android.media.AudioDeviceInfo aparato() {
            AudioTrack t = abierta;
            try { return t == null || t.getPlayState() != AudioTrack.PLAYSTATE_PLAYING ? null : t.getRoutedDevice(); } catch (Throwable e) { return null; }
        }

        AndroidOutput(int sr) {
            this.sr = sr;
            int min = AudioTrack.getMinBufferSize(sr, AudioFormat.CHANNEL_OUT_STEREO, AudioFormat.ENCODING_PCM_FLOAT);
            AudioAttributes aa = new AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build();
            AudioFormat af = new AudioFormat.Builder().setSampleRate(sr).setEncoding(AudioFormat.ENCODING_PCM_FLOAT).setChannelMask(AudioFormat.CHANNEL_OUT_STEREO).build();
            track = new AudioTrack.Builder().setAudioAttributes(aa).setAudioFormat(af)
                .setBufferSizeInBytes(Math.max(min * 2, sr / 5 * 2 * 4)).setTransferMode(AudioTrack.MODE_STREAM).build();
            long b = sr / 5; try { b = track.getBufferSizeInFrames(); } catch (Throwable ignored) { }
            lat = b;
            abierta = track;
        }

        public int sampleRate() { return sr; }
        public void start() {
            // el hilo que da el sonido al altavoz: la prioridad más alta de sonido (sin cortes con la pantalla apagada)
            try { android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_URGENT_AUDIO); } catch (Throwable ignored) { }
            try { track.play(); } catch (Throwable ignored) { }
        }
        public void write(float[] st, int frames) {
            float sp = speed;
            if (sp != applied) {
                applied = sp;
                try { track.setPlaybackParams(new android.media.PlaybackParams().setSpeed(sp).setPitch(1f)); speedErr = ""; } catch (Throwable e) { speedErr = String.valueOf(e); }
                try { real = track.getPlaybackParams().getSpeed(); } catch (Throwable e) { real = -1f; }
            }
            short[] c = cinta;
            if (c != null) { int n = cintaN; for (int i = 0; i < frames * 2 && n < c.length; i++) c[n++] = (short) Math.max(-32768, Math.min(32767, Math.round(st[i] * 32767f))); cintaSr = sr; cintaN = n; }
            track.write(st, 0, frames * 2, AudioTrack.WRITE_BLOCKING);
            written += frames;
            long now = System.nanoTime();
            if (now - lastQ > 200_000_000L) { lastQ = now; measure(now); }
        }
        private void measure(long now) {
            long l = -1;
            try {
                if (track.getTimestamp(ts)) l = written - (ts.framePosition + Math.round((now - ts.nanoTime) * (double) sr * applied / 1e9));
            } catch (Throwable ignored) { }
            if (l < 0 || l > 2L * sr) { try { l = written - (track.getPlaybackHeadPosition() & 0xFFFFFFFFL); } catch (Throwable ignored) { l = -1; } }
            if (l < 0 || l > 2L * sr) return;
            long c = lat; lat = c <= 0 ? l : (c * 3 + l) / 4;
        }
        public long latencyFrames() { return lat; }
        public void pause() { try { track.pause(); } catch (Throwable ignored) { } }
        public void flush() { try { track.flush(); } catch (Throwable ignored) { } }
        public void close() { if (abierta == track) abierta = null; try { track.stop(); } catch (Throwable ignored) { } track.release(); }
    }
}
