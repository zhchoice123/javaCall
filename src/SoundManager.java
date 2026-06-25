package src;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.SourceDataLine;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

public class SoundManager {
    private static final AudioFormat AUDIO_FORMAT = new AudioFormat(8000f, 8, 1, true, false);
    private static final Map<String, byte[]> SOUND_CACHE = createSoundCache();
    private static final Map<String, Long> LAST_PLAY_NANOS = new ConcurrentHashMap<>();
    private static final ExecutorService AUDIO_EXECUTOR = new ThreadPoolExecutor(
            2,
            2,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<Runnable>(8),
            new ThreadFactory() {
                private int index = 1;

                @Override
                public Thread newThread(Runnable r) {
                    Thread t = new Thread(r, "javaCall-audio-" + index++);
                    t.setDaemon(true);
                    return t;
                }
            },
            new ThreadPoolExecutor.DiscardPolicy());
    private static final int LINE_POOL_SIZE = 4;
    private static final BlockingQueue<SourceDataLine> LINE_POOL = new ArrayBlockingQueue<>(LINE_POOL_SIZE);

    // 每个音频线程持有一条常开的SourceDataLine：打开声卡线路有毫秒级开销，
    // 复用后既降低播放延迟，也避免高频open/close
    private static final ThreadLocal<SourceDataLine> LINE_HOLDER = new ThreadLocal<SourceDataLine>();

    /**
     * 播放程序化合成的8-bit复古音效。音频缓冲预生成，播放任务通过小线程池限流。
     * @param type 音效类型: "slash", "parry", "stun", "hit", "omni"
     */
    public static void playSound(String type) {
        // Mute all sound effects as requested by the user
        if (true) return;

        final byte[] buf = SOUND_CACHE.get(type);
        if (buf == null || shouldThrottle(type)) {
            return;
        }

        AUDIO_EXECUTOR.execute(new Runnable() {
            @Override
            public void run() {
                SourceDataLine sdl = LINE_HOLDER.get();
                try {
                    if (sdl == null || !sdl.isOpen()) {
                        sdl = AudioSystem.getSourceDataLine(AUDIO_FORMAT);
                        sdl.open(AUDIO_FORMAT);
                        sdl.start();
                        LINE_HOLDER.set(sdl);
                    }
                    sdl.write(buf, 0, buf.length);
                    sdl.drain();
                } catch (Exception e) {
                    System.err.println("播放音效出错: " + e.getMessage());
                    // 线路异常时关闭丢弃，下次播放重建
                    if (sdl != null) {
                        try {
                            sdl.close();
                        } catch (Exception ignored) {
                            // 关闭失败可忽略
                        }
                    }
                    LINE_HOLDER.remove();
                }
            }
        });
    }

    private static boolean shouldThrottle(String type) {
        long minGap = minGapNanos(type);
        long now = System.nanoTime();
        Long last = LAST_PLAY_NANOS.get(type);
        if (last != null && now - last < minGap) {
            return true;
        }
        LAST_PLAY_NANOS.put(type, now);
        return false;
    }

    private static long minGapNanos(String type) {
        if ("omni".equals(type)) return TimeUnit.MILLISECONDS.toNanos(55);
        if ("hit".equals(type)) return TimeUnit.MILLISECONDS.toNanos(35);
        if ("stun".equals(type)) return TimeUnit.MILLISECONDS.toNanos(150);
        if ("parry_boom".equals(type)) return TimeUnit.MILLISECONDS.toNanos(120);
        if ("qi_empty".equals(type)) return TimeUnit.MILLISECONDS.toNanos(120);
        if ("ready".equals(type)) return TimeUnit.MILLISECONDS.toNanos(120);
        if ("warning".equals(type)) return TimeUnit.MILLISECONDS.toNanos(200);
        return TimeUnit.MILLISECONDS.toNanos(30);
    }

    private static Map<String, byte[]> createSoundCache() {
        Map<String, byte[]> sounds = new HashMap<>();
        sounds.put("slash", createSlash());
        sounds.put("parry", createParry());
        sounds.put("stun", createStun());
        sounds.put("hit", createHit());
        sounds.put("omni", createOmni());
        sounds.put("qi_empty", createQiEmpty());
        sounds.put("parry_boom", createParryBoom());
        sounds.put("ready", createReady());
        sounds.put("warning", createWarning());
        return Collections.unmodifiableMap(sounds);
    }

    // 技能冷却就绪提示音：清亮短"叮"（G6+D7泛音）
    private static byte[] createReady() {
        byte[] buf = new byte[700];
        for (int i = 0; i < buf.length; i++) {
            double angle1 = 2.0 * Math.PI * 1568.0 * i / 8000.0;
            double angle2 = 2.0 * Math.PI * 2349.0 * i / 8000.0;
            double mixed = Math.sin(angle1) * 0.7 + Math.sin(angle2) * 0.3;
            buf[i] = (byte) (mixed * 90.0 * Math.exp(-i / 220.0));
        }
        return buf;
    }

    // 木桩反击预警：两记低鼓点，与红圈警告构成音画双通道telegraph
    private static byte[] createWarning() {
        byte[] buf = new byte[2400];
        for (int i = 0; i < buf.length; i++) {
            int local = i < 1200 ? i : i - 1200; // 第二记鼓从中点重新起振
            double angle = 2.0 * Math.PI * 95.0 * i / 8000.0;
            double noise = (Math.random() - 0.5) * 0.2;
            buf[i] = (byte) ((Math.sin(angle) * 0.9 + noise) * 115.0 * Math.exp(-local / 200.0));
        }
        return buf;
    }

    private static byte[] createSlash() {
        byte[] buf = new byte[1200];
        for (int i = 0; i < buf.length; i++) {
            double freq = 900.0 * (1.0 - (double) i / buf.length);
            double angle = 2.0 * Math.PI * freq * i / 8000.0;
            buf[i] = (byte) (Math.sin(angle) * 120.0 * Math.exp(-i / 300.0));
        }
        return buf;
    }

    private static byte[] createParry() {
        byte[] buf = new byte[2000];
        for (int i = 0; i < buf.length; i++) {
            double angle1 = 2.0 * Math.PI * 1800.0 * i / 8000.0;
            double angle2 = 2.0 * Math.PI * 3600.0 * i / 8000.0;
            double mixed = (Math.sin(angle1) + 0.5 * Math.sin(angle2)) / 1.5;
            buf[i] = (byte) (mixed * 127.0 * Math.exp(-i / 250.0));
        }
        return buf;
    }

    private static byte[] createStun() {
        byte[] buf = new byte[2000];
        for (int i = 0; i < buf.length; i++) {
            double wobble = 1.0 + 0.15 * Math.sin(2.0 * Math.PI * 18.0 * i / 8000.0);
            double freq = 550.0 * wobble;
            double angle = 2.0 * Math.PI * freq * i / 8000.0;
            buf[i] = (byte) (Math.sin(angle) * 70.0 * Math.exp(-i / 800.0));
        }
        return buf;
    }

    private static byte[] createHit() {
        byte[] buf = new byte[1000];
        for (int i = 0; i < buf.length; i++) {
            double freq = 140.0 * (1.0 - 0.5 * (double) i / buf.length);
            double angle = 2.0 * Math.PI * freq * i / 8000.0;
            buf[i] = (byte) (Math.sin(angle) * 110.0 * Math.exp(-i / 200.0));
        }
        return buf;
    }

    private static byte[] createOmni() {
        byte[] buf = new byte[1800];
        for (int i = 0; i < buf.length; i++) {
            double progress = (double) i / buf.length;
            double freq = 2600.0 * (1.0 - progress * 0.86);
            double angle1 = 2.0 * Math.PI * freq * i / 8000.0;
            double angle2 = 2.0 * Math.PI * 950.0 * i / 8000.0;
            double noise = (Math.random() - 0.5) * 0.45;
            double mixed = Math.sin(angle1) * 0.6 + Math.sin(angle2) * 0.25 + noise * 0.15;
            buf[i] = (byte) (mixed * 125.0 * Math.exp(-i / 360.0));
        }
        return buf;
    }

    private static byte[] createQiEmpty() {
        byte[] buf = new byte[1500];
        for (int i = 0; i < buf.length; i++) {
            double angle = 2.0 * Math.PI * 120.0 * i / 8000.0;
            double signal = Math.sin(angle) > 0 ? 1.0 : -1.0;
            buf[i] = (byte) (signal * 70.0 * Math.exp(-i / 350.0));
        }
        return buf;
    }

    private static byte[] createParryBoom() {
        byte[] buf = new byte[4000];
        for (int i = 0; i < buf.length; i++) {
            double freq = 85.0 * (1.0 - 0.6 * (double) i / buf.length);
            double angle = 2.0 * Math.PI * freq * i / 8000.0;
            double noise = (Math.random() - 0.5) * 0.25;
            buf[i] = (byte) ((Math.sin(angle) + noise) * 127.0 * Math.exp(-i / 800.0));
        }
        return buf;
    }
}
