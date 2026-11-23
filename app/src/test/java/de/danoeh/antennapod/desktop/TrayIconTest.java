package de.danoeh.antennapod.desktop;

import static org.junit.Assert.assertEquals;

import java.awt.Color;
import java.awt.image.BufferedImage;
import org.junit.Test;

public class TrayIconTest {
    @Test
    public void testPlayingBarIsFullBlue() {
        BufferedImage icon = TrayManager.withStateBar(artwork(16, 16, Color.RED), TrayManager.STATE_PLAYING);
        assertEquals(16, icon.getWidth());
        assertEquals(16, icon.getHeight());
        for (int x = 0; x < 16; x++) {
            assertEquals(TrayManager.STATE_PLAYING.getRGB(), icon.getRGB(x, 15));
        }
        // above the bar the icon is untouched
        assertEquals(Color.RED.getRGB(), icon.getRGB(8, 8));
    }

    @Test
    public void testPausedBarIsFullAmber() {
        BufferedImage icon = TrayManager.withStateBar(artwork(16, 16, Color.RED), TrayManager.STATE_PAUSED);
        assertEquals(TrayManager.STATE_PAUSED.getRGB(), icon.getRGB(0, 15));
        assertEquals(TrayManager.STATE_PAUSED.getRGB(), icon.getRGB(15, 14));
        assertEquals(Color.RED.getRGB(), icon.getRGB(8, 8));
    }

    private static BufferedImage artwork(int width, int height, Color color) {
        BufferedImage image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
        java.awt.Graphics2D g = image.createGraphics();
        g.setColor(color);
        g.fillRect(0, 0, width, height);
        g.dispose();
        return image;
    }
}
