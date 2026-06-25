package src;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsEnvironment;
import java.awt.RenderingHints;
import java.awt.Transparency;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.LinkedList;
import java.util.Queue;
import javax.imageio.ImageIO;

public class ImageUtils {

    /**
     * 加载图片并移除背景的棋盘格（使背景透明）
     */
    public static BufferedImage loadAndCleanImage(String path) {
        try {
            BufferedImage original = ImageIO.read(new File(path));
            if (original == null) {
                System.err.println("无法加载图片: " + path);
                return null;
            }
            return removeCheckerboardBackground(original);
        } catch (IOException e) {
            System.err.println("加载图片出错: " + path + " - " + e.getMessage());
            return null;
        }
    }

    /**
     * 加载、去背景并一次性预缩放到目标尺寸（取绘制尺寸的2倍以兼顾Retina清晰度）。
     * 原始素材是1024x1024，逐帧实时缩放代价很高；预缩放后每帧只做小图拷贝。
     */
    public static BufferedImage loadAndCleanImage(String path, int drawW, int drawH) {
        BufferedImage cleaned = loadAndCleanImage(path);
        if (cleaned == null) {
            return null;
        }
        int targetW = Math.min(cleaned.getWidth(), drawW * 2);
        int targetH = Math.min(cleaned.getHeight(), drawH * 2);
        return scaleToCompatible(cleaned, targetW, targetH, Transparency.TRANSLUCENT);
    }

    /**
     * 缩放到指定尺寸，并尽量使用与屏幕兼容的图像格式以获得硬件加速。
     */
    public static BufferedImage scaleToCompatible(BufferedImage src, int w, int h, int transparency) {
        BufferedImage out = createCompatibleImage(w, h, transparency);
        Graphics2D g = out.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
        g.drawImage(src, 0, 0, w, h, null);
        g.dispose();
        return out;
    }

    /**
     * 将一组「已紧贴裁剪」的角色帧统一规整到同一画布。
     *
     * 修复点（见 docs/character-animation-consistency-plan.md 根因 2/4）：
     * - 不再逐帧非等比拉伸到 box 大小（那会让身体忽胖忽瘦），改为「等比缩放」；
     * - 同一张图集内的所有帧共用一个缩放系数（取最大帧贴合 box），保留帧间相对大小；
     * - 角色水平居中、底部基线对齐到画布底边，给出统一锚点，消除帧间上下跳动。
     * 返回的每帧都是 boxW×boxH 画布，绘制时 1:1 拷贝即可，不再二次缩放。
     */
    public static BufferedImage[] normalizeFramesBottomCenter(BufferedImage[] cropped, int boxW, int boxH) {
        if (cropped == null) {
            return null;
        }
        int maxW = 1;
        int maxH = 1;
        for (BufferedImage f : cropped) {
            if (f == null) continue;
            if (f.getWidth() > maxW) maxW = f.getWidth();
            if (f.getHeight() > maxH) maxH = f.getHeight();
        }
        // 按「高度」统一缩放（让该图集最高的一帧填满 box 高度），而非按 min(宽,高)。
        // 原因：刀客等宽姿势（刀展开）若按 min 缩放会被宽度限制而压矮 → 待机(高瘦)与跑动(宽)
        // 身高不一致。按高度缩放后各姿势"身高"一致；画布按需加宽以容纳最宽姿势，避免裁切刀刃。
        double scale = (double) boxH / maxH * 0.98;
        int canvasW = Math.max(boxW, (int) Math.ceil(maxW * scale));

        BufferedImage[] out = new BufferedImage[cropped.length];
        for (int i = 0; i < cropped.length; i++) {
            BufferedImage f = cropped[i];
            if (f == null) continue;
            int fw = Math.max(1, (int) Math.round(f.getWidth() * scale));
            int fh = Math.max(1, (int) Math.round(f.getHeight() * scale));
            BufferedImage canvas = createCompatibleImage(canvasW, boxH, Transparency.TRANSLUCENT);
            Graphics2D g = canvas.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            int dx = (canvasW - fw) / 2; // 水平居中
            int dy = boxH - fh;          // 底部基线对齐（脚底落在画布底边）
            g.drawImage(f, dx, dy, fw, fh, null);
            g.dispose();
            out[i] = canvas;
        }
        return out;
    }

    /**
     * 按给定系数等比缩放每帧，画布取「缩放后帧自身尺寸」(fw×fh，可变)。
     * 用于：以角色"身体中位高"定标缩放后，举刀/劈砍等武器伸出包围盒的帧不会被固定框裁切，
     * 且因系数统一，各帧身体大小一致。绘制端按 frame 自身尺寸底部对齐即可。
     */
    public static BufferedImage[] scaleFramesByFactor(BufferedImage[] cropped, double scale) {
        if (cropped == null) {
            return null;
        }
        BufferedImage[] out = new BufferedImage[cropped.length];
        for (int i = 0; i < cropped.length; i++) {
            BufferedImage f = cropped[i];
            if (f == null) continue;
            int fw = Math.max(1, (int) Math.round(f.getWidth() * scale));
            int fh = Math.max(1, (int) Math.round(f.getHeight() * scale));
            BufferedImage canvas = createCompatibleImage(fw, fh, Transparency.TRANSLUCENT);
            Graphics2D g = canvas.createGraphics();
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            g.setRenderingHint(RenderingHints.KEY_RENDERING, RenderingHints.VALUE_RENDER_QUALITY);
            g.drawImage(f, 0, 0, fw, fh, null);
            g.dispose();
            out[i] = canvas;
        }
        return out;
    }

    private static BufferedImage createCompatibleImage(int w, int h, int transparency) {
        try {
            GraphicsConfiguration gc = GraphicsEnvironment.getLocalGraphicsEnvironment()
                    .getDefaultScreenDevice().getDefaultConfiguration();
            return gc.createCompatibleImage(w, h, transparency);
        } catch (Exception e) {
            // 无图形环境时退回普通ARGB图像
            return new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        }
    }

    /**
     * 使用边缘泛洪算法（Flood Fill）将与边缘接触的灰色和白色棋盘格背景设为透明。
     * 这样可以避免角色内部的白色（如长剑反光）被错误擦除。
     */
    public static BufferedImage removeCheckerboardBackground(BufferedImage img) {
        int w = img.getWidth();
        int h = img.getHeight();
        
        // 创建一个透明底色的新图片
        BufferedImage output = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        
        boolean[][] isBackground = new boolean[w][h];
        boolean[][] visited = new boolean[w][h];
        Queue<int[]> queue = new LinkedList<>();
        
        // 判定颜色是否符合棋盘格背景特征 (白色或浅灰色)
        // 棋盘格常见颜色通常是 (255, 255, 255) 和 (224, 224, 224) 左右的灰色
        autoSeedBorder(img, queue, visited, isBackground, w, h);
        
        // BFS 泛洪
        int[] dx = {-1, 1, 0, 0};
        int[] dy = {0, 0, -1, 1};
        
        while (!queue.isEmpty()) {
            int[] curr = queue.poll();
            int cx = curr[0];
            int cy = curr[1];
            
            for (int i = 0; i < 4; i++) {
                int nx = cx + dx[i];
                int ny = cy + dy[i];
                
                if (nx >= 0 && nx < w && ny >= 0 && ny < h && !visited[nx][ny]) {
                    visited[nx][ny] = true;
                    if (isCheckerboardColor(img.getRGB(nx, ny))) {
                        isBackground[nx][ny] = true;
                        queue.add(new int[]{nx, ny});
                    }
                }
            }
        }
        
        // 构建输出图像
        for (int x = 0; x < w; x++) {
            for (int y = 0; y < h; y++) {
                if (isBackground[x][y]) {
                    output.setRGB(x, y, 0x00000000); // 设为完全透明
                } else {
                    output.setRGB(x, y, img.getRGB(x, y));
                }
            }
        }
        
        return output;
    }
    
    // 初始化种子节点：将图像四周所有符合背景色特征的像素作为起点
    private static void autoSeedBorder(BufferedImage img, Queue<int[]> queue, boolean[][] visited, boolean[][] isBackground, int w, int h) {
        // 上下边界
        for (int x = 0; x < w; x++) {
            checkAndAddSeed(img, x, 0, queue, visited, isBackground);
            checkAndAddSeed(img, x, h - 1, queue, visited, isBackground);
        }
        // 左右边界
        for (int y = 0; y < h; y++) {
            checkAndAddSeed(img, 0, y, queue, visited, isBackground);
            checkAndAddSeed(img, w - 1, y, queue, visited, isBackground);
        }
    }
    
    private static void checkAndAddSeed(BufferedImage img, int x, int y, Queue<int[]> queue, boolean[][] visited, boolean[][] isBackground) {
        if (!visited[x][y]) {
            visited[x][y] = true;
            if (isCheckerboardColor(img.getRGB(x, y))) {
                isBackground[x][y] = true;
                queue.add(new int[]{x, y});
            }
        }
    }
    
    // 判断颜色是否为棋盘格的白/灰
    private static boolean isCheckerboardColor(int rgb) {
        int r = (rgb >> 16) & 0xFF;
        int g = (rgb >> 8) & 0xFF;
        int b = rgb & 0xFF;
        
        // 判断是否为近乎纯白，或者近乎等值的浅灰/中灰
        // 棋盘格的背景色一般 R, G, B 值在 200 以上，并且差值极小（无色相的灰度）
        boolean isWhiteOrGray = r > 180 && g > 180 && b > 180 && 
                                Math.abs(r - g) < 8 && 
                                Math.abs(g - b) < 8 && 
                                Math.abs(r - b) < 8;
        return isWhiteOrGray;
    }

    /**
     * 统一角色图片颜色。只保留水墨灰度、肤色（橙/褐）和青玉佩饰（淡青/Teal），其他颜色一律转为灰度。
     */
    public static BufferedImage unifyCharacterColors(BufferedImage img) {
        if (img == null) return null;
        int w = img.getWidth();
        int h = img.getHeight();
        
        BufferedImage out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int rgb = img.getRGB(x, y);
                int alpha = (rgb >> 24) & 0xFF;
                if (alpha == 0) {
                    out.setRGB(x, y, 0);
                    continue;
                }
                
                int r = (rgb >> 16) & 0xFF;
                int g = (rgb >> 8) & 0xFF;
                int b = rgb & 0xFF;
                
                // 通道间最大差值
                int maxVal = Math.max(r, Math.max(g, b));
                int minVal = Math.min(r, Math.min(g, b));
                int maxDiff = maxVal - minVal;
                
                // 如果色差小，属于自然的黑/白/灰，直接保留
                if (maxDiff <= 25) {
                    out.setRGB(x, y, rgb);
                    continue;
                }
                
                // 转换到 HSB 来更精准地识别色域
                float[] hsb = new float[3];
                Color.RGBtoHSB(r, g, b, hsb);
                float hue = hsb[0] * 360;   // 0 .. 360
                float sat = hsb[1];         // 0 .. 1
                
                // 1. 肤色/褐色区域 (橙褐)：Hue 大约在 12 到 55 度之间，且饱和度适中
                boolean isSkin = (hue >= 12 && hue <= 55) && (sat >= 0.15 && sat <= 0.85);
                
                // 2. 青玉饰物区域 (淡青/Teal/Cyan)：Hue 大约在 135 到 215 度之间
                boolean isTeal = (hue >= 135 && hue <= 215) && (sat >= 0.15 && sat <= 0.95);
                
                if (isSkin || isTeal) {
                    // 保留原本的色彩
                    out.setRGB(x, y, rgb);
                } else {
                    // 其他色彩（如大红、紫色等）转为水墨灰度
                    int gray = (int) (0.299 * r + 0.587 * g + 0.114 * b);
                    int newRgb = (alpha << 24) | (gray << 16) | (gray << 8) | gray;
                    out.setRGB(x, y, newRgb);
                }
            }
        }
        return out;
    }
}
