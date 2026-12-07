package id.shisen.app.ui.player;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Pengujian perhitungan tinggi stage Portrait 16:9 agar tidak memakai lebar Landscape yang basi. */
public class PortraitPlayerLayoutTest {

    @Test
    public void staleLandscapeRootWidthFallsBackToPortraitDisplayMin() {
        int height = PlayerActivity.resolvePortraitPlayerHeightPx(2400, 1080, 2400, 1080, 660);
        assertEquals(607, height);
    }

    @Test
    public void measuredPortraitRootUsesRootWidth() {
        int height = PlayerActivity.resolvePortraitPlayerHeightPx(1080, 2400, 1080, 2400, 660);
        assertEquals(607, height);
    }

    @Test
    public void unmeasuredRootUsesSmallerDisplayDimension() {
        int height = PlayerActivity.resolvePortraitPlayerHeightPx(0, 0, 2400, 1080, 660);
        assertEquals(607, height);
    }

    @Test
    public void zeroDimensionsReturnFallbackHeight() {
        int height = PlayerActivity.resolvePortraitPlayerHeightPx(0, 0, 0, 0, 660);
        assertEquals(660, height);
    }
}
