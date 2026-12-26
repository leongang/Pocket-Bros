package com.pocketbros;

import com.pocketbros.input.TouchCoordinateTransform;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class TouchCoordinateTransformTest {

    @Test
    public void mapsS26UltraLetterboxTo1600x720() {
        // S26 Ultra 3120x1440 (2.1667) vs 1600x720 (2.2222) -> slight top/bottom letterbox
        int[] center = TouchCoordinateTransform.mapToX11(1560f, 720f, 3120, 1440, 1600, 720);
        assertEquals(800, center[0]);
        assertEquals(360, center[1]);

        // Clamps above/left of letterbox to 0,0
        int[] topLeft = TouchCoordinateTransform.mapToX11(-20f, 0f, 3120, 1440, 1600, 720);
        assertEquals(0, topLeft[0]);
        assertEquals(0, topLeft[1]);

        // Clamps bottom-right beyond letterbox to maxX, maxY
        int[] bottomRight = TouchCoordinateTransform.mapToX11(3500f, 2000f, 3120, 1440, 1600, 720);
        assertEquals(1599, bottomRight[0]);
        assertEquals(719, bottomRight[1]);
    }
}
