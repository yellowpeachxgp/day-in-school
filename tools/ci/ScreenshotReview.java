import java.awt.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import javax.imageio.ImageIO;

// 只读展示 Roborazzi 差异报告中的候选图，不修改任何基线和原始截图。
class ScreenshotReview {
    public static void main(String[] args) throws Exception {
        var root = Path.of("feature", args[0], "build/outputs/roborazzi-compare/debug");
        try (var stream = Files.list(root)) {
            var files = stream.filter(p -> p.toString().endsWith("_actual.png")).sorted().toList();
            if (files.isEmpty()) return;
            int columns = Math.min(5, files.size());
            int rows = (files.size() + columns - 1) / columns;
            var sheet = new BufferedImage(242 * columns, 520 * rows, BufferedImage.TYPE_INT_RGB);
            var g = sheet.createGraphics();
            g.setColor(Color.WHITE);
            g.fillRect(0, 0, sheet.getWidth(), sheet.getHeight());
            g.setColor(Color.BLACK);
            g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            for (int i = 0; i < files.size(); i++) {
                var frame = ImageIO.read(files.get(i).toFile());
                var label = files.get(i).getFileName().toString().replace("_actual.png", "");
                int x = i % columns * 242, y = i / columns * 520;
                double scale = Math.min(238d / frame.getWidth(), 490d / frame.getHeight());
                g.drawString(label.substring(label.lastIndexOf('.') + 1), x + 4, y + 15);
                g.drawImage(frame, x, y + 22, (int) (frame.getWidth() * scale), (int) (frame.getHeight() * scale), null);
            }
            g.dispose();
            ImageIO.write(sheet, "png", Path.of(args[1]).toFile());
        }
    }
}
